package StockMainAction.persistence;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.MarketBehavior;
import StockMainAction.model.RetailInvestorAI;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.agent.LaoWangRuntime;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.ObservedOrderType;
import StockMainAction.model.belief.OwnExecutionKind;
import StockMainAction.model.belief.OwnExecutionObservation;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderSide;
import StockMainAction.persistence.restore.GameSessionSnapshotRestoreService;
import StockMainAction.persistence.restore.SnapshotRestoreException;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** Restore-boundary rejection proof for malformed Phase 2F.2B snapshots. */
public class GameSessionSnapshotInvalidRestoreTest {
    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void duplicateSequenceAndSequenceAboveHighWaterAreRejected() {
        try (StockMarketModel live = new StockMarketModel(42L, FIXED_CLOCK)) {
            MarketBehavior seller = live.getMarketMakers().get(0);
            RetailInvestorAI buyer = live.getRetailInvestors().get(0);
            Order buy = live.getOrderBook().createLimitOrder(OrderSide.BUY, 8.0, 1, buyer);
            Order sell = live.getOrderBook().createLimitOrder(OrderSide.SELL, 12.0, 1, seller);
            assertTrue(live.getOrderBook().submitBuyOrderResult(buy, live.getStock().getPrice()).accepted());
            assertTrue(live.getOrderBook().submitSellOrderResult(sell, live.getStock().getPrice()).accepted());
            GameSessionSnapshot source = live.captureSnapshot();
            List<GameSessionSnapshot.WorkingOrderSnapshot> orders =
                    new ArrayList<>(source.orderBook().workingOrders());

            GameSessionSnapshot.WorkingOrderSnapshot first = orders.get(0);
            GameSessionSnapshot.WorkingOrderSnapshot second = orders.get(1);
            orders.set(1, copyWithSequence(second, first.sequence()));
            assertReject(replaceOrderBook(source, orders, source.orderBook().orderSequenceHighWater()),
                    SnapshotRestoreException.Code.INVALID_SNAPSHOT);

            orders.set(1, second);
            orders.set(0, copyWithSequence(first, source.orderBook().orderSequenceHighWater() + 1));
            assertReject(replaceOrderBook(source, orders, source.orderBook().orderSequenceHighWater()),
                    SnapshotRestoreException.Code.INVALID_SNAPSHOT);
        }
    }

    @Test
    public void missingRngStreamIsRejectedWithoutReturningDetachedWorld() {
        try (StockMarketModel live = new StockMarketModel(1001L, FIXED_CLOCK)) {
            GameSessionSnapshot source = live.captureSnapshot();
            assertTrue("fixture must contain more than one gameplay stream",
                    source.rng().streams().size() > 1);
            GameSessionSnapshot invalid = replaceRng(source,
                    new GameSessionSnapshot.RngSnapshot(source.rng().formatVersion(),
                            source.rng().streams().subList(0, source.rng().streams().size() - 1)));
            assertReject(invalid, SnapshotRestoreException.Code.RNG_MISMATCH);
        }
    }

    @Test
    public void unknownActorAndInvalidGoalOwnerAreRejected() {
        try (StockMarketModel live = new StockMarketModel(20260911L, FIXED_CLOCK)) {
            GameSessionSnapshot source = live.captureSnapshot();
            GameSessionSnapshot.IdentitySnapshot identity = source.identities().get(0);
            List<GameSessionSnapshot.IdentitySnapshot> identities = new ArrayList<>(source.identities());
            identities.set(0, new GameSessionSnapshot.IdentitySnapshot(
                    "actor.unknown", identity.accountId(), identity.family(),
                    identity.legacyTraderId(), identity.legacyTraderType(), identity.importantActor()));
            assertReject(replaceIdentities(source, identities),
                    SnapshotRestoreException.Code.INVALID_SNAPSHOT);

            GameSessionSnapshot.GoalBeliefRiskSnapshot goalState = source.goalBeliefRisk().get(0);
            List<GameSessionSnapshot.GoalBeliefRiskSnapshot> goalStates =
                    new ArrayList<>(source.goalBeliefRisk());
            goalStates.set(0, new GameSessionSnapshot.GoalBeliefRiskSnapshot(
                    "actor.unknown", goalState.activeMode(), goalState.actualGoal(),
                    goalState.terminalGoal(), goalState.goalHistory(), goalState.goalEvidence(),
                    goalState.beliefRuntime(), goalState.risk(), goalState.pendingGoal()));
            assertReject(replaceGoalBeliefRisk(source, goalStates),
                    SnapshotRestoreException.Code.INVALID_SNAPSHOT);
        }
    }

