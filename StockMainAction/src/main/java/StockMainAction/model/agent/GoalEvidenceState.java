package StockMainAction.model.agent;

/** Immutable snapshot of the bounded shadow evidence clocks. */
public record GoalEvidenceState(
        String actorId,
        GoalType activeGoalType,
        ShadowGoalState lifecycle,
        int supportStreak,
        int supportCountWindow,
        int contradictionStreak,
        int contradictionCountWindow,
        int firstQualifyingTick,
        int lastQualifyingTick,
        int lastMeaningfulSettledProgressTick,
        int ticksSinceMeaningfulSettledProgress,
        int crossDirectionStabilizationCount,
        int conflictCount,
        int uncertaintyCount,
        int sameDirectionCooldownRemaining,
        GoalDecisionOperation lastDecisionOperation,
        GoalDecisionReason lastDecisionReason,
        int lastEvaluatedTick) {

    public GoalEvidenceState {
        actorId = actorId == null ? "" : actorId.strip();
        lifecycle = lifecycle == null ? ShadowGoalState.ACTIVE : lifecycle;
        if (supportStreak < 0 || supportCountWindow < 0 || contradictionStreak < 0
                || contradictionCountWindow < 0 || firstQualifyingTick < -1
                || lastQualifyingTick < -1 || lastMeaningfulSettledProgressTick < -1
                || ticksSinceMeaningfulSettledProgress < 0 || crossDirectionStabilizationCount < 0
                || conflictCount < 0 || uncertaintyCount < 0 || sameDirectionCooldownRemaining < 0
                || lastEvaluatedTick < -1) {
            throw new IllegalArgumentException("invalid shadow evidence state");
        }
    }

    public static GoalEvidenceState empty(String actorId) {
        return new GoalEvidenceState(actorId, null, ShadowGoalState.ACTIVE,
                0, 0, 0, 0, -1, -1, -1, 0, 0, 0, 0, 0,
                GoalDecisionOperation.NO_GOAL, GoalDecisionReason.MODE_INACTIVE, -1);
    }
}
