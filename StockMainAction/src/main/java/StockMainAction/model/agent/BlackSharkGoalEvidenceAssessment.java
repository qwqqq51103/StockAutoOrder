package StockMainAction.model.agent;

import java.util.List;
import java.util.Objects;

/** Immutable Black Shark-specific Belief-to-Goal interpretation. */
public record BlackSharkGoalEvidenceAssessment(
        int tick,
        GoalType candidateGoalType,
        GoalType currentGoalType,
        BlackSharkGoalEvidenceRole entryEvidenceRole,
        List<String> primaryContributors,
        List<String> corroboratingContributors,
        List<String> contextContributors,
        List<String> contradictingContributors,
        List<String> excludedContributors,
        boolean primarySupport,
        boolean corroboratingSupport,
        boolean contextSupport,
        boolean primaryContradiction,
        boolean supportPresent,
        boolean contradictionPresent,
        boolean uncertainty,
        GoalConflictState conflictState,
        boolean sparseObservation,
        boolean staleOnly,
        boolean retiredOnly,
        boolean liquidityUncertain,
        boolean impactUncertain,
        boolean buildQualifying,
        boolean reduceQualifying,
        boolean createEvidenceEligible,
        boolean invalidateEvidenceEligible,
        BlackSharkNoGoalReason noGoalReason,
        String reasonCode,
        GoalEvidenceAvailability primaryAvailability,
        GoalEvidenceAvailability corroboratingAvailability,
        GoalEvidenceAvailability inversePrimaryAvailability,
        GoalEvidenceAvailability liquidityAvailability,
        GoalEvidenceAvailability impactAvailability) {

    public BlackSharkGoalEvidenceAssessment {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        entryEvidenceRole = Objects.requireNonNull(entryEvidenceRole, "entryEvidenceRole");
        conflictState = conflictState == null ? GoalConflictState.NONE : conflictState;
        noGoalReason = noGoalReason == null
                ? BlackSharkNoGoalReason.INSUFFICIENT_EVIDENCE : noGoalReason;
        reasonCode = reasonCode == null || reasonCode.isBlank()
                ? noGoalReason.name() : reasonCode.strip();
        primaryAvailability = availability(primaryAvailability);
        corroboratingAvailability = availability(corroboratingAvailability);
        inversePrimaryAvailability = availability(inversePrimaryAvailability);
        liquidityAvailability = availability(liquidityAvailability);
        impactAvailability = availability(impactAvailability);
        primaryContributors = bounded(primaryContributors);
        corroboratingContributors = bounded(corroboratingContributors);
        contextContributors = bounded(contextContributors);
        contradictingContributors = bounded(contradictingContributors);
        excludedContributors = bounded(excludedContributors);
        if (createEvidenceEligible && (!primarySupport || !corroboratingSupport
                || conflictState != GoalConflictState.NONE)) {
            throw new IllegalArgumentException("create evidence is not a clean primary/corroborating envelope");
        }
        if (invalidateEvidenceEligible && !primaryContradiction) {
            throw new IllegalArgumentException("invalidate evidence requires primary contradiction");
        }
    }

    public boolean qualifyingEvidence() {
        return buildQualifying || reduceQualifying;
    }

    public boolean hasRawOpportunity() {
        return supportPresent || contradictionPresent;
    }

    public GoalEvidenceSupport supportLevel() {
        return primarySupport && corroboratingSupport ? GoalEvidenceSupport.STRONG
                : primarySupport ? GoalEvidenceSupport.MODERATE
                : corroboratingSupport ? GoalEvidenceSupport.WEAK
                : GoalEvidenceSupport.NONE;
    }

    /** Projects to the existing actor-neutral GoalDecision contract. */
    public GoalEvidenceAssessment toGenericAssessment() {
        return new GoalEvidenceAssessment(
                tick,
                candidateGoalType,
                currentGoalType,
                supportLevel(),
                supportPresent,
                contradictionPresent,
                uncertainty,
                conflictState,
                primaryContributors,
                corroboratingContributors,
                excludedContributors,
                primarySupport,
                corroboratingSupport,
                primaryContradiction,
                sparseObservation,
                staleOnly,
                retiredOnly,
                false,
                liquidityUncertain,
                createEvidenceEligible,
                invalidateEvidenceEligible,
                reasonCode,
                primaryAvailability,
                corroboratingAvailability,
                inversePrimaryAvailability,
                liquidityAvailability);
    }

    public static BlackSharkGoalEvidenceAssessment empty(
            String reasonCode, int tick, GoalType candidateGoalType, GoalType currentGoalType) {
        BlackSharkNoGoalReason reason = BlackSharkNoGoalReason.INSUFFICIENT_EVIDENCE;
        return new BlackSharkGoalEvidenceAssessment(
                tick, candidateGoalType, currentGoalType, BlackSharkGoalEvidenceRole.NONE,
                List.of(), List.of(), List.of(), List.of(), List.of(), false, false, false,
                false, false, false, true, GoalConflictState.UNCERTAIN, true, false, false,
                true, true, false, false, false, false, reason, reasonCode,
                GoalEvidenceAvailability.ABSENT, GoalEvidenceAvailability.ABSENT,
                GoalEvidenceAvailability.ABSENT, GoalEvidenceAvailability.ABSENT,
                GoalEvidenceAvailability.ABSENT);
    }

    private static GoalEvidenceAvailability availability(GoalEvidenceAvailability value) {
        return value == null ? GoalEvidenceAvailability.ABSENT : value;
    }

    private static List<String> bounded(List<String> values) {
        if (values == null || values.isEmpty()) return List.of();
        return values.stream().filter(value -> value != null && !value.isBlank())
                .distinct().limit(8).toList();
    }
}
