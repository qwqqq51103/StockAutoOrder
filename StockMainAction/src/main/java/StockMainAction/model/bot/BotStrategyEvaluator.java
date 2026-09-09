package StockMainAction.model.bot;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Lightweight deterministic tournament harness for comparing strategies without touching live accounts. */
public final class BotStrategyEvaluator {
    private static final double STARTING_CASH = 5_000_000.0;
    private static final int STARTING_STOCKS = 0;
    private static final double COST_RATE = 0.0005;

    public EvaluationResult evaluate(BotStrategy strategy, List<MarketSnapshot> market) {
        if (strategy == null || market == null || market.isEmpty()) throw new IllegalArgumentException("strategy and market are required");
        double cash = STARTING_CASH;
        int stocks = STARTING_STOCKS;
        double initialEquity = cash + stocks * market.get(0).price();
        double peak = initialEquity;
        double maxDrawdown = 0.0;
        int trades = 0;
        int buyTrades = 0;
        int sellTrades = 0;
        List<Double> returns = new ArrayList<>();
        double previousEquity = initialEquity;

        for (MarketSnapshot source : market) {
            MarketSnapshot snapshot = withAccount(source, cash, stocks);
            BotDecision decision = strategy.decide(snapshot);
            double executionPrice = executionPrice(decision, snapshot);
            if (executionPrice > 0.0 && decision.action() != BotDecision.Action.HOLD) {
                if (decision.action() == BotDecision.Action.BUY) {
                    int quantity = (int) Math.floor(cash * decision.quantityRatio() / executionPrice);
                    double cost = quantity * executionPrice * (1.0 + COST_RATE);
                    if (quantity > 0 && cost <= cash && hasLiquidity(decision, snapshot, quantity, true)) {
                        cash -= cost; stocks += quantity; trades++; buyTrades++;
                    }
                } else {
                    int quantity = (int) Math.floor(stocks * decision.quantityRatio());
                    if (quantity > 0 && hasLiquidity(decision, snapshot, quantity, false)) {
                        cash += quantity * executionPrice * (1.0 - COST_RATE); stocks -= quantity;
                        trades++; sellTrades++;
                    }
                }
            }
            double equity = cash + stocks * snapshot.price();
            peak = Math.max(peak, equity);
            maxDrawdown = Math.max(maxDrawdown, peak > 0.0 ? (peak - equity) / peak : 0.0);
            returns.add(previousEquity > 0.0 ? (equity - previousEquity) / previousEquity : 0.0);
            previousEquity = equity;
        }
        double finalEquity = cash + stocks * market.get(market.size() - 1).price();
        double totalReturn = initialEquity > 0.0 ? (finalEquity - initialEquity) / initialEquity : 0.0;
        return new EvaluationResult(totalReturn, maxDrawdown, sharpe(returns), trades,
                buyTrades, sellTrades, finalEquity <= initialEquity * 0.20);
    }

    public List<MarketSnapshot> generateScenario(long seed, int ticks) {
        if (ticks <= 0) throw new IllegalArgumentException("ticks must be positive");
        Random random = new Random(seed);
        List<MarketSnapshot> snapshots = new ArrayList<>(ticks);
        double price = 100.0;
        double sma = price;
        for (int tick = 0; tick < ticks; tick++) {
            double regimeDrift = tick < ticks / 3 ? 0.0012 : tick < ticks * 2 / 3 ? -0.0008 : 0.0;
            price = Math.max(1.0, price * (1.0 + regimeDrift + random.nextGaussian() * 0.006));
            sma = sma * 0.92 + price * 0.08;
            double trend = Math.max(-1.0, Math.min(1.0, (price - sma) / sma * 15.0));
            int bidVolume = 500 + random.nextInt(2_000);
            int askVolume = 500 + random.nextInt(2_000);
            int volume = 100 + random.nextInt(1_900);
            snapshots.add(new MarketSnapshot(tick, price, sma, 50.0 - trend * 25.0,
                    price * 0.015, trend, price * 0.999, price * 1.001, bidVolume, askVolume,
                    STARTING_CASH, STARTING_STOCKS, STARTING_CASH, STARTING_STOCKS,
                    100.0, 0, trend * 0.1, 50.0 + trend * 30.0, sma, 1_000.0, volume));
        }
        return List.copyOf(snapshots);
    }

    private static MarketSnapshot withAccount(MarketSnapshot s, double cash, int stocks) {
        return new MarketSnapshot(s.tick(), s.price(), s.sma(), s.rsi(), s.volatility(), s.trend(),
                s.bestBid(), s.bestAsk(), s.bidVolume(), s.askVolume(), cash, stocks, cash, stocks,
                s.averageCost(), 0, s.macdHistogram(), s.stochasticK(), s.vwap(),
                s.averageVolume(), s.lastTradeVolume());
    }

    private static double executionPrice(BotDecision d, MarketSnapshot s) {
        if (d.action() == BotDecision.Action.BUY) return s.bestAsk() > 0.0 ? s.bestAsk() : s.price();
        if (d.action() == BotDecision.Action.SELL) return s.bestBid() > 0.0 ? s.bestBid() : s.price();
        return 0.0;
    }

    private static boolean hasLiquidity(BotDecision d, MarketSnapshot s, int quantity, boolean buy) {
        if (d.orderType() != StockMainAction.model.core.OrderType.FOK) return true;
        return (buy ? s.askVolume() : s.bidVolume()) >= quantity;
    }

    private static double sharpe(List<Double> values) {
        if (values.size() < 2) return 0.0;
        double mean = values.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        double variance = values.stream().mapToDouble(v -> (v - mean) * (v - mean)).sum() / (values.size() - 1);
        return variance <= 0.0 ? 0.0 : mean / Math.sqrt(variance) * Math.sqrt(values.size());
    }

    public record EvaluationResult(double totalReturn, double maxDrawdown, double sharpe,
            int trades, int buyTrades, int sellTrades, boolean ruined) { }
}
