package StockMainAction.model.agent;

import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.strategy.TacticalAssessment;

/** Tactical continuation context; it never owns a shadow Goal transition. */
public final class BlackSharkTacticalReconciliation {
    private BlackSharkTacticalReconciliation() { }

    public static GoalTacticalSignal classify(
            GoalType currentGoalType, TacticalAssessment tactical, RiskAssessment risk) {
        if (risk != null && (risk.riskActive() || risk.defensiveRequired()
                || risk.fallbackActive()
                || risk.state() == RiskAssessment.State.DEFENSIVE)) {
            return GoalTacticalSignal.RISK_DEFENSIVE;
        }
        if (tactical == null || !tactical.actionable()
                || tactical.sourceAction() == StockMainAction.model.strategy.TacticalAction.HOLD) {
            return GoalTacticalSignal.NO_ACTIONABLE;
        }
        if (currentGoalType == GoalType.BUILD_POSITION && tactical.bearish()) {
            return GoalTacticalSignal.MEANINGFUL_OPPOSITE;
        }
        if (currentGoalType == GoalType.REDUCE_POSITION && tactical.bullish()) {
            return GoalTacticalSignal.MEANINGFUL_OPPOSITE;
        }
        if ((currentGoalType == GoalType.BUILD_POSITION && tactical.bullish())
                || (currentGoalType == GoalType.REDUCE_POSITION && tactical.bearish())) {
            return GoalTacticalSignal.COMPATIBLE;
        }
        return GoalTacticalSignal.NEUTRAL;
    }
}
