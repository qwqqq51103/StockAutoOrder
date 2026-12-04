package StockMainAction.application.formal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.StockMarketModel;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.Test;

/** Regression evidence for the detached candle bucket projection. */
public class FormalTradingCandleProjectionTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void boundedHistoryKeepsAbsoluteContiguousBucketsAndValidOhlc() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FormalTradingQueryFacade facade = new FormalTradingQueryFacade(runtime);
            int previousLastBucket = -1;

            for (int iteration = 0; iteration < 260; iteration++) {
                runtime.runSimulationTick();
                FormalTradingViewSnapshot snapshot = facade.snapshot();
                List<FormalTradingViewSnapshot.CandleView> candles = snapshot.candles();

                assertFalse("a post-tick snapshot must expose the live candle", candles.isEmpty());
                int expectedCurrentBucket = (snapshot.tick() - 1) / 10;
                FormalTradingViewSnapshot.CandleView current = candles.get(candles.size() - 1);
                assertEquals(expectedCurrentBucket, current.bucket());
                assertTrue(current.bucket() >= previousLastBucket);
                previousLastBucket = current.bucket();

                int expectedFirstBucket = expectedCurrentBucket - candles.size() + 1;
                assertEquals(expectedFirstBucket, candles.get(0).bucket());
                for (int index = 0; index < candles.size(); index++) {
                    FormalTradingViewSnapshot.CandleView candle = candles.get(index);
                    assertEquals(expectedFirstBucket + index, candle.bucket());
                    assertTrue(candle.high() >= candle.open());
                    assertTrue(candle.high() >= candle.low());
                    assertTrue(candle.high() >= candle.close());
                    assertTrue(candle.low() <= candle.open());
                    assertTrue(candle.low() <= candle.close());
                    assertTrue(candle.volume() >= 0);
                }
            }
        }
    }
}
