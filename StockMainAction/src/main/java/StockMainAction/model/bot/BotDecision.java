package StockMainAction.model.bot;

import StockMainAction.model.core.OrderType;

public record BotDecision(
        Action action,
        OrderType orderType,
        double quantityRatio,
        int priceOffsetTicks,
        double confidence,
        String reason) {

    public enum Action { BUY, SELL, HOLD }

    public BotDecision {
        action = action == null ? Action.HOLD : action;
        orderType = orderType == null ? OrderType.LIMIT : orderType;
        quantityRatio = finiteClamp(quantityRatio, 0.0, 0.25);
        priceOffsetTicks = Math.max(-5, Math.min(5, priceOffsetTicks));
        confidence = finiteClamp(confidence, 0.0, 1.0);
        reason = reason == null ? "" : reason.strip();
        if (reason.length() > 240) reason = reason.substring(0, 240);
        if (action == Action.HOLD) quantityRatio = 0.0;
    }

    public static BotDecision hold(String reason) {
        return new BotDecision(Action.HOLD, OrderType.LIMIT, 0.0, 0, 0.0, reason);
    }

    private static double finiteClamp(double value, double min, double max) {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : min;
    }
}
