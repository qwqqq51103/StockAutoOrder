package StockMainAction.model.agent;

import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.strategy.TacticalAssessment;

/** One bounded, private actual-vs-shadow comparison point. */
public record GoalShadowTrace(
        int tick,
        AgentGoal actualGoal,
        ShadowGoal shadowGoal,
        GoalEvidenceAssessment assessment,
        GoalDecision decision,
        GoalTacticalSignal tacticalSignal,
        TacticalAssessment tacticalAssessment,
        RiskAssessment riskAssessment,
        long settledHoldings,
        LaoWangGoalDecisionCoordinator.CandidateFeasibility candidateFeasibility,
        GoalDecisionAttribution attribution,
        OpenOrderExecutionAssessment openOrderExecutionAssessment) {

    /** Compatibility constructor for pre-2C.5.2 diagnostic callers. */
    public GoalShadowTrace(
            int tick,
            AgentGoal actualGoal,
            ShadowGoal shadowGoal,
            GoalEvidenceAssessment assessment,
            GoalDecision decision,
            GoalTacticalSignal tacticalSignal,
            TacticalAssessment tacticalAssessment,
            RiskAssessment riskAssessment,
            long settledHoldings,
            LaoWangGoalDecisionCoordinator.CandidateFeasibility candidateFeasibility,
            GoalDecisionAttribution attribution) {
        this(tick, actualGoal, shadowGoal, assessment, decision, tacticalSignal,
                tacticalAssessment, riskAssessment, settledHoldings, candidateFeasibility,
                attribution, OpenOrderExecutionAssessment.empty());
    }

    public GoalShadowTrace {
        if (tick < 0 || settledHoldings < 0) {
            throw new IllegalArgumentException("invalid shadow trace");
        }
        decision = java.util.Objects.requireNonNull(decision, "decision");
        assessment = java.util.Objects.requireNonNull(assessment, "assessment");
        tacticalSignal = java.util.Objects.requireNonNull(tacticalSignal, "tacticalSignal");
        candidateFeasibility = java.util.Objects.requireNonNull(
                candidateFeasibility, "candidateFeasibility");
        attribution = java.util.Objects.requireNonNull(attribution, "attribution");
        openOrderExecutionAssessment = java.util.Objects.requireNonNull(
                openOrderExecutionAssessment, "openOrderExecutionAssessment");
    }
}
