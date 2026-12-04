package StockMainAction.model.intelligence.player;

import StockMainAction.model.belief.PublicMarketActivityAvailability;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.PublicMarketActivityEvent;
import StockMainAction.model.core.PublicMarketActivityFrame;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.strategy.OrderIntent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.DoubleUnaryOperator;

/**
 * Actor-local cognition built only from anonymous public market activity.
 * Candidate groups are hypotheses about activity, never participant records.
 */
public final class AnonymousPlayerActivityRuntime {
    private final AnonymousPlayerActivityConfig config;
    private final Map<OrderSide, List<Candidate>> candidates = new EnumMap<>(OrderSide.class);
    private long sequenceHighWater;
    private long lastObservedTick = -1;
    private long lastCompletedLogicalTickProcessed = -1;
    private final boolean captureConsumedFrames;
    private final ArrayList<CareerAnonymousPlayerActivityOwnerSnapshot.ConsumedFrameObservation>
            consumedFrameObservations = new ArrayList<>();
    private long consumedFrameObservationSequence;

    public AnonymousPlayerActivityRuntime(AnonymousPlayerActivityConfig config) {
        this(config, false);
    }

    public AnonymousPlayerActivityRuntime(AnonymousPlayerActivityConfig config,
            boolean captureConsumedFrames) {
        this.config = Objects.requireNonNull(config, "config");
        this.captureConsumedFrames = captureConsumedFrames;
        for (OrderSide side : OrderSide.values()) candidates.put(side, new ArrayList<>());
    }

    /** Invalid or unavailable observations leave every cognitive clock untouched. */
    public synchronized void observe(long tick, PublicMarketActivityFrame frame,
            PublicMarketActivityAvailability availability, DoubleUnaryOperator tickSizeAtPrice) {
        if (tick < 0 || frame == null || availability != PublicMarketActivityAvailability.AVAILABLE
                || tickSizeAtPrice == null || tick < lastObservedTick
                || frame.latestSequence() < sequenceHighWater) {
            return;
        }
        long windowStart = Math.max(0L, tick - config.windowTicks() + 1L);
        if (!frame.isCompleteFromTick(windowStart)) return;
        for (PublicMarketActivityEvent event : frame.events()) {
            if (event.logicalTick() > tick) return;
        }

        long previousHighWater = sequenceHighWater;
        CareerAnonymousPlayerActivityOwnerSnapshot.ConsumedFrameObservation pendingObservation = null;
        if (captureConsumedFrames) {
            if (consumedFrameObservationSequence == Long.MAX_VALUE
                    || consumedFrameObservations.size() == Integer.MAX_VALUE) {
                throw new IllegalStateException("Career G-06 consumed-frame sequence is exhausted");
            }
            List<PublicMarketActivityEvent> consumedEvents = new ArrayList<>();
            for (PublicMarketActivityEvent event : frame.events()) {
                if (event.sequence() > previousHighWater && event.logicalTick() >= windowStart) {
                    consumedEvents.add(event);
                }
            }
            pendingObservation = new CareerAnonymousPlayerActivityOwnerSnapshot
                    .ConsumedFrameObservation(consumedFrameObservationSequence + 1, tick,
                            windowStart, previousHighWater, frame.latestSequence(), consumedEvents);
            consumedFrameObservations.ensureCapacity(consumedFrameObservations.size() + 1);
        }
        for (PublicMarketActivityEvent event : frame.events()) {
            if (event.sequence() <= previousHighWater || event.logicalTick() < windowStart) continue;
            Candidate match = bestMatch(event, tick, tickSizeAtPrice);
            if (match == null) match = createCandidate(event);
            match.evidence.add(event);
            match.lastMatchedTick = Math.max(match.lastMatchedTick, event.logicalTick());
        }

        sequenceHighWater = Math.max(sequenceHighWater, frame.latestSequence());
        long completedTick = tick - 1L;
        boolean advancesCompletedTick = completedTick >= 0
                && completedTick > lastCompletedLogicalTickProcessed;
        for (List<Candidate> sideCandidates : candidates.values()) {
            for (Candidate candidate : sideCandidates) {
                candidate.evidence.removeIf(event -> event.logicalTick() < windowStart);
                candidate.appliedAttentionWeightsByTick.keySet()
                        .removeIf(eventTick -> eventTick < windowStart);
                boolean wasHypothesis = candidate.hypothesis;
                candidate.recalculate(config);
                if (!wasHypothesis && candidate.hypothesis) {
                    candidate.hypothesisSinceObservationTick = tick;
                } else if (!candidate.hypothesis) {
                    candidate.hypothesisSinceObservationTick = -1;
                }
                if (!candidate.hypothesis) {
                    candidate.pendingEffect = false;
                }

                if (candidate.hypothesis
                        && candidate.hypothesisSinceObservationTick <= completedTick) {
                    applyCompletedActivityAttention(candidate, completedTick, windowStart);
                }

                if (advancesCompletedTick) {
                    boolean activityInNewlyCompletedRange = candidate.evidence.stream()
                            .anyMatch(event -> event.logicalTick() > lastCompletedLogicalTickProcessed
                                    && event.logicalTick() <= completedTick);
                    if (activityInNewlyCompletedRange) {
                        int previousAttention = candidate.attention;
                        candidate.idleCompleteTicks = 0;
                        candidate.appliedDecaySteps = 0;
                        if (previousAttention < config.attentionEffectThreshold()
                                && candidate.attention >= config.attentionEffectThreshold()
                                && candidate.hypothesis) {
                            candidate.pendingEffect = true;
                        }
                    } else {
                        candidate.idleCompleteTicks++;
                        int decaySteps = Math.max(0,
                                (candidate.idleCompleteTicks - config.idleGraceTicks())
                                        / config.decayEveryIdleTicks());
                        int decay = Math.max(0, decaySteps - candidate.appliedDecaySteps);
                        if (decay > 0) {
                            candidate.attention = Math.max(0, candidate.attention - decay);
                            candidate.appliedDecaySteps = decaySteps;
                        }
                    }
                }
                if (candidate.attention < config.attentionEffectThreshold()
                        || !candidate.hypothesis) {
                    candidate.pendingEffect = false;
                }
            }
        }
        if (advancesCompletedTick) {
            lastCompletedLogicalTickProcessed = completedTick;
        }
        lastObservedTick = Math.max(lastObservedTick, tick);
        for (List<Candidate> sideCandidates : candidates.values()) {
            sideCandidates.removeIf(candidate -> candidate.attention == 0
                    && candidate.evidence.isEmpty());
        }
        if (pendingObservation != null) {
            consumedFrameObservations.add(pendingObservation);
            consumedFrameObservationSequence = pendingObservation.observationSequence();
        }
    }

