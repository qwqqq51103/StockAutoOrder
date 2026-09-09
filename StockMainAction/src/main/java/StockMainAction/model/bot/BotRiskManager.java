package StockMainAction.model.bot;

/** Converts an alpha score into a bounded position change. */
public final class BotRiskManager {
    public static final double MIN_TARGET_POSITION_RATIO = 0.02;
    public static final double MAX_TARGET_POSITION_RATIO = 0.06;
    public static final double SOFT_POSITION_LIMIT_RATIO = 0.10;
    public static final double HARD_POSITION_LIMIT_RATIO = 0.15;
    private static final double BASE_POSITION_RATIO = 0.04;
    private static final double MAX_SESSION_DRAWDOWN = 0.12;

    public RiskPlan plan(double score, MarketSnapshot s, BotMarketFeatures f,
            BotPersonality personality, double drawdown) {
        return plan(score, s, f, personality, drawdown, 0, RetailBotConfig.defaults());
    }

    public RiskPlan plan(double score, MarketSnapshot s, BotMarketFeatures f,
            BotPersonality personality, double drawdown, int ticksSinceInventoryChange) {
        return plan(score, s, f, personality, drawdown, ticksSinceInventoryChange,
                RetailBotConfig.defaults());
    }

    public RiskPlan plan(double score, MarketSnapshot s, BotMarketFeatures f,
            BotPersonality personality, double drawdown, int ticksSinceInventoryChange,
            RetailBotConfig config) {
        RetailBotConfig settings = config == null ? RetailBotConfig.defaults() : config;
        if (s.equity() <= 0.0 || s.price() <= 0.0 || s.openOrderCount() >= 3) return RiskPlan.hold();

        double stopDistance = clamp(0.018 + f.relativeVolatility() * 1.8, 0.018, 0.065);
        if (s.totalStocks() > 0 && s.unrealizedReturn() < -stopDistance) {
            return new RiskPlan(BotDecision.Action.SELL, 0.45, 0.95, true, false, "波動調整停損");
        }
        if (drawdown >= MAX_SESSION_DRAWDOWN) {
            return s.totalStocks() > 0
                    ? new RiskPlan(BotDecision.Action.SELL, 0.25, 0.90, true, false, "觸發場次回撤限制")
                    : RiskPlan.hold();
        }

        double position = s.positionRatio();
        if (position >= SOFT_POSITION_LIMIT_RATIO && s.totalStocks() > 0) {
            double reductionRatio = clamp((position - MAX_TARGET_POSITION_RATIO) / position, 0.10, 0.25);
            return new RiskPlan(BotDecision.Action.SELL, reductionRatio, 0.90,
                    false, false, "超過10%軟上限，僅允許減碼");
        }

        // Retail accounts start without inventory. Give each personality a different entry time so
        // they can build a small position without creating a synchronized opening-order shock.
        int bootstrapTick = 4 + personality.ordinal() * 3;
        if (s.totalStocks() == 0 && s.openOrderCount() == 0
                && s.tick() >= bootstrapTick) {
            double ratio = clamp(MIN_TARGET_POSITION_RATIO * personality.riskMultiplier(),
                    0.01, Math.min(settings.riskPerTrade(), MAX_TARGET_POSITION_RATIO));
            return new RiskPlan(BotDecision.Action.BUY, ratio, 0.62, false, false, "錯峰初始建倉");
        }

        // Old positions are reduced only when profit exists or the signal is no longer positive.
        // This avoids the old fixed sell-then-immediately-buy-back churn.
        if (s.totalStocks() > 0 && ticksSinceInventoryChange >= 48
                && (s.unrealizedReturn() >= 0.012 || score <= 0.0)) {
            return new RiskPlan(BotDecision.Action.SELL, 0.10, 0.65, true, false, "逾期持倉風險回收");
        }

        double confidence = clamp(Math.abs(score), 0.0, 1.0);
        double threshold = switch (f.regime()) {
            case RANGE -> 0.18;
            case TREND_UP, TREND_DOWN -> 0.22;
            case HIGH_VOLATILITY -> 0.34;
            case ILLIQUID -> 1.0;
        };
        if (confidence < threshold || f.regime() == MarketRegime.ILLIQUID) return RiskPlan.hold();

        double targetPosition = clamp(BASE_POSITION_RATIO + score * 0.02,
                MIN_TARGET_POSITION_RATIO, MAX_TARGET_POSITION_RATIO);
        double signedGap = targetPosition - position;
        if (Math.abs(signedGap) <= 0.00005) return RiskPlan.hold();
        BotDecision.Action action = signedGap > 0.0
                ? BotDecision.Action.BUY : BotDecision.Action.SELL;
        if (action == BotDecision.Action.BUY && settings.spreadLimitRatio() > 0.0
                && s.spreadRatio() > settings.spreadLimitRatio()) return RiskPlan.hold();

        double volatilityScale = clamp(1.0 - f.relativeVolatility() * 9.0, 0.35, 1.0);
        double exposureRatio = action == BotDecision.Action.BUY
                ? Math.abs(signedGap) / Math.max(0.05, 1.0 - position)
                : Math.abs(signedGap) / Math.max(MIN_TARGET_POSITION_RATIO, position);
        double rawRatio = exposureRatio * confidence * personality.riskMultiplier() * volatilityScale;
        double ratio = action == BotDecision.Action.BUY
                ? clamp(rawRatio, 0.002, settings.riskPerTrade())
                : clamp(rawRatio, 0.05, 0.25);
        return new RiskPlan(action, ratio, confidence, false, false, "目標持倉調整");
    }

    public record RiskPlan(BotDecision.Action action, double quantityRatio, double confidence,
            boolean defensive, boolean aggressive, String reason) {
        public RiskPlan(BotDecision.Action action, double quantityRatio, double confidence,
                boolean defensive, String reason) {
            this(action, quantityRatio, confidence, defensive, false, reason);
        }
        static RiskPlan hold() {
            return new RiskPlan(BotDecision.Action.HOLD, 0.0, 0.0, false, false, "觀望");
        }
    }

    private static double clamp(double value, double min, double max) {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : min;
    }
}
