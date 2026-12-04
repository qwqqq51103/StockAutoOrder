package StockMainAction.model.agent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.BlackSharkBeliefTestSupport;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.belief.ObservedOrderSide;
import java.util.List;
import org.junit.Test;

/** Phase2D.2 runtime lifecycle and tick-boundary tests. */
public class BlackSharkBeliefRuntimeTest {
    @Test
    public void modeIsExplicitAndAppliedOnlyAtTickBoundary() {
        BlackSharkBeliefRuntime runtime = new BlackSharkBeliefRuntime(
                BlackSharkBeliefTestSupport.ACTOR_ID);
        assertEquals(BlackSharkBeliefRuntimeMode.BELIEF_OFF, runtime.mode());
        runtime.requestMode(BlackSharkBeliefRuntimeMode.OBSERVE_ONLY);
        assertEquals(BlackSharkBeliefRuntimeMode.BELIEF_OFF, runtime.mode());
        runtime.applyModeAtTick(1);
        assertEquals(BlackSharkBeliefRuntimeMode.OBSERVE_ONLY, runtime.mode());

        BeliefView view = runtime.observePreDecision(
                BlackSharkBeliefTestSupport.observation(1,
                        BlackSharkBeliefTestSupport.MarketShape.POSITIVE, 20));
        assertEquals(1L, runtime.diagnosticsSnapshot().updateCount());
        assertTrue("positive public fixture must create at least one belief", view.snapshots().size() > 0);

        runtime.observePreDecision(BlackSharkBeliefTestSupport.observation(1,
                BlackSharkBeliefTestSupport.MarketShape.POSITIVE, 20));
        assertEquals(1L, runtime.diagnosticsSnapshot().updateCount());
        assertEquals(1L, runtime.diagnosticsSnapshot().duplicateBeliefUpdateCount());
    }

    @Test
    public void ownSettlementIsDeliveredAtNextObservationAndNotEarlier() {
        BlackSharkBeliefRuntime runtime = new BlackSharkBeliefRuntime(
                BlackSharkBeliefTestSupport.ACTOR_ID);
        runtime.requestMode(BlackSharkBeliefRuntimeMode.OBSERVE_ONLY);
        runtime.applyModeAtTick(1);
        runtime.observePreDecision(BlackSharkBeliefTestSupport.observation(1,
                BlackSharkBeliefTestSupport.MarketShape.NEUTRAL, 20));

        runtime.recordSettledFill(1, ObservedOrderSide.BUY,
                StockMainAction.model.belief.ObservedOrderType.LIMIT, 100.0, 4);
        assertEquals(0, runtime.diagnosticsSnapshot().trace().get(0).ownExecutionCount());
        runtime.onAfterSettlement(1);
        assertEquals(1, runtime.diagnosticsSnapshot().queuedOwnExecutionCount());
        runtime.observePreDecision(BlackSharkBeliefTestSupport.observation(2,
                BlackSharkBeliefTestSupport.MarketShape.NEUTRAL, 24));
        assertEquals(1, runtime.diagnosticsSnapshot().trace().get(1).ownExecutionCount());
        assertEquals(1L, runtime.diagnosticsSnapshot().ownExecutionObservationCount());
    }

    @Test
    public void leavingObserveOnlyResetsPrivateCognitionButKeepsModeBoundary() {
        BlackSharkBeliefRuntime runtime = new BlackSharkBeliefRuntime(
                BlackSharkBeliefTestSupport.ACTOR_ID);
        runtime.requestMode(BlackSharkBeliefRuntimeMode.OBSERVE_ONLY);
        runtime.applyModeAtTick(1);
        runtime.observePreDecision(BlackSharkBeliefTestSupport.observation(1,
                BlackSharkBeliefTestSupport.MarketShape.POSITIVE, 20));
        runtime.recordSettledFill(1, ObservedOrderSide.BUY,
                StockMainAction.model.belief.ObservedOrderType.LIMIT, 100.0, 2);
        runtime.onAfterSettlement(1);

        runtime.requestMode(BlackSharkBeliefRuntimeMode.BELIEF_OFF);
        assertEquals(BlackSharkBeliefRuntimeMode.OBSERVE_ONLY, runtime.mode());
        runtime.applyModeAtTick(2);
        BlackSharkBeliefDiagnostics.Snapshot reset = runtime.diagnosticsSnapshot();
        assertEquals(BlackSharkBeliefRuntimeMode.BELIEF_OFF, reset.mode());
        assertEquals(0L, reset.updateCount());
        assertEquals(0, reset.queuedOwnExecutionCount());
        assertEquals(-1L, reset.lastObservationTick());
        assertTrue(reset.currentView().snapshots().isEmpty());

        runtime.requestMode(BlackSharkBeliefRuntimeMode.OBSERVE_ONLY);
        runtime.applyModeAtTick(3);
        runtime.observePreDecision(BlackSharkBeliefTestSupport.observation(3,
                BlackSharkBeliefTestSupport.MarketShape.NEUTRAL, 20));
        assertEquals(1L, runtime.diagnosticsSnapshot().updateCount());
    }

    @Test
    public void goalModesAreRejectedByTheBlackSharkObserveOnlyFacade() {
        BlackSharkBeliefRuntime runtime = new BlackSharkBeliefRuntime(
                BlackSharkBeliefTestSupport.ACTOR_ID);
        for (BeliefRuntimeMode forbidden : List.of(
                BeliefRuntimeMode.GOAL_SHADOW, BeliefRuntimeMode.GOAL_AWARE)) {
            try {
                runtime.requestMode(forbidden);
                fail("Goal mode must be rejected in Phase2D.2: " + forbidden);
            } catch (IllegalArgumentException expected) {
                // The explicit Phase2D.2 gate is the expected behavior.
            }
        }
    }
}
