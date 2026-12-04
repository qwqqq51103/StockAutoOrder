package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.belief.OwnExecutionKind;
import StockMainAction.model.belief.OwnExecutionObservation;
import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.ObservedOrderType;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.Test;

/** Focused Phase 3B.8D.2.1 actor-memory continuation evidence. */
public class LaoWangActorContinuationTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-04T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void exactActorStateRoundTripsQueuesAndV2OffHandoff() {
        try (StockMarketModel source = new StockMarketModel(20261104L, CLOCK);
                StockMarketModel detached = StockMarketModel.createRestoreCandidate(
                        20261104L, CLOCK);
                StockMarketModel offDetached = StockMarketModel.createRestoreCandidate(
                        20261104L, CLOCK)) {
            source.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            detached.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            source.runSimulationTick();
            detached.restoreDetachedCoreState(source.getTimeStep(), 0, null);

            var runtime = source.getLaoWangRuntime();
            long tick = source.getTimeStep();
            OwnExecutionObservation first = observation(tick, OwnExecutionKind.ACCEPTED,
                    ObservedOrderSide.BUY, 101.0);
            OwnExecutionObservation second = observation(tick, OwnExecutionKind.SETTLED_FILL,
                    ObservedOrderSide.BUY, 102.0);
            OwnExecutionObservation current = observation(tick, OwnExecutionKind.REJECTED,
                    ObservedOrderSide.SELL, 103.0);
            source.withSessionLifecycle(() -> {
                runtime.beliefRuntime().queueOwnExecution(first);
                runtime.beliefRuntime().queueOwnExecution(second);
                runtime.onBeliefAfterSettlement(tick);
                runtime.beliefRuntime().queueOwnExecution(current);
                return null;
            });

            assertTrue(runtime.beliefRuntime().hasEverRequestedDepthV2());
            var activeState = source.captureLaoWangExactContinuationState();
            assertEquals(List.of(current), activeState.beliefState().currentTickQueue());
            assertEquals(List.of(first, second), activeState.beliefState().nextTickQueue());
            assertTrue(activeState.modelDepthV2EverEnabled());
            assertTrue(activeState.actorDepthV2EverRequested());
            assertFalse(activeState.goalShadowActive());

            detached.markDetachedSession();
            var detachedBeforeRejectedRestore = detached.captureLaoWangExactContinuationState();
            var wrongTickState = new StockMainAction.model.agent.LaoWangRuntime.ContinuationState(
                    activeState.version(), activeState.simulationTick() + 1,
                    activeState.modelDepthV2EverEnabled(),
                    activeState.actorDepthV2EverRequested(), activeState.runtimeMode(),
                    activeState.compatibilityGoalHandoffActive(), activeState.beliefState(),
                    activeState.compatibilityState(), activeState.goalAwareState(),
                    activeState.lifecycleState(), activeState.supportState(),
                    activeState.goalShadowActive(), activeState.loadedV1OriginGuarded());
            try {
                detached.restoreDetachedLaoWangExactContinuation(wrongTickState);
                fail("a mismatched detached tick must be rejected");
            } catch (IllegalStateException expected) {
                // expected
            }
            assertEquals(detachedBeforeRejectedRestore,
                    detached.captureLaoWangExactContinuationState());

            detached.restoreDetachedLaoWangExactContinuation(activeState);
            assertEquals(activeState, detached.captureLaoWangExactContinuationState());
            assertFalse("the V2 no-save gate must stay closed",
                    detached.isSnapshotCaptureSupported());
            try {
                activeState.beliefState().nextTickQueue().clear();
                fail("captured execution queues must be immutable");
            } catch (UnsupportedOperationException expected) {
                // expected
            }

            adoptLiveGoal(source);
            source.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.BELIEF_OFF);
            source.runSimulationTick();

