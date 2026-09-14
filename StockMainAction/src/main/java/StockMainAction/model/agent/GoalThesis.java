package StockMainAction.model.agent;

import java.util.Objects;

/**
 * Actor-private, versioned explanation for a shadow Goal.  It is deliberately
 * separate from {@link AgentGoal}; a shadow thesis can be characterized
 * without changing the production Goal lifecycle.
 */
public record GoalThesis(
        String thesisId,
        String actorId,
        GoalType goalType,
        int version,
        int createdTick) {

    public static final String LAO_ACCUMULATE_WEAKNESS_V1 =
            "LAO_CONTRARIAN_ACCUMULATE_WEAKNESS_V1";
    public static final String LAO_REDUCE_INTO_STRENGTH_V1 =
            "LAO_CONTRARIAN_REDUCE_INTO_STRENGTH_V1";

    public GoalThesis {
        thesisId = requireNonBlank(thesisId, "thesisId");
        actorId = requireNonBlank(actorId, "actorId");
        goalType = Objects.requireNonNull(goalType, "goalType");
        if (version <= 0) throw new IllegalArgumentException("version must be positive");
        if (createdTick < 0) throw new IllegalArgumentException("createdTick must not be negative");
    }

    public static GoalThesis laoWang(String actorId, GoalType goalType, int createdTick) {
        String thesisId = goalType == GoalType.BUILD_POSITION
                ? LAO_ACCUMULATE_WEAKNESS_V1 : LAO_REDUCE_INTO_STRENGTH_V1;
        return new GoalThesis(thesisId, actorId, goalType, 1, createdTick);
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
