package StockMainAction.model.agent;

import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.core.OrderSide;

/** Applies a Goal direction constraint before a legacy decision becomes an order intent. */
public final class GoalDirectionCompatibility {
    private GoalDirectionCompatibility() { }

    public enum Verdict {
        ALLOWED,
        HOLD,
        BLOCKED_BY_GOAL,
        RISK_OVERRIDE
    }

    public static Verdict evaluate(GoalType goalType, BotDecision decision) {
        if (goalType == null || decision == null
                || decision.action() == BotDecision.Action.HOLD
                || decision.confidence() < 0.20) {
            return Verdict.HOLD;
        }
        OrderSide side = decision.action() == BotDecision.Action.BUY
                ? OrderSide.BUY : OrderSide.SELL;
        boolean compatible = (goalType == GoalType.BUILD_POSITION && side == OrderSide.BUY)
                || (goalType == GoalType.REDUCE_POSITION && side == OrderSide.SELL);
        if (compatible) return Verdict.ALLOWED;
        return decision.riskDisposition() == BotDecision.RiskDisposition.RISK_OVERRIDE
                ? Verdict.RISK_OVERRIDE : Verdict.BLOCKED_BY_GOAL;
    }
}
