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

    /** Pure bounded continuation capture; it never analyzes or advances a candle. */
    public synchronized State captureState() {
        return new State(ticksPerCandle, bucket, open, high, low, close, volume,
                signal, List.copyOf(closed));
    }

    /** Restore-only seam; no candle is closed and no pattern analysis runs. */
    public synchronized void restoreState(State state) {
        validateStateForRestore(state);
        closed.clear();
        closed.addAll(state.closedCandles());
        bucket = state.bucket();
        open = state.open();
        high = state.high();
        low = state.low();
        close = state.close();
        volume = state.volume();
        signal = state.signal();
    }

    /** Checks a detached tracker state against this target without changing its history. */
    public synchronized void validateStateForRestore(State state) {
        if (state == null || state.ticksPerCandle() != ticksPerCandle) {
            throw new IllegalArgumentException("candle tracker configuration does not match");
        }
        if (state.bucket() < -1 || state.volume() < 0
                || !Double.isFinite(state.open()) || !Double.isFinite(state.high())
                || !Double.isFinite(state.low()) || !Double.isFinite(state.close())) {
            throw new IllegalArgumentException("invalid candle tracker state");
        }
        if (state.closedCandles().size() > 20
                || state.bucket() >= 0 && (state.low() <= 0 || state.high() < state.low()
                        || state.open() < state.low() || state.open() > state.high()
                        || state.close() < state.low() || state.close() > state.high())) {
            throw new IllegalArgumentException("candle tracker history exceeds its bounds");
        }
        for (CandlePatternAnalyzer.Candle candle : state.closedCandles()) {
            if (candle == null || !Double.isFinite(candle.open())
                    || !Double.isFinite(candle.high()) || !Double.isFinite(candle.low())
                    || !Double.isFinite(candle.close()) || !Double.isFinite(candle.volume())
                    || candle.low() <= 0 || candle.high() < candle.low()
                    || candle.open() < candle.low() || candle.open() > candle.high()
                    || candle.close() < candle.low() || candle.close() > candle.high()
                    || candle.volume() < 0) {
                throw new IllegalArgumentException("invalid closed candle state");
            }
        }
        CandlePatternAnalyzer.Signal restoredSignal = state.signal();
        if (restoredSignal == null || restoredSignal.pattern() == null
                || !Double.isFinite(restoredSignal.score())
                || Math.abs(restoredSignal.score()) > 1
                || !Double.isFinite(restoredSignal.confidence())
                || restoredSignal.confidence() < 0 || restoredSignal.confidence() > 1) {
            throw new IllegalArgumentException("invalid candle signal state");
        }
        int direction = restoredSignal.pattern().direction();
        if (direction == 0 ? restoredSignal.score() != 0.0
                : Math.signum(restoredSignal.score()) != direction
                        || Double.compare(Math.abs(restoredSignal.score()),
                                restoredSignal.confidence()) != 0) {
            throw new IllegalArgumentException("candle signal conflicts with its pattern");
        }
    }

    /** Immutable K-line tracker state, including the current open candle. */
    public record State(
            int ticksPerCandle,
            int bucket,
            double open,
            double high,
            double low,
            double close,
            long volume,
            CandlePatternAnalyzer.Signal signal,
            List<CandlePatternAnalyzer.Candle> closedCandles) {
        public State {
            signal = signal == null ? CandlePatternAnalyzer.Signal.none() : signal;
            closedCandles = closedCandles == null ? List.of() : List.copyOf(closedCandles);
        }
    }
}
