package StockMainAction.model.agent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Immutable bounded diagnostics snapshot for Black Shark Goal Shadow mode. */
public record BlackSharkGoalShadowDiagnosticsSnapshot(
        String actorId,
        boolean active,
        long evaluationCount,
        long duplicateBeliefUpdateCount,
        long duplicateShadowGoalEvaluationCount,
        long duplicateShadowGoalMutationCount,
        long tacticalEvaluationCount,
        long riskEvaluationCount,
        long sameTickOppositeGoal,
        long antiThrashViolations,
        long terminalOnProposal,
        long waitTicks,
        long holdTicks,
        long allowedTicks,
        long riskPauseTicks,
        long riskResumeCount,
        long activeGoalTicks,
        long compatibleTacticalTicks,
        long incompatibleTacticalTicks,
        long rawOpportunityCount,
        long qualifyingOpportunityCount,
        long feasibleOpportunityCount,
        long persistentOpportunityCount,
        long opportunityConversionCount,
        long impactSoleCreate,
        long impactSoleInvalidate,
        long liquiditySoleCreate,
        long liquiditySoleInvalidate,
        long staleCreate,
        long staleInvalidate,
        long retiredCreate,
        long retiredInvalidate,
        long conflictCount,
        long uncertaintyCount,
        long actualOrderIntentCount,
        long actualAcceptedOrderCount,
        long actualRejectedOrderCount,
        long actualFillCount,
        Map<GoalDecisionOperation, Long> operationCounts,
        Map<BlackSharkNoGoalReason, Long> noGoalReasonCounts,
        List<Integer> goalLifetimes,
        List<Integer> noGoalDurations,
        List<CanonicalPauseInterval> pauseIntervals,
        List<BlackSharkGoalShadowTrace> trace,
        BlackSharkShadowGoal currentShadowGoal,
        BlackSharkShadowGoal lastTerminalGoal,
        BlackSharkPendingShadowCreate pendingCreate,
        GoalEvidenceState evidenceState,
        BlackSharkGoalDecisionMutationAudit.Snapshot mutationAudit) {

    public BlackSharkGoalShadowDiagnosticsSnapshot {
        actorId = actorId == null ? "" : actorId.strip();
        operationCounts = operationCounts == null ? Map.of() : Map.copyOf(operationCounts);
        noGoalReasonCounts = noGoalReasonCounts == null ? Map.of() : Map.copyOf(noGoalReasonCounts);
        goalLifetimes = goalLifetimes == null ? List.of() : List.copyOf(goalLifetimes);
        noGoalDurations = noGoalDurations == null ? List.of() : List.copyOf(noGoalDurations);
        pauseIntervals = pauseIntervals == null ? List.of() : List.copyOf(pauseIntervals);
        trace = trace == null ? List.of() : List.copyOf(trace);
        evidenceState = evidenceState == null
                ? GoalEvidenceState.empty(actorId) : evidenceState;
        mutationAudit = mutationAudit == null
                ? new BlackSharkGoalDecisionMutationAudit.Snapshot(
                        0, 0, 0, 0, 0, 0, 0, 0, 0, 0, Map.of(), Map.of())
                : mutationAudit;
    }

    public static BlackSharkGoalShadowDiagnosticsSnapshot empty(String actorId) {
        return new BlackSharkGoalShadowDiagnosticsSnapshot(
                actorId, false, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0,
                Map.of(), Map.of(), List.of(), List.of(), List.of(), List.of(), null,
                null, null, GoalEvidenceState.empty(actorId),
                new BlackSharkGoalDecisionMutationAudit.Snapshot(
                        0, 0, 0, 0, 0, 0, 0, 0, 0, 0, Map.of(), Map.of()));
    }

    public long operationCount(GoalDecisionOperation operation) {
        return operationCounts.getOrDefault(operation, 0L);
    }

    public long noGoalReasonCount(BlackSharkNoGoalReason reason) {
        return noGoalReasonCounts.getOrDefault(reason, 0L);
    }

    public long noGoalDecisionCount() {
        return operationCount(GoalDecisionOperation.NO_GOAL);
    }

    public long createDecisionCount() {
        return operationCount(GoalDecisionOperation.CREATE);
    }

    public long completedCount() {
        return mutationAudit.completionCount();
    }

    public long invalidateCount() {
        return mutationAudit.invalidationCount();
    }

    public long invalidationCount() {
        return invalidateCount();
    }

    public long pauseCount() {
        return mutationAudit.pauseCount();
    }

    public long resumeCount() {
        return mutationAudit.resumeCount();
    }

    public long shadowCreateActivationCount() {
        return mutationAudit.actualCreateCount();
    }

    public long orderIntentCount() {
        return actualOrderIntentCount;
    }

    public long acceptedOrderCount() {
        return actualAcceptedOrderCount;
    }

    public long rejectedOrderCount() {
        return actualRejectedOrderCount;
    }

    public long fillCount() {
        return actualFillCount;
    }

    public long noGoalRatePer1000() {
        return ratePer1000(noGoalDecisionCount(), evaluationCount);
    }

    public long createRatePer1000() {
        return ratePer1000(createDecisionCount(), evaluationCount);
    }

    public long invalidationRatePer1000() {
        return ratePer1000(invalidateCount(), evaluationCount);
    }

    public long directionReversalRatePer1000() {
        return ratePer1000(invalidationCount(), evaluationCount);
    }

    public int goalLifetimeP50() {
        return percentile(goalLifetimes, 0.50);
    }

    public int goalLifetimeP75() {
        return percentile(goalLifetimes, 0.75);
    }

    public int goalLifetimeP90() {
        return percentile(goalLifetimes, 0.90);
    }

    public int goalLifetimeP95() {
        return percentile(goalLifetimes, 0.95);
    }

    public int goalLifetimeMax() {
        return maximum(goalLifetimes);
    }

    public int noGoalEpisodeP50() {
        return percentile(noGoalDurations, 0.50);
    }

    public int noGoalEpisodeP75() {
        return percentile(noGoalDurations, 0.75);
    }

    public int noGoalEpisodeP90() {
        return percentile(noGoalDurations, 0.90);
    }

    public int noGoalEpisodeP95() {
        return percentile(noGoalDurations, 0.95);
    }

    public int noGoalEpisodeMax() {
        return maximum(noGoalDurations);
    }

    public boolean boundedState() {
        return trace.size() <= BlackSharkGoalShadowDiagnostics.MAX_TRACE
                && goalLifetimes.size() <= BlackSharkGoalShadowDiagnostics.MAX_LIFETIMES
                && noGoalDurations.size() <= BlackSharkGoalShadowDiagnostics.MAX_NO_GOAL_DURATIONS
                && pauseIntervals.size() <= BlackSharkGoalShadowDiagnostics.MAX_PAUSE_INTERVALS;
    }

    private static long ratePer1000(long count, long total) {
        return total <= 0 ? 0 : Math.round((double) count * 1_000.0 / total);
    }

    private static int percentile(List<Integer> values, double percentile) {
        if (values == null || values.isEmpty()) return 0;
        List<Integer> sorted = new ArrayList<>(values);
        sorted.sort(Integer::compareTo);
        int index = (int) Math.ceil(percentile * sorted.size()) - 1;
        index = Math.max(0, Math.min(sorted.size() - 1, index));
        return Math.max(0, sorted.get(index));
    }

    private static int maximum(List<Integer> values) {
        if (values == null || values.isEmpty()) return 0;
        int max = 0;
        for (Integer value : values) if (value != null) max = Math.max(max, value);
        return max;
    }
}
