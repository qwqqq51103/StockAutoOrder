package StockMainAction.persistence;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.Schema2SnapshotValidationBridge;
import StockMainAction.model.agent.LaoWangBeliefRuntime;
import StockMainAction.model.agent.LaoWangRuntime;
import StockMainAction.model.agent.LaoWangRuntimeSupport;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.ObservedOrderType;
import StockMainAction.model.belief.OwnExecutionKind;
import StockMainAction.model.belief.OwnExecutionObservation;
import StockMainAction.model.core.ExecutionResult;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderSubmissionResult;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.StrategyExecutionResult;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import StockMainAction.persistence.snapshot.GameSessionSnapshot.LaoWangDepthV2Continuation;
import StockMainAction.persistence.snapshot.GameSessionSnapshotFingerprint;
import StockMainAction.persistence.validation.GameSessionSnapshotValidator;
import StockMainAction.persistence.restore.Schema2RestoreValidationBridge;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.Test;

/** Schema-1 fingerprint freeze and schema-2 exact actor DTO checks. */
public class GameSessionSnapshotDepthV2FingerprintTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);
    private static final String V1_GOLDEN =
            "67e5df2a613f1afa6e4ecf96504286b3913ce55e32782ac91ab1a1e1bb1cc68e";

    @Test
    public void schemaOneFingerprintMatchesFrozenFixture() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            GameSessionSnapshot snapshot = model.captureSnapshot();
            assertEquals(V1_GOLDEN, snapshot.semanticFingerprint());
            assertEquals(V1_GOLDEN, GameSessionSnapshotFingerprint.continuationFingerprint(snapshot));
        }
    }

    @Test
    public void extensionIsRequiredOnlyForSchemaTwoAndRequiredValuesAreChecked() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            GameSessionSnapshot v1 = model.captureSnapshot();
            state(model);
            GameSessionSnapshot schema2Base = Schema2SnapshotValidationBridge.capture(model);
            LaoWangRuntime.ContinuationState state = schema2Base.laoWangDepthV2Continuation().state();
            LaoWangDepthV2Continuation extension = extension(schema2Base, state);
            expectFailure(() -> snapshot(v1, 2, null));
            expectFailure(() -> snapshot(v1, 1, extension));
            expectFailure(() -> new LaoWangDepthV2Continuation(9, "actor.lao_wang", "T", state));
            expectFailure(() -> new LaoWangDepthV2Continuation(1, " ", "T", state));
            expectFailure(() -> new LaoWangDepthV2Continuation(1, "actor.lao_wang", "T", null));
            assertTrue(GameSessionSnapshotValidator.isValid(snapshot(schema2Base, 2, extension)));
        }
    }

    @Test
    public void validatorRejectsWrongOwnerSymbolTickAndMissingLatch() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            GameSessionSnapshot v1 = model.captureSnapshot();
            LaoWangRuntime.ContinuationState state = state(model);
            assertFalse(GameSessionSnapshotValidator.isValid(snapshot(v1, 2,
                    new LaoWangDepthV2Continuation(1, "actor.someone_else", v1.world().symbol(), state))));
            assertFalse(GameSessionSnapshotValidator.isValid(snapshot(v1, 2,
                    new LaoWangDepthV2Continuation(1, LaoWangRuntime.ACTOR_ID, "WRONG", state))));
            var wrongTick = copyState(state, state.simulationTick() + 1,
                    state.modelDepthV2EverEnabled(), state.actorDepthV2EverRequested(),
                    state.beliefState(), state.supportState());
            assertFalse(GameSessionSnapshotValidator.isValid(snapshot(v1, 2, extension(v1, wrongTick))));
            var unlatchedBelief = copyBelief(state.beliefState(), List.of(), false);
            var unlatched = copyState(state, state.simulationTick(), false, false,
                    unlatchedBelief, state.supportState());
            assertFalse(GameSessionSnapshotValidator.isValid(snapshot(v1, 2, extension(v1, unlatched))));
            var modelOnly = copyState(state, state.simulationTick(), true, false,
                    unlatchedBelief, state.supportState());
            assertFalse(GameSessionSnapshotValidator.isValid(
                    snapshot(v1, 2, extension(v1, modelOnly))));
        }
    }

    @Test
    public void validatorRejectsConflictingLegacyBeliefProjection() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            GameSessionSnapshot source = Schema2SnapshotValidationBridge.capture(model);
            var goalBelief = source.goalBeliefRisk().stream()
                    .filter(item -> LaoWangRuntime.ACTOR_ID.equals(item.actorId()))
                    .findFirst().orElseThrow();
            var belief = goalBelief.beliefRuntime();
            var inconsistentBelief = new GameSessionSnapshot.BeliefRuntimeSnapshot(
                    belief.activeMode(), belief.requestedMode(), belief.lastObservationTick(),
                    belief.lastUpdateTick(), belief.updateCount() + 1, belief.duplicateUpdateCount(),
                    belief.beliefs(), belief.currentTickQueue(), belief.nextTickQueue(),
                    belief.traceFingerprints());
            var inconsistentProjection = new GameSessionSnapshot.GoalBeliefRiskSnapshot(
                    goalBelief.actorId(), goalBelief.activeMode(), goalBelief.actualGoal(),
                    goalBelief.terminalGoal(), goalBelief.goalHistory(), goalBelief.goalEvidence(),
                    inconsistentBelief, goalBelief.risk(), goalBelief.pendingGoal());
            var projections = source.goalBeliefRisk().stream()
                    .map(item -> LaoWangRuntime.ACTOR_ID.equals(item.actorId())
                            ? inconsistentProjection : item).toList();
            var invalid = new GameSessionSnapshot(source.schemaVersion(), source.metadata(),
                    source.session(), source.world(), source.marketAnalyzer(), source.candle(),
                    source.orderBook(), source.accounts(), source.transactionJournal(), source.rng(),
                    source.events(), source.identities(), source.actorRuntimes(), projections,
                    source.pendingObservations(), source.laoWangDepthV2Continuation());
            assertFalse(GameSessionSnapshotValidator.isValid(invalid));
        }
    }

    @Test
    public void fingerprintTracksExactQueueOrderAndNestedState() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            GameSessionSnapshot v1 = model.captureSnapshot();
            LaoWangRuntime.ContinuationState state = state(model);
            var first = observation("first", 1);
            var second = observation("second", 2);
            var a = withQueue(state, List.of(first, second));
            var b = withQueue(state, List.of(second, first));
            var c = withQueue(state, List.of(first, first));
            assertFingerprintsDiffer(snapshot(v1, 2, extension(v1, a)),
                    snapshot(v1, 2, extension(v1, b)));
            assertFingerprintsDiffer(snapshot(v1, 2, extension(v1, a)),
                    snapshot(v1, 2, extension(v1, c)));
            var differentLatch = copyState(a, a.simulationTick(), !a.modelDepthV2EverEnabled(),
                    a.actorDepthV2EverRequested(), a.beliefState(), a.supportState());
            assertFingerprintsDiffer(snapshot(v1, 2, extension(v1, a)),
                    snapshot(v1, 2, extension(v1, differentLatch)));
        }
    }

    @Test
    public void extensionRetainsDetachedImmutableQueue() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            GameSessionSnapshot v1 = model.captureSnapshot();
            var original = new ArrayList<>(List.of(observation("first", 1), observation("second", 2)));
            var state = withQueue(state(model), original);
            var snapshot = snapshot(v1, 2, extension(v1, state));
            String fingerprint = snapshot.semanticFingerprint();
            original.clear();
            assertEquals(2, snapshot.laoWangDepthV2Continuation().state().beliefState()
                    .currentTickQueue().size());
            expectFailure(() -> snapshot.laoWangDepthV2Continuation().state().beliefState()
                    .currentTickQueue().clear());
            assertEquals(fingerprint, snapshot.semanticFingerprint());
        }
    }

    @Test
    public void schemaTwoExcludesOnlyDiagnosticSubmissionIdButIncludesOtherFields() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            GameSessionSnapshot v1 = model.captureSnapshot();
            var state = state(model);
            var a = withExecution(state, "id-a", true, 1, 1);
            var b = withExecution(state, "id-b", true, 1, 1);
            var acceptedChanged = withExecution(state, "id-a", false, 1, 1);
            var intentChanged = withExecution(state, "id-a", true, 2, 1);
            var executionChanged = withExecution(state, "id-a", true, 1, 0);
            var absentSubmission = withExecution(state, null, true, 1, 1);
            var sa = snapshot(v1, 2, extension(v1, a));
            var sb = snapshot(v1, 2, extension(v1, b));
            assertEquals(sa.semanticFingerprint(), sb.semanticFingerprint());
            assertEquals(GameSessionSnapshotFingerprint.continuationFingerprint(sa),
                    GameSessionSnapshotFingerprint.continuationFingerprint(sb));
            for (var changed : List.of(acceptedChanged, intentChanged, executionChanged, absentSubmission)) {
                assertFingerprintsDiffer(sa, snapshot(v1, 2, extension(v1, changed)));
            }
            assertNotEquals(a.supportState().snapshot().lastExecution().result().submission().orderId(),
                    b.supportState().snapshot().lastExecution().result().submission().orderId());
        }
    }

    @Test
    public void detachedRecaptureChecksExactDiagnosticIdOutsideFingerprint() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            state(model);
            GameSessionSnapshot base = Schema2SnapshotValidationBridge.capture(model);
            var original = base.laoWangDepthV2Continuation().state();
            var withIdA = withExecution(original, "diagnostic-id-a", true, 1, 1);
            var withIdB = withExecution(original, "diagnostic-id-b", true, 1, 1);
            GameSessionSnapshot sourceA = snapshot(base, 2, extension(base, withIdA));
            GameSessionSnapshot sourceB = snapshot(base, 2, extension(base, withIdB));
            assertEquals(sourceA.semanticFingerprint(), sourceB.semanticFingerprint());

            try (var detached = Schema2RestoreValidationBridge.restore(sourceA, CLOCK)) {
                try {
                    Schema2RestoreValidationBridge.verifyRecapture(detached, sourceB);
                    fail("raw diagnostic ID mismatch must be checked outside the fingerprint");
                } catch (IllegalStateException expected) {
                    assertTrue(expected.getMessage().contains("validation failed"));
                }
            }
        }
    }

    @Test
    public void schemaTwoSemanticFingerprintDoesNotDependOnWorkingOrderUuid() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            GameSessionSnapshot v1 = model.captureSnapshot();
            var state = state(model);
            var a = withOrder(snapshot(v1, 2, extension(v1, state)), "id-a");
            var b = withOrder(snapshot(v1, 2, extension(v1, state)), "id-b");
            assertEquals(a.semanticFingerprint(), b.semanticFingerprint());
            assertEquals(GameSessionSnapshotFingerprint.continuationFingerprint(a),
                    GameSessionSnapshotFingerprint.continuationFingerprint(b));
            assertNotEquals(withOrder(v1, "id-a").semanticFingerprint(),
                    withOrder(v1, "id-b").semanticFingerprint());
        }
    }

    @Test
    public void schemaTwoFingerprintsPreserveOrderSequenceToTrackingValues() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            state(model);
            model.runSimulationTick();
            var buyer = model.getRetailInvestors().get(0);
            var first = model.getOrderBook().createLimitOrder(OrderSide.BUY, 8.0, 1, buyer);
            var second = model.getOrderBook().createLimitOrder(OrderSide.BUY, 8.0, 1, buyer);
            assertTrue(model.getOrderBook().submitBuyOrderResult(first, model.getStock().getPrice()).accepted());
            assertTrue(model.getOrderBook().submitBuyOrderResult(second, model.getStock().getPrice()).accepted());
            GameSessionSnapshot source = Schema2SnapshotValidationBridge.capture(model);
            var firstOrder = source.orderBook().workingOrders().stream()
                    .filter(order -> first.getId().equals(order.orderId())).findFirst().orElseThrow();
            var secondOrder = source.orderBook().workingOrders().stream()
                    .filter(order -> second.getId().equals(order.orderId())).findFirst().orElseThrow();
            assertEquals(firstOrder.ownerId(), secondOrder.ownerId());
            String a = firstOrder.orderId();
            String b = secondOrder.orderId();
            GameSessionSnapshot original = withTrackedOrders(source, firstOrder.ownerId(),
                    Map.of(a, 10L, b, 20L), Map.of(a, 0L, b, 1L));
            GameSessionSnapshot swappedAges = withTrackedOrders(source, firstOrder.ownerId(),
                    Map.of(a, 20L, b, 10L), Map.of(a, 0L, b, 1L));
            GameSessionSnapshot swappedTicks = withTrackedOrders(source, firstOrder.ownerId(),
                    Map.of(a, 10L, b, 20L), Map.of(a, 1L, b, 0L));
            GameSessionSnapshotValidator.validate(original);
            GameSessionSnapshotValidator.validate(swappedAges);
            GameSessionSnapshotValidator.validate(swappedTicks);
            assertFingerprintsDiffer(original, swappedAges);
            assertFingerprintsDiffer(original, swappedTicks);
            expectFailure(() -> withTrackedOrders(source, firstOrder.ownerId(),
                    Map.of("orphan", 10L), Map.of()).semanticFingerprint());
            var orphan = withOrphanTracker(source);
            try {
                GameSessionSnapshotValidator.validate(orphan);
                fail("an orphan order tracker must be rejected before restore");
            } catch (StockMainAction.persistence.capture.SnapshotCaptureException expected) {
                assertTrue(expected.getMessage().contains("working order"));
            }
        }
    }

    private static GameSessionSnapshot withOrphanTracker(GameSessionSnapshot source) {
        var owner = source.actorRuntimes().get(0);
        var previous = owner.continuation();
        var continuation = new GameSessionSnapshot.ActorContinuationSnapshot(Map.of("orphan", 10L),
                previous.managedOrderPlacementTicks(), previous.orderManagementCounter(),
                previous.nextEventTick(), previous.targetReferencePrice(), previous.marketBehavior(),
                previous.botStrategy());
        var replacement = new GameSessionSnapshot.ActorRuntimeSnapshot(owner.actorId(), owner.family(),
                owner.accountId(), owner.activeMode(), owner.decisionCycleCount(), owner.currentGoalId(),
                owner.lastTradeTick(), owner.lastOrderTick(), owner.cooldownRemainingTicks(), owner.phase(),
                owner.phaseTicks(), owner.manualLock(), owner.averageCostPrice(), owner.realizedPnl(),
                owner.peakReference(), owner.consecutiveLosses(), owner.counters(), continuation);
        var runtimes = new ArrayList<>(source.actorRuntimes());
        runtimes.set(0, replacement);
        return new GameSessionSnapshot(source.schemaVersion(), source.metadata(), source.session(),
                source.world(), source.marketAnalyzer(), source.candle(), source.orderBook(), source.accounts(),
                source.transactionJournal(), source.rng(), source.events(), source.identities(), runtimes,
                source.goalBeliefRisk(), source.pendingObservations(), source.laoWangDepthV2Continuation());
    }

    private static GameSessionSnapshot withTrackedOrders(GameSessionSnapshot source, String ownerId,
            Map<String, Long> ages, Map<String, Long> ticks) {
        var owner = source.actorRuntimes().stream()
                .filter(runtime -> ownerId.equals(runtime.actorId())).findFirst().orElseThrow();
        var previous = owner.continuation();
        var continuation = new GameSessionSnapshot.ActorContinuationSnapshot(ages, ticks,
                previous.orderManagementCounter(), previous.nextEventTick(), previous.targetReferencePrice(),
                previous.marketBehavior(), previous.botStrategy());
        var replacement = new GameSessionSnapshot.ActorRuntimeSnapshot(owner.actorId(), owner.family(),
                owner.accountId(), owner.activeMode(), owner.decisionCycleCount(), owner.currentGoalId(),
                owner.lastTradeTick(), owner.lastOrderTick(), owner.cooldownRemainingTicks(), owner.phase(),
                owner.phaseTicks(), owner.manualLock(), owner.averageCostPrice(), owner.realizedPnl(),
                owner.peakReference(), owner.consecutiveLosses(), owner.counters(), continuation);
        List<GameSessionSnapshot.ActorRuntimeSnapshot> runtimes = new ArrayList<>(source.actorRuntimes());
        runtimes.set(runtimes.indexOf(owner), replacement);
        return new GameSessionSnapshot(source.schemaVersion(), source.metadata(), source.session(),
                source.world(), source.marketAnalyzer(), source.candle(), source.orderBook(), source.accounts(),
                source.transactionJournal(), source.rng(), source.events(), source.identities(), runtimes,
                source.goalBeliefRisk(), source.pendingObservations(), source.laoWangDepthV2Continuation());
    }

    private static LaoWangRuntime.ContinuationState state(StockMarketModel model) {
        model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
        return model.captureLaoWangExactContinuationState();
    }

    private static LaoWangDepthV2Continuation extension(
            GameSessionSnapshot v1, LaoWangRuntime.ContinuationState state) {
        return new LaoWangDepthV2Continuation(1, LaoWangRuntime.ACTOR_ID, v1.world().symbol(), state);
    }

    private static GameSessionSnapshot snapshot(GameSessionSnapshot source, int schema,
            LaoWangDepthV2Continuation extension) {
        return new GameSessionSnapshot(schema, source.metadata(), source.session(), source.world(),
                source.marketAnalyzer(), source.candle(), source.orderBook(), source.accounts(),
                source.transactionJournal(), source.rng(), source.events(), source.identities(),
                source.actorRuntimes(), source.goalBeliefRisk(), source.pendingObservations(), extension);
    }

    private static GameSessionSnapshot withOrder(GameSessionSnapshot source, String id) {
        var book = source.orderBook();
        var order = new GameSessionSnapshot.WorkingOrderSnapshot(id, "owner", "account",
                source.world().symbol(), "BUY", "LIMIT", 10.0, 1, 1, "OPEN", 1, 0,
                0, "CASH", 1000, false);
        return new GameSessionSnapshot(source.schemaVersion(), source.metadata(), source.session(),
                source.world(), source.marketAnalyzer(), source.candle(),
                new GameSessionSnapshot.OrderBookSnapshot(book.matchingMode(), book.maxMarketSlippageRatio(),
                        1, List.of(order)), source.accounts(), source.transactionJournal(), source.rng(),
                source.events(), source.identities(), source.actorRuntimes(), source.goalBeliefRisk(),
                source.pendingObservations(), source.laoWangDepthV2Continuation());
    }

    private static OwnExecutionObservation observation(String reason, int volume) {
        return new OwnExecutionObservation(0, OwnExecutionKind.ACCEPTED, ObservedOrderSide.BUY,
                ObservedOrderType.LIMIT, 10.0, volume, true, reason);
    }

    private static LaoWangRuntime.ContinuationState withQueue(
            LaoWangRuntime.ContinuationState state, List<OwnExecutionObservation> queue) {
        return copyState(state, state.simulationTick(), state.modelDepthV2EverEnabled(),
                state.actorDepthV2EverRequested(), copyBelief(state.beliefState(), queue,
                        state.beliefState().depthV2EverRequested()), state.supportState());
    }

    private static LaoWangBeliefRuntime.RuntimeState copyBelief(LaoWangBeliefRuntime.RuntimeState state,
            List<OwnExecutionObservation> queue, boolean everRequested) {
        return new LaoWangBeliefRuntime.RuntimeState(state.activeMode(), state.requestedMode(),
                state.lastObservationTick(), state.lastUpdateTick(), state.updateCount(),
                state.duplicateUpdateCount(), state.currentView(), queue, state.nextTickQueue(),
                state.trace(), everRequested, state.engineContinuation(), state.lastEvidence());
    }

    private static LaoWangRuntime.ContinuationState copyState(LaoWangRuntime.ContinuationState state,
            long tick, boolean modelLatch, boolean actorLatch, LaoWangBeliefRuntime.RuntimeState belief,
            LaoWangRuntimeSupport.ContinuationState support) {
        return new LaoWangRuntime.ContinuationState(state.version(), tick, modelLatch, actorLatch,
                state.runtimeMode(), state.compatibilityGoalHandoffActive(), belief, state.compatibilityState(),
                state.goalAwareState(), state.lifecycleState(), support, state.goalShadowActive(),
                state.loadedV1OriginGuarded());
    }

    private static LaoWangRuntime.ContinuationState withExecution(LaoWangRuntime.ContinuationState state,
            String orderId, boolean accepted, int intentVolume, int filledVolume) {
        var old = state.supportState().snapshot();
        var submission = orderId == null ? null : new OrderSubmissionResult(orderId, accepted, "result");
        var result = new StrategyExecutionResult(accepted, submission,
                new ExecutionResult(1, filledVolume, 10.0, 10.0, "result"), "result");
        var execution = new LaoWangRuntimeSupport.ExecutionTrace(0,
                OrderIntent.limit(OrderSide.BUY, intentVolume, 10.0, "intent"), result, null);
        var replacement = new LaoWangRuntimeSupport.Snapshot(old.actorAgentId(), old.aggressiveOpportunity(),
                old.sourceEvaluations(), old.gateBlocks(), old.executionAttempts(), old.acceptedExecutions(),
                old.rejectedExecutions(), old.holdDecisions(), old.waitDecisions(), old.allowedDecisions(),
                old.riskOverrideDecisions(), old.lastDecision(), execution, old.lastAccountObservation(),
                old.lastOpenOrderObservation(), old.lastGoalProgress());
        var support = new LaoWangRuntimeSupport.ContinuationState(state.supportState().version(),
                replacement, state.supportState().lastSourceEvaluationTick());
        return copyState(state, state.simulationTick(), state.modelDepthV2EverEnabled(),
                state.actorDepthV2EverRequested(), state.beliefState(), support);
    }

    private static void assertFingerprintsDiffer(GameSessionSnapshot left, GameSessionSnapshot right) {
        assertNotEquals(left.semanticFingerprint(), right.semanticFingerprint());
        assertNotEquals(GameSessionSnapshotFingerprint.continuationFingerprint(left),
                GameSessionSnapshotFingerprint.continuationFingerprint(right));
    }

    private static void expectFailure(Runnable action) {
        try {
            action.run();
            fail("expected input to be rejected");
        } catch (IllegalArgumentException | NullPointerException | UnsupportedOperationException expected) {
            // expected
        }
    }
}
