package StockMainAction.model.agent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Immutable bounded diagnostics for the Black Shark production Goal owner. */
public record BlackSharkGoalAwareDiagnosticsSnapshot(
        String actorId,
        boolean active,
        long evaluationCount,
        long duplicateBeliefUpdateCount,
        long duplicateGoalEvaluationCount,
        long duplicateGoalMutationCount,
        long tacticalEvaluationCount,
        long riskEvaluationCount,
        long duplicateTacticalEvaluationCount,
        long duplicateRiskEvaluationCount,
        long decisionMutationMismatches,
        long noGoalDecisions,
        long createDecisions,
        long keepDecisions,
        long invalidateDecisions,
        long pauseDecisions,
        long resumeDecisions,
        long completionDecisions,
        long actualCreateMutations,
        long actualCompleteMutations,
        long actualInvalidateMutations,
        long actualAbortedMutations,
        long actualFailedMutations,
        long actualPauseMutations,
        long actualResumeMutations,
        long waitDecisions,
        long holdDecisions,
        long allowedDecisions,
        long riskOverrideDecisions,
        long orderIntentCount,
        long acceptedOrders,
        long rejectedOrders,
        long fills,
        long executionGateBlocks,
        long sameTickOppositeGoal,
        long antiThrashViolations,
        long terminalOnProposal,
        long rawEvidenceTicks,
        long qualifyingEvidenceTicks,
        long feasibleCandidateTicks,
        long createEligibleTicks,
        long directionReversalCount,
        long activeGoalTicks,
        long compatibleTacticalTicks,
        long incompatibleTacticalTicks,
        List<Integer> goalLifetimes,
        Map<GoalType, List<Integer>> goalLifetimesByType,
        List<Integer> noGoalDurations,
        List<CanonicalPauseInterval> pauseIntervals,
        List<BlackSharkGoalAwareTrace> trace,
        AgentGoal currentGoal,
        AgentGoal lastTerminalGoal,
        int openNoGoalDuration,
        int currentGoalLifetime,
        Map<BlackSharkNoGoalReason, Long> noGoalReasonCounts,
        BlackSharkGoalAwareMutationAudit.Snapshot mutationAudit) {

    public BlackSharkGoalAwareDiagnosticsSnapshot {
        actorId = actorId == null ? "" : actorId.strip();
        if (evaluationCount < 0 || duplicateBeliefUpdateCount < 0
                || duplicateGoalEvaluationCount < 0 || duplicateGoalMutationCount < 0
                || tacticalEvaluationCount < 0 || riskEvaluationCount < 0
                || duplicateTacticalEvaluationCount < 0 || duplicateRiskEvaluationCount < 0
                || decisionMutationMismatches < 0 || noGoalDecisions < 0
                || createDecisions < 0 || keepDecisions < 0 || invalidateDecisions < 0
                || pauseDecisions < 0 || resumeDecisions < 0 || completionDecisions < 0
                || actualCreateMutations < 0 || actualCompleteMutations < 0
                || actualInvalidateMutations < 0 || actualAbortedMutations < 0
                || actualFailedMutations < 0 || actualPauseMutations < 0
                || actualResumeMutations < 0 || waitDecisions < 0 || holdDecisions < 0
                || allowedDecisions < 0 || riskOverrideDecisions < 0
                || orderIntentCount < 0 || acceptedOrders < 0 || rejectedOrders < 0
                || fills < 0 || executionGateBlocks < 0 || sameTickOppositeGoal < 0
                || antiThrashViolations < 0 || terminalOnProposal < 0
                || rawEvidenceTicks < 0 || qualifyingEvidenceTicks < 0
                || feasibleCandidateTicks < 0 || createEligibleTicks < 0
                || directionReversalCount < 0
                || activeGoalTicks < 0 || compatibleTacticalTicks < 0
                || incompatibleTacticalTicks < 0 || openNoGoalDuration < 0
                || currentGoalLifetime < 0) {
            throw new IllegalArgumentException("invalid Black Shark GOAL_AWARE counters");
        }
        goalLifetimes = goalLifetimes == null ? List.of() : List.copyOf(goalLifetimes);
        if (goalLifetimesByType == null || goalLifetimesByType.isEmpty()) {
            goalLifetimesByType = Map.of();
        } else {
            Map<GoalType, List<Integer>> copy = new java.util.EnumMap<>(GoalType.class);
            goalLifetimesByType.forEach((type, values) -> {
                if (type != null && values != null) copy.put(type, List.copyOf(values));
            });
            goalLifetimesByType = Map.copyOf(copy);
        }
        noGoalDurations = noGoalDurations == null ? List.of() : List.copyOf(noGoalDurations);
        pauseIntervals = pauseIntervals == null ? List.of() : List.copyOf(pauseIntervals);
        trace = trace == null ? List.of() : List.copyOf(trace);
        noGoalReasonCounts = noGoalReasonCounts == null ? Map.of() : Map.copyOf(noGoalReasonCounts);
        mutationAudit = mutationAudit == null
                ? new BlackSharkGoalAwareMutationAudit.Snapshot(
                        0, 0, 0, 0, 0, 0, 0, 0, 0, 0, Map.of(), Map.of())
                : mutationAudit;
    }

    public Map<GoalDecisionOperation, Long> operationCounts() {
        return Map.of(
                GoalDecisionOperation.NO_GOAL, noGoalDecisions,
                GoalDecisionOperation.CREATE, createDecisions,
                GoalDecisionOperation.KEEP, keepDecisions,
                GoalDecisionOperation.INVALIDATE, invalidateDecisions,
                GoalDecisionOperation.PAUSE, pauseDecisions,
                GoalDecisionOperation.RESUME, resumeDecisions);
    }

    public long operationCount(GoalDecisionOperation operation) {
        return operationCounts().getOrDefault(operation, 0L);
    }

    public long noGoalDecisionCount() { return noGoalDecisions; }
    public long createDecisionCount() { return createDecisions; }
    public long completedCount() { return completionDecisions; }
    public long invalidateCount() { return invalidateDecisions; }
    public long invalidationCount() { return invalidateDecisions; }
    public long pauseCount() { return pauseDecisions; }
    public long resumeCount() { return resumeDecisions; }
    public long actualCreateCount() { return actualCreateMutations; }
    public long orderIntentCount() { return orderIntentCount; }
    public long acceptedOrderCount() { return acceptedOrders; }
    public long rejectedOrderCount() { return rejectedOrders; }
    public long fillCount() { return fills; }

    public long noGoalRatePer1000() { return ratePer1000(noGoalDecisions, evaluationCount); }
    public long createRatePer1000() { return ratePer1000(createDecisions, evaluationCount); }
    public long invalidationRatePer1000() {
        return ratePer1000(invalidateDecisions, evaluationCount);
    }
    public long directionReversalRatePer1000() {
        return ratePer1000(directionReversalCount, evaluationCount);
    }
    public int goalLifetimeP50() { return percentile(goalLifetimes, .50); }
    public int goalLifetimeP75() { return percentile(goalLifetimes, .75); }
    public int goalLifetimeP90() { return percentile(goalLifetimes, .90); }
    public int goalLifetimeP95() { return percentile(goalLifetimes, .95); }
    public int goalLifetimeMax() { return maximum(goalLifetimes); }
    public List<Integer> goalLifetimes(GoalType type) {
        return type == null ? List.of() : goalLifetimesByType.getOrDefault(type, List.of());
    }
    public int goalLifetimeP50(GoalType type) { return percentile(goalLifetimes(type), .50); }
    public int goalLifetimeP75(GoalType type) { return percentile(goalLifetimes(type), .75); }
    public int goalLifetimeP90(GoalType type) { return percentile(goalLifetimes(type), .90); }
    public int goalLifetimeP95(GoalType type) { return percentile(goalLifetimes(type), .95); }
    public int goalLifetimeMax(GoalType type) { return maximum(goalLifetimes(type)); }
    public int noGoalEpisodeP50() { return percentile(noGoalDurations, .50); }
    public int noGoalEpisodeP75() { return percentile(noGoalDurations, .75); }
    public int noGoalEpisodeP90() { return percentile(noGoalDurations, .90); }
    public int noGoalEpisodeP95() { return percentile(noGoalDurations, .95); }
    public int noGoalEpisodeMax() { return maximum(noGoalDurations); }

    public boolean boundedState() {
        return trace.size() <= BlackSharkGoalAwareDiagnostics.MAX_TRACE
                && goalLifetimes.size() <= BlackSharkGoalAwareDiagnostics.MAX_LIFETIMES
                && goalLifetimesByType.values().stream().allMatch(values ->
                        values != null && values.size() <= BlackSharkGoalAwareDiagnostics.MAX_LIFETIMES)
                && noGoalDurations.size() <= BlackSharkGoalAwareDiagnostics.MAX_NO_GOAL_DURATIONS
                && pauseIntervals.size() <= BlackSharkGoalAwareDiagnostics.MAX_PAUSE_INTERVALS;
    }

    public static BlackSharkGoalAwareDiagnosticsSnapshot empty(String actorId) {
        return new BlackSharkGoalAwareDiagnosticsSnapshot(
                actorId, false,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 0,
                List.of(), Map.of(), List.of(), List.of(), List.of(), null, null, 0, 0,
                Map.of(),
                new BlackSharkGoalAwareMutationAudit.Snapshot(
                        0, 0, 0, 0, 0, 0, 0, 0, 0, 0, Map.of(), Map.of()));
    }

    private static long ratePer1000(long count, long total) {
        return total <= 0 ? 0 : Math.round((double) count * 1_000.0 / total);
    }

    private static int percentile(List<Integer> values, double percentile) {
        if (values == null || values.isEmpty()) return 0;
        List<Integer> sorted = new ArrayList<>(values);
        sorted.sort(Integer::compareTo);
        int index = Math.max(0, Math.min(sorted.size() - 1,
                (int) Math.ceil(percentile * sorted.size()) - 1));
        return Math.max(0, sorted.get(index));
    }

    private static int maximum(List<Integer> values) {
        if (values == null || values.isEmpty()) return 0;
        int max = 0;
        for (Integer value : values) if (value != null) max = Math.max(max, value);
        return max;
    }
}
