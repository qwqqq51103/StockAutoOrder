package StockMainAction.model.agent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.belief.ActorObservation;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.belief.DerivedMarketObservation;
import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.ObservedOrderType;
import StockMainAction.model.belief.ObservationPhase;
import StockMainAction.model.belief.OwnAccountObservation;
import StockMainAction.model.belief.OwnExecutionKind;
import StockMainAction.model.belief.OwnExecutionObservation;
import StockMainAction.model.belief.OwnOrderObservation;
import StockMainAction.model.belief.PublicEventObservation;
import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.PublicMarketDepthObservation;
import StockMainAction.model.belief.PublicMarketObservation;
import StockMainAction.model.belief.PublicOrderBookObservation;
import StockMainAction.model.belief.PublicTradeFlowObservation;
import java.util.List;
import org.junit.Test;

public class LaoWangBeliefRuntimeTest {
    @Test
    public void observeOnlyUpdatesOnceAndDeliversSettlementsOnNextTick() {
        LaoWangBeliefRuntime runtime = new LaoWangBeliefRuntime("actor.lao_wang");
        runtime.requestMode(BeliefRuntimeMode.OBSERVE_ONLY);
        runtime.applyModeAtTick(1);
        assertEquals(BeliefRuntimeMode.OBSERVE_ONLY, runtime.mode());
        runtime.observePreDecision(observation(1));
        runtime.queueOwnExecution(new OwnExecutionObservation(1, OwnExecutionKind.SETTLED_FILL,
                ObservedOrderSide.BUY, ObservedOrderType.LIMIT, 10.0, 2, true, "fill"));
        runtime.onAfterSettlement(1);
        assertEquals(1, runtime.diagnosticsSnapshot().queuedOwnExecutionCount());
        runtime.observePreDecision(observation(2));
        assertEquals(2, runtime.diagnosticsSnapshot().lastObservationTick());
        assertEquals(1, runtime.diagnosticsSnapshot().trace().get(1).ownExecutionCount());
        runtime.observePreDecision(observation(2));
        assertEquals(1L, runtime.diagnosticsSnapshot().duplicateUpdateCount());
    }

    @Test
    public void offDoesNotReadBeliefAndGoalAwareActivatesAtBoundary() {
        LaoWangBeliefRuntime runtime = new LaoWangBeliefRuntime("actor.lao_wang");
        runtime.observePreDecision(observation(1).withPublicMarketDepth(depth(1, 10, 100)));
        assertEquals(0L, runtime.diagnosticsSnapshot().updateCount());
        assertFalse(runtime.latestDepthPressureShadowForVerification().isPresent());
        runtime.requestMode(BeliefRuntimeMode.GOAL_AWARE);
        assertEquals(BeliefRuntimeMode.BELIEF_OFF, runtime.mode());
        assertEquals(BeliefRuntimeMode.GOAL_AWARE, runtime.requestedMode());
        runtime.applyModeAtTick(1);
        assertEquals(BeliefRuntimeMode.GOAL_AWARE, runtime.mode());
        runtime.observePreDecision(observation(1));
        assertEquals(1L, runtime.diagnosticsSnapshot().updateCount());
    }

    @Test
    public void shadowDepthDoesNotChangeBeliefDiagnosticsOrContinuationState() {
        LaoWangBeliefRuntime withoutDepth = activeRuntime();
        LaoWangBeliefRuntime withDepth = activeRuntime();

        withoutDepth.observePreDecision(observation(1));
        withDepth.observePreDecision(observation(1).withPublicMarketDepth(depth(1, 10, 100)));

        assertSameBeliefDiagnostics(withoutDepth.diagnosticsSnapshot(), withDepth.diagnosticsSnapshot());
        assertSameContinuationState(withoutDepth.captureState(), withDepth.captureState());
        assertEquals(LaoWangDepthPressureShadowComparator.DepthStatus.UNAVAILABLE,
                withoutDepth.latestDepthPressureShadowForVerification().orElseThrow().depthStatus());
        assertEquals(LaoWangDepthPressureShadowComparator.DepthStatus.COMPARABLE,
                withDepth.latestDepthPressureShadowForVerification().orElseThrow().depthStatus());
    }

