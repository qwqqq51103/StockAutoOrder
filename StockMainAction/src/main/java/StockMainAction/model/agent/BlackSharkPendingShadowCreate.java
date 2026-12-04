package StockMainAction.model.agent;

import java.util.Objects;

/** T-boundary CREATE proposal waiting for the T+1 shadow activation tick. */
public record BlackSharkPendingShadowCreate(
        String goalId,
        String ownerAgentId,
        String symbol,
        GoalType goalType,
        int baselineSettledShares,
        int targetDeltaShares,
        int proposalTick,
        int activationTick,
        BlackSharkGoalThesis thesis) {

    public BlackSharkPendingShadowCreate {
        goalId = requireNonBlank(goalId, "goalId");
        ownerAgentId = requireNonBlank(ownerAgentId, "ownerAgentId");
        symbol = requireNonBlank(symbol, "symbol");
        goalType = Objects.requireNonNull(goalType, "goalType");
        thesis = Objects.requireNonNull(thesis, "thesis");
        if (!goalId.equals(thesis.shadowGoalId()) || !ownerAgentId.equals(thesis.actorId())
                || goalType != thesis.goalType() || proposalTick != thesis.proposalTick()
                || activationTick != thesis.activationTick()
                || activationTick != proposalTick + 1
                || baselineSettledShares < 0 || targetDeltaShares <= 0) {
            throw new IllegalArgumentException("invalid pending Black Shark shadow CREATE");
        }
    }

    public static BlackSharkPendingShadowCreate from(
            String ownerAgentId, String symbol, String goalId, GoalType type,
            int baselineSettledShares, int targetDeltaShares, int proposalTick) {
        BlackSharkGoalThesis thesis = BlackSharkGoalThesis.forGoal(
                ownerAgentId, goalId, type, proposalTick);
        return new BlackSharkPendingShadowCreate(
                goalId, ownerAgentId, symbol, type, baselineSettledShares, targetDeltaShares,
                proposalTick, proposalTick + 1, thesis);
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
