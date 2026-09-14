package StockMainAction.model.bot;

import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.strategy.ExecutionStyle;
import StockMainAction.model.strategy.ExecutionUrgency;
import StockMainAction.model.strategy.TacticalAssessment;

/** Selects urgency and queue placement without bypassing the normal order pipeline. */
public final class SmartOrderPlanner {
    /**
     * Normalizes the existing planner's urgency signals for the Goal-aware
     * boundary. This does not place an order or consume randomness.
     */
    public ExecutionUrgency classifyUrgency(
            BotDecision decision,
            MarketSnapshot snapshot,
            GoalProgress progress,
            boolean aggressiveOpportunity) {
        if (decision == null || snapshot == null
                || decision.action() == BotDecision.Action.HOLD
                || decision.confidence() < TacticalAssessment.MIN_ACTIONABLE_CONFIDENCE) {
            return ExecutionUrgency.DEFERRED;
        }
        boolean buy = decision.action() == BotDecision.Action.BUY;
        double supportingFlow = buy ? snapshot.orderBookImbalance() : -snapshot.orderBookImbalance();
        boolean strongFlow = decision.confidence() >= 0.85 && supportingFlow > 0.15;
        boolean largeRemainingGap = progress != null
                && progress.remainingShares() > Math.max(1L,
                        (long) Math.ceil(progress.targetDeltaShares() * 0.75));
        return aggressiveOpportunity || strongFlow || largeRemainingGap
                ? ExecutionUrgency.URGENT : ExecutionUrgency.NORMAL;
    }

    /**
     * Reuses the existing spread/volatility/liquidity semantics as a concrete
     * execution style. The Goal-aware strategy applies the returned style to
     * the eventual OrderIntent, so this is not diagnostics-only metadata.
     */
    public ExecutionStyle classifyStyle(
            BotDecision decision,
            MarketSnapshot snapshot,
            ExecutionUrgency urgency,
            boolean aggressiveOpportunity) {
        if (decision == null || snapshot == null
                || decision.action() == BotDecision.Action.HOLD) {
            return ExecutionStyle.NORMAL;
        }
        double relativeVolatility = snapshot.price() > 0.0
                ? Math.max(0.0, snapshot.volatility() / snapshot.price()) : Double.POSITIVE_INFINITY;
        boolean wideMarket = snapshot.spreadRatio() > 0.008 || relativeVolatility > 0.02;
        if (wideMarket) return ExecutionStyle.PASSIVE;
        if (decision.orderType() == OrderType.MARKET
                || (urgency == ExecutionUrgency.URGENT
                        && hasEnoughLiquidity(decision, snapshot))) {
            return ExecutionStyle.AGGRESSIVE;
        }
        return ExecutionStyle.NORMAL;
    }

    public BotDecision build(BotRiskManager.RiskPlan risk, MarketSnapshot s,
            BotMarketFeatures features, StrategyArm arm) {
        if (risk.action() == BotDecision.Action.HOLD) return BotDecision.hold(risk.reason());
        boolean buy = risk.action() == BotDecision.Action.BUY;
        double supportingFlow = buy ? features.imbalance() : -features.imbalance();
        boolean narrowSpread = s.spreadRatio() > 0.0 && s.spreadRatio() < 0.004;
        boolean enoughLiquidity = oppositeVolume(s, buy) >= estimatedQuantity(risk, s, buy);
        boolean urgent = risk.defensive() || risk.aggressive()
                || (risk.confidence() > 0.82 && supportingFlow > 0.15);

        OrderType type;
        int offset;
        if (risk.defensive() && oppositeVolume(s, buy) > 0) {
            type = OrderType.MARKET;
            offset = 0;
        } else if (risk.aggressive() && enoughLiquidity) {
            type = OrderType.MARKET;
            offset = 0;
        } else if (urgent && narrowSpread && enoughLiquidity) {
            type = OrderType.MARKET;
            offset = 0;
        } else if (risk.confidence() > 0.92 && narrowSpread && oppositeVolume(s, buy) > 0) {
            type = OrderType.FOK;
            offset = buy ? 1 : -1;
        } else {
            type = OrderType.LIMIT;
            boolean patient = s.spreadRatio() > 0.008 || features.regime() == MarketRegime.HIGH_VOLATILITY;
            offset = patient ? (buy ? -1 : 1) : (supportingFlow > 0.30 ? (buy ? 1 : -1) : 0);
        }
        return new BotDecision(risk.action(), type, risk.quantityRatio(), offset, risk.confidence(),
                arm.displayName() + "/" + features.regime().displayName() + "；" + risk.reason(),
                risk.defensive()
                        ? BotDecision.RiskDisposition.RISK_OVERRIDE
                        : BotDecision.RiskDisposition.NORMAL);
    }

    private static int oppositeVolume(MarketSnapshot s, boolean buy) {
        return buy ? s.askVolume() : s.bidVolume();
    }

    private static int estimatedQuantity(BotRiskManager.RiskPlan risk, MarketSnapshot s, boolean buy) {
        if (s.price() <= 0.0) return Integer.MAX_VALUE;
        double quantity = buy
                ? s.availableFunds() * risk.quantityRatio() / s.price()
                : s.availableStocks() * risk.quantityRatio();
        return Math.max(1, (int) Math.min(Integer.MAX_VALUE, Math.floor(quantity)));
    }

    private static boolean hasEnoughLiquidity(BotDecision decision, MarketSnapshot snapshot) {
        boolean buy = decision.action() == BotDecision.Action.BUY;
        double quantity = buy
                ? snapshot.availableFunds() * decision.quantityRatio() / Math.max(0.01, snapshot.price())
                : Math.max(0, snapshot.availableStocks()) * decision.quantityRatio();
        int required = Math.max(1, (int) Math.min(Integer.MAX_VALUE, Math.floor(quantity)));
        return (buy ? snapshot.askVolume() : snapshot.bidVolume()) >= required;
    }

}
