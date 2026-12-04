package StockMainAction.persistence.session;

import StockMainAction.model.CareerNoiseTraderDecisionOwnerSnapshot;
import StockMainAction.model.game.CareerTradingPhase;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;
import static org.junit.Assert.*;

public class GameSessionRuntimeCareerNoiseTraderDecisionOwnerTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void trustedRootCapturesEightDetachedNoiseTraderSlotsAndSeparateCaches() {
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(9_317L, CLOCK)) {
            CareerNoiseTraderDecisionOwnerSnapshot snapshot =
                    runtime.captureCareerNoiseTraderDecisionOwnerSnapshot(
                            runtime.currentGeneration());

            assertEquals(CareerNoiseTraderDecisionOwnerSnapshot.REVISION, snapshot.revision());
            assertEquals(CareerNoiseTraderDecisionOwnerSnapshot.OwnerKind
                    .CAREER_NOISE_TRADER_DECISION, snapshot.ownerKind());
            assertEquals(runtime.currentGeneration().value(),
                    snapshot.captureIdentity().generation());
            assertEquals(CareerTradingPhase.PRE_MARKET, snapshot.captureIdentity().phase());
            assertEquals(0, snapshot.captureIdentity().tradingTicksCompleted());
            assertEquals(8, snapshot.actorSlots().size());

            assertNotNull(snapshot.modelState().noiseSignalQuality());
            assertEquals(0.5, snapshot.modelState().noiseSignalQuality().longHitRate01(), 0.0);
            assertEquals(0.5, snapshot.modelState().noiseSignalQuality().shortHitRate01(), 0.0);
            assertEquals(0, snapshot.modelState().noiseSignalQuality().sampleN());
            assertEquals(CLOCK.millis(), snapshot.modelState().noiseSignalQuality().updatedAtMs());
            assertFalse(snapshot.modelState().noiseSignalQuality().enabled());
            assertTrue(snapshot.modelState().noiseAdaptiveConfig().enabled());
            assertEquals(30, snapshot.modelState().noiseAdaptiveConfig().sampleMin());
            assertEquals(1, snapshot.modelState().noiseTradingConfig().cooldownMin());

            for (int index = 0; index < snapshot.actorSlots().size(); index++) {
                CareerNoiseTraderDecisionOwnerSnapshot.ActorSlot slot =
                        snapshot.actorSlots().get(index);
                int ordinal = index + 1;
                assertEquals("NOISE_TRADER:" + ordinal, slot.participantInstanceId());
                assertEquals("ACCOUNT:NOISE_TRADER:" + ordinal, slot.accountInstanceId());
                assertEquals("NoiseTrader" + ordinal, slot.decisionState().traderId());
                assertEquals(0, slot.decisionState().cooldownTicks());
                assertTrue(slot.decisionState().adaptiveEnabled());

                // Before the first model tick, actor caches are null even though the model
                // already owns its default adaptive configuration. Preserve both facts.
                assertNull(slot.decisionState().noiseQuality());
                assertNull(slot.decisionState().adaptiveConfig());
                assertNotNull(slot.decisionState().tradingConfig());
                assertEquals(1, slot.decisionState().tradingConfig().cooldownMin());
            }

            try {
                snapshot.actorSlots().clear();
                fail("actor slots must be detached and immutable");
            } catch (UnsupportedOperationException expected) {
                // Expected: the DTO exposes an immutable copied roster.
            }
            try {
                runtime.assertCurrentCareerPersistenceUnsupported();
                fail("E3B.17 must not enable Career persistence");
            } catch (IllegalStateException expected) {
                // Owner-only capture does not open Career persistence.
            }
        }
    }
}
