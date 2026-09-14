package StockMainAction.model.agent;

import java.util.List;
import java.util.Map;

/** Runtime-only GOAL_AWARE evidence; never a formal UI or Career model. */
public record LaoWangGoalAwareDiagnosticsSnapshot(
        String actorId,
        boolean active,
        long evaluationCount,
        long duplicateGoalEvaluationCount,
        long tacticalEvaluationCount,
        long riskEvaluationCount,
        long duplicateTacticalEvaluationCount,
        long duplicateRiskEvaluationCount,
        long duplicateGoalMutationCount,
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
        List<Integer> goalLifetimes,
        List<Integer> noGoalDurations,
        List<CanonicalPauseInterval> pauseIntervals,
        List<LaoWangGoalAwareTrace> trace,
        AgentGoal currentGoal,
        AgentGoal lastTerminalGoal,
        int openNoGoalDuration,
        int currentGoalLifetime,
        GoalDecisionMutationAudit.Snapshot mutationAudit) {

    public LaoWangGoalAwareDiagnosticsSnapshot {
        actorId = actorId == null ? "" : actorId.strip();
        if (evaluationCount < 0 || duplicateGoalEvaluationCount < 0
                || tacticalEvaluationCount < 0 || riskEvaluationCount < 0
                || duplicateTacticalEvaluationCount < 0 || duplicateRiskEvaluationCount < 0
                || duplicateGoalMutationCount < 0 || decisionMutationMismatches < 0
                || noGoalDecisions < 0 || createDecisions < 0 || keepDecisions < 0
                || invalidateDecisions < 0 || pauseDecisions < 0 || resumeDecisions < 0
                || completionDecisions < 0 || actualCreateMutations < 0
                || actualCompleteMutations < 0 || actualInvalidateMutations < 0
                || actualAbortedMutations < 0 || actualFailedMutations < 0
                || actualPauseMutations < 0 || actualResumeMutations < 0
                || waitDecisions < 0 || holdDecisions < 0 || allowedDecisions < 0
                || riskOverrideDecisions < 0 || orderIntentCount < 0 || acceptedOrders < 0
                || rejectedOrders < 0 || fills < 0 || executionGateBlocks < 0
                || sameTickOppositeGoal < 0 || antiThrashViolations < 0
                || openNoGoalDuration < 0 || currentGoalLifetime < 0) {
            throw new IllegalArgumentException("invalid GOAL_AWARE diagnostic counters");
        }
        goalLifetimes = goalLifetimes == null ? List.of() : List.copyOf(goalLifetimes);
        noGoalDurations = noGoalDurations == null ? List.of() : List.copyOf(noGoalDurations);
        pauseIntervals = pauseIntervals == null ? List.of() : List.copyOf(pauseIntervals);
        trace = trace == null ? List.of() : List.copyOf(trace);
        mutationAudit = mutationAudit == null
                ? new GoalDecisionMutationAudit.Snapshot(
                        0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
                : mutationAudit;
    }

    public Map<GoalDecisionOperation, Long> operationCounts() {
        return Map.of(
                GoalDecisionOperation.CREATE, createDecisions,
                GoalDecisionOperation.KEEP, keepDecisions,
                GoalDecisionOperation.INVALIDATE, invalidateDecisions,
                GoalDecisionOperation.PAUSE, pauseDecisions,
                GoalDecisionOperation.RESUME, resumeDecisions,
                GoalDecisionOperation.NO_GOAL, noGoalDecisions);
    }

    public static LaoWangGoalAwareDiagnosticsSnapshot empty(String actorId) {
        return new LaoWangGoalAwareDiagnosticsSnapshot(
                actorId,
                false,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                List.of(), List.of(), List.of(), List.of(), null, null, 0, 0,
                new GoalDecisionMutationAudit.Snapshot(
                        0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0));
    }
}
