package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.controller.TechnicalIndicatorsCalculator;
import StockMainAction.model.game.GameMode;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

/** Focused acceptance evidence for the Career last-known indicator boundary. */
public class StockMarketModelCareerLastKnownIndicatorGuardTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-13T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void careerRejectsPublicGettersButActorHelpersReadTheSameCache() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(8_310L, CLOCK)) {
            setDouble(model, "lastMacdHist", 1.375);
            setDouble(model, "lastK", 82.25);

            assertCareerGetterRejected(model::getLastMacdHist);
            assertCareerGetterRejected(model::getLastK);
            assertEquals(1.375, model.readLastMacdHistForActor(), 0.0);
            assertEquals(82.25, model.readLastKForActor(), 0.0);
        }
    }

    @Test
    public void careerActorTickCompletesWithPublicIndicatorGettersDenied() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(8_315L, CLOCK)) {
            setDouble(model, "lastMacdHist", 1.375);
            setDouble(model, "lastK", 82.25);
            assertCareerGetterRejected(model::getLastMacdHist);
            assertCareerGetterRejected(model::getLastK);

            assertTrue(model.openCareerMarket());
            model.runSimulationTick();

            assertEquals(1, model.getTimeStep());
            assertFalse(model.getCareerTradingDaySnapshot().tradingFrozen());
        }
    }

    @Test
    public void nonCareerActorHelpersRetainPublicVirtualGetterDispatch() {
        try (OverriddenIndicatorModel model = new OverriddenIndicatorModel()) {
            assertEquals(17.5, model.readLastMacdHistForActor(), 0.0);
            assertEquals(63.25, model.readLastKForActor(), 0.0);
        }
    }

    @Test
    public void detachedRestoringModelRetainsRestoredGetterAndHelperValues() {
        try (StockMarketModel model = StockMarketModel.createRestoreCandidate(8_311L, CLOCK)) {
            model.restoreDetachedTechnicalIndicators(
                    TechnicalIndicatorsCalculator.State.empty(), -0.625, 71.5);

            assertEquals(-0.625, model.getLastMacdHist(), 0.0);
            assertEquals(71.5, model.getLastK(), 0.0);
            assertEquals(-0.625, model.readLastMacdHistForActor(), 0.0);
            assertEquals(71.5, model.readLastKForActor(), 0.0);
        }
    }

    @Test
    public void legacyAndNewsSandboxGettersRemainAvailable() {
        try (StockMarketModel legacy = new StockMarketModel(8_312L, CLOCK)) {
            assertTrue(Double.isNaN(legacy.getLastMacdHist()));
            assertTrue(Double.isNaN(legacy.getLastK()));
            assertTrue(Double.isNaN(legacy.readLastMacdHistForActor()));
            assertTrue(Double.isNaN(legacy.readLastKForActor()));
        }

        try (StockMarketModel sandbox = StockMarketModel.createNewsSandboxSession(
                8_313L, CLOCK, GameMode.SANDBOX)) {
            assertTrue(Double.isNaN(sandbox.getLastMacdHist()));
            assertTrue(Double.isNaN(sandbox.getLastK()));
            assertTrue(Double.isNaN(sandbox.readLastMacdHistForActor()));
            assertTrue(Double.isNaN(sandbox.readLastKForActor()));
        }
    }

    private static void assertCareerGetterRejected(DoubleSupplier getter) {
        try {
            getter.getAsDouble();
            fail("Career must reject direct access to last-known indicator caches");
        } catch (IllegalStateException expected) {
            // The public Career boundary rejects before returning the cached value.
        }
    }

    private static void setDouble(StockMarketModel model, String fieldName, double value)
            throws ReflectiveOperationException {
        Field field = StockMarketModel.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        field.setDouble(model, value);
    }

    @FunctionalInterface
    private interface DoubleSupplier {
        double getAsDouble();
    }

    private static final class OverriddenIndicatorModel extends StockMarketModel {
        private OverriddenIndicatorModel() {
            super(8_314L, CLOCK);
        }

        @Override
        public double getLastMacdHist() {
            return 17.5;
        }

        @Override
        public double getLastK() {
            return 63.25;
        }
    }
}
