package StockMainAction.model.bot;

import StockMainAction.model.core.OrderType;

/** Selects urgency and queue placement without bypassing the normal order pipeline. */
public final class SmartOrderPlanner {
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
                arm.displayName() + "/" + features.regime().displayName() + "；" + risk.reason());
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
}
