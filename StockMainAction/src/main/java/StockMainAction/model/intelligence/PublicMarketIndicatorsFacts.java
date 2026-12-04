package StockMainAction.model.intelligence;

/** Detached scalar technical indicators for the public formal-market query. */
public record PublicMarketIndicatorsFacts(
        double sma,
        double weightedAveragePrice,
        double volatility,
        double rsi,
        double recentPriceTrend) { }
