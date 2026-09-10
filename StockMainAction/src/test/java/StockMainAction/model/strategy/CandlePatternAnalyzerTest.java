package StockMainAction.model.strategy;

import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class CandlePatternAnalyzerTest {
    private static CandlePatternAnalyzer.Candle c(double o, double h, double l, double close) {
        return new CandlePatternAnalyzer.Candle(o, h, l, close, 100);
    }

    @Test public void detectsBullishAndBearishEngulfing() {
        var bull = CandlePatternAnalyzer.analyze(List.of(c(10, 10.2, 8.8, 9), c(8.9, 10.4, 8.8, 10.3)));
        assertEquals(CandlePatternAnalyzer.Pattern.BULLISH_ENGULFING, bull.pattern());
        assertTrue(bull.score() > 0);
        var bear = CandlePatternAnalyzer.analyze(List.of(c(9, 10.2, 8.9, 10), c(10.1, 10.2, 8.7, 8.8)));
        assertEquals(CandlePatternAnalyzer.Pattern.BEARISH_ENGULFING, bear.pattern());
        assertTrue(bear.score() < 0);
    }

    @Test public void trackerDoesNotAnalyzeLiveCandle() {
        CandlePatternTracker tracker = new CandlePatternTracker(2);
        tracker.update(0, 10, 1); tracker.update(1, 9, 1);
        assertEquals(CandlePatternAnalyzer.Pattern.NONE, tracker.signal().pattern());
        tracker.update(2, 8.8, 1);
        assertEquals(1, tracker.closedCandles().size());
    }
}
