package StockMainAction.persistence;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.RetailInvestorAI;
import StockMainAction.model.agent.AgentIdentity;
import StockMainAction.model.agent.LaoWangRuntime;
import StockMainAction.model.bot.BotPersonality;
import StockMainAction.model.bot.RegimeAwareBotStrategy;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.random.RngSnapshot;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.persistence.capture.SnapshotCaptureException;
import StockMainAction.persistence.capture.GameSessionSnapshotService;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import StockMainAction.persistence.validation.GameSessionSnapshotValidator;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;

/** Focused Phase 2F.2A capture purity and detached-schema tests. */
public class GameSessionSnapshotCaptureTest {
    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void captureIsDetachedValidatedAndSemanticallyRepeatable() {
        try (StockMarketModel model = new StockMarketModel(42L, FIXED_CLOCK)) {
            int tickBefore = model.getTimeStep();
            double priceBefore = model.getStock().getPrice();
            int volumeBefore = model.getStock().getVolume();
            RngSnapshot rngBefore = model.captureAllRngStates();
            long sequenceBefore = model.getOrderBook().currentOrderSequence();
            int journalSizeBefore = model.getTransactionHistory().size();

            GameSessionSnapshot first = model.captureSnapshot();
            GameSessionSnapshot second = model.captureSnapshot();

            assertNotNull(first);
            assertEquals(GameSessionSnapshot.SCHEMA_VERSION, first.schemaVersion());
            assertEquals(0L, first.session().tick());
            assertEquals(first.semanticFingerprint(), second.semanticFingerprint());
            assertEquals(tickBefore, model.getTimeStep());
            assertEquals(Double.doubleToLongBits(priceBefore),
                    Double.doubleToLongBits(model.getStock().getPrice()));
            assertEquals(volumeBefore, model.getStock().getVolume());
            assertEquals(rngBefore, model.captureAllRngStates());
            assertEquals(sequenceBefore, model.getOrderBook().currentOrderSequence());
            assertEquals(journalSizeBefore, model.getTransactionHistory().size());
            assertTrue(first.accounts().size() >= 1);
            assertTrue(first.identities().stream().anyMatch(
                    identity -> "actor.lao_wang".equals(identity.actorId())));

            try {
                first.accounts().clear();
                fail("snapshot account list must be immutable");
            } catch (UnsupportedOperationException expected) {
                // expected: detached DTO collections are not writable
            }
            try {
                first.session().actorModeGates().put("illegal", "MUTATED");
                fail("snapshot mode gates must be immutable");
            } catch (UnsupportedOperationException expected) {
                // expected: detached DTO maps are not writable
            }
        }
    }

    @Test
    public void unsupportedLegacyRandomIsReportedAsTypedCaptureFailure() {
        try (StockMarketModel model = new StockMarketModel(
                new java.util.Random(42L), FIXED_CLOCK)) {
            try {
                model.captureSnapshot();
                fail("capture must reject a non-stateful gameplay RNG");
            } catch (SnapshotCaptureException exception) {
                assertEquals(SnapshotCaptureException.Code.UNSUPPORTED_CONTINUATION,
                        exception.code());
            }
        }
    }