    private void applyCompletedActivityAttention(Candidate candidate,
            long completedTick, long windowStart) {
        if (!candidate.hypothesis || candidate.hypothesisSinceObservationTick > completedTick) return;
        Map<Long, Integer> weightsByTick = new java.util.HashMap<>();
        for (PublicMarketActivityEvent event : candidate.evidence) {
            if (event.logicalTick() < Math.max(windowStart,
                    candidate.hypothesisSinceObservationTick)
                    || event.logicalTick() > completedTick) continue;
            weightsByTick.merge(event.logicalTick(), weightOf(event.kind()), Integer::sum);
        }
        int previousAttention = candidate.attention;
        for (Map.Entry<Long, Integer> entry : weightsByTick.entrySet()) {
            int targetWeight = Math.min(config.maximumAttentionIncreasePerTick(), entry.getValue());
            int alreadyApplied = candidate.appliedAttentionWeightsByTick
                    .getOrDefault(entry.getKey(), 0);
            int increment = Math.max(0, targetWeight - alreadyApplied);
            if (increment == 0) continue;
            candidate.appliedAttentionWeightsByTick.put(entry.getKey(), targetWeight);
            candidate.attention = Math.min(config.maximumAttention(), candidate.attention + increment);
        }
        if (previousAttention < config.attentionEffectThreshold()
                && candidate.attention >= config.attentionEffectThreshold()) {
            candidate.pendingEffect = true;
        }
    }

    /**
     * Consumes at most one half-size effect for a side. All same-side effects
     * already eligible at this decision are cleared together.
     */
    public synchronized boolean consumePendingEffect(OrderSide side) {
        Objects.requireNonNull(side, "side");
        List<Candidate> eligible = candidates.get(side).stream()
                .filter(candidate -> candidate.hypothesis && candidate.pendingEffect
                        && candidate.attention >= config.attentionEffectThreshold())
                .sorted(Comparator.comparingInt((Candidate candidate) -> candidate.attention).reversed()
                        .thenComparing(Comparator.comparingInt(
                                (Candidate candidate) -> candidate.score).reversed())
                        .thenComparingLong(candidate -> candidate.createdSequence))
                .toList();
        if (eligible.isEmpty()) return false;
        Candidate selected = eligible.get(0);
        selected.pendingEffect = false;
        for (Candidate candidate : candidates.get(side)) {
            if (candidate.pendingEffect
                    && candidate.attention >= config.attentionEffectThreshold()) {
                candidate.pendingEffect = false;
            }
        }
        return true;
    }

