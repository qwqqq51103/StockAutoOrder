package StockMainAction.model.agent;

import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.strategy.TacticalAction;
import StockMainAction.model.strategy.TacticalAssessment;

/** Pure adapter from one already-produced tactical observation to Goal terms. */
public final class LaoWangTacticalReconciliation {
    private LaoWangTacticalReconciliation() { }

    public static GoalTacticalSignal classify(
            GoalType goalType, TacticalAssessment tactical, RiskAssessment risk) {
        if (risk != null && (risk.riskActive() || risk.defensiveRequired()
                || risk.fallbackActive() || risk.state() == RiskAssessment.State.DEFENSIVE)) {
            return GoalTacticalSignal.RISK_DEFENSIVE;
        }
        if (goalType == null || tactical == null || !tactical.actionable()
                || !tactical.sourceAction().directional()) {
            return tactical == null || tactical.sourceAction() == TacticalAction.HOLD
                    ? GoalTacticalSignal.NO_ACTIONABLE : GoalTacticalSignal.NEUTRAL;
        }
        boolean compatible = (goalType == GoalType.BUILD_POSITION
                && tactical.sourceAction() == TacticalAction.BUY)
                || (goalType == GoalType.REDUCE_POSITION
                && tactical.sourceAction() == TacticalAction.SELL);
        if (compatible) return GoalTacticalSignal.COMPATIBLE;
        boolean opposite = (goalType == GoalType.BUILD_POSITION
                && tactical.sourceAction() == TacticalAction.SELL)
                || (goalType == GoalType.REDUCE_POSITION
                && tactical.sourceAction() == TacticalAction.BUY);
        return opposite ? GoalTacticalSignal.MEANINGFUL_OPPOSITE : GoalTacticalSignal.NEUTRAL;
    }
}