    @Test
    public void modeResetAndContinuationRestoreClearTheBoundedShadowResult() {
        LaoWangBeliefRuntime runtime = activeRuntime();
        runtime.observePreDecision(observation(1).withPublicMarketDepth(depth(1, 10, 100)));
        LaoWangBeliefRuntime.RuntimeState savedState = runtime.captureState();
        assertTrue(runtime.latestDepthPressureShadowForVerification().isPresent());

        runtime.observePreDecision(observation(2).withPublicMarketDepth(depth(2, 100, 10)));
        assertEquals(2, runtime.latestDepthPressureShadowForVerification().orElseThrow().tick());
        runtime.restoreContinuationState(savedState);
        assertFalse(runtime.latestDepthPressureShadowForVerification().isPresent());

        runtime.observePreDecision(observation(2).withPublicMarketDepth(depth(2, 100, 10)));
        assertTrue(runtime.latestDepthPressureShadowForVerification().isPresent());
        runtime.requestMode(BeliefRuntimeMode.BELIEF_OFF);
        runtime.applyModeAtTick(3);
        assertFalse(runtime.latestDepthPressureShadowForVerification().isPresent());
    }

    private static LaoWangBeliefRuntime activeRuntime() {
        LaoWangBeliefRuntime runtime = new LaoWangBeliefRuntime("actor.lao_wang");
        runtime.requestMode(BeliefRuntimeMode.OBSERVE_ONLY);
        runtime.applyModeAtTick(1);
        return runtime;
    }

    private static void assertSameBeliefDiagnostics(
            StockMainAction.model.belief.BeliefDiagnosticSnapshot expected,
            StockMainAction.model.belief.BeliefDiagnosticSnapshot actual) {
        assertEquals(expected.actorId(), actual.actorId());
        assertEquals(expected.mode(), actual.mode());
        assertEquals(expected.requestedMode(), actual.requestedMode());
        assertEquals(expected.lastObservationTick(), actual.lastObservationTick());
        assertEquals(expected.lastUpdateTick(), actual.lastUpdateTick());
        assertEquals(expected.updateCount(), actual.updateCount());
        assertEquals(expected.duplicateUpdateCount(), actual.duplicateUpdateCount());
        assertEquals(expected.queuedOwnExecutionCount(), actual.queuedOwnExecutionCount());
        assertEquals(expected.lastEvidence(), actual.lastEvidence());
        assertEquals(expected.currentView().fingerprint(), actual.currentView().fingerprint());
        assertEquals(expected.trace(), actual.trace());
    }

    private static void assertSameContinuationState(
            LaoWangBeliefRuntime.RuntimeState expected,
            LaoWangBeliefRuntime.RuntimeState actual) {
        assertEquals(expected.activeMode(), actual.activeMode());
        assertEquals(expected.requestedMode(), actual.requestedMode());
        assertEquals(expected.lastObservationTick(), actual.lastObservationTick());
        assertEquals(expected.lastUpdateTick(), actual.lastUpdateTick());
        assertEquals(expected.updateCount(), actual.updateCount());
        assertEquals(expected.duplicateUpdateCount(), actual.duplicateUpdateCount());
        assertEquals(expected.currentView().fingerprint(), actual.currentView().fingerprint());
        assertEquals(expected.currentTickQueue(), actual.currentTickQueue());
        assertEquals(expected.nextTickQueue(), actual.nextTickQueue());
        assertEquals(expected.trace(), actual.trace());
    }

    private static PublicMarketDepthObservation depth(long tick, long buyVolume, long sellVolume) {
        return new PublicMarketDepthObservation(tick,
                PublicMarketDepthObservation.SideDepth.available(ObservedOrderSide.BUY,
                        List.of(new PublicMarketDepthObservation.Level(100.0, buyVolume))),
                PublicMarketDepthObservation.SideDepth.available(ObservedOrderSide.SELL,
                        List.of(new PublicMarketDepthObservation.Level(101.0, sellVolume))));
    }

    private static ActorObservation observation(long tick) {
        PublicMarketObservation market = new PublicMarketObservation(
                tick, 10.0 + tick, 10.0, 72.0, 0.05, 0.30,
                0.1, 70.0, 10.0, 100.0, 5, 0.0, "");
        PublicOrderBookObservation book = new PublicOrderBookObservation(
                tick, 9.9, 10.1, 120, 30, List.of());
        return new ActorObservation("actor.lao_wang", tick, ObservationPhase.PRE_DECISION,
                market, book, new PublicTradeFlowObservation(tick, 5, 0.0),
                new OwnAccountObservation(tick, 100_000, 0, 10, 0),
                new OwnOrderObservation(tick, List.of()), List.of(),
                new PublicEventObservation(tick, "", "NONE", false, ""),
                new DerivedMarketObservation(tick, 0.02, 0.60));
    }
}
