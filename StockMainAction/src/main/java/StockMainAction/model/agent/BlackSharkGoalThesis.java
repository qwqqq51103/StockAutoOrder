package StockMainAction.model.agent;

import java.util.List;
import java.util.Objects;

/**
 * Black Shark's actor-private explanation for one institutional shadow Goal.
 * It stores typed evidence roles and bounded conditions, never a full
 * BeliefView or an execution command.
 */
public record BlackSharkGoalThesis(
        String thesisId,
        String actorId,
        String shadowGoalId,
        GoalType goalType,
        BlackSharkGoalEvidenceRole entryEvidenceRole,
        List<String> maintainConditions,
        List<String> contradictionConditions,
        String completionCondition,
        int proposalTick,
        int activationTick,
        int version) {

    public static final String ACTOR_ID = "actor.black_shark_capital";
    public static final String BUILD_THESIS_ID =
            "BLACK_SHARK_INSTITUTIONAL_ACCUMULATION_V1";
    public static final String REDUCE_THESIS_ID =
            "BLACK_SHARK_INSTITUTIONAL_DISTRIBUTION_V1";
    public static final int VERSION = 1;

    public BlackSharkGoalThesis {
        thesisId = requireNonBlank(thesisId, "thesisId");
        actorId = requireNonBlank(actorId, "actorId");
        shadowGoalId = requireNonBlank(shadowGoalId, "shadowGoalId");
        goalType = Objects.requireNonNull(goalType, "goalType");
        entryEvidenceRole = Objects.requireNonNull(entryEvidenceRole, "entryEvidenceRole");
        if (entryEvidenceRole != BlackSharkGoalEvidenceRole.PRIMARY) {
            throw new IllegalArgumentException("institutional Goal entry must be primary evidence");
        }
        maintainConditions = bounded(maintainConditions);
        contradictionConditions = bounded(contradictionConditions);
        completionCondition = requireNonBlank(completionCondition, "completionCondition");
        if (proposalTick < 0 || activationTick != proposalTick + 1 || version <= 0) {
            throw new IllegalArgumentException("invalid Black Shark thesis lifecycle metadata");
        }
    }

    public static BlackSharkGoalThesis forGoal(
            String actorId, String shadowGoalId, GoalType goalType, int proposalTick) {
        Objects.requireNonNull(goalType, "goalType");
        boolean build = goalType == GoalType.BUILD_POSITION;
        return new BlackSharkGoalThesis(
                build ? BUILD_THESIS_ID : REDUCE_THESIS_ID,
                actorId,
                shadowGoalId,
                goalType,
                BlackSharkGoalEvidenceRole.PRIMARY,
                build
                        ? List.of("accumulation_acceptance remains active",
                                "trend or liquidity corroborates accumulation")
                        : List.of("distribution_risk remains active",
                                "adverse trend or liquidity deterioration corroborates reduction"),
                build
                        ? List.of("persistent distribution risk", "settled accumulation makes progress")
                        : List.of("persistent accumulation acceptance", "settled reduction makes progress"),
                build ? "settled holdings reach the accumulation target"
                        : "settled holdings reach the reduction target",
                proposalTick, Math.addExact(proposalTick, 1), VERSION);
    }

    public boolean institutionalAccumulation() {
        return goalType == GoalType.BUILD_POSITION;
    }

    public boolean institutionalDistribution() {
        return goalType == GoalType.REDUCE_POSITION;
    }

    private static List<String> bounded(List<String> values) {
        if (values == null || values.isEmpty()) return List.of();
        return values.stream().filter(value -> value != null && !value.isBlank())
                .limit(8).toList();
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
