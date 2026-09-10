package StockMainAction.model.bot;

/** Runtime settings shared by every second-generation retail strategy. */
public record RetailBotConfig(
        LogicMode logicMode,
        double riskPerTrade,
        double spreadLimitRatio,
        double rsiBuy,
        double rsiSell,
        double trendEntry,
        double macdHistogramEntry,
        int minTradeWaitTicks,
        int lossCooldownPerLoss, RetailActivityConfig activity) {

    public RetailBotConfig(LogicMode mode, double risk, double spread, double buyRsi,
            double sellRsi, double trend, double macd, int wait, int loss) {
        this(mode, risk, spread, buyRsi, sellRsi, trend, macd, wait, loss,
                RetailActivityConfig.defaults());
    }

    public enum LogicMode { MIXED, TREND_FOLLOW, MEAN_REVERT, CONSERVATIVE }

    public RetailBotConfig {
        activity = activity == null ? RetailActivityConfig.defaults() : activity;
        logicMode = logicMode == null ? LogicMode.MIXED : logicMode;
        riskPerTrade = clamp(riskPerTrade, 0.001, 0.15, 0.03);
        spreadLimitRatio = clamp(spreadLimitRatio, 0.0, 0.05, 0.008);
        rsiBuy = clamp(rsiBuy, 0.0, 100.0, 30.0);
        rsiSell = clamp(rsiSell, 0.0, 100.0, 70.0);
        trendEntry = clamp(trendEntry, 0.0, 1.0, 0.20);
        macdHistogramEntry = clamp(macdHistogramEntry, 0.0, 1.0, 0.02);
        minTradeWaitTicks = Math.max(0, Math.min(200, minTradeWaitTicks));
        lossCooldownPerLoss = Math.max(0, Math.min(500, lossCooldownPerLoss));
    }

    public static RetailBotConfig defaults() {
        return new RetailBotConfig(LogicMode.MIXED, 0.03, 0.008,
                30.0, 70.0, 0.20, 0.02, 3, 20);
    }

    private static double clamp(double value, double min, double max, double fallback) {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : fallback;
    }
}
