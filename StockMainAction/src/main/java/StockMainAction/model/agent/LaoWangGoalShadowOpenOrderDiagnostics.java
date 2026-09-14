package StockMainAction.model.agent;

import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.ObservedOrderStatus;
import StockMainAction.model.belief.ObservedOrderType;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Bounded streaming collector for the Phase2C.5.2 open-order reconciliation.
 * It observes an owner-filtered diagnostic projection only; it never reads or
 * mutates the OrderBook and never participates in a Goal decision.
 */
final class LaoWangGoalShadowOpenOrderDiagnostics {
    private static final int MAX_SAMPLES = 256;
    private static final Comparator<OwnerOpenOrderDiagnostic> STABLE_ORDER =
            Comparator.comparing((OwnerOpenOrderDiagnostic row) -> row.side().name())
                    .thenComparing(row -> row.type().name())
                    .thenComparingDouble(OwnerOpenOrderDiagnostic::price)
                    .thenComparingInt(OwnerOpenOrderDiagnostic::originalQuantity)
                    .thenComparingInt(OwnerOpenOrderDiagnostic::remainingQuantity);

    private final String actorId;
    private final Deque<Integer> obstructionDurations = new ArrayDeque<>();
    private final Deque<OpenOrderObstructionEpisode> obstructionEpisodes = new ArrayDeque<>();
    private final Deque<NoGoalObstructionOverlap> noGoalOverlaps = new ArrayDeque<>();
    private final Map<String, OwnerOpenOrderDiagnostic> previousRows = new HashMap<>();
    private EpisodeState openObstruction;
    private OpenOrderObstructionEpisode longestObstructionEpisode;
    private NoGoalState openNoGoal;
    private long obstructionTicks;
    private long obstructionEpisodeCount;
    private int maxObstructionDuration;
    private long noGoalTicksOverlappingObstruction;
    private long noGoalEpisodesOverlappingObstruction;
    private long terminalRowsObserved;
    private long zeroRemainingRowsObserved;
    private long terminalRowsCountedAsObstruction;
    private long zeroRemainingRowsCountedAsObstruction;
    private long foreignRowsIgnored;
    private long summaryFallbackObstructionTicks;
    private long summaryFallbackEpisodeCount;
    private int lastTick = -1;

    LaoWangGoalShadowOpenOrderDiagnostics(String actorId) {
        this.actorId = actorId;
        reset();
    }

    void reset() {
        obstructionDurations.clear();
        obstructionEpisodes.clear();
        noGoalOverlaps.clear();
        previousRows.clear();
        openObstruction = null;
        longestObstructionEpisode = null;
        openNoGoal = null;
        obstructionTicks = 0;
        obstructionEpisodeCount = 0;
        maxObstructionDuration = 0;
        noGoalTicksOverlappingObstruction = 0;
        noGoalEpisodesOverlappingObstruction = 0;
        terminalRowsObserved = 0;
        zeroRemainingRowsObserved = 0;
        terminalRowsCountedAsObstruction = 0;
        zeroRemainingRowsCountedAsObstruction = 0;
        foreignRowsIgnored = 0;
        summaryFallbackObstructionTicks = 0;
        summaryFallbackEpisodeCount = 0;
        lastTick = -1;
    }

