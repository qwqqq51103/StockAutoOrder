package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.application.formal.FormalTradingQueryFacade;
import StockMainAction.application.formal.FormalTradingViewSnapshot;
import StockMainAction.application.intelligence.PublicMarketFactProvider;
import StockMainAction.model.game.GameMode;
import StockMainAction.model.intelligence.PublicMarketFactFrame;
import StockMainAction.model.strategy.CandlePatternAnalyzer;
import StockMainAction.model.strategy.CandlePatternTracker;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.lang.reflect.Field;
import java.lang.reflect.RecordComponent;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** Focused acceptance for the Career candle public-facts boundary. */
public class StockMarketModelCareerCandleContinuationAcceptanceTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-13T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void careerUsesDetachedPublicFactsAndRejectsRawContinuationBeforeTrackerRead()
            throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(8_340L, CLOCK)) {
            assertTrue(model.openCareerMarket());
            for (int tick = 0; tick < 11; tick++) {
                model.runSimulationTick();
            }

            CandlePatternTracker tracker = candleTracker(model);
            CandlePatternTracker.State originalState = tracker.captureState();
            List<PublicMarketFactFrame.CandleFacts> expected = publicFacts(originalState);
            assertFalse("live Career ticks should produce a current candle", expected.isEmpty());

            List<PublicMarketFactFrame.CandleFacts> publicFacts =
                    model.capturePublicMarketCandleFacts();
            assertEquals(expected, publicFacts);
            assertEquals(expected, new PublicMarketFactProvider().capture(model).candles());
            assertEquals(List.of("bucket", "open", "high", "low", "close", "volume", "closed"),
                    Arrays.stream(PublicMarketFactFrame.CandleFacts.class.getRecordComponents())
                            .map(RecordComponent::getName).toList());

            try {
                publicFacts.clear();
                fail("public candle facts must be immutable");
            } catch (UnsupportedOperationException expectedImmutable) {
                // The projection is detached and immutable.
            }

            tracker.update(11, originalState.close() + 1.0, 0);
            assertEquals("a later tracker mutation cannot change the captured projection",
                    expected, publicFacts);
            tracker.restoreState(originalState);

            Field trackerField = StockMarketModel.class.getDeclaredField("candlePatternTracker");
            trackerField.setAccessible(true);
            trackerField.set(model, null);
            try {
                try {
                    model.captureCandlePatternState();
                    fail("Career must reject raw candle continuation");
                } catch (IllegalStateException expectedDenial) {
                    assertEquals("Career candle continuation is not publicly available",
                            expectedDenial.getMessage());
                }
            } finally {
                trackerField.set(model, tracker);
            }

            try (GameSessionRuntime runtime = new GameSessionRuntime(model)) {
                FormalTradingViewSnapshot snapshot =
                        new FormalTradingQueryFacade(runtime).snapshot();
                assertEquals(formalFacts(expected), snapshot.candles());
            }
        }
    }

    @Test
    public void legacyAndNewsSandboxKeepRawCaptureAndFormalProjectionMapping() {
        assertNonCareerRawAndFormalMapping(new StockMarketModel(8_341L, CLOCK));
        assertNonCareerRawAndFormalMapping(StockMarketModel.createNewsSandboxSession(
                8_342L, CLOCK, GameMode.SANDBOX));
    }

    private static void assertNonCareerRawAndFormalMapping(StockMarketModel model) {
        try (model) {
            for (int tick = 0; tick < 11; tick++) {
                model.runSimulationTick();
            }

            CandlePatternTracker.State state = model.captureCandlePatternState();
            assertNotNull(state);
            assertFalse(state.closedCandles().isEmpty());
            List<FormalTradingViewSnapshot.CandleView> expected = legacyFormalFacts(state);

            try (GameSessionRuntime runtime = new GameSessionRuntime(model)) {
                FormalTradingViewSnapshot snapshot =
                        new FormalTradingQueryFacade(runtime).snapshot();
                assertEquals(expected, snapshot.candles());
            }
        }
    }

    private static CandlePatternTracker candleTracker(StockMarketModel model) throws Exception {
        Field field = StockMarketModel.class.getDeclaredField("candlePatternTracker");
        field.setAccessible(true);
        return (CandlePatternTracker) field.get(model);
    }

    private static List<PublicMarketFactFrame.CandleFacts> publicFacts(
            CandlePatternTracker.State state) {
        int closedCount = state.closedCandles().size();
        int bucket = Math.max(0, state.bucket() - closedCount);
        java.util.ArrayList<PublicMarketFactFrame.CandleFacts> result = new java.util.ArrayList<>();
        for (CandlePatternAnalyzer.Candle candle : state.closedCandles()) {
            result.add(new PublicMarketFactFrame.CandleFacts(
                    bucket++, candle.open(), candle.high(), candle.low(), candle.close(),
                    Math.max(0L, Math.round(candle.volume())), true));
        }
        if (state.bucket() >= 0) {
            result.add(new PublicMarketFactFrame.CandleFacts(
                    state.bucket(), state.open(), state.high(), state.low(), state.close(),
                    state.volume(), false));
        }
        return List.copyOf(result);
    }

    private static List<FormalTradingViewSnapshot.CandleView> legacyFormalFacts(
            CandlePatternTracker.State state) {
        java.util.ArrayList<FormalTradingViewSnapshot.CandleView> result = new java.util.ArrayList<>();
        int bucket = state.bucket() - state.closedCandles().size();
        for (CandlePatternAnalyzer.Candle candle : state.closedCandles()) {
            result.add(new FormalTradingViewSnapshot.CandleView(
                    bucket++, candle.open(), candle.high(), candle.low(), candle.close(),
                    Math.max(0L, (long) candle.volume()), true));
        }
        if (state.bucket() >= 0) {
            result.add(new FormalTradingViewSnapshot.CandleView(
                    state.bucket(), state.open(), state.high(), state.low(), state.close(),
                    state.volume(), false));
        }
        return List.copyOf(result);
    }

    private static List<FormalTradingViewSnapshot.CandleView> formalFacts(
            List<PublicMarketFactFrame.CandleFacts> facts) {
        return facts.stream()
                .map(candle -> new FormalTradingViewSnapshot.CandleView(
                        candle.bucket(), candle.open(), candle.high(), candle.low(), candle.close(),
                        candle.volume(), candle.closed()))
                .toList();
    }
}
