package StockMainAction.model.strategy;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Aggregates prices into closed strategy candles; the live candle is never analyzed. */
public final class CandlePatternTracker {
    private final int ticksPerCandle;
    private final ArrayDeque<CandlePatternAnalyzer.Candle> closed = new ArrayDeque<>();
    private int bucket = -1;
    private double open, high, low, close;
    private long volume;
    private CandlePatternAnalyzer.Signal signal = CandlePatternAnalyzer.Signal.none();

    public CandlePatternTracker(int ticksPerCandle) {
        if (ticksPerCandle < 1) throw new IllegalArgumentException("ticksPerCandle must be positive");
        this.ticksPerCandle = ticksPerCandle;
    }

    public synchronized void update(int tick, double price, int tradeVolume) {
        if (!Double.isFinite(price) || price <= 0) return;
        int nextBucket = Math.max(0, tick / ticksPerCandle);
        if (bucket < 0) start(nextBucket, price, tradeVolume);
        else if (nextBucket != bucket) {
            closed.addLast(new CandlePatternAnalyzer.Candle(open, high, low, close, volume));
            while (closed.size() > 20) closed.removeFirst();
            signal = CandlePatternAnalyzer.analyze(new ArrayList<>(closed));
            start(nextBucket, price, tradeVolume);
        } else {
            high = Math.max(high, price); low = Math.min(low, price); close = price;
            volume += Math.max(0, tradeVolume);
        }
    }

    private void start(int nextBucket, double price, int tradeVolume) {
        bucket = nextBucket; open = high = low = close = price; volume = Math.max(0, tradeVolume);
    }
    public synchronized CandlePatternAnalyzer.Signal signal() { return signal; }
    public synchronized List<CandlePatternAnalyzer.Candle> closedCandles() { return List.copyOf(closed); }
}
