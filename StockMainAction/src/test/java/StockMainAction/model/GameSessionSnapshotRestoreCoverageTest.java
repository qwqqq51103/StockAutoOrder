package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalDecisionOperation;
import StockMainAction.model.agent.GoalDecisionReason;
import StockMainAction.model.agent.GoalEvidenceState;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.LaoWangRuntime;
import StockMainAction.model.agent.RiskRecoveryPolicy;
import StockMainAction.model.agent.ShadowGoalState;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.ObservedOrderType;
import StockMainAction.model.belief.OwnExecutionKind;
import StockMainAction.model.belief.OwnExecutionObservation;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderSide;
import StockMainAction.persistence.restore.DetachedRestoredGameSession;
import StockMainAction.persistence.restore.GameSessionSnapshotRestoreService;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.Test;

/** Cross-domain Phase 2F.2B restore fixtures. */
public class GameSessionSnapshotRestoreCoverageTest {
    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void workingBuyAndSellRestoreWithFrozenReservations() {
        try (StockMarketModel live = new StockMarketModel(42L, FIXED_CLOCK)) {
            RetailInvestorAI buyer = live.getRetailInvestors().get(0);
            MarketBehavior seller = live.getMarketMakers().get(0);
            Order buy = live.getOrderBook().createLimitOrder(
                    OrderSide.BUY, 9.0, 3, buyer);
            Order sell = live.getOrderBook().createLimitOrder(
                    OrderSide.SELL, 11.0, 2, seller);
            assertTrue(live.getOrderBook().submitBuyOrderResult(
                    buy, live.getStock().getPrice()).accepted());
            assertTrue(live.getOrderBook().submitSellOrderResult(
                    sell, live.getStock().getPrice()).accepted());
            GameSessionSnapshot source = live.captureSnapshot();

            try (DetachedRestoredGameSession restored =
                    GameSessionSnapshotRestoreService.restore(source, FIXED_CLOCK)) {
                GameSessionSnapshot roundTrip = restored.model().captureSnapshot();
                assertEquals(source.semanticFingerprint(), roundTrip.semanticFingerprint());
                assertEquals(source.orderBook().workingOrders().size(),
                        roundTrip.orderBook().workingOrders().size());
                assertEquals(source.accounts().stream().mapToLong(
                        GameSessionSnapshot.AccountSnapshot::frozenCashCents).sum(),
                        roundTrip.accounts().stream().mapToLong(
                                GameSessionSnapshot.AccountSnapshot::frozenCashCents).sum());
                assertEquals(source.accounts().stream().mapToLong(
                        GameSessionSnapshot.AccountSnapshot::frozenShares).sum(),
                        roundTrip.accounts().stream().mapToLong(
                                GameSessionSnapshot.AccountSnapshot::frozenShares).sum());
            }
        }
    }

    @Test
    public void partialFillKeepsOriginalQuantityRemainingQuantityAndSequence() {
        try (StockMarketModel live = new StockMarketModel(1001L, FIXED_CLOCK)) {
            MarketBehavior seller = live.getMarketMakers().get(0);
            RetailInvestorAI buyer = live.getRetailInvestors().get(1);
            Order sell = live.getOrderBook().createLimitOrder(
                    OrderSide.SELL, live.getStock().getPrice(), 3, seller);
            Order buy = live.getOrderBook().createLimitOrder(
                    OrderSide.BUY, live.getStock().getPrice(), 1, buyer);
            assertTrue(live.getOrderBook().submitSellOrderResult(
                    sell, live.getStock().getPrice()).accepted());
            assertTrue(live.getOrderBook().submitBuyOrderResult(
                    buy, live.getStock().getPrice()).accepted());
            live.getOrderBook().processOrders(live.getStock());

            GameSessionSnapshot source = live.captureSnapshot();
            GameSessionSnapshot.WorkingOrderSnapshot remaining = source.orderBook()
                    .workingOrders().stream().filter(order -> order.orderId().equals(sell.getId()))
                    .findFirst().orElseThrow();
            assertEquals(3, remaining.originalQuantity());
            assertEquals(2, remaining.remainingQuantity());

            try (DetachedRestoredGameSession restored =
                    GameSessionSnapshotRestoreService.restore(source, FIXED_CLOCK)) {
                GameSessionSnapshot.WorkingOrderSnapshot restoredOrder = restored.model()
                        .captureSnapshot().orderBook().workingOrders().stream()
                        .filter(order -> order.orderId().equals(sell.getId()))
                        .findFirst().orElseThrow();
                assertEquals(remaining.originalQuantity(), restoredOrder.originalQuantity());
                assertEquals(remaining.remainingQuantity(), restoredOrder.remainingQuantity());
                assertEquals(remaining.sequence(), restoredOrder.sequence());
            }
        }
    }

