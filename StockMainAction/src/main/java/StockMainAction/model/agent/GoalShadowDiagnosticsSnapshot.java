package StockMainAction.model.agent;

import java.util.List;
import java.util.Map;

/** Runtime-only, bounded characterization evidence; not a Career/UI model. */
public record GoalShadowDiagnosticsSnapshot(
        String actorId,
        boolean active,
        long evaluationCount,
        long duplicateGoalEvaluationCount,
        long saturatedBuyingPressureSoleGoalDecision,
        long liquidityUnknownTreatedSafe,
        long liquiditySoleCreate,
        long liquiditySoleInvalidate,
        long staleSoleCreate,
        long staleSoleInvalidate,
        long retiredContribution,
        long sameTickOppositeGoal,
        long antiThrashViolations,
        long conflictCount,
        long uncertaintyCount,
        long noGoalDecisions,
        long createDecisions,
        long keepDecisions,
        long invalidateDecisions,
        long replaceDecisions,
        long pauseDecisions,
        long resumeDecisions,
        List<Integer> goalLifetimes,
        List<Integer> noGoalDurations,
        List<CanonicalPauseInterval> pauseIntervals,
        List<GoalShadowTrace> trace,
        ShadowGoal currentShadowGoal,
        ShadowGoal lastTerminalGoal,
        GoalEvidenceState evidenceState,
        GoalShadowAttributionSnapshot attribution,
        OpenOrderReconciliationSnapshot openOrderReconciliation) {

    public GoalShadowDiagnosticsSnapshot {
        actorId = actorId == null ? "" : actorId.strip();
        if (evaluationCount < 0 || duplicateGoalEvaluationCount < 0
                || saturatedBuyingPressureSoleGoalDecision < 0
                || liquidityUnknownTreatedSafe < 0 || liquiditySoleCreate < 0
                || liquiditySoleInvalidate < 0 || staleSoleCreate < 0
                || staleSoleInvalidate < 0 || retiredContribution < 0
                || sameTickOppositeGoal < 0 || antiThrashViolations < 0
                || conflictCount < 0 || uncertaintyCount < 0 || noGoalDecisions < 0
                || createDecisions < 0 || keepDecisions < 0 || invalidateDecisions < 0
                || replaceDecisions < 0 || pauseDecisions < 0 || resumeDecisions < 0) {
            throw new IllegalArgumentException("invalid shadow diagnostic counters");
        }
        goalLifetimes = goalLifetimes == null ? List.of() : List.copyOf(goalLifetimes);
        noGoalDurations = noGoalDurations == null ? List.of() : List.copyOf(noGoalDurations);
        pauseIntervals = pauseIntervals == null ? List.of() : List.copyOf(pauseIntervals);
        trace = trace == null ? List.of() : List.copyOf(trace);
        evidenceState = evidenceState == null ? GoalEvidenceState.empty(actorId) : evidenceState;
        attribution = attribution == null ? GoalShadowAttributionSnapshot.empty() : attribution;
        openOrderReconciliation = openOrderReconciliation == null
                ? OpenOrderReconciliationSnapshot.empty() : openOrderReconciliation;
    }

    /** Compatibility constructor for pre-2C.5.2 diagnostic callers. */
    public GoalShadowDiagnosticsSnapshot(
            String actorId,
            boolean active,
            long evaluationCount,
            long duplicateGoalEvaluationCount,
            long saturatedBuyingPressureSoleGoalDecision,
            long liquidityUnknownTreatedSafe,
            long liquiditySoleCreate,
            long liquiditySoleInvalidate,
            long staleSoleCreate,
            long staleSoleInvalidate,
            long retiredContribution,
            long sameTickOppositeGoal,
            long antiThrashViolations,
            long conflictCount,
            long uncertaintyCount,
            long noGoalDecisions,
            long createDecisions,
            long keepDecisions,
            long invalidateDecisions,
            long replaceDecisions,
            long pauseDecisions,
            long resumeDecisions,
            List<Integer> goalLifetimes,
            List<Integer> noGoalDurations,
            List<CanonicalPauseInterval> pauseIntervals,
            List<GoalShadowTrace> trace,
            ShadowGoal currentShadowGoal,
            ShadowGoal lastTerminalGoal,
            GoalEvidenceState evidenceState,
            GoalShadowAttributionSnapshot attribution) {
        this(actorId, active, evaluationCount, duplicateGoalEvaluationCount,
                saturatedBuyingPressureSoleGoalDecision, liquidityUnknownTreatedSafe,
                liquiditySoleCreate, liquiditySoleInvalidate, staleSoleCreate,
                staleSoleInvalidate, retiredContribution, sameTickOppositeGoal,
                antiThrashViolations, conflictCount, uncertaintyCount, noGoalDecisions,
                createDecisions, keepDecisions, invalidateDecisions, replaceDecisions,
                pauseDecisions, resumeDecisions, goalLifetimes, noGoalDurations,
                pauseIntervals, trace, currentShadowGoal, lastTerminalGoal, evidenceState,
                attribution, OpenOrderReconciliationSnapshot.empty());
    }

    public static GoalShadowDiagnosticsSnapshot empty(String actorId) {
        return new GoalShadowDiagnosticsSnapshot(actorId, false, 0, 0, 0, 0, 0, 0, 0, 0,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                List.of(), List.of(), List.of(), List.of(), null, null,
                GoalEvidenceState.empty(actorId), GoalShadowAttributionSnapshot.empty(),
                OpenOrderReconciliationSnapshot.empty());
    }

    public Map<GoalDecisionOperation, Long> operationCounts() {
        return Map.of(
                GoalDecisionOperation.CREATE, createDecisions,
                GoalDecisionOperation.KEEP, keepDecisions,
                GoalDecisionOperation.INVALIDATE, invalidateDecisions,
                GoalDecisionOperation.REPLACE, replaceDecisions,
                GoalDecisionOperation.PAUSE, pauseDecisions,
                GoalDecisionOperation.RESUME, resumeDecisions,
                GoalDecisionOperation.NO_GOAL, noGoalDecisions);
    }
}
