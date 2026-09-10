package StockMainAction.model.bot;

public record MarketSnapshot(
        int tick,
        double price,
        double sma,
        double rsi,
        double volatility,
        double trend,
        double bestBid,
        double bestAsk,
        int bidVolume,
        int askVolume,
        double availableFunds,
        int availableStocks,
        double totalFunds,
        int totalStocks,
        double averageCost,
        int openOrderCount,
        double macdHistogram,
        double stochasticK,
        double vwap,
        double averageVolume,
        int lastTradeVolume,
        double candlePatternScore,
        String candlePatternLabel) {

    public MarketSnapshot(int tick, double price, double sma, double rsi, double volatility,
            double trend, double bestBid, double bestAsk, int bidVolume, int askVolume,
            double availableFunds, int availableStocks, double totalFunds, int totalStocks,
            double averageCost, int openOrderCount, double macdHistogram, double stochasticK,
            double vwap, double averageVolume, int lastTradeVolume) {
        this(tick, price, sma, rsi, volatility, trend, bestBid, bestAsk, bidVolume, askVolume,
                availableFunds, availableStocks, totalFunds, totalStocks, averageCost, openOrderCount,
                macdHistogram, stochasticK, vwap, averageVolume, lastTradeVolume, 0.0, "無明確型態");
    }

    public MarketSnapshot(int tick, double price, double sma, double rsi, double volatility,
            double trend, double bestBid, double bestAsk, int bidVolume, int askVolume,
            double availableFunds, int availableStocks) {
        this(tick, price, sma, rsi, volatility, trend, bestBid, bestAsk, bidVolume, askVolume,
                availableFunds, availableStocks, availableFunds, availableStocks, 0.0, 0,
                Double.NaN, Double.NaN, Double.NaN, 0.0, 0, 0.0, "無明確型態");
    }

    public double spreadRatio() {
        return price > 0.0 && bestAsk > 0.0 && bestBid > 0.0
                ? Math.max(0.0, (bestAsk - bestBid) / price) : 0.0;
    }

    public double orderBookImbalance() {
        long total = (long) bidVolume + askVolume;
        return total == 0 ? 0.0 : (double) (bidVolume - askVolume) / total;
    }

    public double equity() {
        return Math.max(0.0, totalFunds) + Math.max(0, totalStocks) * Math.max(0.0, price);
    }

    public double positionRatio() {
        double equity = equity();
        return equity <= 0.0 ? 0.0 : Math.max(0, totalStocks) * Math.max(0.0, price) / equity;
    }

    public double unrealizedReturn() {
        return averageCost > 0.0 && totalStocks > 0 ? (price - averageCost) / averageCost : 0.0;
    }
}
