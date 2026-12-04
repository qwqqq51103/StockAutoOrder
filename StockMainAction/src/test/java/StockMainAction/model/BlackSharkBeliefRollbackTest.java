package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.agent.BlackSharkBeliefRuntimeMode;
import StockMainAction.model.belief.BeliefRuntimeMode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

/** Phase2D.2 actor-scoped rollback and mode-isolation tests. */
public class BlackSharkBeliefRollbackTest {
    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void observeOnlyRollsBackAtTheNextTickWithoutStaleCognition() {
        try (StockMarketModel model = new StockMarketModel(42L, FIXED_CLOCK)) {
            assertEquals(BlackSharkRuntimeMode.LEGACY, model.getBlackSharkRuntimeMode());
            assertEquals(BlackSharkBeliefRuntimeMode.BELIEF_OFF,
                    model.getBlackSharkBeliefRuntimeMode());
            model.setBlackSharkObserveOnlyEnabled(true);
            assertEquals(BlackSharkBeliefRuntimeMode.BELIEF_OFF,
                    model.getBlackSharkBeliefRuntimeMode());

            model.runSimulationTick();
            assertEquals(BlackSharkBeliefRuntimeMode.OBSERVE_ONLY,
                    model.getBlackSharkBeliefRuntimeMode());
            assertEquals(1L, model.getBlackSharkBeliefDiagnostics().updateCount());

            model.setBlackSharkObserveOnlyEnabled(false);
            assertEquals("mode request must wait for a tick boundary",
                    BlackSharkBeliefRuntimeMode.OBSERVE_ONLY,
                    model.getBlackSharkBeliefRuntimeMode());
            model.runSimulationTick();
            var reset = model.getBlackSharkBeliefDiagnostics();
            assertEquals(BlackSharkBeliefRuntimeMode.BELIEF_OFF, reset.mode());
            assertEquals(0L, reset.updateCount());
            assertTrue(reset.currentView().snapshots().isEmpty());

            model.setBlackSharkRuntimeMode(BlackSharkRuntimeMode.CANDIDATE);
            for (int tick = 0; tick < 120; tick++) model.runSimulationTick();
            assertTrue("legacy Phase2B Black Shark route remains available",
                    model.getBlackSharkRuntimeDiagnostics().sourceEvaluations() > 0);
            assertEquals(0L, model.getBlackSharkBeliefDiagnostics().updateCount());
        }
    }

    @Test
    public void blackSharkFacadeRejectsFutureGoalModesAndDoesNotChangeOtherActors() {
        try (StockMarketModel model = new StockMarketModel(1001L, FIXED_CLOCK)) {
            for (BeliefRuntimeMode forbidden : new BeliefRuntimeMode[] {
                    BeliefRuntimeMode.GOAL_SHADOW, BeliefRuntimeMode.GOAL_AWARE}) {
                try {
                    model.setBlackSharkBeliefRuntimeMode(forbidden);
                    fail("future Goal mode must remain unavailable: " + forbidden);
                } catch (IllegalArgumentException expected) {
                    // Explicit Phase2D.2 gate.
                }
            }
            assertEquals(BeliefRuntimeMode.BELIEF_OFF, model.getLaoWangBeliefRuntimeMode());
            assertEquals(BlackSharkRuntimeMode.LEGACY, model.getBlackSharkRuntimeMode());
        }
    }
}
