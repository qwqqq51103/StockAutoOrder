package StockMainAction.model.agent;

import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.Objects;

/** One bounded actor-private production GOAL_AWARE decision point. */
public record BlackSharkGoalAwareTrace(
        int tick,
        AgentGoal actualGoal,
        BlackSharkShadowGoal decisionGoal,
        GoalDecision decision,
        BlackSharkGoalEvidenceAssessment assessment,
        GoalTacticalSignal tacticalSignal,
        TacticalAssessment tacticalAssessment,
        RiskAssessment riskAssessment,
        ExecutionProposal executionProposal,
        boolean executionAllowed,
        BlackSharkGoalCandidate.Candidates candidates,
        BlackSharkActualGoalMutationAdapter.MutationResult mutation,
        boolean tacticalSourceEvaluated) {

    public BlackSharkGoalAwareTrace {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        decision = Objects.requireNonNull(decision, "decision");
        assessment = Objects.requireNonNull(assessment, "assessment");
        tacticalSignal = tacticalSignal == null
                ? GoalTacticalSignal.NO_ACTIONABLE : tacticalSignal;
        tacticalAssessment = Objects.requireNonNull(tacticalAssessment, "tacticalAssessment");
        riskAssessment = Objects.requireNonNull(riskAssessment, "riskAssessment");
        executionProposal = Objects.requireNonNull(executionProposal, "executionProposal");
        candidates = Objects.requireNonNull(candidates, "candidates");
        mutation = Objects.requireNonNull(mutation, "mutation");
        if (decision.tick() != tick || assessment.tick() != tick
                || tacticalAssessment.observedTick() != tick) {
            throw new IllegalArgumentException("Black Shark GOAL_AWARE trace tick mismatch");
        }
        if (mutation.pendingCreate() != null
                && mutation.pendingCreate().proposalTick() != tick) {
            throw new IllegalArgumentException("pending CREATE must belong to trace tick");
        }
    }

    public boolean wouldWait() {
        return executionProposal.disposition() == ExecutionProposal.Disposition.WAIT;
    }

    public boolean wouldHold() {
        return executionProposal.disposition() == ExecutionProposal.Disposition.HOLD;
    }

    public boolean wouldAllow() {
        return executionProposal.disposition() == ExecutionProposal.Disposition.ALLOWED;
    }
}
