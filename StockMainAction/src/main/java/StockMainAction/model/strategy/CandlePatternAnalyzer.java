package StockMainAction.model.strategy;

import java.util.List;

/** Pure, look-ahead-free candlestick morphology analysis over closed candles. */
public final class CandlePatternAnalyzer {
    private CandlePatternAnalyzer() { }

    public record Candle(double open, double high, double low, double close, double volume) {
        public Candle {
            if (!Double.isFinite(open) || !Double.isFinite(high) || !Double.isFinite(low)
                    || !Double.isFinite(close) || high < low) {
                throw new IllegalArgumentException("K 棒價格無效");
            }
        }
    }

    public enum Pattern {
        NONE("無明確型態", 0), DOJI("十字線", 0), HAMMER("錘子線", 1),
        INVERTED_HAMMER("倒錘子線", 1), HANGING_MAN("上吊線", -1),
        SHOOTING_STAR("流星線", -1), BULLISH_MARUBOZU("多方光頭光腳", 1),
        BEARISH_MARUBOZU("空方光頭光腳", -1), BULLISH_ENGULFING("多頭吞噬", 1),
        BEARISH_ENGULFING("空頭吞噬", -1), BULLISH_HARAMI("多頭孕線", 1),
        BEARISH_HARAMI("空頭孕線", -1), PIERCING("曙光初現", 1),
        DARK_CLOUD("烏雲罩頂", -1), MORNING_STAR("晨星", 1), EVENING_STAR("暮星", -1),
        THREE_WHITE_SOLDIERS("紅三兵", 1), THREE_BLACK_CROWS("黑三鴉", -1);

        private final String label;
        private final int direction;
        Pattern(String label, int direction) { this.label = label; this.direction = direction; }
        public String label() { return label; }
        public int direction() { return direction; }
    }

    public record Signal(Pattern pattern, double score, double confidence) {
        public static Signal none() { return new Signal(Pattern.NONE, 0.0, 0.0); }
        public String label() { return pattern.label(); }
        public boolean actionable(double minimumConfidence) {
            return pattern.direction() != 0 && confidence >= minimumConfidence;
        }
    }

    public static Signal analyze(List<Candle> closedCandles) {
        if (closedCandles == null || closedCandles.isEmpty()) return Signal.none();
        int n = closedCandles.size();
        Candle c = closedCandles.get(n - 1);
        double range = range(c), body = body(c);
        if (range <= 0) return Signal.none();

        if (n >= 3) {
            Candle a = closedCandles.get(n - 3), b = closedCandles.get(n - 2);
            if (threeBull(a, b, c)) return signal(Pattern.THREE_WHITE_SOLDIERS, .92);
            if (threeBear(a, b, c)) return signal(Pattern.THREE_BLACK_CROWS, .92);
            if (bear(a) && small(b) && bull(c) && c.close() > midpoint(a)) return signal(Pattern.MORNING_STAR, .88);
            if (bull(a) && small(b) && bear(c) && c.close() < midpoint(a)) return signal(Pattern.EVENING_STAR, .88);
        }
        if (n >= 2) {
            Candle p = closedCandles.get(n - 2);
            if (bear(p) && bull(c) && c.open() <= p.close() && c.close() >= p.open()) return signal(Pattern.BULLISH_ENGULFING, .86);
            if (bull(p) && bear(c) && c.open() >= p.close() && c.close() <= p.open()) return signal(Pattern.BEARISH_ENGULFING, .86);
            if (bear(p) && bull(c) && insideBody(c, p)) return signal(Pattern.BULLISH_HARAMI, .70);
            if (bull(p) && bear(c) && insideBody(c, p)) return signal(Pattern.BEARISH_HARAMI, .70);
            if (bear(p) && bull(c) && c.close() > midpoint(p) && c.close() < p.open()) return signal(Pattern.PIERCING, .78);
            if (bull(p) && bear(c) && c.close() < midpoint(p) && c.close() > p.open()) return signal(Pattern.DARK_CLOUD, .78);
        }

        double upper = c.high() - Math.max(c.open(), c.close());
        double lower = Math.min(c.open(), c.close()) - c.low();
        boolean priorUp = priorTrend(closedCandles) > 0;
        boolean priorDown = priorTrend(closedCandles) < 0;
        if (body / range <= .08) return new Signal(Pattern.DOJI, 0, .55);
        if (body / range >= .88 && upper / range <= .07 && lower / range <= .07)
            return signal(bull(c) ? Pattern.BULLISH_MARUBOZU : Pattern.BEARISH_MARUBOZU, .76);
        if (lower >= body * 2.0 && upper <= body * .7)
            return signal(priorUp ? Pattern.HANGING_MAN : Pattern.HAMMER, priorUp ? .72 : priorDown ? .80 : .66);
        if (upper >= body * 2.0 && lower <= body * .7)
            return signal(priorUp ? Pattern.SHOOTING_STAR : Pattern.INVERTED_HAMMER, priorUp ? .80 : priorDown ? .72 : .66);
        return Signal.none();
    }

    private static Signal signal(Pattern pattern, double confidence) {
        return new Signal(pattern, pattern.direction() * confidence, confidence);
    }
    private static boolean bull(Candle c) { return c.close() > c.open(); }
    private static boolean bear(Candle c) { return c.close() < c.open(); }
    private static double body(Candle c) { return Math.abs(c.close() - c.open()); }
    private static double range(Candle c) { return Math.max(0, c.high() - c.low()); }
    private static double midpoint(Candle c) { return (c.open() + c.close()) / 2.0; }
    private static boolean small(Candle c) { return range(c) > 0 && body(c) / range(c) <= .32; }
    private static boolean insideBody(Candle inner, Candle outer) {
        return Math.max(inner.open(), inner.close()) < Math.max(outer.open(), outer.close())
                && Math.min(inner.open(), inner.close()) > Math.min(outer.open(), outer.close());
    }
    private static boolean threeBull(Candle a, Candle b, Candle c) {
        return bull(a) && bull(b) && bull(c) && b.close() > a.close() && c.close() > b.close()
                && body(a) / Math.max(range(a), 1e-9) > .45 && body(b) / Math.max(range(b), 1e-9) > .45;
    }
    private static boolean threeBear(Candle a, Candle b, Candle c) {
        return bear(a) && bear(b) && bear(c) && b.close() < a.close() && c.close() < b.close()
                && body(a) / Math.max(range(a), 1e-9) > .45 && body(b) / Math.max(range(b), 1e-9) > .45;
    }
    private static int priorTrend(List<Candle> candles) {
        int end = candles.size() - 1, start = Math.max(0, end - 4);
        if (end - start < 2) return 0;
        double first = candles.get(start).close(), last = candles.get(end - 1).close();
        double move = first == 0 ? 0 : (last - first) / Math.abs(first);
        return move > .003 ? 1 : move < -.003 ? -1 : 0;
    }
}
