package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.agent.BlackSharkBeliefRuntimeMode;
import StockMainAction.model.belief.BeliefRuntimeMode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

/** Phase2D.3 actor-scoped mode gate and rollback evidence. */
public class BlackSharkGoalShadowRollbackTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void goalShadowIsExplicitActorScopedAndAppliedAtTickBoundary() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            assertEquals(BlackSharkRuntimeMode.LEGACY, model.getBlackSharkRuntimeMode());
            assertEquals(BlackSharkBeliefRuntimeMode.BELIEF_OFF,
                    model.getBlackSharkBeliefRuntimeMode());

            model.setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode.GOAL_SHADOW);
            assertEquals(BlackSharkBeliefRuntimeMode.BELIEF_OFF,
                    model.getBlackSharkBeliefRuntimeMode());
            assertEquals(BlackSharkBeliefRuntimeMode.GOAL_SHADOW,
                    model.getBlackSharkBeliefRequestedMode());
            assertEquals(BlackSharkRuntimeMode.LEGACY, model.getBlackSharkRuntimeMode());

            model.runSimulationTick();
            assertEquals(BlackSharkBeliefRuntimeMode.GOAL_SHADOW,
                    model.getBlackSharkBeliefRuntimeMode());
            assertTrue(model.getBlackSharkBeliefDiagnostics().updateCount() == 1);
            assertTrue(model.getBlackSharkGoalShadowDiagnostics().active());
            assertEquals(1L, model.getBlackSharkGoalShadowDiagnostics().evaluationCount());
            assertEquals(0L, model.getBlackSharkGoalShadowDiagnostics()
                    .duplicateShadowGoalEvaluationCount());
        }
    }

    @Test
    public void rollbackResetsOnlyBlackSharkPrivateCognitionAndKeepsLegacyPath() {
        try (StockMarketModel model = new StockMarketModel(1_001L, CLOCK)) {
            model.setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode.GOAL_SHADOW);
            model.runSimulationTick();
            model.runSimulationTick();
            int transactionsBeforeRollback = model.getTransactionHistory().size();
            int inventoryBeforeRollback = model.calculateMarketInventory();

            model.setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode.OBSERVE_ONLY);
            assertEquals(BlackSharkBeliefRuntimeMode.GOAL_SHADOW,
                    model.getBlackSharkBeliefRuntimeMode());
            model.runSimulationTick();
            assertEquals(BlackSharkBeliefRuntimeMode.OBSERVE_ONLY,
                    model.getBlackSharkBeliefRuntimeMode());
            assertFalse(model.getBlackSharkGoalShadowDiagnostics().active());
            assertEquals(0L, model.getBlackSharkGoalShadowDiagnostics().evaluationCount());
            assertEquals(1L, model.getBlackSharkBeliefDiagnostics().updateCount());
            assertTrue(Double.isFinite(model.getStock().getPrice())
                    && model.getStock().getPrice() > 0.0);
            assertTrue(model.getTransactionHistory().size() >= transactionsBeforeRollback);
            assertEquals(inventoryBeforeRollback, model.calculateMarketInventory());

            model.setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode.BELIEF_OFF);
            model.runSimulationTick();
            assertEquals(BlackSharkBeliefRuntimeMode.BELIEF_OFF,
                    model.getBlackSharkBeliefRuntimeMode());
            assertFalse(model.getBlackSharkGoalShadowDiagnostics().active());
            assertEquals(0L, model.getBlackSharkGoalShadowDiagnostics().evaluationCount());
            assertEquals(0L, model.getBlackSharkBeliefDiagnostics().updateCount());
            assertTrue(model.getBlackSharkBeliefDiagnostics().currentView().snapshots().isEmpty());
            assertEquals(BlackSharkRuntimeMode.LEGACY, model.getBlackSharkRuntimeMode());
        }
    }

    @Test
    public void sharedGoalModesRemainRejectedByBlackSharkCompatibilityFacade() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            for (BeliefRuntimeMode forbidden : new BeliefRuntimeMode[] {
                BeliefRuntimeMode.GOAL_SHADOW, BeliefRuntimeMode.GOAL_AWARE
            }) {
                try {
                    model.setBlackSharkBeliefRuntimeMode(forbidden);
                    fail("shared Goal mode must remain rejected: " + forbidden);
                } catch (IllegalArgumentException expected) {
                    // GOAL_SHADOW must be selected through the actor-local gate.
                }
            }
            assertEquals(BlackSharkBeliefRuntimeMode.BELIEF_OFF,
                    model.getBlackSharkBeliefRuntimeMode());
        }
    }
}
