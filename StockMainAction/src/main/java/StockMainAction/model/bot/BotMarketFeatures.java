package StockMainAction.model.bot;

public record BotMarketFeatures(
        MarketRegime regime,
        double shortMomentum,
        double mediumMomentum,
        double longMomentum,
        double volumeRatio,
        double imbalance,
        double imbalanceDelta,
        double relativeVolatility,
        double fastEmaGap,
        double slowEmaGap,
        double trueRangeRatio) {

    public BotMarketFeatures(MarketRegime regime, double shortMomentum, double mediumMomentum,
            double longMomentum, double volumeRatio, double imbalance, double imbalanceDelta,
            double relativeVolatility) {
        this(regime, shortMomentum, mediumMomentum, longMomentum, volumeRatio, imbalance,
                imbalanceDelta, relativeVolatility, 0.0, 0.0, relativeVolatility);
    }
}
