package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.agent.BlackSharkBeliefRuntimeMode;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.game.CareerSimulationSpeed;
import StockMainAction.model.random.RngSnapshot;
import StockMainAction.model.testing.CareerModelTestAccess;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

public class StockMarketModelCareerRootOwnedNpcConfigurationAcceptanceTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
    private static final String ROOT_OWNED_REJECTION =
            "Root-owned Career actor configuration cannot be changed directly";

    @Test
    public void rootOwnedCareerRejectsNpcConfigurationSettersAndWrappersWithoutMutation()
            throws Exception {
        try (StockMarketModel career = pausedCareer(1211L);
                GameSessionRuntime root = new GameSessionRuntime(career)) {
            assertNotNull(root.currentGeneration());
            assertTrue(booleanField(career, "sessionRootOwned"));

            ConfigurationState before = capture(career);
            assertRejectedWithoutMutation(career, before,
                    () -> career.setNoiseTradingConfig(new NoiseTradingConfig(
                            false, 2, 4, 5, 30, 0.25, 0.4, 0.07, 0.02)));
            assertRejectedWithoutMutation(career, before,
                    () -> career.setNoiseAdaptiveConfig(
                            StockMarketModel.NoiseAdaptiveConfig.defaults()));
            assertRejectedWithoutMutation(career, before,
                    () -> career.setNoiseSignalQuality(0.9, 0.1, 12));
            assertRejectedWithoutMutation(career, before,
                    () -> career.setRetailStrategyConfig(
                            StockMarketModel.RetailStrategyConfig.defaults()));
            assertRejectedWithoutMutation(career, before,
                    () -> career.configureEliteBots(false, 0));
            assertRejectedWithoutMutation(career, before,
                    () -> career.setBlackSharkRuntimeMode(BlackSharkRuntimeMode.CANDIDATE));
            assertRejectedWithoutMutation(career, before,
                    () -> career.setBlackSharkBeliefRuntimeMode(
                            BlackSharkBeliefRuntimeMode.OBSERVE_ONLY));
            assertRejectedWithoutMutation(career, before,
                    () -> career.setYongshengRuntimeMode(YongshengRuntimeMode.CANDIDATE));

            assertRejectedWithoutMutation(career, before,
                    () -> career.setBlackSharkCandidateEnabled(true));
            assertRejectedWithoutMutation(career, before,
                    () -> career.setBlackSharkBeliefRuntimeMode(
                            BeliefRuntimeMode.OBSERVE_ONLY));
            assertRejectedWithoutMutation(career, before,
                    () -> career.setBlackSharkObserveOnlyEnabled(true));
            assertRejectedWithoutMutation(career, before,
                    () -> career.setYongshengCandidateEnabled(true));
        }
    }

    @Test
    public void preRootCareerConfigurationStillUsesExistingAdmission() throws Exception {
        try (StockMarketModel career = pausedCareer(1212L)) {
            assertFalse(booleanField(career, "sessionRootOwned"));
            assertEquals(BlackSharkRuntimeMode.LEGACY,
                    CareerModelTestAccess.blackSharkRuntimeMode(career));

            career.setBlackSharkRuntimeMode(BlackSharkRuntimeMode.CANDIDATE);

            assertEquals(BlackSharkRuntimeMode.CANDIDATE,
                    CareerModelTestAccess.blackSharkRuntimeMode(career));
        }
    }

    private static StockMarketModel pausedCareer(long seed) {
        StockMarketModel career = StockMarketModel.createCareerSession(seed, CLOCK);
        career.setCareerSimulationSpeed(CareerSimulationSpeed.PAUSED);
        return career;
    }

    private static void assertRejectedWithoutMutation(
            StockMarketModel model, ConfigurationState before, Runnable operation)
            throws Exception {
        try {
            operation.run();
            fail("Root-owned Career NPC configuration must reject direct mutation");
        } catch (IllegalStateException expected) {
            assertEquals(ROOT_OWNED_REJECTION, expected.getMessage());
        }
        assertUnchanged(model, before);
    }

    private static ConfigurationState capture(StockMarketModel model) throws Exception {
        BlackSharkRuntime runtime = (BlackSharkRuntime) field(model, "blackSharkRuntime");
        BlackSharkBeliefRuntimeMode activeMode = runtime == null
                ? null : runtime.beliefRuntime().mode();
        BlackSharkBeliefRuntimeMode requestedMode = runtime == null
                ? null : runtime.beliefRuntime().requestedMode();
        return new ConfigurationState(
                CareerModelTestAccess.noiseTradingConfig(model),
                CareerModelTestAccess.noiseAdaptiveConfig(model),
                field(model, "noiseSignalQuality"),
                CareerModelTestAccess.retailStrategyConfig(model),
                intField(model, "eliteBotCount"),
                field(model, "eliteBots"),
                field(model, "openAiDecisionProvider"),
                CareerModelTestAccess.rngSnapshot(model),
                CareerModelTestAccess.blackSharkRuntimeMode(model),
                field(model, "blackSharkBeliefRuntimeMode"),
                runtime,
                activeMode,
                requestedMode,
                field(model, "yongshengRuntimeMode"));
    }

    private static void assertUnchanged(StockMarketModel model, ConfigurationState expected)
            throws Exception {
        assertSame(expected.noiseTradingConfig(),
                CareerModelTestAccess.noiseTradingConfig(model));
        assertSame(expected.noiseAdaptiveConfig(),
                CareerModelTestAccess.noiseAdaptiveConfig(model));
        assertSame(expected.noiseSignalQuality(), field(model, "noiseSignalQuality"));
        assertSame(expected.retailStrategyConfig(),
                CareerModelTestAccess.retailStrategyConfig(model));
        assertEquals(expected.eliteBotCount(), intField(model, "eliteBotCount"));
        assertSame(expected.eliteBots(), field(model, "eliteBots"));
        assertSame(expected.openAiDecisionProvider(), field(model, "openAiDecisionProvider"));
        assertEquals(expected.rngSnapshot(), CareerModelTestAccess.rngSnapshot(model));
        assertEquals(expected.blackSharkRuntimeMode(),
                CareerModelTestAccess.blackSharkRuntimeMode(model));
        assertEquals(expected.blackSharkBeliefConfigMode(),
                field(model, "blackSharkBeliefRuntimeMode"));
        BlackSharkRuntime runtime = (BlackSharkRuntime) field(model, "blackSharkRuntime");
        assertSame(expected.blackSharkRuntime(), runtime);
        if (runtime != null) {
            assertEquals(expected.blackSharkBeliefActiveMode(), runtime.beliefRuntime().mode());
            assertEquals(expected.blackSharkBeliefRequestedMode(),
                    runtime.beliefRuntime().requestedMode());
        }
        assertEquals(expected.yongshengRuntimeMode(), field(model, "yongshengRuntimeMode"));
    }

    private static Object field(StockMarketModel model, String name) throws Exception {
        Field field = StockMarketModel.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(model);
    }

    private static boolean booleanField(StockMarketModel model, String name) throws Exception {
        Field field = StockMarketModel.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.getBoolean(model);
    }

    private static int intField(StockMarketModel model, String name) throws Exception {
        Field field = StockMarketModel.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.getInt(model);
    }

    private record ConfigurationState(
            Object noiseTradingConfig,
            Object noiseAdaptiveConfig,
            Object noiseSignalQuality,
            Object retailStrategyConfig,
            int eliteBotCount,
            Object eliteBots,
            Object openAiDecisionProvider,
            RngSnapshot rngSnapshot,
            BlackSharkRuntimeMode blackSharkRuntimeMode,
            Object blackSharkBeliefConfigMode,
            BlackSharkRuntime blackSharkRuntime,
            BlackSharkBeliefRuntimeMode blackSharkBeliefActiveMode,
            BlackSharkBeliefRuntimeMode blackSharkBeliefRequestedMode,
            Object yongshengRuntimeMode) { }

}