    /** Applies the accepted quantity-only effect and consumes a zero-size skip. */
    public synchronized Optional<OrderIntent> applyPendingEffect(OrderIntent intent) {
        Objects.requireNonNull(intent, "intent");
        if (!consumePendingEffect(intent.side())) return Optional.of(intent);
        int reducedQuantity = intent.quantity() / 2;
        return reducedQuantity == 0 ? Optional.empty()
                : Optional.of(intent.withQuantity(reducedQuantity));
    }

    /** Fixed-purpose detached Career copy; a model-issued permit is required. */
    public synchronized CareerAnonymousPlayerActivityOwnerSnapshot captureCareerOwnerSnapshot(
            StockMarketModel.CareerAnonymousPlayerActivityCapturePermit permit) {
        Objects.requireNonNull(permit, "permit");
        CareerAnonymousPlayerActivityOwnerSnapshot.CaptureIdentity identity =
                permit.consumeForOwnerSnapshot(this);
        List<CareerAnonymousPlayerActivityOwnerSnapshot.SideCandidates> copiedSides =
                new ArrayList<>(OrderSide.values().length);
        for (OrderSide side : OrderSide.values()) {
            List<CareerAnonymousPlayerActivityOwnerSnapshot.CandidateState> copiedCandidates =
                    new ArrayList<>();
            for (Candidate candidate : candidates.get(side)) {
                copiedCandidates.add(new CareerAnonymousPlayerActivityOwnerSnapshot.CandidateState(
                        candidate.side, candidate.createdSequence, candidate.evidence,
                        candidate.lastMatchedTick, candidate.score, candidate.evidenceTicks,
                        candidate.evidenceKinds, candidate.hypothesis, candidate.attention,
                        candidate.idleCompleteTicks, candidate.appliedDecaySteps,
                        candidate.pendingEffect, candidate.hypothesisSinceObservationTick,
                        candidate.appliedAttentionWeightsByTick));
            }
            copiedSides.add(new CareerAnonymousPlayerActivityOwnerSnapshot.SideCandidates(
                    side, copiedCandidates));
        }
        return new CareerAnonymousPlayerActivityOwnerSnapshot(identity, true, config,
                sequenceHighWater, lastObservedTick, lastCompletedLogicalTickProcessed,
                copiedSides, consumedFrameObservations);
    }

    /** Restores the exact captured raw Career state into a fresh detached runtime. */
    public synchronized boolean restoreCareerOwnerSnapshot(
            CareerAnonymousPlayerActivityOwnerSnapshot snapshot,
            StockMarketModel.CareerAnonymousPlayerActivityRestorePermit permit) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(permit, "permit");
        CareerAnonymousPlayerActivityOwnerSnapshot decodedSnapshot =
                CareerAnonymousPlayerActivityOwnerBinaryCodec.roundTrip(snapshot);
        if (!CareerAnonymousPlayerActivityOwnerBinaryCodec.hasSameEncoding(
                snapshot, decodedSnapshot)) {
            throw new IllegalStateException(
                    "Career G-06 binary round-trip changed the source owner");
        }
        permit.bindDecodedSnapshotForRestore(decodedSnapshot);
        snapshot = decodedSnapshot;
        validateCareerRestoreShape(snapshot);
        if (!captureConsumedFrames || !config.equals(snapshot.config())
                || !isFreshForCareerRestore()) {
            throw new IllegalStateException(
                    "Career G-06 restore target is not fresh or does not match its source");
        }