    @Test
    public void depthV2RequestPermanentlyRejectsModelAndDirectServiceCapture() {
        try (StockMarketModel model = new StockMarketModel(20261104L, FIXED_CLOCK)) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            assertFalse(model.isSnapshotCaptureSupported());
            assertTrue(model.hasLaoWangDepthV2EverBeenEnabled());
            assertCaptureRejected(model);
            assertDirectServiceCaptureRejected(model);

            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.BELIEF_OFF);
            assertFalse(model.isSnapshotCaptureSupported());
            assertTrue(model.hasLaoWangDepthV2EverBeenEnabled());
            assertCaptureRejected(model);
            assertDirectServiceCaptureRejected(model);
            assertRuntimeModeRejected(model, BeliefRuntimeMode.GOAL_AWARE);
            assertLowLevelModeRejected(model, BeliefRuntimeMode.OBSERVE_ONLY);
        }
    }

    @Test
    public void directRuntimeDepthV2RequestLatchesSaveGuardAndRollsBackAtTickBoundary() {
        try (StockMarketModel model = new StockMarketModel(20261105L, FIXED_CLOCK)) {
            model.getLaoWangRuntime().requestBeliefMode(
                    BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            model.runSimulationTick();
            assertEquals(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2,
                    model.getLaoWangBeliefRuntimeMode());
            assertCaptureRejected(model);
            assertDirectServiceCaptureRejected(model);

            model.getLaoWangRuntime().requestBeliefMode(BeliefRuntimeMode.BELIEF_OFF);
            assertEquals(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2,
                    model.getLaoWangBeliefRuntimeMode());
            assertEquals(BeliefRuntimeMode.BELIEF_OFF,
                    model.getLaoWangBeliefRequestedMode());
            model.runSimulationTick();
            assertEquals(BeliefRuntimeMode.BELIEF_OFF,
                    model.getLaoWangBeliefRuntimeMode());
            assertCaptureRejected(model);
            assertDirectServiceCaptureRejected(model);
        }
    }

    @Test
    public void directRuntimeCannotSelectDepthV2AfterFirstTick() {
        try (StockMarketModel model = new StockMarketModel(20261107L, FIXED_CLOCK)) {
            model.runSimulationTick();
            assertTrue("fixture must have completed its first tick", model.getTimeStep() > 0);
            assertRuntimeModeRejected(model, BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            assertEquals(BeliefRuntimeMode.BELIEF_OFF,
                    model.getLaoWangBeliefRequestedMode());
        }
    }

    @Test
    public void compatibilityRuntimeWithoutSessionTickAuthorityCannotSelectDepthV2() {
        try (StockMarketModel model = new StockMarketModel(20261109L, FIXED_CLOCK)) {
            RetailInvestorAI owner = model.getRetailInvestors().get(2);
            LaoWangRuntime compatibilityRuntime = new LaoWangRuntime(
                    new AgentIdentity(LaoWangRuntime.ACTOR_ID, "Lao Wang", "RETAIL",
                            LaoWangRuntime.LEGACY_TRADER_ID, "RETAIL_INVESTOR", true, "fixture"),
                    model.getStock().getName(), owner,
                    new RegimeAwareBotStrategy(BotPersonality.CONTRARIAN, 2));
            compatibilityRuntime.applyBeliefModeAtTick(1);

            try {
                compatibilityRuntime.requestBeliefMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
                fail("a runtime without session tick authority must reject depth V2");
            } catch (IllegalStateException expected) {
                // expected: only a session-bound runtime can opt in.
            }
        }
    }

    @Test
    public void depthV2RequestAndDirectServiceCaptureAreSerialized() throws Exception {
        try (BlockingCaptureModel model = new BlockingCaptureModel(20261108L, FIXED_CLOCK)) {
            ExecutorService executor = Executors.newFixedThreadPool(2);
            model.blockNextCaptureClockRead();
            try {
                Future<GameSessionSnapshot> capture = executor.submit(
                        () -> new GameSessionSnapshotService(model).captureAtQuiescentBoundary());
                assertTrue("direct service capture did not reach the guarded assembly",
                        model.captureEntered().await(5, TimeUnit.SECONDS));

                AtomicReference<Thread> requestThread = new AtomicReference<>();
                CountDownLatch requestStarted = new CountDownLatch(1);
                Future<?> request = executor.submit(() -> {
                    requestThread.set(Thread.currentThread());
                    requestStarted.countDown();
                    model.setLaoWangBeliefRuntimeMode(
                            BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
                });
                assertTrue(requestStarted.await(5, TimeUnit.SECONDS));
                awaitBlocked(requestThread.get());

                model.releaseCapture();
                GameSessionSnapshot capturedBeforeV2 = capture.get(5, TimeUnit.SECONDS);
                request.get(5, TimeUnit.SECONDS);
                assertNotNull(capturedBeforeV2);
                assertCaptureRejected(model);
            } finally {
                model.releaseCapture();
                executor.shutdownNow();
            }
        }
    }

    private static void assertCaptureRejected(StockMarketModel model) {
        try {
            model.captureSnapshot();
            fail("V2 session must not be captured through the model");
        } catch (SnapshotCaptureException exception) {
            assertEquals(SnapshotCaptureException.Code.UNSUPPORTED_CONTINUATION,
                    exception.code());
        }
    }

    private static void assertDirectServiceCaptureRejected(StockMarketModel model) {
        try {
            new GameSessionSnapshotService(model).captureAtQuiescentBoundary();
            fail("V2 session must not be captured through the direct service");
        } catch (SnapshotCaptureException exception) {
            assertEquals(SnapshotCaptureException.Code.UNSUPPORTED_CONTINUATION,
                    exception.code());
        }
    }

    private static void assertRuntimeModeRejected(
            StockMarketModel model, BeliefRuntimeMode mode) {
        try {
            model.getLaoWangRuntime().requestBeliefMode(mode);
            fail("runtime mode request must obey the session mode boundary: " + mode);
        } catch (IllegalStateException expected) {
            // expected
        }
    }

    private static void assertLowLevelModeRejected(
            StockMarketModel model, BeliefRuntimeMode mode) {
        try {
            model.getLaoWangRuntime().beliefRuntime().requestMode(mode);
            fail("low-level mode request must obey the sticky V2 rollback rule: " + mode);
        } catch (IllegalStateException expected) {
            // expected
        }
    }

    private static void awaitBlocked(Thread thread) throws InterruptedException {
        assertNotNull("mode request thread was not recorded", thread);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (thread.getState() != Thread.State.BLOCKED && System.nanoTime() < deadline) {
            Thread.sleep(1L);
        }
        assertEquals("V2 request must wait on the capture lifecycle lock",
                Thread.State.BLOCKED, thread.getState());
    }

    private static final class BlockingCaptureModel extends StockMarketModel {
        private final CountDownLatch captureEntered = new CountDownLatch(1);
        private final CountDownLatch releaseCapture = new CountDownLatch(1);
        private volatile boolean blockClockRead;

        private BlockingCaptureModel(long seed, Clock clock) {
            super(seed, clock);
        }

        private void blockNextCaptureClockRead() {
            blockClockRead = true;
        }

        private CountDownLatch captureEntered() {
            return captureEntered;
        }

        private void releaseCapture() {
            releaseCapture.countDown();
        }

        @Override
        public long getClockMillisForSnapshot() {
            if (blockClockRead) {
                blockClockRead = false;
                captureEntered.countDown();
                try {
                    if (!releaseCapture.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("timed out waiting to release capture");
                    }
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("capture was interrupted", exception);
                }
            }
            return super.getClockMillisForSnapshot();
        }
    }

    @Test
    public void workingOrdersCaptureLogicalAgeAndFrozenReservationWithoutMutation() {
        try (StockMarketModel model = new StockMarketModel(1001L, FIXED_CLOCK)) {
            RetailInvestorAI trader = model.getRetailInvestors().get(0);
            long sequenceBefore = model.getOrderBook().currentOrderSequence();
            Order order = model.getOrderBook().createLimitOrder(
                    OrderSide.BUY, 9.50, 3, trader);
            assertTrue(model.getOrderBook().submitBuyOrderResult(order, model.getStock().getPrice()).accepted());
            long frozenCashAfterSubmit = trader.getAccount().snapshot().frozenCashCents();

            GameSessionSnapshot snapshot = model.captureSnapshot();
            GameSessionSnapshot repeat = model.captureSnapshot();

            assertEquals(sequenceBefore + 1, snapshot.orderBook().orderSequenceHighWater());
            assertEquals(snapshot.semanticFingerprint(), repeat.semanticFingerprint());
            assertEquals(sequenceBefore + 1, model.getOrderBook().currentOrderSequence());
            assertEquals(1, snapshot.orderBook().workingOrders().size());
            GameSessionSnapshot.WorkingOrderSnapshot captured =
                    snapshot.orderBook().workingOrders().get(0);
            assertEquals(order.getId(), captured.orderId());
            assertEquals(0L, captured.logicalPlacementTick());
            assertEquals(0L, captured.logicalAgeTicks());
            assertEquals(frozenCashAfterSubmit,
                    snapshot.accounts().stream()
                            .filter(account -> account.ownerId().equals(captured.ownerId()))
                            .findFirst().orElseThrow().frozenCashCents());
            assertEquals(frozenCashAfterSubmit, trader.getAccount().snapshot().frozenCashCents());
        }
    }

    @Test
    public void validatorRejectsAReorderedRootEvenThoughFingerprintIsSemantic() {
        try (StockMarketModel model = new StockMarketModel(20260911L, FIXED_CLOCK)) {
            GameSessionSnapshot original = model.captureSnapshot();
            List<GameSessionSnapshot.AccountSnapshot> reversed =
                    new ArrayList<>(original.accounts());
            Collections.reverse(reversed);
            GameSessionSnapshot reordered = new GameSessionSnapshot(
                    original.schemaVersion(), original.metadata(), original.session(), original.world(),
                    original.marketAnalyzer(), original.candle(), original.orderBook(), reversed,
                    original.transactionJournal(), original.rng(), original.events(), original.identities(),
                    original.actorRuntimes(), original.goalBeliefRisk(), original.pendingObservations());

            assertEquals(original.semanticFingerprint(), reordered.semanticFingerprint());
            try {
                GameSessionSnapshotValidator.validate(reordered);
                fail("validator must reject non-canonical account ordering");
            } catch (SnapshotCaptureException exception) {
                assertEquals(SnapshotCaptureException.Code.VALIDATION_FAILED,
                        exception.code());
            }
        }
    }
}