    @Test
    public void persistedHighWaterGapRemainsAuthoritativeAfterRestore() {
        try (StockMarketModel live = new StockMarketModel(20260911L, FIXED_CLOCK)) {
            Order order = live.getOrderBook().createLimitOrder(
                    OrderSide.BUY, 9.0, 1, live.getRetailInvestors().get(0));
            assertTrue(live.getOrderBook().submitBuyOrderResult(
                    order, live.getStock().getPrice()).accepted());
            GameSessionSnapshot source = live.captureSnapshot();
            GameSessionSnapshot.OrderBookSnapshot book = source.orderBook();
            GameSessionSnapshot.OrderBookSnapshot withGap = new GameSessionSnapshot.OrderBookSnapshot(
                    book.matchingMode(), book.maxMarketSlippageRatio(), 137L, book.workingOrders());
            GameSessionSnapshot modified = replaceOrderBook(source, withGap);

            try (DetachedRestoredGameSession restored =
                    GameSessionSnapshotRestoreService.restore(modified, FIXED_CLOCK)) {
                assertEquals(137L, restored.model().getOrderBook().currentOrderSequence());
                Order next = restored.model().getOrderBook().createLimitOrder(
                        OrderSide.BUY, 8.0, 1, restored.model().getRetailInvestors().get(0));
                assertEquals(138L, next.getSequence());
            }
        }
    }