        EnumMap<OrderSide, List<Candidate>> restoredCandidates =
                new EnumMap<>(OrderSide.class);
        for (OrderSide side : OrderSide.values()) {
            restoredCandidates.put(side, new ArrayList<>());
        }
        for (CareerAnonymousPlayerActivityOwnerSnapshot.SideCandidates sideState
                : snapshot.candidatesBySide()) {
            List<Candidate> sideCandidates = restoredCandidates.get(sideState.side());
            for (CareerAnonymousPlayerActivityOwnerSnapshot.CandidateState state
                    : sideState.candidates()) {
                Candidate candidate = new Candidate(state.side(), state.createdSequence(),
                        state.lastMatchedTick());
                candidate.evidence.addAll(state.evidence());
                candidate.lastMatchedTick = state.lastMatchedTick();
                candidate.score = state.score();
                candidate.evidenceTicks = state.evidenceTicks();
                candidate.evidenceKinds = state.evidenceKinds();
                candidate.hypothesis = state.hypothesis();
                candidate.attention = state.attention();
                candidate.idleCompleteTicks = state.idleCompleteTicks();
                candidate.appliedDecaySteps = state.appliedDecaySteps();
                candidate.pendingEffect = state.pendingEffect();
                candidate.hypothesisSinceObservationTick =
                        state.hypothesisSinceObservationTick();
                candidate.appliedAttentionWeightsByTick = new LinkedHashMap<>(
                        state.appliedAttentionWeightsByTick());
                sideCandidates.add(candidate);
            }
        }
        ArrayList<CareerAnonymousPlayerActivityOwnerSnapshot.ConsumedFrameObservation>
                restoredObservations = new ArrayList<>(snapshot.consumedFrameObservations());
        long restoredObservationSequence = restoredObservations.isEmpty() ? 0L
                : restoredObservations.get(restoredObservations.size() - 1)
                        .observationSequence();

