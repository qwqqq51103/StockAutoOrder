package StockMainAction.model.bot;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Builds public, backward-looking features and scores independent strategy arms. */
public final class BotSignalEngine {
    private static final int HISTORY_LIMIT = 32;
    private final Deque<Double> prices = new ArrayDeque<>();
    private double previousImbalance;
    private double previousClose = Double.NaN;
    private double fastEma = Double.NaN;
    private double slowEma = Double.NaN;
    private double averageTrueRange;

    public BotMarketFeatures update(MarketSnapshot snapshot) {
        prices.addLast(snapshot.price());
        while (prices.size() > HISTORY_LIMIT) prices.removeFirst();

        double imbalance = snapshot.orderBookImbalance();
        double imbalanceDelta = clamp(imbalance - previousImbalance, -1.0, 1.0);
        previousImbalance = imbalance;
        double statisticalVolatility = snapshot.price() > 0.0
                ? clamp(Math.abs(snapshot.volatility()) / snapshot.price(), 0.0, 0.20) : 0.0;
        fastEma = ema(fastEma, snapshot.price(), 5);
        slowEma = ema(slowEma, snapshot.price(), 18);
        double fastEmaGap = snapshot.price() > 0.0 ? (fastEma - snapshot.price()) / snapshot.price() : 0.0;
        double slowEmaGap = snapshot.price() > 0.0 ? (slowEma - snapshot.price()) / snapshot.price() : 0.0;
        double high = snapshot.bestAsk() > 0.0 ? Math.max(snapshot.price(), snapshot.bestAsk()) : snapshot.price();
        double low = snapshot.bestBid() > 0.0 ? Math.min(snapshot.price(), snapshot.bestBid()) : snapshot.price();
        double trueRange = high - low;
        if (Double.isFinite(previousClose)) {
            trueRange = Math.max(trueRange, Math.max(Math.abs(high - previousClose), Math.abs(low - previousClose)));
        }
        averageTrueRange = averageTrueRange == 0.0 ? trueRange : (averageTrueRange * 13.0 + trueRange) / 14.0;
        previousClose = snapshot.price();
        double trueRangeRatio = snapshot.price() > 0.0 ? clamp(averageTrueRange / snapshot.price(), 0.0, 0.20) : 0.0;
        double relativeVolatility = Math.max(statisticalVolatility, trueRangeRatio);
        double volumeRatio = snapshot.averageVolume() > 0.0
                ? clamp(snapshot.lastTradeVolume() / snapshot.averageVolume(), 0.0, 4.0) : 1.0;
        double shortMomentum = momentum(3);
        double mediumMomentum = momentum(8);
        double longMomentum = momentum(20);

        MarketRegime regime;
        if (snapshot.spreadRatio() > 0.02 || snapshot.bidVolume() + snapshot.askVolume() < 20) {
            regime = MarketRegime.ILLIQUID;
        } else if (relativeVolatility > 0.035) {
            regime = MarketRegime.HIGH_VOLATILITY;
        } else if (mediumMomentum > 0.008 || snapshot.trend() > 0.25) {
            regime = MarketRegime.TREND_UP;
        } else if (mediumMomentum < -0.008 || snapshot.trend() < -0.25) {
            regime = MarketRegime.TREND_DOWN;
        } else {
            regime = MarketRegime.RANGE;
        }
        return new BotMarketFeatures(regime, shortMomentum, mediumMomentum, longMomentum,
                volumeRatio, imbalance, imbalanceDelta, relativeVolatility,
                fastEmaGap, slowEmaGap, trueRangeRatio);
    }

