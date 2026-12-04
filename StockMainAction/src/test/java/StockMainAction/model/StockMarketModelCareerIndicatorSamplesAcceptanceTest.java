package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.application.formal.CareerPublicTechnicalIndicatorSamplesSnapshot;
import StockMainAction.controller.TechnicalIndicatorsCalculator;
import StockMainAction.model.game.CareerSimulationSpeed;
import StockMainAction.model.intelligence.FactAvailability;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import StockMainAction.persistence.session.SessionPublishException;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

/** Focused dynamic acceptance for the Career current-tick indicator query. */
public class StockMarketModelCareerIndicatorSamplesAcceptanceTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-13T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void queryReturnsFiniteSamplesFromTheCurrentLogicalTickAndRejectsStaleGeneration()
            throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(8_320L, CLOCK)) {
            installCalculator(model, new ScriptedCalculator(
                    new double[][] {{0.0, 0.0, 1.25}},
                    new double[][] {{42.0, 41.0, 44.0}}));
            assertTrue(model.openCareerMarket());
            model.runSimulationTick();
            model.setCareerSimulationSpeed(CareerSimulationSpeed.PAUSED);

            try (GameSessionRuntime runtime = new GameSessionRuntime(model)) {
                SessionGeneration generation = runtime.currentGeneration();
                CareerPublicTechnicalIndicatorSamplesSnapshot samples =
                        runtime.readCareerPublicTechnicalIndicatorSamples(generation);

                assertEquals(generation.value(), samples.generation());
                assertEquals(model.getTimeStep(), samples.currentTick());
                assertAvailable(samples.macdHistogram(), 1.25, samples.currentTick());
                assertAvailable(samples.kValue(), 42.0, samples.currentTick());
                assertStaleGenerationRejected(runtime, generation.next());
            }
        }
    }

    @Test
    public void warmupReportsBothIndicatorsUnavailableWithoutValuesOrSourceTicks() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(8_321L, CLOCK)) {
            assertTrue(model.openCareerMarket());
            model.runSimulationTick();
            model.setCareerSimulationSpeed(CareerSimulationSpeed.PAUSED);

            try (GameSessionRuntime runtime = new GameSessionRuntime(model)) {
                CareerPublicTechnicalIndicatorSamplesSnapshot samples =
                        runtime.readCareerPublicTechnicalIndicatorSamples(
                                runtime.currentGeneration());

                assertEquals(FactAvailability.UNAVAILABLE,
                        samples.macdHistogram().availability());
                assertFalse(samples.macdHistogram().value().isPresent());
                assertFalse(samples.macdHistogram().sourceTick().isPresent());
                assertEquals(FactAvailability.UNAVAILABLE, samples.kValue().availability());
                assertFalse(samples.kValue().value().isPresent());
                assertFalse(samples.kValue().sourceTick().isPresent());
            }
        }
    }

    @Test
    public void failedMacdSampleDoesNotReusePriorValueAndKRemainsIndependent()
            throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(8_322L, CLOCK)) {
            installCalculator(model, new ScriptedCalculator(
                    new double[][] {{0.0, 0.0, 1.25}, null},
                    new double[][] {{42.0, 41.0, 44.0}, {43.0, 42.0, 45.0}}));
            assertTrue(model.openCareerMarket());
            model.runSimulationTick();
            model.runSimulationTick();
            model.setCareerSimulationSpeed(CareerSimulationSpeed.PAUSED);

            try (GameSessionRuntime runtime = new GameSessionRuntime(model)) {
                CareerPublicTechnicalIndicatorSamplesSnapshot samples =
                        runtime.readCareerPublicTechnicalIndicatorSamples(
                                runtime.currentGeneration());

                assertEquals(2L, samples.currentTick());
                assertEquals(FactAvailability.UNAVAILABLE,
                        samples.macdHistogram().availability());
                assertFalse(samples.macdHistogram().value().isPresent());
                assertFalse(samples.macdHistogram().sourceTick().isPresent());
                assertAvailable(samples.kValue(), 43.0, samples.currentTick());
                assertEquals("NPC last-known cache remains unchanged",
                        1.25, model.readLastMacdHistForActor(), 0.0);
            }
        }
    }

    private static void assertAvailable(
            CareerPublicTechnicalIndicatorSamplesSnapshot.Sample sample,
            double expectedValue, long expectedTick) {
        assertEquals(FactAvailability.AVAILABLE, sample.availability());
        assertTrue(sample.value().isPresent());
        assertEquals(expectedValue, sample.value().getAsDouble(), 0.0);
        assertTrue(sample.sourceTick().isPresent());
        assertEquals(expectedTick, sample.sourceTick().getAsLong());
    }

    private static void assertStaleGenerationRejected(
            GameSessionRuntime runtime, SessionGeneration staleGeneration) {
        try {
            runtime.readCareerPublicTechnicalIndicatorSamples(staleGeneration);
            fail("Career indicator reads must reject stale generations");
        } catch (SessionPublishException expected) {
            assertEquals(SessionPublishException.Code.STALE_SESSION_GENERATION,
                    expected.code());
        }
    }

    private static void installCalculator(
            StockMarketModel model, TechnicalIndicatorsCalculator calculator)
            throws ReflectiveOperationException {
        Field field = StockMarketModel.class.getDeclaredField("technicalCalculator");
        field.setAccessible(true);
        field.set(model, calculator);
    }

    private static final class ScriptedCalculator extends TechnicalIndicatorsCalculator {
        private final double[][] macdResults;
        private final double[][] kdjResults;
        private int macdIndex;
        private int kdjIndex;

        private ScriptedCalculator(double[][] macdResults, double[][] kdjResults) {
            this.macdResults = macdResults;
            this.kdjResults = kdjResults;
        }

        @Override
        public synchronized double[] calculateMACD() {
            return next(macdResults, macdIndex++);
        }

        @Override
        public synchronized double[] calculateBollingerBands() {
            return null;
        }

        @Override
        public synchronized double[] calculateKDJ() {
            return next(kdjResults, kdjIndex++);
        }

        private static double[] next(double[][] results, int index) {
            if (index >= results.length || results[index] == null) return null;
            return results[index].clone();
        }
    }
}
