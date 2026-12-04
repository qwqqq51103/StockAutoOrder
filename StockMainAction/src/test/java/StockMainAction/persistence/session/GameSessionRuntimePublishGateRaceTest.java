package StockMainAction.persistence.session;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.Schema2SnapshotValidationBridge;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.agent.LaoWangBeliefRuntime;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.persistence.restore.DetachedRestoredGameSession;
import StockMainAction.persistence.restore.GameSessionSnapshotRestoreService;
import StockMainAction.persistence.restore.SnapshotRestoreException;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;

/** Authoritative public publish checks under root and child mutation races. */
public class GameSessionRuntimePublishGateRaceTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void unknownSchemaIsRejectedBeforeAnySwap() {
        try (StockMarketModel sourceModel = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(new StockMarketModel(1001L, CLOCK))) {
            GameSessionSnapshot v1 = sourceModel.captureSnapshot();
            GameSessionSnapshot unknown = new GameSessionSnapshot(3, v1.metadata(), v1.session(),
                    v1.world(), v1.marketAnalyzer(), v1.candle(), v1.orderBook(), v1.accounts(),
                    v1.transactionJournal(), v1.rng(), v1.events(), v1.identities(),
                    v1.actorRuntimes(), v1.goalBeliefRisk(), v1.pendingObservations());
            StockMarketModel original = runtime.currentModel();
            try {
                GameSessionSnapshotRestoreService.restore(unknown, CLOCK);
                fail("unknown schema must be rejected before a detached token is issued");
            } catch (SnapshotRestoreException expected) {
                assertEquals(SnapshotRestoreException.Code.INVALID_SNAPSHOT, expected.code());
            }
            assertSame(original, runtime.currentModel());
            assertEquals(new SessionGeneration(1L), runtime.currentGeneration());
        }
    }

    @Test
    public void modelV2MutationUnderLifecycleIsRejectedBeforeValidPublish() throws Exception {
        try (StockMarketModel sourceModel = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(new StockMarketModel(1001L, CLOCK))) {
            GameSessionSnapshot v1 = sourceModel.captureSnapshot();
            try (DetachedRestoredGameSession candidate =
                    GameSessionSnapshotRestoreService.restore(v1, CLOCK)) {
                StockMarketModel candidateModel = candidate.model();
                StockMarketModel original = runtime.currentModel();
                CountDownLatch held = new CountDownLatch(1);
                CountDownLatch mutate = new CountDownLatch(1);
                AtomicReference<Throwable> mutationFailure = new AtomicReference<>();
                Thread holder = new Thread(() -> {
                    try {
                        candidateModel.withSessionLifecycle(() -> {
                            held.countDown();
                            await(mutate);
                            try {
                                candidateModel.setLaoWangBeliefRuntimeMode(
                                        BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
                            } catch (Throwable failure) {
                                mutationFailure.set(failure);
                            }
                            return null;
                        });
                    } catch (Throwable exception) {
                        mutationFailure.set(exception);
                    }
                }, "test-model-mutation");
                AtomicReference<Throwable> publication = new AtomicReference<>();
                Thread publisher = publishThread(runtime, candidate, publication);
                holder.start();
                try {
                    assertTrue("model lock was not acquired", held.await(5, TimeUnit.SECONDS));
                    publisher.start();
                    awaitBlocked(publisher);
                } finally {
                    mutate.countDown();
                    holder.join(5_000L);
                    publisher.join(5_000L);
                }
                assertFalse(holder.isAlive());
                assertFalse(publisher.isAlive());
                assertTrue("V1-origin model mutation must be rejected",
                        mutationFailure.get() instanceof IllegalStateException);
                assertEquals(null, publication.get());
                assertSame(candidateModel, runtime.currentModel());
                assertTrue(runtime.currentModel() != original);
                assertEquals(new SessionGeneration(2L), runtime.currentGeneration());
                assertEquals(BeliefRuntimeMode.BELIEF_OFF,
                        candidateModel.getLaoWangBeliefRuntimeMode());
            }
        }
    }

    @Test
    public void childV2MutationWithoutLifecycleLockFailsFastAndPublishCompletes()
            throws Exception {
        LaoWangBeliefRuntime.RuntimeState v2State = schema2BeliefState();
        try (StockMarketModel sourceModel = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(new StockMarketModel(1001L, CLOCK))) {
            GameSessionSnapshot v1 = sourceModel.captureSnapshot();
            try (DetachedRestoredGameSession candidate =
                    GameSessionSnapshotRestoreService.restore(v1, CLOCK)) {
                StockMarketModel candidateModel = candidate.model();
                StockMarketModel original = runtime.currentModel();
                LaoWangBeliefRuntime child = candidateModel.getLaoWangRuntime().beliefRuntime();
                LaoWangBeliefRuntime.RuntimeState beforeMutation = child.captureState();
                CountDownLatch held = new CountDownLatch(1);
                CountDownLatch mutate = new CountDownLatch(1);
                AtomicReference<Throwable> mutationFailure = new AtomicReference<>();
                AtomicReference<Throwable> lifecycleFailure = new AtomicReference<>();
                Thread holder = new Thread(() -> {
                    synchronized (child) {
                        held.countDown();
                        await(mutate);
                        try {
                            child.restoreContinuationState(v2State);
                        } catch (Throwable failure) {
                            mutationFailure.set(failure);
                        }
                    }
                }, "test-child-mutation");
                CountDownLatch lifecycleHeld = new CountDownLatch(1);
                CountDownLatch captureChild = new CountDownLatch(1);
                Thread lifecycleHolder = new Thread(() -> {
                    try {
                        candidateModel.withSessionLifecycle(() -> {
                            lifecycleHeld.countDown();
                            await(captureChild);
                            child.captureState();
                            return null;
                        });
                    } catch (Throwable failure) {
                        lifecycleFailure.set(failure);
                    }
                }, "test-lifecycle-capture");
                AtomicReference<Throwable> publication = new AtomicReference<>();
                Thread publisher = publishThread(runtime, candidate, publication);
                holder.start();
                lifecycleHolder.start();
                try {
                    assertTrue("child lock was not acquired", held.await(5, TimeUnit.SECONDS));
                    assertTrue("model lifecycle lock was not acquired",
                            lifecycleHeld.await(5, TimeUnit.SECONDS));
                    captureChild.countDown();
                    awaitBlocked(lifecycleHolder);
                    publisher.start();
                    awaitBlocked(publisher);
                } finally {
                    mutate.countDown();
                    holder.join(5_000L);
                    lifecycleHolder.join(5_000L);
                    publisher.join(5_000L);
                }
                assertFalse(holder.isAlive());
                assertFalse(lifecycleHolder.isAlive());
                assertFalse(publisher.isAlive());
                assertEquals(null, lifecycleFailure.get());
                assertTrue("child restore without the lifecycle lock must fail fast",
                        mutationFailure.get() instanceof IllegalStateException);
                assertEquals(beforeMutation, child.captureState());
                assertEquals(null, publication.get());
                assertSame(candidateModel, runtime.currentModel());
                assertTrue(runtime.currentModel() != original);
                assertEquals(new SessionGeneration(2L), runtime.currentGeneration());
                try {
                    child.restoreContinuationState(v2State);
                    fail("published V1-origin child must reject direct V2 restore");
                } catch (IllegalStateException expected) {
                    assertTrue(candidateModel.isSnapshotCaptureSupported());
                }
            }
        }
    }

    private static LaoWangBeliefRuntime.RuntimeState schema2BeliefState() {
        try (StockMarketModel source = new StockMarketModel(42L, CLOCK)) {
            source.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            source.runSimulationTick();
            return Schema2SnapshotValidationBridge.capture(source)
                    .laoWangDepthV2Continuation().state().beliefState();
        }
    }

    private static Thread publishThread(GameSessionRuntime runtime,
            DetachedRestoredGameSession candidate, AtomicReference<Throwable> result) {
        return new Thread(() -> {
            try {
                runtime.publish(candidate);
                result.set(null);
            } catch (Throwable exception) {
                result.set(exception);
            }
        }, "test-publication");
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) throw new AssertionError("timed out waiting for mutation");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(exception);
        }
    }

    private static void awaitBlocked(Thread thread) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (thread.isAlive() && thread.getState() != Thread.State.BLOCKED
                && System.nanoTime() < deadline) {
            Thread.yield();
        }
        assertEquals("thread must reach the contested monitor", Thread.State.BLOCKED, thread.getState());
    }
}