    @Test
    public void invalidPendingDeliveryTickIsRejectedBeforeDetachedWorldIsReturned() {
        try (StockMarketModel live = new StockMarketModel(987654L, FIXED_CLOCK)) {
            live.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.OBSERVE_ONLY);
            LaoWangRuntime runtime = live.getLaoWangRuntime();
            runtime.beliefRuntime().applyModeAtTick(0);
            runtime.beliefRuntime().queueOwnExecution(new OwnExecutionObservation(
                    0, OwnExecutionKind.SETTLED_FILL, ObservedOrderSide.BUY,
                    ObservedOrderType.LIMIT, 10.0, 1, true, "invalid-pending-fixture"));
            runtime.beliefRuntime().onAfterSettlement(0);
            GameSessionSnapshot source = live.captureSnapshot();
            GameSessionSnapshot.PendingObservationSnapshot pending = source.pendingObservations()
                    .stream().filter(value -> "actor.lao_wang".equals(value.actorId()))
                    .findFirst().orElseThrow();
            GameSessionSnapshot.PendingObservationSnapshot invalidPending =
                    new GameSessionSnapshot.PendingObservationSnapshot(
                            pending.actorId(), pending.sourceIdentity(), pending.sourceTick(),
                            pending.sourceTick(), pending.kind(), pending.side(), pending.orderType(),
                            pending.price(), pending.quantity(), pending.accepted(), pending.semantic());
            List<GameSessionSnapshot.PendingObservationSnapshot> pendingValues =
                    new ArrayList<>(source.pendingObservations());
            pendingValues.set(pendingValues.indexOf(pending), invalidPending);
            assertReject(replacePendingObservations(source, pendingValues),
                    SnapshotRestoreException.Code.INVALID_SNAPSHOT);
        }
    }

    @Test
    public void v2BeliefModesAreRejectedBeforeDetachedRestore() {
        try (StockMarketModel live = new StockMarketModel(20261106L, FIXED_CLOCK)) {
            GameSessionSnapshot source = live.captureSnapshot();
            GameSessionSnapshot.GoalBeliefRiskSnapshot laoWang = source.goalBeliefRisk().stream()
                    .filter(value -> "actor.lao_wang".equals(value.actorId()))
                    .findFirst().orElseThrow();
            GameSessionSnapshot.BeliefRuntimeSnapshot belief = laoWang.beliefRuntime();

            assertReject(withBeliefMode(source, laoWang,
                    new GameSessionSnapshot.BeliefRuntimeSnapshot(
                            "GOAL_AWARE_DEPTH_V2", belief.requestedMode(),
                            belief.lastObservationTick(), belief.lastUpdateTick(),
                            belief.updateCount(), belief.duplicateUpdateCount(), belief.beliefs(),
                            belief.currentTickQueue(), belief.nextTickQueue(), belief.traceFingerprints())),
                    SnapshotRestoreException.Code.UNSUPPORTED_CONTINUATION);
            assertReject(withBeliefMode(source, laoWang,
                    new GameSessionSnapshot.BeliefRuntimeSnapshot(
                            belief.activeMode(), "GOAL_AWARE_DEPTH_V2",
                            belief.lastObservationTick(), belief.lastUpdateTick(),
                            belief.updateCount(), belief.duplicateUpdateCount(), belief.beliefs(),
                            belief.currentTickQueue(), belief.nextTickQueue(), belief.traceFingerprints())),
                    SnapshotRestoreException.Code.UNSUPPORTED_CONTINUATION);

            GameSessionSnapshot.ActorRuntimeSnapshot laoRuntime = source.actorRuntimes().stream()
                    .filter(value -> "actor.lao_wang".equals(value.actorId()))
                    .findFirst().orElseThrow();
            assertReject(withActorRuntimeMode(source, laoRuntime,
                    "LEGACY|GOAL_AWARE_DEPTH_V2"),
                    SnapshotRestoreException.Code.UNSUPPORTED_CONTINUATION);
            assertReject(withGoalRuntimeMode(source, laoWang,
                    "LEGACY|GOAL_AWARE_DEPTH_V2"),
                    SnapshotRestoreException.Code.UNSUPPORTED_CONTINUATION);
        }
    }

    private static GameSessionSnapshot withBeliefMode(
            GameSessionSnapshot source,
            GameSessionSnapshot.GoalBeliefRiskSnapshot original,
            GameSessionSnapshot.BeliefRuntimeSnapshot belief) {
        List<GameSessionSnapshot.GoalBeliefRiskSnapshot> values =
                new ArrayList<>(source.goalBeliefRisk());
        int index = values.indexOf(original);
        values.set(index, new GameSessionSnapshot.GoalBeliefRiskSnapshot(
                original.actorId(), original.activeMode(), original.actualGoal(),
                original.terminalGoal(), original.goalHistory(), original.goalEvidence(),
                belief, original.risk(), original.pendingGoal()));
        return replaceGoalBeliefRisk(source, values);
    }

    private static GameSessionSnapshot withGoalRuntimeMode(
            GameSessionSnapshot source,
            GameSessionSnapshot.GoalBeliefRiskSnapshot original,
            String activeMode) {
        List<GameSessionSnapshot.GoalBeliefRiskSnapshot> values =
                new ArrayList<>(source.goalBeliefRisk());
        int index = values.indexOf(original);
        values.set(index, new GameSessionSnapshot.GoalBeliefRiskSnapshot(
                original.actorId(), activeMode, original.actualGoal(), original.terminalGoal(),
                original.goalHistory(), original.goalEvidence(), original.beliefRuntime(),
                original.risk(), original.pendingGoal()));
        return replaceGoalBeliefRisk(source, values);
    }

    private static GameSessionSnapshot withActorRuntimeMode(
            GameSessionSnapshot source,
            GameSessionSnapshot.ActorRuntimeSnapshot original,
            String activeMode) {
        List<GameSessionSnapshot.ActorRuntimeSnapshot> values =
                new ArrayList<>(source.actorRuntimes());
        int index = values.indexOf(original);
        values.set(index, new GameSessionSnapshot.ActorRuntimeSnapshot(
                original.actorId(), original.family(), original.accountId(), activeMode,
                original.decisionCycleCount(), original.currentGoalId(), original.lastTradeTick(),
                original.lastOrderTick(), original.cooldownRemainingTicks(), original.phase(),
                original.phaseTicks(), original.manualLock(), original.averageCostPrice(),
                original.realizedPnl(), original.peakReference(), original.consecutiveLosses(),
                original.counters(), original.continuation()));
        return new GameSessionSnapshot(source.schemaVersion(), source.metadata(), source.session(),
                source.world(), source.marketAnalyzer(), source.candle(), source.orderBook(),
                source.accounts(), source.transactionJournal(), source.rng(), source.events(),
                source.identities(), values, source.goalBeliefRisk(), source.pendingObservations());
    }

    private static void assertReject(GameSessionSnapshot invalid,
            SnapshotRestoreException.Code expected) {
        try {
            GameSessionSnapshotRestoreService.restore(invalid, FIXED_CLOCK);
            fail("invalid snapshot must be rejected: " + expected);
        } catch (SnapshotRestoreException exception) {
            assertEquals(expected, exception.code());
        }
    }

    private static GameSessionSnapshot.WorkingOrderSnapshot copyWithSequence(
            GameSessionSnapshot.WorkingOrderSnapshot source, long sequence) {
        return new GameSessionSnapshot.WorkingOrderSnapshot(
                source.orderId(), source.ownerId(), source.accountId(), source.symbol(),
                source.side(), source.orderType(), source.price(), source.originalQuantity(),
                source.remainingQuantity(), source.status(), sequence, source.logicalPlacementTick(),
                source.logicalAgeTicks(), source.reservationKind(), source.reservedAmount(),
                source.simulation());
    }

    private static GameSessionSnapshot replaceOrderBook(GameSessionSnapshot source,
            List<GameSessionSnapshot.WorkingOrderSnapshot> orders, long highWater) {
        return replace(source, source.orderBook().matchingMode(),
                source.orderBook().maxMarketSlippageRatio(), highWater, orders,
                source.rng(), source.identities(), source.goalBeliefRisk(), source.pendingObservations());
    }

    private static GameSessionSnapshot replaceRng(GameSessionSnapshot source,
            GameSessionSnapshot.RngSnapshot rng) {
        return replace(source, source.orderBook().matchingMode(),
                source.orderBook().maxMarketSlippageRatio(), source.orderBook().orderSequenceHighWater(),
                source.orderBook().workingOrders(), rng, source.identities(), source.goalBeliefRisk(),
                source.pendingObservations());
    }

    private static GameSessionSnapshot replaceIdentities(GameSessionSnapshot source,
            List<GameSessionSnapshot.IdentitySnapshot> identities) {
        return replace(source, source.orderBook().matchingMode(),
                source.orderBook().maxMarketSlippageRatio(), source.orderBook().orderSequenceHighWater(),
                source.orderBook().workingOrders(), source.rng(), identities, source.goalBeliefRisk(),
                source.pendingObservations());
    }

    private static GameSessionSnapshot replaceGoalBeliefRisk(GameSessionSnapshot source,
            List<GameSessionSnapshot.GoalBeliefRiskSnapshot> goalBeliefRisk) {
        return replace(source, source.orderBook().matchingMode(),
                source.orderBook().maxMarketSlippageRatio(), source.orderBook().orderSequenceHighWater(),
                source.orderBook().workingOrders(), source.rng(), source.identities(), goalBeliefRisk,
                source.pendingObservations());
    }

    private static GameSessionSnapshot replacePendingObservations(GameSessionSnapshot source,
            List<GameSessionSnapshot.PendingObservationSnapshot> pending) {
        return replace(source, source.orderBook().matchingMode(),
                source.orderBook().maxMarketSlippageRatio(), source.orderBook().orderSequenceHighWater(),
                source.orderBook().workingOrders(), source.rng(), source.identities(),
                source.goalBeliefRisk(), pending);
    }

    private static GameSessionSnapshot replace(GameSessionSnapshot source, String matchingMode,
            double slippage, long highWater,
            List<GameSessionSnapshot.WorkingOrderSnapshot> orders,
            GameSessionSnapshot.RngSnapshot rng,
            List<GameSessionSnapshot.IdentitySnapshot> identities,
            List<GameSessionSnapshot.GoalBeliefRiskSnapshot> goalBeliefRisk,
            List<GameSessionSnapshot.PendingObservationSnapshot> pending) {
        return new GameSessionSnapshot(source.schemaVersion(), source.metadata(), source.session(),
                source.world(), source.marketAnalyzer(), source.candle(),
                new GameSessionSnapshot.OrderBookSnapshot(matchingMode, slippage, highWater, orders),
                source.accounts(), source.transactionJournal(), rng, source.events(), identities,
                source.actorRuntimes(), goalBeliefRisk, pending);
    }
}
