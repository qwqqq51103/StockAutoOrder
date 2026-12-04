package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.game.GameMode;
import StockMainAction.model.strategy.CandlePatternAnalyzer;
import StockMainAction.model.strategy.CandlePatternTracker;
import StockMainAction.model.testing.CareerModelTestAccess;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

/** Focused acceptance for the Career candle-pattern signal query boundary. */
public class StockMarketModelCareerCandlePatternSignalAcceptanceTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-13T00:00:00Z"), ZoneOffset.UTC);
    private static final CandlePatternAnalyzer.Signal EXPECTED_SIGNAL =
            new CandlePatternAnalyzer.Signal(
                    CandlePatternAnalyzer.Pattern.BULLISH_ENGULFING, 0.86, 0.91);

    @Test
    public void careerPublicGetterRejectsBeforeTrackerReadAndNpcSnapshotsKeepSignal()
            throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(8_350L, CLOCK)) {
            CandlePatternTracker tracker = candleTracker(model);
            tracker.restoreState(state(EXPECTED_SIGNAL));
            CandlePatternTracker.State before = tracker.captureState();

            Field trackerField = StockMarketModel.class.getDeclaredField("candlePatternTracker");
            trackerField.setAccessible(true);
            trackerField.set(model, null);
            try {
                try {
                    model.getCandlePatternSignal();
                    fail("Career must reject public candle-pattern signal access");
                } catch (IllegalStateException expectedDenial) {
                    assertEquals("Career candle pattern signal access is restricted",
                            expectedDenial.getMessage());
                }
            } finally {
                trackerField.set(model, tracker);
            }

            assertEquals("public denial must not mutate tracker state", before,
                    tracker.captureState());
            RetailInvestorAI retail = CareerModelTestAccess.allTraders(model).stream()
                    .filter(RetailInvestorAI.class::isInstance)
                    .map(RetailInvestorAI.class::cast)
                    .findFirst().orElseThrow();
            InstitutionalTraderAI institutional = CareerModelTestAccess.allTraders(model).stream()
                    .filter(InstitutionalTraderAI.class::isInstance)
                    .map(InstitutionalTraderAI.class::cast)
                    .findFirst().orElseThrow();

            assertSignal(retailMarketSnapshot(model, retail));
            assertSignal(model.createInstitutionalMarketSnapshot(institutional));
            assertEquals("NPC snapshot reads must not advance candle state", before,
                    tracker.captureState());
        }
    }

    @Test
    public void legacyVirtualGetterAndNewsSandboxGetterRemainNpcSnapshotInputs() throws Exception {
        LegacySignalOverrideModel legacy = new LegacySignalOverrideModel(8_351L, CLOCK);
        try (legacy) {
            RetailInvestorAI retail = legacy.getRetailInvestors().get(0);
            InstitutionalTraderAI institutional = legacy.getInstitutionalInvestors().get(0);

            assertSignal(retailMarketSnapshot(legacy, retail));
            assertSignal(legacy.createInstitutionalMarketSnapshot(institutional));
            assertTrue("both Legacy producers retain public virtual getter dispatch",
                    legacy.publicSignalReads.get() >= 3);
        }

        try (StockMarketModel sandbox = StockMarketModel.createNewsSandboxSession(
                8_352L, CLOCK, GameMode.SANDBOX)) {
            CandlePatternTracker tracker = candleTracker(sandbox);
            tracker.restoreState(state(EXPECTED_SIGNAL));
            assertSame(EXPECTED_SIGNAL, sandbox.getCandlePatternSignal());

            assertSignal(retailMarketSnapshot(sandbox, sandbox.getRetailInvestors().get(0)));
            assertSignal(sandbox.createInstitutionalMarketSnapshot(
                    sandbox.getInstitutionalInvestors().get(0)));
            assertEquals("Sandbox snapshot reads must not mutate the signal",
                    EXPECTED_SIGNAL, sandbox.getCandlePatternSignal());
        }
    }

    private static MarketSnapshot retailMarketSnapshot(
            StockMarketModel model, RetailInvestorAI investor) throws Exception {
        Method frameFactory = StockMarketModel.class.getDeclaredMethod("createBotMarketFrame");
        frameFactory.setAccessible(true);
        Object frame = frameFactory.invoke(model);
        Method snapshotFactory = StockMarketModel.class.getDeclaredMethod(
                "createMarketSnapshot", frame.getClass(), RetailInvestorAI.class);
        snapshotFactory.setAccessible(true);
        return (MarketSnapshot) snapshotFactory.invoke(model, frame, investor);
    }

    private static void assertSignal(MarketSnapshot snapshot) {
        assertEquals(EXPECTED_SIGNAL.score(), snapshot.candlePatternScore(), 0.0);
        assertEquals(EXPECTED_SIGNAL.label(), snapshot.candlePatternLabel());
    }

    private static CandlePatternTracker candleTracker(StockMarketModel model) throws Exception {
        Field field = StockMarketModel.class.getDeclaredField("candlePatternTracker");
        field.setAccessible(true);
        return (CandlePatternTracker) field.get(model);
    }

    private static CandlePatternTracker.State state(CandlePatternAnalyzer.Signal signal) {
        return new CandlePatternTracker.State(
                10, 1, 100.0, 105.0, 99.0, 104.0, 32L, signal,
                List.of(new CandlePatternAnalyzer.Candle(98.0, 103.0, 97.0, 102.0, 28.0)));
    }

    private static final class LegacySignalOverrideModel extends StockMarketModel {
        private final AtomicInteger publicSignalReads = new AtomicInteger();

        private LegacySignalOverrideModel(long seed, Clock clock) {
            super(seed, clock);
        }

        @Override
        public CandlePatternAnalyzer.Signal getCandlePatternSignal() {
            publicSignalReads.incrementAndGet();
            return EXPECTED_SIGNAL;
        }
    }
}
