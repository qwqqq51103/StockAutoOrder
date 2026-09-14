package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.LaoWangRuntime;
import StockMainAction.model.agent.LaoWangRuntimeSupport;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.TacticalAction;
import StockMainAction.model.strategy.TacticalAssessment;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.junit.Test;

/**
 * Phase 2B.4F replay evidence and threshold comparison.
 *
 * <p>This test replays the actual Lao Wang candidate route and applies
 * hypothetical lifecycle thresholds to captured evidence in memory. The
 * threshold comparison itself does not mutate an AgentGoal, account, order,
 * price, or production policy.</p>
 */
public class LaoWangGoalLifecycleThresholdSimulationTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-12T00:00:00Z"), ZoneOffset.UTC);
    private static final long[] SEEDS = {42L, 1001L, 20260911L, 987654L};
    private static final int FORMAL_HORIZON = 1_500;
    private static final int SOAK_HORIZON = 5_000;
    private static final int[] OPPOSITE_THRESHOLDS = {10, 25, 50, 100, 200};
    private static final int[] NO_PROGRESS_THRESHOLDS = {20, 50, 100, 250, 500};
    private static final int MEANINGFUL_PROGRESS_BPS = 100;

    @Test
    public void thresholdGridReplaysFourFormalRunsAndSoakWithoutMutation() {
        List<GoalSeries> series = new ArrayList<>();
        for (long seed : SEEDS) {
            series.addAll(capture(seed, FORMAL_HORIZON));
        }
        series.addAll(capture(987654L, SOAK_HORIZON));

        assertTrue("4x1500 + 1x5000 must expose all replayed Goal series",
                series.size() >= 29);
        assertTrue("threshold replay must include pathological soak Goal",
                series.stream().anyMatch(this::isPathologicalReference));
        assertTrue("threshold replay must include recoverable Goal1",
                series.stream().anyMatch(this::isRecoverableReference));

        for (int opposite : OPPOSITE_THRESHOLDS) {
            for (int noProgress : NO_PROGRESS_THRESHOLDS) {
                ThresholdOutcome outcome = simulate(series, opposite, noProgress);
                printOutcome(outcome);
                assertTrue("every grid point must be evaluated", outcome.seriesCount() > 0);
            }
        }

        ThresholdOutcome selectedEnvelope = simulate(series, 300, 500);
        printOutcome(selectedEnvelope);
        assertTrue("300/500 must terminate the pathological 987654 soak Goal",
                selectedEnvelope.pathologicalInvalidated());
        assertFalse("300/500 must preserve the recoverable 1001 Goal1",
                selectedEnvelope.recoverableInvalidated());
        System.out.println("LAO_LIFECYCLE_THRESHOLD_GATE|result=PASS|grid=5x5"
                + "|selected=opposite300,noProgress500"
                + "|pathologicalInvalidated=" + selectedEnvelope.pathologicalInvalidated()
                + "|recoverableInvalidated=" + selectedEnvelope.recoverableInvalidated());
    }

    private List<GoalSeries> capture(long seed, int horizon) {
        try (StockMarketModel model = new StockMarketModel(seed, CLOCK)) {
            model.setLaoWangCandidateEnabled(true);
            LaoWangRuntime runtime = model.getLaoWangRuntime();
            assertNotNull(runtime);
            List<TickEvidence> evidence = new ArrayList<>();
            for (int ignored = 0; ignored < horizon; ignored++) {
                model.runSimulationTick();
                LaoWangRuntimeSupport.DecisionTrace trace =
                        runtime.diagnosticsSnapshot().lastDecision();
                if (trace == null || trace.tick() != model.getTimeStep()
                        || trace.goal() == null) continue;
                TacticalAssessment tactical = trace.tacticalAssessment();
                ExecutionProposal proposal = trace.proposal();
                long progress = runtime.runtime().lastProgress()
                        .map(value -> value.progressShares()).orElse(0L);
                evidence.add(new TickEvidence(
                        trace.goal().goalId(), trace.goal().goalType(),
                        trace.goal().targetDeltaShares(), trace.tick(),
                        trace.goal().state(), tactical, proposal, progress));
            }
            Map<String, List<AgentGoal>> history = runtime.runtime().goalHistory().stream()
                    .collect(Collectors.groupingBy(AgentGoal::goalId, LinkedHashMap::new,
                            Collectors.toList()));
            return history.entrySet().stream()
                    .map(entry -> GoalSeries.from(seed, horizon, entry.getKey(),
                            entry.getValue(), evidence.stream()
                                    .filter(value -> entry.getKey().equals(value.goalId()))
                                    .sorted(Comparator.comparingInt(TickEvidence::tick))
                                    .toList()))
                    .filter(Objects::nonNull)
                    .toList();
        }
    }

    private ThresholdOutcome simulate(
            List<GoalSeries> series, int oppositeThreshold, int noProgressThreshold) {
        List<SimulationResult> results = series.stream()
                .map(value -> simulate(value, oppositeThreshold, noProgressThreshold))
                .toList();
        return new ThresholdOutcome(
                oppositeThreshold,
                noProgressThreshold,
                results.size(),
                results.stream().filter(SimulationResult::wouldInvalidate).count(),
                results.stream().filter(SimulationResult::recoverableInvalidated).count(),
                results.stream().filter(SimulationResult::naturalCompletionInvalidated).count(),
                results.stream().filter(value ->
                        value.zeroProgress() && value.wouldInvalidate()).count(),
                results.stream().anyMatch(value ->
                        value.series().seed() == 987654L
                                && value.series().horizon() == SOAK_HORIZON
                                && "actor.lao_wang.goal.1".equals(value.series().goalId())
                                && value.wouldInvalidate()),
                results.stream().anyMatch(value ->
                        isRecoverableReference(value.series()) && value.wouldInvalidate()));
    }

    private SimulationResult simulate(
            GoalSeries series, int oppositeThreshold, int noProgressThreshold) {
        int lastMeaningfulProgressTick = series.activationTick();
        long previousProgress = series.evidence().isEmpty()
                ? 0L : series.evidence().get(0).progressShares();
        int oppositeCount = 0;
        double weightedOppositeScore = 0.0;
        int firstOppositeTick = -1;
        int invalidationTick = -1;

        for (TickEvidence sample : series.evidence()) {
            long progressDelta = sample.progressShares() - previousProgress;
            if (progressDelta >= meaningfulProgressDelta(series.targetDeltaShares())) {
                lastMeaningfulProgressTick = sample.tick();
            }
            previousProgress = sample.progressShares();

            if (isOpposite(series.goalType(), sample.tactical())) {
                oppositeCount++;
                weightedOppositeScore += sample.tactical().confidence();
                if (firstOppositeTick < 0) firstOppositeTick = sample.tick();
            }

            int noProgressTicks = Math.max(0, sample.tick() - lastMeaningfulProgressTick);
            int evidenceAge = firstOppositeTick < 0
                    ? 0 : sample.tick() - firstOppositeTick;
            if (invalidationTick < 0
                    && oppositeCount >= oppositeThreshold
                    && weightedOppositeScore >= oppositeThreshold * 0.60
                    && noProgressTicks >= noProgressThreshold
                    && evidenceAge >= noProgressThreshold) {
                invalidationTick = sample.tick();
            }
        }

        final int simulatedInvalidationTick = invalidationTick;
        boolean laterCompatible = simulatedInvalidationTick >= 0 && series.evidence().stream()
                .anyMatch(sample -> sample.tick() > simulatedInvalidationTick
                        && isCompatible(series.goalType(), sample.tactical())
                        && sample.proposal() != null
                        && sample.proposal().disposition() == ExecutionProposal.Disposition.ALLOWED);
        boolean naturalCompletionBeforeInvalidation = simulatedInvalidationTick >= 0
                && series.evidence().stream().anyMatch(sample ->
                        sample.tick() <= simulatedInvalidationTick && sample.progressShares()
                                >= series.targetDeltaShares());
        long maxProgress = series.evidence().stream()
                .mapToLong(TickEvidence::progressShares).max().orElse(0L);
        return new SimulationResult(
                series, invalidationTick, oppositeCount, weightedOppositeScore,
                laterCompatible, naturalCompletionBeforeInvalidation, maxProgress == 0L);
    }

    private int meaningfulProgressDelta(int targetDeltaShares) {
        long relative = ((long) targetDeltaShares * MEANINGFUL_PROGRESS_BPS + 9_999L)
                / 10_000L;
        return (int) Math.max(1L, relative);
    }

    private boolean isOpposite(GoalType goalType, TacticalAssessment tactical) {
        return tactical != null && tactical.actionable()
                && ((goalType == GoalType.BUILD_POSITION
                        && tactical.sourceAction() == TacticalAction.SELL)
                    || (goalType == GoalType.REDUCE_POSITION
                        && tactical.sourceAction() == TacticalAction.BUY));
    }

    private boolean isCompatible(GoalType goalType, TacticalAssessment tactical) {
        return tactical != null && tactical.actionable()
                && ((goalType == GoalType.BUILD_POSITION
                        && tactical.sourceAction() == TacticalAction.BUY)
                    || (goalType == GoalType.REDUCE_POSITION
                        && tactical.sourceAction() == TacticalAction.SELL));
    }

    private boolean isPathologicalReference(GoalSeries series) {
        return series.seed() == 987654L && series.horizon() == SOAK_HORIZON
                && "actor.lao_wang.goal.1".equals(series.goalId());
    }

    private boolean isRecoverableReference(GoalSeries series) {
        return series.seed() == 1001L && series.horizon() == FORMAL_HORIZON
                && "actor.lao_wang.goal.1".equals(series.goalId());
    }

    private void printOutcome(ThresholdOutcome outcome) {
        System.out.println("LAO_LIFECYCLE_THRESHOLD"
                + "|opposite=" + outcome.oppositeThreshold()
                + "|noProgress=" + outcome.noProgressThreshold()
                + "|wouldInvalidate=" + outcome.wouldInvalidate()
                + "|recoverableInvalidated=" + outcome.recoverableInvalidatedCount()
                + "|naturalCompletionInvalidated=" + outcome.naturalCompletionInvalidatedCount()
                + "|zeroProgressInvalidated=" + outcome.zeroProgressInvalidatedCount()
                + "|pathologicalInvalidated=" + outcome.pathologicalInvalidated());
    }

    private record TickEvidence(
            String goalId,
            GoalType goalType,
            int targetDeltaShares,
            int tick,
            GoalState state,
            TacticalAssessment tactical,
            ExecutionProposal proposal,
            long progressShares) {
        private TickEvidence {
            goalId = Objects.requireNonNull(goalId, "goalId");
            goalType = Objects.requireNonNull(goalType, "goalType");
            tactical = tactical == null ? TacticalAssessment.neutral(tick) : tactical;
            if (tick < 0 || targetDeltaShares <= 0 || progressShares < 0) {
                throw new IllegalArgumentException("threshold evidence is invalid");
            }
        }
    }

    private record GoalSeries(
            long seed,
            int horizon,
            String goalId,
            GoalType goalType,
            int targetDeltaShares,
            int activationTick,
            GoalState finalState,
            List<TickEvidence> evidence) {
        private GoalSeries {
            goalId = Objects.requireNonNull(goalId, "goalId");
            goalType = Objects.requireNonNull(goalType, "goalType");
            finalState = Objects.requireNonNull(finalState, "finalState");
            evidence = List.copyOf(evidence);
        }

        private static GoalSeries from(
                long seed, int horizon, String goalId, List<AgentGoal> history,
                List<TickEvidence> evidence) {
            if (history == null || history.isEmpty()) return null;
            AgentGoal first = history.get(0);
            AgentGoal last = history.get(history.size() - 1);
            AgentGoal activated = history.stream()
                    .filter(goal -> goal.state() != GoalState.CREATED)
                    .findFirst()
                    .orElse(first);
            int activationTick = activated.activatedTick() >= 0
                    ? activated.activatedTick()
                    : activated.createdTick();
            return new GoalSeries(seed, horizon, goalId, first.goalType(),
                    first.targetDeltaShares(), activationTick, last.state(), evidence);
        }
    }

    private record SimulationResult(
            GoalSeries series,
            int invalidationTick,
            int oppositeCount,
            double weightedOppositeScore,
            boolean recoverableInvalidated,
            boolean naturalCompletionInvalidated,
            boolean zeroProgress) {
        private boolean wouldInvalidate() {
            return invalidationTick >= 0;
        }
    }

    private record ThresholdOutcome(
            int oppositeThreshold,
            int noProgressThreshold,
            int seriesCount,
            long wouldInvalidate,
            long recoverableInvalidatedCount,
            long naturalCompletionInvalidatedCount,
            long zeroProgressInvalidatedCount,
            boolean pathologicalInvalidated,
            boolean recoverableInvalidated) { }
}
