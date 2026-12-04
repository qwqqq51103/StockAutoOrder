package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.game.GameMode;
import StockMainAction.model.intelligence.player.AnonymousPlayerActivityConfig;
import StockMainAction.model.intelligence.player.AnonymousPlayerActivityRuntime;
import StockMainAction.model.belief.PublicMarketActivityAvailability;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.core.PublicMarketActivityEvent;
import StockMainAction.model.core.PublicMarketActivityFrame;
import StockMainAction.model.agent.LaoWangRuntimeMode;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.random.RngSnapshot;
import StockMainAction.persistence.restore.DetachedRestoredGameSession;
import StockMainAction.persistence.restore.GameSessionSnapshotRestoreService;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionPublishException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

public class StockMarketModelG06LifecycleTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-05T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void closedModelCannotReconfigureEliteBots() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            model.configureEliteBots(false, 1);
            assertEquals(1, model.getEliteBotCount());

            model.close();
            assertEquals("未啟用菁英對手", model.getEliteAiStatus());
            try {
                model.configureEliteBots(false, 2);
                fail("closed model must not recreate elite bot resources");
            } catch (IllegalStateException expected) {
                assertEquals(1, model.getEliteBotCount());
                assertEquals("未啟用菁英對手", model.getEliteAiStatus());
            }
        }
    }

    @Test
    public void everyCurrentProductionModeStartsLatchedAndCannotBeUnlockedByModeChanges() {
        for (GameMode mode : GameMode.values()) {
            try (StockMarketModel model = StockMarketModel.createProductionSession(
                    20261105L, CLOCK, mode)) {
                assertTrue(mode.name(), model.isAnonymousPlayerActivityLatched());
                assertFalse(mode.name(), model.isSnapshotCaptureSupported());
                model.setLaoWangRuntimeMode(StockMainAction.model.agent.LaoWangRuntimeMode.CANDIDATE);
                model.setLaoWangRuntimeMode(StockMainAction.model.agent.LaoWangRuntimeMode.LEGACY);
                assertTrue(mode.name(), model.isAnonymousPlayerActivityLatched());
                try {
                    model.captureSnapshot();
                    fail("G-06 production session must not expose a snapshot");
                } catch (RuntimeException expected) {
                    // The sticky latch rejects capture before DTO exposure.
                }
            }
        }
    }

    @Test
    public void invalidTuningAndLiveRestoreMutationFailClosed() {
        try {
            new AnonymousPlayerActivityConfig(0, 1, 1, 2, 4, 4,
                    2, 2, 4, 100, 4, 12, 12, 40);
            fail("invalid tuning must be rejected");
        } catch (IllegalArgumentException expected) {
            // Expected before a model or root is constructed.
        }

        try (StockMarketModel model = StockMarketModel.createProductionSession(
                42L, CLOCK, GameMode.BEGINNER)) {
            var rngSnapshot = model.captureAllRngStates();
            try {
                model.restoreAllRngStates(rngSnapshot);
                fail("a live production model cannot accept an RNG-only restore");
            } catch (IllegalStateException expected) {
                // Restore authority is reserved for an unpublished restore candidate.
            }
            try {
                model.restoreDetachedCoreState(100, 0, null);
                fail("a live production model cannot be hydrated through a restore seam");
            } catch (IllegalStateException expected) {
                assertEquals(0, model.getTimeStep());
            }
        }
    }

    @Test
    public void liveG06ModelCannotRebuildEliteTopologyFromDetachedRngSnapshot() {
        RngSnapshot snapshot;
        try (StockMarketModel source = new StockMarketModel(43L, CLOCK)) {
            source.configureEliteBots(false, 1);
            snapshot = source.captureAllRngStates();
        }

        try (StockMarketModel model = StockMarketModel.createProductionSession(
                44L, CLOCK, GameMode.BEGINNER)) {
            int originalEliteCount = model.getEliteBotCount();
            assertEquals(0, originalEliteCount);
            try {
                model.prepareDetachedRngTopology(snapshot);
                fail("a live G-06 model cannot rebuild restore-only RNG topology");
            } catch (IllegalStateException expected) {
                assertEquals(originalEliteCount, model.getEliteBotCount());
            }
        }
    }

    @Test
    public void g06OffStandaloneLiveModelCannotPartiallyRestoreRngAfterTicking() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            var earlierRng = model.captureAllRngStates();
            model.runSimulationTick();
            try {
                model.restoreAllRngStates(earlierRng);
                fail("a live G-06-off model cannot partially restore RNG state");
            } catch (IllegalStateException expected) {
                assertEquals(1, model.getTimeStep());
            }
        }
    }

    @Test
    public void retiredRestoreCandidateCannotRestoreRngButDetachedCandidateRemainsRejected() {
        try (StockMarketModel candidate = StockMarketModel.createRestoreCandidate(51L, CLOCK);
                StockMarketModel otherCandidate = StockMarketModel.createRestoreCandidate(52L, CLOCK)) {
            RngSnapshot original = candidate.captureAllRngStates();
            RngSnapshot otherState = otherCandidate.captureAllRngStates();
            assertFalse("distinct seeds must yield a distinct continuation state",
                    original.equals(otherState));

            candidate.restoreAllRngStates(otherState);
            assertEquals(otherState, candidate.captureAllRngStates());

            candidate.retireSession();
            RngSnapshot retiredState = candidate.captureAllRngStates();
            assertRestoreMutationRejected(() -> candidate.restoreAllRngStates(original));
            assertEquals(retiredState, candidate.captureAllRngStates());
        }

        try (StockMarketModel detached = StockMarketModel.createRestoreCandidate(53L, CLOCK)) {
            detached.markDetachedSession();
            RngSnapshot detachedState = detached.captureAllRngStates();
            assertRestoreMutationRejected(() -> detached.restoreAllRngStates(detachedState));
            assertEquals(detachedState, detached.captureAllRngStates());
        }
    }

    @Test
    public void liveG06ChildrenCannotAcceptRestoreOnlyStateThroughPublicGetters() {
        try (StockMarketModel model = StockMarketModel.createProductionSession(
                43L, CLOCK, GameMode.BEGINNER)) {
            var account = model.getUserInvestor().getAccount();
            assertRestoreMutationRejected(() -> account.restoreState(
                    account.snapshot(), account.auditTrail()));
            assertRestoreMutationRejected(() -> model.getStock().restoreState(
                    model.getStock().snapshot()));
            assertRestoreMutationRejected(() -> model.getOrderBook()
                    .restorePublicMarketActivityHistoryAtTick(0));
            assertRestoreMutationRejected(() -> model.getOrderBook()
                    .restoreOrderSequenceState(model.getOrderBook().captureOrderSequenceState()));
            assertRestoreMutationRejected(() -> model.getMarketAnalyzer()
                    .restoreState(model.getMarketAnalyzer().captureState()));
            assertRestoreMutationRejected(() -> model.getMarketEvents()
                    .restoreState(model.getMarketEvents().captureState()));
            assertRestoreMutationRejected(() -> model.getRetailInvestors().get(0)
                    .restoreContinuationState(0, 0, 0.0, 0.0, 0, 0.0, 0,
                            java.util.Map.of(), java.util.Map.of(), 0));
            assertRestoreMutationRejected(() -> model.getLaoWangRuntime().runtime()
                    .restoreExactContinuationState(null));
            assertRestoreMutationRejected(() -> model.getBlackSharkRuntimeForVerification()
                    .beliefRuntime().restoreContinuationState(null));
            assertRestoreMutationRejected(() -> model.getYongshengRuntimeForVerification()
                    .runtime().restoreExactContinuationState(null));
            assertRestoreMutationRejected(() -> model.getRetailBotStrategyForSnapshot(
                    model.getRetailInvestors().get(0)).restoreContinuationState(null));
        }
    }

    @Test
    public void defaultLegacyBeliefOffTickConsumesTheRealOrderBookActivityFrame() throws Exception {
        try (StockMarketModel model = StockMarketModel.createProductionSession(
                20261105L, CLOCK, GameMode.BEGINNER)) {
            assertEquals(LaoWangRuntimeMode.LEGACY, model.getLaoWangRuntimeMode());
            assertEquals(BeliefRuntimeMode.BELIEF_OFF, model.getLaoWangBeliefRuntimeMode());
            var origin = model.getRetailInvestors().get(0);
            var order = model.getOrderBook().createLimitOrder(
                    OrderSide.BUY, model.getStock().getPrice(), 3, origin);
            assertTrue(model.getOrderBook().submitBuyOrderResult(
                    order, model.getStock().getPrice()).accepted());

            model.runSimulationTick();

            assertTrue("G-06 should consume the anonymous pre-decision frame in LEGACY/BELIEF_OFF",
                    g06SequenceHighWaterForTesting(model) > 0);
        }
    }

    @Test
    public void modelOwnedObservationAttentionAdjustsLaoWangIntentThroughRealOrderBook() throws Exception {
        try (StockMarketModel model = StockMarketModel.createProductionSession(
                20261106L, CLOCK, GameMode.BEGINNER)) {
            AnonymousPlayerActivityRuntime runtime = g06RuntimeForTesting(model);
            double observedPrice = model.getStock().getPrice();
            List<PublicMarketActivityEvent> events = new ArrayList<>();
            long sequence = 0;
            events.add(activity(0, ++sequence, PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED,
                    observedPrice));
            runtime.observe(0, activityFrame(events, sequence),
                    PublicMarketActivityAvailability.AVAILABLE, model.getOrderBook()::getTickSize);

            events.add(activity(1, ++sequence, PublicMarketActivityEvent.Kind.LIMIT_ORDER_CANCELLED,
                    observedPrice));
            runtime.observe(1, activityFrame(events, sequence),
                    PublicMarketActivityAvailability.AVAILABLE, model.getOrderBook()::getTickSize);

            events.add(activity(2, ++sequence, PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED,
                    observedPrice));
            events.add(activity(2, ++sequence, PublicMarketActivityEvent.Kind.LIMIT_ORDER_CANCELLED,
                    observedPrice));
            runtime.observe(2, activityFrame(events, sequence),
                    PublicMarketActivityAvailability.AVAILABLE, model.getOrderBook()::getTickSize);

            for (long tick = 3; tick <= 21; tick++) {
                events.add(activity(tick, ++sequence,
                        PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED, observedPrice));
                events.add(activity(tick, ++sequence,
                        PublicMarketActivityEvent.Kind.LIMIT_ORDER_CANCELLED, observedPrice));
                runtime.observe(tick, activityFrame(events, sequence),
                        PublicMarketActivityAvailability.AVAILABLE, model.getOrderBook()::getTickSize);
            }
            runtime.observe(22, activityFrame(events, sequence),
                    PublicMarketActivityAvailability.AVAILABLE, model.getOrderBook()::getTickSize);
            assertTrue("model-owned G-06 runtime should queue attention effect",
                    pendingEffectForTesting(runtime));

            var laoWang = model.getRetailInvestors().get(2);
            double price = model.getStock().getPrice();
            double availableFunds = laoWang.getAccount().getAvailableFunds();
            int availableStocks = laoWang.getAccount().getStockInventory();
            MarketSnapshot snapshot = new MarketSnapshot(0, price, price, 50.0,
                    0.01, 0.0, 0.0, 0.0, 0, 0, availableFunds, availableStocks,
                    laoWang.getAccount().getTotalFunds(), laoWang.getAccount().getTotalStocks(),
                    0.0, 0, 0.0, 0.0, price, 0.0, 0);
            AtomicInteger proposedQuantity = new AtomicInteger();
            BotDecision decision = new BotDecision(BotDecision.Action.BUY, OrderType.LIMIT,
                    0.01, 0, 0.95, "G-06 integration fixture",
                    BotDecision.RiskDisposition.RISK_OVERRIDE);

            assertTrue(laoWang.executeBotDecision(decision, snapshot, intent -> {
                proposedQuantity.set(intent.quantity());
                return model.applyLaoWangAnonymousAttention(intent);
            }));
            assertTrue(proposedQuantity.get() > 1);
            assertEquals(proposedQuantity.get() / 2,
                    model.getOrderBook().getBuyOrders().stream()
                            .filter(order -> order.getTrader() == laoWang)
                            .mapToInt(order -> order.getVolume()).sum());
        }
    }

    @Test
    public void detachedRestoreStaysG06OffAndOnlyAValidRootCanPublishIt() {
        try (StockMarketModel source = new StockMarketModel(7L, CLOCK);
                GameSessionRuntime root = new GameSessionRuntime(
                        StockMarketModel.createProductionSession(8L, CLOCK, GameMode.SANDBOX))) {
            DetachedRestoredGameSession candidate = GameSessionSnapshotRestoreService.restore(
                    source.captureSnapshot(), CLOCK);
            try (candidate) {
                assertTrue(candidate.model().isRestoredOrigin());
                assertFalse(candidate.model().isAnonymousPlayerActivityLatched());
                long generation = root.currentGeneration().value();
                StockMarketModel current = root.currentModel();
                try {
                    root.publish(candidate, root.currentGeneration());
                    fail("a G-06-latched root cannot publish a replacement");
                } catch (SessionPublishException expected) {
                    assertEquals(SessionPublishException.Code.INVALID_DETACHED_SESSION,
                            expected.code());
                }
                assertEquals(generation, root.currentGeneration().value());
                assertTrue(current == root.currentModel());
            }
        }
    }

    private static long g06SequenceHighWaterForTesting(StockMarketModel model) throws Exception {
        var field = StockMarketModel.class.getDeclaredField("laoWangAnonymousPlayerActivity");
        field.setAccessible(true);
        Object runtime = field.get(model);
        var method = runtime.getClass().getDeclaredMethod("sequenceHighWaterForTesting");
        method.setAccessible(true);
        return (long) method.invoke(runtime);
    }

    private static AnonymousPlayerActivityRuntime g06RuntimeForTesting(
            StockMarketModel model) throws Exception {
        var field = StockMarketModel.class.getDeclaredField("laoWangAnonymousPlayerActivity");
        field.setAccessible(true);
        return (AnonymousPlayerActivityRuntime) field.get(model);
    }

    private static PublicMarketActivityEvent activity(long tick, long sequence,
            PublicMarketActivityEvent.Kind kind, double price) {
        return new PublicMarketActivityEvent(tick, sequence, kind, OrderSide.BUY, price, 100);
    }

    private static PublicMarketActivityFrame activityFrame(
            List<PublicMarketActivityEvent> events, long latestSequence) {
        return new PublicMarketActivityFrame(events, latestSequence, 0, -1, 0);
    }

    private static boolean pendingEffectForTesting(AnonymousPlayerActivityRuntime runtime)
            throws Exception {
        var snapshot = runtime.getClass().getDeclaredMethod("snapshotForTesting");
        snapshot.setAccessible(true);
        List<?> candidates = (List<?>) snapshot.invoke(runtime);
        if (candidates.isEmpty()) return false;
        var pendingEffect = candidates.get(0).getClass().getDeclaredMethod("pendingEffect");
        pendingEffect.setAccessible(true);
        return (boolean) pendingEffect.invoke(candidates.get(0));
    }

    private static void assertRestoreMutationRejected(Runnable mutation) {
        try {
            mutation.run();
            fail("live production child must reject restore-only mutation");
        } catch (IllegalStateException expected) {
            // Public child references must not bypass the model restore gate.
        }
    }
}
