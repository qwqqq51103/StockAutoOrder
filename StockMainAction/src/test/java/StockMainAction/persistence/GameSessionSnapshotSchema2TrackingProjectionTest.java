package StockMainAction.persistence;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.RetailInvestorAI;
import StockMainAction.model.Schema2SnapshotValidationBridge;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.strategy.OrderAgeTracker;
import StockMainAction.persistence.capture.SnapshotCaptureException;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.codec.SaveCodecException;
import StockMainAction.persistence.codec.Schema2CodecValidationBridge;
import StockMainAction.persistence.repository.SaveId;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import StockMainAction.persistence.restore.Schema2RestoreValidationBridge;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

/** D2.2 coverage for the schema-2 same-cut order-tracking projection. */
public class GameSessionSnapshotSchema2TrackingProjectionTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);
    @Test
    public void schemaTwoRejectsOrphansWithoutMutatingLiveOwners() throws Exception {
        GameSessionSaveCodec codec = new GameSessionSaveCodec();
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            RetailInvestorAI retail = model.getRetailInvestors().get(0);
            Order filled = model.getOrderBook().createLimitOrder(OrderSide.BUY, 9.50, 1, retail);
            Order active = model.getOrderBook().createLimitOrder(OrderSide.BUY, 9.40, 1, retail);
            assertTrue(model.getOrderBook().submitBuyOrderResult(
                    filled, model.getStock().getPrice()).accepted());
            assertTrue(model.getOrderBook().submitBuyOrderResult(
                    active, model.getStock().getPrice()).accepted());
            OrderAgeTracker ageTracker = orderAgeTracker(retail);
            ageTracker.track(active.getId());
            ageTracker.track(filled.getId());
            botOrderTicks(retail).put(active.getId(), 0);
            botOrderTicks(retail).put(filled.getId(), 0);
            Order execution = Order.createLimitSellOrder(
                    9.50, 1, model.getMarketMakers().get(0));
            assertTrue(model.getOrderBook().submitSellOrderResult(execution,
                    model.getStock().getPrice()).accepted());
            model.getOrderBook().processOrders(model.getStock());
            assertEquals(OrderStatus.FILLED, filled.getStatus());
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            assertFalse(model.isSnapshotCaptureSupported());
            assertTrue(model.hasLaoWangDepthV2EverBeenEnabled());

            Map<String, Long> liveAgesBefore = retail.captureOrderAgesForSnapshot(CLOCK.millis());
            Map<String, Long> livePlacementsBefore = retail.captureBotOrderTicksForSnapshot();
            try {
                Schema2SnapshotValidationBridge.capture(model);
                fail("schema-2 capture must fail closed when a tracker has no working order");
            } catch (SnapshotCaptureException expected) {
                assertEquals(SnapshotCaptureException.Code.INVALID_LIVE_STATE, expected.code());
            }
            assertEquals(liveAgesBefore, retail.captureOrderAgesForSnapshot(CLOCK.millis()));
            assertEquals(livePlacementsBefore, retail.captureBotOrderTicksForSnapshot());

            ageTracker.remove(filled.getId());
            botOrderTicks(retail).remove(filled.getId());
            Map<String, Long> liveAgesAfterCleanup = retail.captureOrderAgesForSnapshot(CLOCK.millis());
            Map<String, Long> livePlacementsAfterCleanup = retail.captureBotOrderTicksForSnapshot();
            GameSessionSnapshot snapshot = Schema2SnapshotValidationBridge.capture(model);
            String actorId = snapshot.identities().stream()
                    .filter(identity -> retail.getTraderID().equals(identity.legacyTraderId()))
                    .map(GameSessionSnapshot.IdentitySnapshot::actorId)
                    .findFirst().orElseThrow();
            var continuation = snapshot.actorRuntimes().stream()
                    .filter(runtime -> actorId.equals(runtime.actorId()))
                    .findFirst().orElseThrow().continuation();

            assertEquals(Map.of(active.getId(), 0L), continuation.trackedOrderAgesMillis());
            assertEquals(Map.of(active.getId(), 0L), continuation.managedOrderPlacementTicks());
            assertTrue(liveAgesBefore.containsKey(filled.getId()));
            assertTrue(livePlacementsBefore.containsKey(filled.getId()));
            assertEquals(liveAgesAfterCleanup, retail.captureOrderAgesForSnapshot(CLOCK.millis()));
            assertEquals(livePlacementsAfterCleanup, retail.captureBotOrderTicksForSnapshot());

            byte[] encoded = Schema2CodecValidationBridge.encode(codec, snapshot,
                    SaveId.of("v2-tracking"), CLOCK.instant()).bytes();
            try {
                Schema2CodecValidationBridge.decode(codec,
                        Schema2CodecValidationBridge.corruptNestedField(
                                codec, encoded, "schema2TrackingOrphan"));
                fail("schema-2 DTO validation must still reject an orphan tracking key");
            } catch (SaveCodecException expected) {
                assertEquals(SaveCodecException.Code.INVALID_SNAPSHOT, expected.code());
            }

            RetailInvestorAI foreignRetail = model.getRetailInvestors().get(1);
            Order foreign = model.getOrderBook().createLimitOrder(
                    OrderSide.BUY, 8.00, 1, foreignRetail);
            assertTrue(model.getOrderBook().submitBuyOrderResult(
                    foreign, model.getStock().getPrice()).accepted());
            ageTracker.track(foreign.getId());
            Map<String, Long> rawAgesBeforeForeignRejection = rawOrderAgeTimes(ageTracker);
            Map<String, Integer> rawPlacementsBeforeForeignRejection =
                    new HashMap<>(botOrderTicks(retail));
            try {
                Schema2SnapshotValidationBridge.capture(model);
                fail("tracking an existing foreign order must fail capture");
            } catch (SnapshotCaptureException expected) {
                assertEquals(SnapshotCaptureException.Code.INVALID_LIVE_STATE, expected.code());
            }
            assertEquals(rawAgesBeforeForeignRejection, rawOrderAgeTimes(ageTracker));
            assertEquals(rawPlacementsBeforeForeignRejection, botOrderTicks(retail));
            assertFalse(model.getOrderBook().getBuyOrders().isEmpty());
        }
    }

    @Test
    public void schemaTwoPreservesIdKeyedTrackingWhenTerminalOrderIdIsReused() throws Exception {
        MutableClock sourceClock = new MutableClock(1_000L);
        GameSessionSaveCodec codec = new GameSessionSaveCodec();
        String terminalAId;
        String workingBId;
        GameSessionSnapshot terminalASnapshot;
        try (StockMarketModel model = new StockMarketModel(43L, sourceClock)) {
            RetailInvestorAI retail = model.getRetailInvestors().get(0);
            Order terminalA = model.getOrderBook().createLimitOrder(
                    OrderSide.BUY, 9.50, 1, retail);
            Order counterpart = model.getOrderBook().createLimitOrder(
                    OrderSide.SELL, 9.50, 1, model.getMarketMakers().get(0));
            assertTrue(model.getOrderBook().submitBuyOrderResult(
                    terminalA, model.getStock().getPrice()).accepted());
            assertTrue(model.getOrderBook().submitSellOrderResult(
                    counterpart, model.getStock().getPrice()).accepted());
            model.getOrderBook().processOrders(model.getStock());
            assertEquals(OrderStatus.FILLED, terminalA.getStatus());

            Order workingB = model.getOrderBook().createLimitOrder(
                    OrderSide.BUY, 9.40, 1, retail);
            assertTrue(model.getOrderBook().submitBuyOrderResult(
                    workingB, model.getStock().getPrice()).accepted());
            terminalAId = terminalA.getId();
            workingBId = workingB.getId();
            OrderAgeTracker tracker = orderAgeTracker(retail);
            tracker.track(workingBId);
            botOrderTicks(retail).put(workingBId, 0);
            sourceClock.setMillis(2_500L);

            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            GameSessionSnapshot captured = Schema2SnapshotValidationBridge.capture(model);
            terminalASnapshot = remapWorkingOrderAndTracking(
                    captured, workingBId, terminalAId);
        }

        byte[] bytes = Schema2CodecValidationBridge.encode(codec, terminalASnapshot,
                SaveId.of("v2-terminal-id-reuse"), CLOCK.instant()).bytes();
        GameSessionSnapshot decoded = Schema2CodecValidationBridge.decode(codec, bytes).snapshot();
        Clock restoreClock = Clock.fixed(Instant.ofEpochMilli(5_000L), ZoneOffset.UTC);
        try (var restored = Schema2RestoreValidationBridge.restore(decoded, restoreClock)) {
            assertEquals(Map.of(terminalAId, 1_500L),
                    Schema2RestoreValidationBridge.captureRetailOrderAges(restored, 5_000L));
            assertEquals(Map.of(terminalAId, 0L),
                    Schema2RestoreValidationBridge.captureRetailOrderPlacementTicks(restored));
            assertTrue(Schema2RestoreValidationBridge.isRetailOrderOlderThan(
                    restored, terminalAId, 1_000L));

            boolean restoredBStillActive = Schema2RestoreValidationBridge.manageRetailOrder(
                    restored, terminalAId, 5, 5);
            assertEquals(0, Schema2RestoreValidationBridge.captureRetailOrderPlacementTicks(restored).size());
            assertFalse(restoredBStillActive);
            assertTrue(decoded.orderBook().workingOrders().stream()
                    .anyMatch(order -> terminalAId.equals(order.orderId())));
        }
    }

    private static GameSessionSnapshot remapWorkingOrderAndTracking(
            GameSessionSnapshot snapshot, String workingOrderId, String reusedTerminalId) {
        List<GameSessionSnapshot.WorkingOrderSnapshot> workingOrders = snapshot.orderBook()
                .workingOrders().stream().map(order -> workingOrderId.equals(order.orderId())
                        ? new GameSessionSnapshot.WorkingOrderSnapshot(
                                reusedTerminalId, order.ownerId(), order.accountId(), order.symbol(),
                                order.side(), order.orderType(), order.price(), order.originalQuantity(),
                                order.remainingQuantity(), order.status(), order.sequence(),
                                order.logicalPlacementTick(), order.logicalAgeTicks(),
                                order.reservationKind(), order.reservedAmount(), order.simulation())
                        : order).toList();
        GameSessionSnapshot.OrderBookSnapshot orderBook = new GameSessionSnapshot.OrderBookSnapshot(
                snapshot.orderBook().matchingMode(), snapshot.orderBook().maxMarketSlippageRatio(),
                snapshot.orderBook().orderSequenceHighWater(), workingOrders);

        boolean[] remapped = {false};
        List<GameSessionSnapshot.ActorRuntimeSnapshot> actorRuntimes = snapshot.actorRuntimes()
                .stream().map(runtime -> {
                    var continuation = runtime.continuation();
                    if (!continuation.trackedOrderAgesMillis().containsKey(workingOrderId)
                            && !continuation.managedOrderPlacementTicks().containsKey(workingOrderId)) {
                        return runtime;
                    }
                    Map<String, Long> ages = remapKey(
                            continuation.trackedOrderAgesMillis(), workingOrderId, reusedTerminalId);
                    Map<String, Long> placements = remapKey(
                            continuation.managedOrderPlacementTicks(), workingOrderId, reusedTerminalId);
                    var remappedContinuation = new GameSessionSnapshot.ActorContinuationSnapshot(
                            ages, placements, continuation.orderManagementCounter(),
                            continuation.nextEventTick(), continuation.targetReferencePrice(),
                            continuation.marketBehavior(), continuation.botStrategy());
                    remapped[0] = true;
                    return new GameSessionSnapshot.ActorRuntimeSnapshot(
                            runtime.actorId(), runtime.family(), runtime.accountId(), runtime.activeMode(),
                            runtime.decisionCycleCount(), runtime.currentGoalId(), runtime.lastTradeTick(),
                            runtime.lastOrderTick(), runtime.cooldownRemainingTicks(), runtime.phase(),
                            runtime.phaseTicks(), runtime.manualLock(), runtime.averageCostPrice(),
                            runtime.realizedPnl(), runtime.peakReference(), runtime.consecutiveLosses(),
                            runtime.counters(), remappedContinuation);
                }).toList();
        if (!remapped[0] || workingOrders.stream().noneMatch(order ->
                reusedTerminalId.equals(order.orderId()))) {
            throw new AssertionError("fixture did not remap the active B order and its ID-keyed state");
        }
        return new GameSessionSnapshot(snapshot.schemaVersion(), snapshot.metadata(), snapshot.session(),
                snapshot.world(), snapshot.marketAnalyzer(), snapshot.candle(), orderBook,
                snapshot.accounts(), snapshot.transactionJournal(), snapshot.rng(), snapshot.events(),
                snapshot.identities(), actorRuntimes, snapshot.goalBeliefRisk(),
                snapshot.pendingObservations(), snapshot.laoWangDepthV2Continuation());
    }

    private static Map<String, Long> remapKey(
            Map<String, Long> source, String oldKey, String newKey) {
        Map<String, Long> result = new HashMap<>(source);
        Long value = result.remove(oldKey);
        if (value != null) result.put(newKey, value);
        return result;
    }

    private static OrderAgeTracker orderAgeTracker(RetailInvestorAI retail) throws Exception {
        Field field = RetailInvestorAI.class.getDeclaredField("orderAges");
        field.setAccessible(true);
        return (OrderAgeTracker) field.get(retail);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Long> rawOrderAgeTimes(OrderAgeTracker tracker) throws Exception {
        Field field = OrderAgeTracker.class.getDeclaredField("creationTimes");
        field.setAccessible(true);
        return new HashMap<>((Map<String, Long>) field.get(tracker));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Integer> botOrderTicks(RetailInvestorAI retail) throws Exception {
        Field field = RetailInvestorAI.class.getDeclaredField("botOrderTicks");
        field.setAccessible(true);
        return (Map<String, Integer>) field.get(retail);
    }

    private static final class MutableClock extends Clock {
        private long millis;
        private MutableClock(long millis) { this.millis = millis; }
        private void setMillis(long millis) { this.millis = millis; }
        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(millis); }
    }
}
