package StockMainAction.model.belief;

/** Public market projection; it contains no actor/account/order object. */
public record PublicMarketObservation(
        long tick,
        double price,
        double sma,
        double rsi,
        double volatility,
        double trend,
        double macdHistogram,
        double stochasticK,
        double vwap,
        double averageVolume,
        int lastTradeVolume,
        double candlePatternScore,
        String candlePatternLabel) {
    public PublicMarketObservation {
        if (tick < 0 || !Double.isFinite(price) || price < 0.0) {
            throw new IllegalArgumentException("invalid public market observation");
        }
        candlePatternLabel = candlePatternLabel == null ? "" : candlePatternLabel.strip();
    }
}
