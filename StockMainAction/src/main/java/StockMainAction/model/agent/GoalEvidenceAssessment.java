package StockMainAction.model.agent;

import java.util.List;

/**
 * Immutable, bounded Belief-to-Goal assessment.  The shape intentionally
 * contains qualitative evidence and guards rather than a single goal score.
 */
public record GoalEvidenceAssessment(
        int tick,
        GoalType candidateGoalType,
        GoalType currentGoalType,
        GoalEvidenceSupport supportLevel,
        boolean supportPresent,
        boolean contradictionPresent,
        boolean uncertainty,
        GoalConflictState conflictState,
        List<String> primaryContributors,
        List<String> corroboratingContributors,
        List<String> excludedContributors,
        boolean primarySupport,
        boolean corroboratingSupport,
        boolean primaryContradiction,
        boolean sparseObservation,
        boolean staleOnly,
        boolean retiredOnly,
        boolean saturatedBuyingPressure,
        boolean liquidityUncertain,
        boolean createEvidenceEligible,
        boolean invalidateEvidenceEligible,
        String reasonCode,
        GoalEvidenceAvailability primaryAvailability,
        GoalEvidenceAvailability corroboratingAvailability,
        GoalEvidenceAvailability inversePrimaryAvailability,
        GoalEvidenceAvailability liquidityAvailability) {

    public GoalEvidenceAssessment {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        supportLevel = supportLevel == null ? GoalEvidenceSupport.NONE : supportLevel;
        conflictState = conflictState == null ? GoalConflictState.NONE : conflictState;
        primaryAvailability = primaryAvailability == null
                ? GoalEvidenceAvailability.ABSENT : primaryAvailability;
        corroboratingAvailability = corroboratingAvailability == null
                ? GoalEvidenceAvailability.ABSENT : corroboratingAvailability;
        inversePrimaryAvailability = inversePrimaryAvailability == null
                ? GoalEvidenceAvailability.ABSENT : inversePrimaryAvailability;
        liquidityAvailability = liquidityAvailability == null
                ? GoalEvidenceAvailability.ABSENT : liquidityAvailability;
        primaryContributors = bounded(primaryContributors);
        corroboratingContributors = bounded(corroboratingContributors);
        excludedContributors = bounded(excludedContributors);
        reasonCode = reasonCode == null ? "" : reasonCode.strip();
        if (createEvidenceEligible && (!primarySupport || !corroboratingSupport)) {
            throw new IllegalArgumentException("create evidence requires primary and corroborating support");
        }
        if (invalidateEvidenceEligible && !primaryContradiction) {
            throw new IllegalArgumentException("invalidate evidence requires primary contradiction");
        }
    }

    public static GoalEvidenceAssessment empty(int tick, GoalType candidate, GoalType current) {
        return new GoalEvidenceAssessment(tick, candidate, current, GoalEvidenceSupport.NONE,
                false, false, true, GoalConflictState.UNCERTAIN, List.of(), List.of(), List.of(),
                false, false, false, true, false, false, false, true, false, false,
                "NO_BELIEF_EVIDENCE", GoalEvidenceAvailability.ABSENT,
                GoalEvidenceAvailability.ABSENT, GoalEvidenceAvailability.ABSENT,
                GoalEvidenceAvailability.ABSENT);
    }

    private static List<String> bounded(List<String> values) {
        if (values == null || values.isEmpty()) return List.of();
        return values.stream().filter(value -> value != null && !value.isBlank()).limit(8).toList();
    }
}
