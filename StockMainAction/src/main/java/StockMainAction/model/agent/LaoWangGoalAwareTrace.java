package StockMainAction.model.agent;

import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.Objects;

/** Bounded, test/diagnostic-only trace for the production GOAL_AWARE path. */
public record LaoWangGoalAwareTrace(
        int tick,
        AgentGoal actualGoal,
        ShadowGoal decisionGoal,
        GoalDecision decision,
        TacticalAssessment tacticalAssessment,
        RiskAssessment riskAssessment,
        ExecutionProposal executionProposal,
        boolean executionAllowed,
        LaoWangGoalDecisionCoordinator.CandidateFeasibility candidateFeasibility,
        LaoWangActualGoalMutationAdapter.MutationResult mutation) {

    public LaoWangGoalAwareTrace {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        decision = Objects.requireNonNull(decision, "decision");
        tacticalAssessment = Objects.requireNonNull(tacticalAssessment, "tacticalAssessment");
        riskAssessment = Objects.requireNonNull(riskAssessment, "riskAssessment");
        executionProposal = Objects.requireNonNull(executionProposal, "executionProposal");
        candidateFeasibility = Objects.requireNonNull(candidateFeasibility, "candidateFeasibility");
        mutation = Objects.requireNonNull(mutation, "mutation");
    }
}
