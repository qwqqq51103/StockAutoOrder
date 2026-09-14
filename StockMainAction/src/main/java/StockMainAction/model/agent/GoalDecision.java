package StockMainAction.model.agent;

import StockMainAction.model.agent.policy.RiskAssessment;
import java.util.Objects;

/** Immutable shadow decision; it has no execution or mutation capability. */
public record GoalDecision(
        int tick,
        GoalDecisionOperation operation,
        GoalDecisionReason reason,
        String reasonCode,
        String shadowGoalId,
        GoalType candidateGoalType,
        GoalType currentGoalType,
        GoalEvidenceAssessment assessment,
        GoalEvidenceState evidenceState,
        GoalTacticalSignal tacticalSignal,
        RiskAssessment riskAssessment,
        boolean executionEligibleNextTick,
        boolean sameTickOppositeGoal) {

    public GoalDecision {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        operation = Objects.requireNonNull(operation, "operation");
        reason = Objects.requireNonNull(reason, "reason");
        reasonCode = reasonCode == null ? reason.name() : reasonCode.strip();
        assessment = Objects.requireNonNull(assessment, "assessment");
        evidenceState = Objects.requireNonNull(evidenceState, "evidenceState");
        tacticalSignal = tacticalSignal == null ? GoalTacticalSignal.NO_ACTIONABLE : tacticalSignal;
    }
}