            assertTrue(source.getLaoWangRuntime().isCompatibilityGoalHandoffActive());
            var offState = source.captureLaoWangExactContinuationState();
            assertEquals(BeliefRuntimeMode.BELIEF_OFF, offState.beliefState().activeMode());
            assertTrue(offState.compatibilityGoalHandoffActive());
            offDetached.restoreDetachedCoreState(source.getTimeStep(), 0, null);
            offDetached.markDetachedSession();
            offDetached.restoreDetachedLaoWangExactContinuation(offState);
            assertEquals(offState, offDetached.captureLaoWangExactContinuationState());
            assertFalse(offDetached.isSnapshotCaptureSupported());
        }
    }

    @Test
    public void v2OffHandoffRequiresDetachedTargetAndRoundTripsExactly() {
        try (StockMarketModel source = new StockMarketModel(20261106L, CLOCK);
                StockMarketModel attachedTarget = new StockMarketModel(20261106L, CLOCK);
                StockMarketModel detachedTarget = StockMarketModel.createRestoreCandidate(
                        20261106L, CLOCK)) {
            source.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            attachedTarget.setLaoWangBeliefRuntimeMode(
                    BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            source.runSimulationTick();
            attachedTarget.runSimulationTick();

            adoptLiveGoal(source);
            source.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.BELIEF_OFF);
            attachedTarget.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.BELIEF_OFF);
            source.runSimulationTick();
            attachedTarget.runSimulationTick();

            var offState = source.captureLaoWangExactContinuationState();
            assertTrue(offState.compatibilityGoalHandoffActive());
            var attachedBefore = attachedTarget.captureLaoWangExactContinuationState();
            try {
                attachedTarget.restoreDetachedLaoWangExactContinuation(offState);
                fail("an attached session must not accept detached actor state");
            } catch (IllegalStateException expected) {
                // expected
            }
            assertEquals(attachedBefore,
                    attachedTarget.captureLaoWangExactContinuationState());

            detachedTarget.restoreDetachedCoreState(source.getTimeStep(), 0, null);
            detachedTarget.markDetachedSession();
            detachedTarget.restoreDetachedLaoWangExactContinuation(offState);
            assertEquals(offState, detachedTarget.captureLaoWangExactContinuationState());
            assertFalse("the V2 no-save gate must stay closed",
                    detachedTarget.isSnapshotCaptureSupported());
        }
    }

    @Test
    public void directActorRequestKeepsTheTwoV2LatchesIndependent() {
        try (StockMarketModel source = new StockMarketModel(20261105L, CLOCK);
                StockMarketModel detached = StockMarketModel.createRestoreCandidate(
                        20261105L, CLOCK)) {
            source.getLaoWangRuntime().requestBeliefMode(
                    BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            source.runSimulationTick();

            var state = source.captureLaoWangExactContinuationState();
            assertFalse(state.modelDepthV2EverEnabled());
            assertTrue(state.actorDepthV2EverRequested());
            detached.restoreDetachedCoreState(source.getTimeStep(), 0, null);
            detached.markDetachedSession();
            detached.restoreDetachedLaoWangExactContinuation(state);
            assertEquals(state, detached.captureLaoWangExactContinuationState());
            assertFalse("either sticky latch must keep the save gate closed",
                    detached.isSnapshotCaptureSupported());
        }
    }

    private static void adoptLiveGoal(StockMarketModel model) {
        var runtime = model.getLaoWangRuntime();
        model.withSessionLifecycle(() -> {
            var account = runtime.owner().getAccount().snapshot();
            int tick = model.getTimeStep();
            AgentGoal goal = new AgentGoal("actor.lao_wang.goal.1", "actor.lao_wang",
                    model.getStock().getName(), GoalType.BUILD_POSITION,
                    Math.toIntExact(account.totalStocks()), 1, GoalState.ACTIVE,
                    tick, tick, tick, "continuation-fixture");
            GoalProgress progress = runtime.goalPolicy().evaluateProgress(goal, account);
            runtime.goalAwareRuntimeForVerification().adoptCompatibilityGoal(
                    goal, progress, List.of(goal), tick);
            return null;
        });
    }

    private static OwnExecutionObservation observation(
            long tick, OwnExecutionKind kind, ObservedOrderSide side, double price) {
        return new OwnExecutionObservation(tick, kind, side, ObservedOrderType.LIMIT,
                price, 1, kind != OwnExecutionKind.REJECTED, "continuation-test");
    }
}