    @Test
    public void pendingTPlusOneObservationIsRestoredWithoutConsumption() {
        try (StockMarketModel live = new StockMarketModel(20260911L, FIXED_CLOCK)) {
            live.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.OBSERVE_ONLY);
            LaoWangRuntime runtime = live.getLaoWangRuntime();
            runtime.beliefRuntime().applyModeAtTick(0);
            runtime.beliefRuntime().queueOwnExecution(new OwnExecutionObservation(
                    0, OwnExecutionKind.SETTLED_FILL, ObservedOrderSide.BUY,
                    ObservedOrderType.LIMIT, 10.0, 2, true, "fixture"));
            runtime.beliefRuntime().onAfterSettlement(0);
            GameSessionSnapshot source = live.captureSnapshot();
            GameSessionSnapshot.PendingObservationSnapshot pending = source.pendingObservations()
                    .stream().filter(value -> "actor.lao_wang".equals(value.actorId()))
                    .findFirst().orElseThrow();
            assertEquals(0L, pending.sourceTick());
            assertEquals(1L, pending.deliveryTick());

            try (DetachedRestoredGameSession restored =
                    GameSessionSnapshotRestoreService.restore(source, FIXED_CLOCK)) {
                GameSessionSnapshot.PendingObservationSnapshot restoredPending = restored.model()
                        .captureSnapshot().pendingObservations().stream()
                        .filter(value -> "actor.lao_wang".equals(value.actorId()))
                        .findFirst().orElseThrow();
                assertEquals(pending, restoredPending);
            }
        }
    }

    @Test
    public void activeEventAndTwentyFourHourDowntimeDoNotChangeRelativeContinuation() {
        MutableClock clock = new MutableClock(Instant.parse("2026-09-14T00:00:00Z"));
        try (StockMarketModel live = new StockMarketModel(987654L, clock)) {
            live.getMarketEvents().configureAutomation(false, 120);
            live.getMarketEvents().request("earnings_miss");
            for (int i = 0; i < 50; i++) live.runSimulationTick();
            GameSessionSnapshot source = live.captureSnapshot();
            assertNotNull(source.events().active());
            long sourceTransactionAge = source.transactionJournal().records().stream()
                    .mapToLong(GameSessionSnapshot.TransactionRecordSnapshot::ageMillisAtCapture)
                    .findFirst().orElse(-1L);
            GameSessionSnapshot.MarketBehaviorSnapshot sourceMarketBehavior = source.actorRuntimes()
                    .stream().filter(value -> "MARKET_MAKER".equals(value.family()))
                    .findFirst().orElseThrow().continuation().marketBehavior();

            clock.advance(Duration.ofHours(24));
            try (DetachedRestoredGameSession restored =
                    GameSessionSnapshotRestoreService.restore(source, clock)) {
                GameSessionSnapshot roundTrip = restored.model().captureSnapshot();
                assertEquals(source.semanticFingerprint(), roundTrip.semanticFingerprint());
                assertEquals(sourceTransactionAge, roundTrip.transactionJournal().records().stream()
                        .mapToLong(GameSessionSnapshot.TransactionRecordSnapshot::ageMillisAtCapture)
                        .findFirst().orElse(-1L));
                GameSessionSnapshot.MarketBehaviorSnapshot restoredMarketBehavior = roundTrip
                        .actorRuntimes().stream().filter(value -> "MARKET_MAKER".equals(value.family()))
                        .findFirst().orElseThrow().continuation().marketBehavior();
                assertEquals(sourceMarketBehavior.lastOrderAgeMillis(),
                        restoredMarketBehavior.lastOrderAgeMillis());
                assertEquals(source.events().active(), roundTrip.events().active());
            }
        }
    }

    @Test
    public void actorScopedGoalAwareModeAndImportantIdentitiesRoundTrip() {
        try (StockMarketModel live = new StockMarketModel(42L, FIXED_CLOCK)) {
            live.setLaoWangRuntimeMode(StockMainAction.model.agent.LaoWangRuntimeMode.CANDIDATE);
            live.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE);
            live.setBlackSharkRuntimeMode(StockMainAction.model.BlackSharkRuntimeMode.CANDIDATE);
            live.setBlackSharkBeliefRuntimeMode(
                    StockMainAction.model.agent.BlackSharkBeliefRuntimeMode.GOAL_AWARE);
            for (int i = 0; i < 25; i++) live.runSimulationTick();
            GameSessionSnapshot source = live.captureSnapshot();

            try (DetachedRestoredGameSession restored =
                    GameSessionSnapshotRestoreService.restore(source, FIXED_CLOCK)) {
                GameSessionSnapshot roundTrip = restored.model().captureSnapshot();
                assertEquals(source.semanticFingerprint(), roundTrip.semanticFingerprint());
                for (String actorId : List.of("actor.kevin", "actor.lao_wang",
                        "actor.black_shark_capital", "actor.yongsheng_investment",
                        "actor.lin_guo_xiong", "actor.alpha_trading")) {
                    GameSessionSnapshot.IdentitySnapshot identity = source.identities().stream()
                            .filter(value -> actorId.equals(value.actorId())).findFirst().orElseThrow();
                    assertEquals(identity, roundTrip.identities().stream()
                            .filter(value -> actorId.equals(value.actorId())).findFirst().orElseThrow());
                }
                assertTrue(roundTrip.session().actorModeGates().get("actor.lao_wang")
                        .contains("GOAL_AWARE"));
                assertTrue(roundTrip.session().actorModeGates().get("actor.black_shark_capital")
                        .contains("GOAL_AWARE"));
            }
        }
    }

    @Test
    public void activeGoalRoundTripPreservesLifecycleAndSettledProgress() {
        try (StockMarketModel live = new StockMarketModel(42L, FIXED_CLOCK)) {
            live.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE);
            AgentGoal active = null;
            for (int i = 0; i < 1_500; i++) {
                live.runSimulationTick();
                active = live.getLaoWangRuntime().actualGoal().orElse(null);
                if (active != null && active.state() == GoalState.ACTIVE) break;
            }
            assertNotNull("GOAL_AWARE fixture must produce an active Goal", active);
            assertEquals(GoalState.ACTIVE, active.state());
            GameSessionSnapshot source = live.captureSnapshot();
            GameSessionSnapshot.GoalBeliefRiskSnapshot sourceState = source.goalBeliefRisk().stream()
                    .filter(value -> "actor.lao_wang".equals(value.actorId()))
                    .findFirst().orElseThrow();
            assertNotNull(sourceState.actualGoal());

            try (DetachedRestoredGameSession restored =
                    GameSessionSnapshotRestoreService.restore(source, FIXED_CLOCK)) {
                GameSessionSnapshot.GoalBeliefRiskSnapshot restoredState = restored.model()
                        .captureSnapshot().goalBeliefRisk().stream()
                        .filter(value -> "actor.lao_wang".equals(value.actorId()))
                        .findFirst().orElseThrow();
                assertEquals(sourceState.actualGoal(), restoredState.actualGoal());
                assertEquals(sourceState.actualGoal().goalId(), restoredState.actualGoal().goalId());
                assertEquals(sourceState.actualGoal().state(), restoredState.actualGoal().state());
                assertEquals(sourceState.actualGoal().progress(), restoredState.actualGoal().progress());
            }
        }
    }

    @Test
    public void pausedGoalRoundTripPreservesRiskPauseAndGoalIdentity() {
        try (StockMarketModel live = new StockMarketModel(1001L, FIXED_CLOCK)) {
            live.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE);
            live.runSimulationTick();
            LaoWangRuntime runtime = live.getLaoWangRuntime();
            int tick = live.getTimeStep();
            int settledShares = runtime.owner().getAccount().snapshot().totalStocks();
            String goalId = "actor.lao_wang.goal.900";
            AgentGoal active = new AgentGoal(goalId, "actor.lao_wang", "台積電",
                    GoalType.BUILD_POSITION, settledShares, 5, GoalState.ACTIVE,
                    tick, tick, tick, "restore-paused-fixture");
            AgentGoal paused = active.pause(tick);
            GoalEvidenceState evidence = new GoalEvidenceState(
                    "actor.lao_wang", GoalType.BUILD_POSITION, ShadowGoalState.PAUSED,
                    0, 0, 0, 0, -1, -1, -1, 0, 0, 0, 0, 0,
                    GoalDecisionOperation.PAUSE, GoalDecisionReason.RISK_PAUSE, tick);
            RiskRecoveryPolicy.Evaluation riskEvaluation = new RiskRecoveryPolicy.Evaluation(
                    RiskRecoveryPolicy.State.DEFENSIVE,
                    RiskRecoveryPolicy.Cause.POSITION_EXPOSURE,
                    true, true, false, false, false, 0, 0, .05, "POSITION_EXPOSURE");
            RiskRecoveryPolicy.StateSnapshot riskState = new RiskRecoveryPolicy.StateSnapshot(
                    goalId, 0, tick, RiskRecoveryPolicy.DEFAULT_REQUIRED_STABLE_TICKS,
                    RiskRecoveryPolicy.DEFAULT_MAX_PAUSE_TICKS, riskEvaluation);
            runtime.goalAwareRuntimeForVerification().restoreContinuationState(
                    paused, null,
                    new GoalProgress(settledShares, 0, 5, 5, false),
                    List.of(paused), null, 901, evidence, riskState);

            GameSessionSnapshot source = live.captureSnapshot();
            GameSessionSnapshot.GoalBeliefRiskSnapshot sourceState = source.goalBeliefRisk().stream()
                    .filter(value -> "actor.lao_wang".equals(value.actorId()))
                    .findFirst().orElseThrow();
            assertNotNull(sourceState.actualGoal());
            assertEquals(GoalState.PAUSED.name(), sourceState.actualGoal().state());
            assertEquals("POSITION_EXPOSURE", sourceState.risk().cause());

            try (DetachedRestoredGameSession restored =
                    GameSessionSnapshotRestoreService.restore(source, FIXED_CLOCK)) {
                GameSessionSnapshot.GoalBeliefRiskSnapshot restoredState = restored.model()
                        .captureSnapshot().goalBeliefRisk().stream()
                        .filter(value -> "actor.lao_wang".equals(value.actorId()))
                        .findFirst().orElseThrow();
                assertEquals(sourceState.actualGoal(), restoredState.actualGoal());
                assertEquals(sourceState.risk(), restoredState.risk());
                assertEquals(sourceState.goalEvidence(), restoredState.goalEvidence());
            }
        }
    }

    private static GameSessionSnapshot replaceOrderBook(GameSessionSnapshot source,
            GameSessionSnapshot.OrderBookSnapshot orderBook) {
        return new GameSessionSnapshot(source.schemaVersion(), source.metadata(), source.session(),
                source.world(), source.marketAnalyzer(), source.candle(), orderBook, source.accounts(),
                source.transactionJournal(), source.rng(), source.events(), source.identities(),
                source.actorRuntimes(), source.goalBeliefRisk(), source.pendingObservations());
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        private MutableClock(Instant initial) { current = initial; }

        private void advance(Duration duration) { current = current.plus(duration); }

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return current; }
    }
}