        permit.consumeForOwnerRestore(this, snapshot);
        for (OrderSide side : OrderSide.values()) {
            candidates.get(side).addAll(restoredCandidates.get(side));
        }
        sequenceHighWater = snapshot.sequenceHighWater();
        lastObservedTick = snapshot.lastObservedTick();
        lastCompletedLogicalTickProcessed = snapshot.lastCompletedLogicalTickProcessed();
        consumedFrameObservations.addAll(restoredObservations);
        consumedFrameObservationSequence = restoredObservationSequence;
        return matchesCareerOwnerSnapshot(snapshot);
    }

    private boolean isFreshForCareerRestore() {
        if (sequenceHighWater != 0 || lastObservedTick != -1
                || lastCompletedLogicalTickProcessed != -1
                || consumedFrameObservationSequence != 0
                || !consumedFrameObservations.isEmpty()) {
            return false;
        }
        for (List<Candidate> sideCandidates : candidates.values()) {
            if (!sideCandidates.isEmpty()) return false;
        }
        return true;
    }

    private static void validateCareerRestoreShape(
            CareerAnonymousPlayerActivityOwnerSnapshot snapshot) {
        if (snapshot.sequenceHighWater() < 0 || snapshot.lastObservedTick() < -1
                || snapshot.lastCompletedLogicalTickProcessed() < -1
                || snapshot.lastCompletedLogicalTickProcessed() > snapshot.lastObservedTick()
                || snapshot.candidatesBySide().size() != OrderSide.values().length) {
            throw new IllegalArgumentException("Career G-06 raw restore state is invalid");
        }
        long expectedObservationSequence = 1L;
        long expectedSourceHighWater = 0L;
        long previousObservationTick = -1L;
        for (CareerAnonymousPlayerActivityOwnerSnapshot.ConsumedFrameObservation observation
                : snapshot.consumedFrameObservations()) {
            if (observation.observationSequence() != expectedObservationSequence
                    || observation.previousSourceSequenceHighWater() != expectedSourceHighWater
                    || observation.logicalTick() < previousObservationTick
                    || observation.logicalTick() > snapshot.lastObservedTick()) {
                throw new IllegalArgumentException(
                        "Career G-06 accepted-observation prefix is inconsistent");
            }
            expectedSourceHighWater = Math.max(expectedSourceHighWater,
                    observation.frameSourceSequenceHighWater());
            previousObservationTick = observation.logicalTick();
            expectedObservationSequence = Math.addExact(expectedObservationSequence, 1L);
        }
        if (expectedSourceHighWater != snapshot.sequenceHighWater()) {
            throw new IllegalArgumentException(
                    "Career G-06 accepted-observation high-water is inconsistent");
        }
        for (int index = 0; index < OrderSide.values().length; index++) {
            OrderSide expectedSide = OrderSide.values()[index];
            CareerAnonymousPlayerActivityOwnerSnapshot.SideCandidates sideState =
                    snapshot.candidatesBySide().get(index);
            if (sideState.side() != expectedSide) {
                throw new IllegalArgumentException(
                        "Career G-06 candidate side order is inconsistent");
            }
            for (CareerAnonymousPlayerActivityOwnerSnapshot.CandidateState candidate
                    : sideState.candidates()) {
                if (candidate.side() != expectedSide || candidate.createdSequence() <= 0
                        || candidate.createdSequence() > snapshot.sequenceHighWater()
                        || candidate.lastMatchedTick() < 0
                        || candidate.lastMatchedTick() > snapshot.lastObservedTick()) {
                    throw new IllegalArgumentException(
                            "Career G-06 candidate binding is inconsistent");
                }
            }
        }
    }

    private boolean matchesCareerOwnerSnapshot(
            CareerAnonymousPlayerActivityOwnerSnapshot snapshot) {
        if (!config.equals(snapshot.config())
                || sequenceHighWater != snapshot.sequenceHighWater()
                || lastObservedTick != snapshot.lastObservedTick()
                || lastCompletedLogicalTickProcessed
                        != snapshot.lastCompletedLogicalTickProcessed()
                || consumedFrameObservationSequence
                        != (snapshot.consumedFrameObservations().isEmpty() ? 0L
                                : snapshot.consumedFrameObservations().get(
                                        snapshot.consumedFrameObservations().size() - 1)
                                                .observationSequence())
                || !consumedFrameObservations.equals(snapshot.consumedFrameObservations())) {
            return false;
        }
        for (int index = 0; index < OrderSide.values().length; index++) {
            CareerAnonymousPlayerActivityOwnerSnapshot.SideCandidates sideState =
                    snapshot.candidatesBySide().get(index);
            List<Candidate> restored = candidates.get(sideState.side());
            if (restored.size() != sideState.candidates().size()) return false;
            for (int candidateIndex = 0; candidateIndex < restored.size(); candidateIndex++) {
                Candidate candidate = restored.get(candidateIndex);
                CareerAnonymousPlayerActivityOwnerSnapshot.CandidateState state =
                        sideState.candidates().get(candidateIndex);
                if (candidate.side != state.side()
                        || candidate.createdSequence != state.createdSequence()
                        || !candidate.evidence.equals(state.evidence())
                        || candidate.lastMatchedTick != state.lastMatchedTick()
                        || candidate.score != state.score()
                        || candidate.evidenceTicks != state.evidenceTicks()
                        || candidate.evidenceKinds != state.evidenceKinds()
                        || candidate.hypothesis != state.hypothesis()
                        || candidate.attention != state.attention()
                        || candidate.idleCompleteTicks != state.idleCompleteTicks()
                        || candidate.appliedDecaySteps != state.appliedDecaySteps()
                        || candidate.pendingEffect != state.pendingEffect()
                        || candidate.hypothesisSinceObservationTick
                                != state.hypothesisSinceObservationTick()
                        || !new ArrayList<>(candidate.appliedAttentionWeightsByTick.entrySet())
                                .equals(new ArrayList<>(
                                        state.appliedAttentionWeightsByTick().entrySet()))) {
                    return false;
                }
            }
        }
        return true;
    }

    synchronized List<CandidateSnapshot> snapshotForTesting() {
        return candidates.values().stream().flatMap(List::stream)
                .map(Candidate::snapshot).toList();
    }

    synchronized long sequenceHighWaterForTesting() { return sequenceHighWater; }

    private Candidate bestMatch(PublicMarketActivityEvent event, long tick,
            DoubleUnaryOperator tickSizeAtPrice) {
        List<Candidate> matches = new ArrayList<>();
        for (Candidate candidate : candidates.get(event.side())) {
            candidate.evidence.removeIf(existing -> existing.logicalTick()
                    < Math.max(0L, tick - config.windowTicks() + 1L));
            if (candidate.evidence.isEmpty()) continue;
            double medianPrice = lowerMedianPrice(candidate.evidence);
            long medianQuantity = lowerMedianQuantity(candidate.evidence);
            double priceTolerance = Math.max(safeTickSize(tickSizeAtPrice, event.price()),
                    safeTickSize(tickSizeAtPrice, medianPrice));
            boolean priceMatches = Math.abs(event.price() - medianPrice) <= priceTolerance;
            boolean quantityMatches = event.quantity() >= medianQuantity / 2.0
                    && event.quantity() <= medianQuantity * 2.0;
            if (priceMatches && quantityMatches) matches.add(candidate);
        }
        return matches.stream().min(Comparator
                .comparingDouble((Candidate candidate) -> Math.abs(
                        event.price() - lowerMedianPrice(candidate.evidence)))
                .thenComparingDouble(candidate -> Math.abs(event.quantity()
                        - lowerMedianQuantity(candidate.evidence)))
                .thenComparingLong(candidate -> candidate.createdSequence)).orElse(null);
    }

    private Candidate createCandidate(PublicMarketActivityEvent event) {
        List<Candidate> sideCandidates = candidates.get(event.side());
        if (sideCandidates.size() >= config.candidatesPerSide()) {
            sideCandidates.stream().min(Comparator
                    .comparingInt((Candidate candidate) -> candidate.attention)
                    .thenComparingLong(candidate -> candidate.lastMatchedTick)
                    .thenComparingLong(candidate -> candidate.createdSequence))
                    .ifPresent(sideCandidates::remove);
        }
        Candidate candidate = new Candidate(event.side(), event.sequence(), event.logicalTick());
        sideCandidates.add(candidate);
        return candidate;
    }

    private int weightOf(PublicMarketActivityEvent.Kind kind) {
        return switch (kind) {
            case LIMIT_ORDER_ACCEPTED -> config.acceptedLimitWeight();
            case LIMIT_ORDER_CANCELLED -> config.cancelledLimitWeight();
            case TRADE_SETTLED -> config.settledTradeWeight();
        };
    }

    private static double safeTickSize(DoubleUnaryOperator tickSizeAtPrice, double price) {
        double tickSize = tickSizeAtPrice.applyAsDouble(price);
        return Double.isFinite(tickSize) && tickSize > 0.0 ? tickSize : 0.0;
    }

    private static double lowerMedianPrice(List<PublicMarketActivityEvent> events) {
        List<Double> values = events.stream().map(PublicMarketActivityEvent::price).sorted().toList();
        return values.get((values.size() - 1) / 2);
    }

    private static long lowerMedianQuantity(List<PublicMarketActivityEvent> events) {
        List<Long> values = events.stream().map(PublicMarketActivityEvent::quantity).sorted().toList();
        return values.get((values.size() - 1) / 2);
    }

    enum ConfidenceBand { NONE, LOW, MEDIUM, HIGH }

    record CandidateSnapshot(OrderSide side, int score, int evidenceTicks, int evidenceKinds,
            ConfidenceBand confidence, int attention, boolean pendingEffect, long createdSequence) { }

    private static final class Candidate {
        private final OrderSide side;
        private final long createdSequence;
        private final List<PublicMarketActivityEvent> evidence = new ArrayList<>();
        private long lastMatchedTick;
        private int score;
        private int evidenceTicks;
        private int evidenceKinds;
        private boolean hypothesis;
        private int attention;
        private int idleCompleteTicks;
        private int appliedDecaySteps;
        private boolean pendingEffect;
        private long hypothesisSinceObservationTick = -1;
        private Map<Long, Integer> appliedAttentionWeightsByTick = new java.util.HashMap<>();

        private Candidate(OrderSide side, long createdSequence, long createdTick) {
            this.side = side;
            this.createdSequence = createdSequence;
            this.lastMatchedTick = createdTick;
        }

        private void recalculate(AnonymousPlayerActivityConfig config) {
            Map<Long, Integer> weightsByTick = new java.util.HashMap<>();
            Set<PublicMarketActivityEvent.Kind> kinds = EnumSet.noneOf(
                    PublicMarketActivityEvent.Kind.class);
            for (PublicMarketActivityEvent event : evidence) {
                int weight = switch (event.kind()) {
                    case LIMIT_ORDER_ACCEPTED -> config.acceptedLimitWeight();
                    case LIMIT_ORDER_CANCELLED -> config.cancelledLimitWeight();
                    case TRADE_SETTLED -> config.settledTradeWeight();
                };
                weightsByTick.merge(event.logicalTick(), weight, Integer::sum);
                kinds.add(event.kind());
            }
            score = weightsByTick.values().stream()
                    .mapToInt(weight -> Math.min(config.maximumEvidenceWeightPerTick(), weight)).sum();
            evidenceTicks = weightsByTick.size();
            evidenceKinds = kinds.size();
            hypothesis = score >= config.hypothesisScoreThreshold()
                    && evidenceTicks >= config.hypothesisMinimumTicks()
                    && evidenceKinds >= config.hypothesisMinimumKinds();
        }

        private CandidateSnapshot snapshot() {
            ConfidenceBand confidence = !hypothesis ? ConfidenceBand.NONE
                    : score <= 7 ? ConfidenceBand.LOW
                    : score <= 15 ? ConfidenceBand.MEDIUM : ConfidenceBand.HIGH;
            return new CandidateSnapshot(side, score, evidenceTicks, evidenceKinds,
                    confidence, attention, pendingEffect, createdSequence);
        }
    }
}