    void record(
            GoalShadowTrace point,
            java.util.Collection<OwnerOpenOrderDiagnostic> suppliedRows) {
        if (point == null) throw new NullPointerException("point");
        int tick = point.tick();
        GoalType candidateGoalType = point.assessment().candidateGoalType();
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        if (tick < lastTick) throw new IllegalArgumentException("open-order ticks must be monotonic");
        lastTick = tick;

        List<OwnerOpenOrderDiagnostic> allRows = suppliedRows == null
                ? List.of() : suppliedRows.stream().filter(java.util.Objects::nonNull).toList();
        boolean detailProjectionProvided = suppliedRows != null;
        List<OwnerOpenOrderDiagnostic> ownedRows = new ArrayList<>();
        for (OwnerOpenOrderDiagnostic row : allRows) {
            if (!actorId.equals(row.ownerAgentId())) {
                foreignRowsIgnored++;
                continue;
            }
            ownedRows.add(row);
            if (row.terminal()) terminalRowsObserved++;
            if (row.remainingQuantity() == 0) zeroRemainingRowsObserved++;
        }
        Map<String, OwnerOpenOrderDiagnostic> currentRows = new HashMap<>();
        for (OwnerOpenOrderDiagnostic row : ownedRows) currentRows.put(row.orderId(), row);
        List<OwnerOpenOrderDiagnostic> workingRows = ownedRows.stream()
                .filter(OwnerOpenOrderDiagnostic::working)
                .sorted(STABLE_ORDER)
                .toList();
        boolean hasOwnedDetail = detailProjectionProvided;
        GoalDecision decision = point.decision();
        OpenOrderExecutionAssessment assessment = point.openOrderExecutionAssessment();
        boolean obstructed = hasOwnedDetail
                ? !workingRows.isEmpty() : assessment.hasWorkingOwnOrders();
        boolean summaryFallback = !hasOwnedDetail && assessment.hasWorkingOwnOrders();
        if (summaryFallback) summaryFallbackObstructionTicks++;
        if (obstructed) {
            obstructionTicks++;
            if (openObstruction == null) {
                openObstruction = EpisodeState.start(tick, point,
                        workingRows, assessment);
                obstructionEpisodeCount++;
                if (summaryFallback) summaryFallbackEpisodeCount++;
            } else {
                openObstruction.observe(tick, candidateGoalType, workingRows, previousRows);
            }
            int duration = openObstruction.durationAt(tick);
            maxObstructionDuration = Math.max(maxObstructionDuration, duration);
            considerLongest(openObstruction.toEpisode(
                    tick, currentRows, OpenOrderEpisodeEndReason.OPEN_AT_SNAPSHOT, true));
            if (workingRows.stream().anyMatch(row -> row.terminal()
                    || row.remainingQuantity() == 0)) {
                // Defensive invariant: the working predicate above excludes both cases.
                terminalRowsCountedAsObstruction++;
                zeroRemainingRowsCountedAsObstruction++;
            }
        } else if (openObstruction != null) {
            closeObstruction(tick - 1, currentRows, false);
        }

        boolean noGoal = decision.operation() == GoalDecisionOperation.NO_GOAL;
        if (noGoal) {
            if (openNoGoal == null) openNoGoal = new NoGoalState(tick);
            openNoGoal.lastTick = tick;
            if (obstructed) {
                openNoGoal.obstructionTicks++;
                noGoalTicksOverlappingObstruction++;
            }
        } else if (openNoGoal != null) {
            closeNoGoal(tick - 1, false);
        }
        previousRows.clear();
        previousRows.putAll(currentRows);
    }

    OpenOrderReconciliationSnapshot snapshot() {
        List<Integer> durations = new ArrayList<>(obstructionDurations);
        List<OpenOrderObstructionEpisode> episodes = new ArrayList<>(obstructionEpisodes);
        if (openObstruction != null && lastTick >= openObstruction.startTick) {
            OpenOrderObstructionEpisode open = openObstruction.toEpisode(
                    lastTick, previousRows, OpenOrderEpisodeEndReason.OPEN_AT_SNAPSHOT, true);
            durations.add(open.duration());
            episodes.add(open);
            considerLongest(open);
        }
        List<NoGoalObstructionOverlap> overlaps = new ArrayList<>(noGoalOverlaps);
        long episodeCount = noGoalEpisodesOverlappingObstruction;
        if (openNoGoal != null && openNoGoal.obstructionTicks > 0) {
            overlaps.add(openNoGoal.toOverlap(lastTick, true));
            episodeCount++;
        }
        return new OpenOrderReconciliationSnapshot(
                obstructionTicks, obstructionEpisodeCount, maxObstructionDuration,
                noGoalTicksOverlappingObstruction, episodeCount, durations, episodes,
                longestObstructionEpisode, overlaps, terminalRowsObserved,
                zeroRemainingRowsObserved,
                terminalRowsCountedAsObstruction, zeroRemainingRowsCountedAsObstruction,
                foreignRowsIgnored, summaryFallbackObstructionTicks,
                summaryFallbackEpisodeCount);
    }

    private void considerLongest(OpenOrderObstructionEpisode episode) {
        if (episode == null || longestObstructionEpisode == null
                || episode.duration() > longestObstructionEpisode.duration()
                || episode.duration() == longestObstructionEpisode.duration()
                && longestObstructionEpisode.openAtSnapshot()
                && !episode.openAtSnapshot()) {
            longestObstructionEpisode = episode;
        }
    }