    public Map<StrategyArm, Double> score(MarketSnapshot s, BotMarketFeatures f) {
        EnumMap<StrategyArm, Double> scores = new EnumMap<>(StrategyArm.class);
        double emaTrend = clamp((-f.fastEmaGap() * 18.0) + (-f.slowEmaGap() * 8.0), -1.0, 1.0);
        double pattern = clamp(s.candlePatternScore(), -1.0, 1.0);
        double trend = clamp(4.0 * f.shortMomentum() + 2.5 * f.mediumMomentum()
                + 0.35 * s.trend() + 0.20 * emaTrend + finite(s.macdHistogram()) * 0.08
                + pattern * .18, -1.0, 1.0);
        double rsi = Double.isFinite(s.rsi()) ? clamp((50.0 - s.rsi()) / 30.0, -1.0, 1.0) : 0.0;
        double sma = validPositive(s.sma()) ? clamp((s.sma() - s.price()) / s.sma() * 15.0, -1.0, 1.0) : 0.0;
        double vwap = validPositive(s.vwap()) ? clamp((s.vwap() - s.price()) / s.vwap() * 12.0, -1.0, 1.0) : 0.0;
        double meanReversion = clamp(0.45 * rsi + 0.35 * sma + 0.20 * vwap, -1.0, 1.0);
        double breakoutDirection = Math.signum(f.shortMomentum() + f.mediumMomentum());
        double breakout = clamp((Math.abs(f.shortMomentum()) * 8.0
                + Math.max(0.0, f.volumeRatio() - 1.0) * 0.22
                + f.trueRangeRatio() * 5.0) * breakoutDirection + pattern * .28, -1.0, 1.0);
        double liquidity = clamp(0.60 * f.imbalance() + 0.30 * f.imbalanceDelta()
                + 0.10 * Math.signum(f.shortMomentum()) + pattern * .12, -1.0, 1.0);
        scores.put(StrategyArm.TREND, trend);
        scores.put(StrategyArm.MEAN_REVERSION, meanReversion);
        scores.put(StrategyArm.BREAKOUT, breakout);
        scores.put(StrategyArm.LIQUIDITY, liquidity);
        return scores;
    }

    /** Captures only the bounded backward-looking signal memory. */
    public State captureContinuationState() {
        return new State(List.copyOf(prices), previousImbalance, previousClose,
                fastEma, slowEma, averageTrueRange);
    }

    /** Restore-only state injection; it consumes no market data. */
    public void restoreContinuationState(State state) {
        if (state == null) throw new IllegalArgumentException("signal state is required");
        prices.clear();
        prices.addAll(state.prices());
        previousImbalance = state.previousImbalance();
        previousClose = state.previousClose();
        fastEma = state.fastEma();
        slowEma = state.slowEma();
        averageTrueRange = state.averageTrueRange();
    }

    private double momentum(int lookback) {
        if (prices.size() <= lookback) return 0.0;
        Double[] values = prices.toArray(Double[]::new);
        double previous = values[values.length - 1 - lookback];
        double current = values[values.length - 1];
        return previous > 0.0 ? (current - previous) / previous : 0.0;
    }

    private static double ema(double previous, double value, int period) {
        if (!Double.isFinite(previous)) return value;
        double alpha = 2.0 / (period + 1.0);
        return previous + alpha * (value - previous);
    }

    private static boolean validPositive(double value) { return Double.isFinite(value) && value > 0.0; }
    private static double finite(double value) { return Double.isFinite(value) ? value : 0.0; }
    private static double clamp(double value, double min, double max) {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : 0.0;
    }

    public record State(
            List<Double> prices,
            double previousImbalance,
            double previousClose,
            double fastEma,
            double slowEma,
            double averageTrueRange) {
        public State {
            prices = List.copyOf(prices);
            if (prices.size() > HISTORY_LIMIT || prices.stream().anyMatch(value ->
                    value == null || !Double.isFinite(value) || value <= 0.0)
                    || !Double.isFinite(previousImbalance)
                    || !validNaN(previousClose) || !validNaN(fastEma)
                    || !validNaN(slowEma) || !Double.isFinite(averageTrueRange)
                    || averageTrueRange < 0.0) {
                throw new IllegalArgumentException("invalid bot signal continuation state");
            }
        }

        private static boolean validNaN(double value) {
            return Double.isNaN(value) || Double.isFinite(value);
        }
    }
}
