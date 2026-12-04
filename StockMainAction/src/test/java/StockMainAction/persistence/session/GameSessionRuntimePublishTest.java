package StockMainAction.persistence.session;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.StockMarketModel;
import StockMainAction.persistence.restore.DetachedRestoredGameSession;
import StockMainAction.persistence.restore.GameSessionSnapshotRestoreService;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;

/** Atomic publish, generation and rollback evidence for Phase 2F.2C. */
public class GameSessionRuntimePublishTest {
    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void normalPublishSwapsExactlyOneAuthoritativeSession() {
        try (StockMarketModel live = new StockMarketModel(42L, FIXED_CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(live)) {
            GameSessionSnapshot source = live.captureSnapshot();
            try (DetachedRestoredGameSession candidate = restore(source)) {
                expectIllegalState(() -> candidate.model().executeMarketBuyResult(1),
                        "detached model must not accept production commands");
                SessionGeneration published = runtime.publish(candidate);

                assertEquals(new SessionGeneration(2L), published);
                assertEquals(new SessionGeneration(2L), runtime.currentGeneration());
                assertEquals(SessionLifecycleState.ACTIVE, runtime.lifecycleState());
                assertEquals(1, runtime.activeSessionCount());
                assertSame(candidate.model(), runtime.currentModel());
                assertEquals(DetachedRestoredGameSession.Lifecycle.PUBLISHED,
                        candidate.lifecycle());
                assertTrue(live.isSessionRetired());
                assertEquals(source.session().tick(), runtime.currentModel().getTimeStep());

                expectIllegalState(live::runSimulationTick, "retired model must not tick");
                runtime.runSimulationTick();
                assertEquals(source.session().tick() + 1,
                        runtime.currentModel().getTimeStep());
                assertSame(runtime.currentModel(), runtime.withCurrentSession(model -> model));
            }
        }
    }

    @Test
    public void preCommitFailureLeavesAUsableAndDisposesCandidate() {
        try (StockMarketModel live = new StockMarketModel(1001L, FIXED_CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(live)) {
            GameSessionSnapshot source = live.captureSnapshot();
            try (DetachedRestoredGameSession candidate = restore(source)) {
                runtime.setTestFailurePoint(GameSessionRuntime.PublishFailurePoint.BEFORE_COMMIT);
                try {
                    runtime.publish(candidate);
                    fail("pre-commit failure must reject publish");
                } catch (SessionPublishException exception) {
                    assertEquals(SessionPublishException.Code.PRE_COMMIT_FAILED,
                            exception.code());
                } finally {
                    runtime.setTestFailurePoint(GameSessionRuntime.PublishFailurePoint.NONE);
                }

                assertSame(live, runtime.currentModel());
                assertEquals(new SessionGeneration(1L), runtime.currentGeneration());
                assertEquals(SessionLifecycleState.ACTIVE, runtime.lifecycleState());
                assertEquals(DetachedRestoredGameSession.Lifecycle.DISPOSED,
                        candidate.lifecycle());
                live.runSimulationTick();
                assertEquals(1, live.getTimeStep());
            }
        }
    }

    @Test
    public void postCommitCleanupFailureKeepsBAuthoritative() {
        try (StockMarketModel live = new StockMarketModel(20260911L, FIXED_CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(live)) {
            GameSessionSnapshot source = live.captureSnapshot();
            try (DetachedRestoredGameSession candidate = restore(source)) {
                runtime.setTestFailurePoint(
                        GameSessionRuntime.PublishFailurePoint.AFTER_REFERENCE_SWAP_BEFORE_OLD_CLEANUP);
                try {
                    runtime.publish(candidate);
                    fail("post-commit failure must be reported");
                } catch (SessionPublishException exception) {
                    assertEquals(SessionPublishException.Code.POST_COMMIT_CLEANUP_FAILED,
                            exception.code());
                } finally {
                    runtime.setTestFailurePoint(GameSessionRuntime.PublishFailurePoint.NONE);
                }

                assertSame(candidate.model(), runtime.currentModel());
                assertEquals(new SessionGeneration(2L), runtime.currentGeneration());
                assertEquals(SessionLifecycleState.ACTIVE, runtime.lifecycleState());
                assertEquals(DetachedRestoredGameSession.Lifecycle.PUBLISHED,
                        candidate.lifecycle());
                assertTrue(live.isSessionRetired());
                runtime.runSimulationTick();
                assertEquals(source.session().tick() + 1,
                        runtime.currentModel().getTimeStep());
            }
        }
    }

    @Test
    public void staleDoubleAndDisposedPublishesAreRejected() {
        try (StockMarketModel live = new StockMarketModel(987654L, FIXED_CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(live)) {
            GameSessionSnapshot source = live.captureSnapshot();
            DetachedRestoredGameSession first = restore(source);
            DetachedRestoredGameSession second = restore(source);
            try {
                runtime.publish(first);
                try {
                    runtime.publish(first, new SessionGeneration(1L));
                    fail("stale generation must be rejected");
                } catch (SessionPublishException exception) {
                    assertEquals(SessionPublishException.Code.STALE_SESSION_GENERATION,
                            exception.code());
                }
                try {
                    runtime.publish(first);
                    fail("published token must not be reused");
                } catch (SessionPublishException exception) {
                    assertEquals(SessionPublishException.Code.SESSION_ALREADY_RETIRED,
                            exception.code());
                }

                second.disposeDetached();
                try {
                    runtime.publish(second);
                    fail("disposed token must not be published");
                } catch (SessionPublishException exception) {
                    assertEquals(SessionPublishException.Code.INVALID_DETACHED_SESSION,
                            exception.code());
                }
            } finally {
                first.close();
                second.close();
            }
        }
    }

    @Test
    public void concurrentPublishesHaveOneCommitAndOneStaleGeneration() throws Exception {
        try (StockMarketModel live = new StockMarketModel(42L, FIXED_CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(live)) {
            GameSessionSnapshot source = live.captureSnapshot();
            DetachedRestoredGameSession first = restore(source);
            DetachedRestoredGameSession second = restore(source);
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            AtomicReference<SessionGeneration> firstResult = new AtomicReference<>();
            AtomicReference<SessionGeneration> secondResult = new AtomicReference<>();
            AtomicReference<SessionPublishException.Code> firstFailure = new AtomicReference<>();
            AtomicReference<SessionPublishException.Code> secondFailure = new AtomicReference<>();
            SessionGeneration expectedGeneration = runtime.currentGeneration();
            Thread firstThread = publishThread(runtime, first, ready, start,
                    expectedGeneration, firstResult, firstFailure);
            Thread secondThread = publishThread(runtime, second, ready, start,
                    expectedGeneration, secondResult, secondFailure);
            firstThread.start();
            secondThread.start();
            ready.await();
            start.countDown();
            firstThread.join();
            secondThread.join();

            assertTrue((firstResult.get() != null) ^ (secondResult.get() != null));
            assertTrue(firstFailure.get() == null
                    ? secondFailure.get() == SessionPublishException.Code.STALE_SESSION_GENERATION
                    : firstFailure.get() == SessionPublishException.Code.STALE_SESSION_GENERATION);
            assertEquals(new SessionGeneration(2L), runtime.currentGeneration());
            assertEquals(1, runtime.activeSessionCount());
            first.close();
            second.close();
        }
    }

    private static Thread publishThread(GameSessionRuntime runtime,
            DetachedRestoredGameSession candidate, CountDownLatch ready, CountDownLatch start,
            SessionGeneration expectedGeneration,
            AtomicReference<SessionGeneration> result,
            AtomicReference<SessionPublishException.Code> failure) {
        return new Thread(() -> {
            ready.countDown();
            try {
                start.await();
                result.set(runtime.publish(candidate, expectedGeneration));
            } catch (SessionPublishException exception) {
                failure.set(exception.code());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                failure.set(SessionPublishException.Code.PRE_COMMIT_FAILED);
            }
        });
    }

    private static DetachedRestoredGameSession restore(GameSessionSnapshot source) {
        return GameSessionSnapshotRestoreService.restore(source, FIXED_CLOCK);
    }

    private static void expectIllegalState(Runnable action, String message) {
        try {
            action.run();
            fail(message);
        } catch (IllegalStateException expected) {
            // expected retired-session guard
        }
    }
}