    private void closeObstruction(
            int endTick,
            Map<String, OwnerOpenOrderDiagnostic> currentRows,
            boolean openAtSnapshot) {
        if (openObstruction == null) return;
        int end = Math.max(openObstruction.startTick, endTick);
        OpenOrderEpisodeEndReason reason = openAtSnapshot
                ? OpenOrderEpisodeEndReason.OPEN_AT_SNAPSHOT
                : terminalReason(openObstruction, currentRows);
        OpenOrderObstructionEpisode episode = openObstruction.toEpisode(
                end, currentRows, reason, openAtSnapshot);
        addSample(obstructionDurations, episode.duration());
        addSample(obstructionEpisodes, episode);
        considerLongest(episode);
        maxObstructionDuration = Math.max(maxObstructionDuration, episode.duration());
        openObstruction = null;
    }

    private void closeNoGoal(int endTick, boolean openAtSnapshot) {
        if (openNoGoal == null) return;
        if (openNoGoal.obstructionTicks > 0) {
            NoGoalObstructionOverlap overlap = openNoGoal.toOverlap(
                    Math.max(openNoGoal.startTick, endTick), openAtSnapshot);
            addSample(noGoalOverlaps, overlap);
            noGoalEpisodesOverlappingObstruction++;
        }
        openNoGoal = null;
    }

    private static OpenOrderEpisodeEndReason terminalReason(
            EpisodeState episode, Map<String, OwnerOpenOrderDiagnostic> currentRows) {
        OpenOrderEpisodeEndReason representative = terminalReason(
                currentRows.get(episode.representativeId));
        if (representative != OpenOrderEpisodeEndReason.UNKNOWN) return representative;
        for (String orderId : episode.lastActiveOrderIds) {
            OpenOrderEpisodeEndReason reason = terminalReason(currentRows.get(orderId));
            if (reason != OpenOrderEpisodeEndReason.UNKNOWN) return reason;
        }
        return OpenOrderEpisodeEndReason.REMOVED_FROM_ACTIVE_BOOK_UNOBSERVED;
    }

    private static OpenOrderEpisodeEndReason terminalReason(OwnerOpenOrderDiagnostic row) {
        if (row == null || !row.terminal()) return OpenOrderEpisodeEndReason.UNKNOWN;
        return switch (row.status()) {
            case FILLED -> OpenOrderEpisodeEndReason.FILLED;
            case CANCELLED -> OpenOrderEpisodeEndReason.CANCELLED;
            case REJECTED -> OpenOrderEpisodeEndReason.REJECTED;
            default -> OpenOrderEpisodeEndReason.UNKNOWN;
        };
    }

    private static <T> void addSample(Deque<T> target, T value) {
        target.addLast(value);
        while (target.size() > MAX_SAMPLES) target.removeFirst();
    }

    private static final class EpisodeState {
        private final int startTick;
        private GoalType candidateGoalType;
        private final LaoWangGoalDecisionCoordinator.CandidateFeasibility candidateFeasibility;
        private final GoalEvidenceAvailability primaryAvailability;
        private final GoalEvidenceAvailability corroboratingAvailability;
        private final boolean createEvidenceEligible;
        private final boolean invalidateEvidenceEligible;
        private final GoalDecisionOperation shadowDecision;
        private final GoalDecisionReason shadowDecisionReason;
        private final ShadowGoalState shadowGoalState;
        private final String representativeId;
        private ObservedOrderSide representativeSide;
        private ObservedOrderType representativeType;
        private double representativePrice;
        private final int initialRemainingQuantity;
        private int finalRemainingQuantity;
        private int minimumRemainingQuantity;
        private int partialFillQuantity;
        private int partialFillEvents;
        private final Deque<String> lastActiveOrderIds = new ArrayDeque<>();

        private EpisodeState(
                int startTick,
                GoalShadowTrace point,
                OwnerOpenOrderDiagnostic representative,
                OpenOrderExecutionAssessment assessment) {
            this.startTick = startTick;
            GoalDecision decision = point.decision();
            this.candidateGoalType = point.assessment().candidateGoalType();
            this.candidateFeasibility = point.candidateFeasibility();
            this.primaryAvailability = decision.assessment().primaryAvailability();
            this.corroboratingAvailability = decision.assessment().corroboratingAvailability();
            this.createEvidenceEligible = decision.assessment().createEvidenceEligible();
            this.invalidateEvidenceEligible = decision.assessment().invalidateEvidenceEligible();
            this.shadowDecision = decision.operation();
            this.shadowDecisionReason = decision.reason();
            this.shadowGoalState = point.shadowGoal() == null
                    ? null : point.shadowGoal().state();
            this.representativeId = representative == null ? "" : representative.orderId();
            this.representativeSide = representative == null
                    ? ObservedOrderSide.UNKNOWN : representative.side();
            this.representativeType = representative == null
                    ? ObservedOrderType.UNKNOWN : representative.type();
            this.representativePrice = representative == null ? 0.0 : representative.price();
            int fallback = assessment.pendingShares();
            this.initialRemainingQuantity = representative == null
                    ? Math.max(0, fallback) : representative.remainingQuantity();
            this.finalRemainingQuantity = initialRemainingQuantity;
            this.minimumRemainingQuantity = initialRemainingQuantity;
        }

        private static EpisodeState start(
                int tick,
                GoalShadowTrace point,
                List<OwnerOpenOrderDiagnostic> workingRows,
                OpenOrderExecutionAssessment assessment) {
            EpisodeState state = new EpisodeState(tick, point,
                    workingRows.isEmpty() ? null : workingRows.get(0), assessment);
            state.updateActiveIds(workingRows);
            return state;
        }

        private void observe(
                int tick,
                GoalType candidateType,
                List<OwnerOpenOrderDiagnostic> workingRows,
                Map<String, OwnerOpenOrderDiagnostic> previousRows) {
            if (candidateGoalType == null) candidateGoalType = candidateType;
            OwnerOpenOrderDiagnostic current = workingRows.stream()
                    .filter(row -> row.orderId().equals(representativeId))
                    .findFirst().orElse(null);
            OwnerOpenOrderDiagnostic previous = previousRows.get(representativeId);
            if (current != null) {
                finalRemainingQuantity = current.remainingQuantity();
                minimumRemainingQuantity = Math.min(minimumRemainingQuantity,
                        current.remainingQuantity());
                if (previous != null && current.remainingQuantity() < previous.remainingQuantity()) {
                    partialFillQuantity += previous.remainingQuantity() - current.remainingQuantity();
                    partialFillEvents++;
                }
                representativeSide = current.side();
                representativeType = current.type();
                representativePrice = current.price();
            }
            updateActiveIds(workingRows);
        }

        private void updateActiveIds(List<OwnerOpenOrderDiagnostic> workingRows) {
            lastActiveOrderIds.clear();
            workingRows.forEach(row -> lastActiveOrderIds.addLast(row.orderId()));
        }

        private int durationAt(int tick) {
            return Math.max(1, tick - startTick + 1);
        }

        private OpenOrderObstructionEpisode toEpisode(
                int endTick,
                Map<String, OwnerOpenOrderDiagnostic> currentRows,
                OpenOrderEpisodeEndReason reason,
                boolean openAtSnapshot) {
            OwnerOpenOrderDiagnostic terminal = currentRows.get(representativeId);
            int finalQuantity = terminal == null
                    ? finalRemainingQuantity : terminal.remainingQuantity();
            int partial = Math.max(partialFillQuantity,
                    Math.max(0, initialRemainingQuantity - Math.min(
                            minimumRemainingQuantity, finalQuantity)));
            return new OpenOrderObstructionEpisode(
                    startTick, Math.max(startTick, endTick), durationAt(Math.max(startTick, endTick)),
                    candidateGoalType, candidateFeasibility, primaryAvailability,
                    corroboratingAvailability, createEvidenceEligible,
                    invalidateEvidenceEligible, shadowDecision, shadowDecisionReason,
                    shadowGoalState, representativeSide, representativeType,
                    representativePrice, initialRemainingQuantity, Math.max(0, finalQuantity),
                    partial, partialFillEvents, reason, openAtSnapshot);
        }

    }

    private static final class NoGoalState {
        private final int startTick;
        private int lastTick;
        private int obstructionTicks;

        private NoGoalState(int startTick) {
            this.startTick = startTick;
            this.lastTick = startTick;
        }

        private NoGoalObstructionOverlap toOverlap(int endTick, boolean openAtSnapshot) {
            int end = Math.max(startTick, endTick);
            int duration = end - startTick + 1;
            return new NoGoalObstructionOverlap(startTick, end, duration,
                    obstructionTicks, (double) obstructionTicks / duration, openAtSnapshot);
        }
    }
}
