package StockMainAction.persistence.session;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.Schema2SnapshotValidationBridge;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.RetailInvestorAI;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.strategy.OrderAgeTracker;
import StockMainAction.persistence.restore.DetachedRestoredGameSession;
import StockMainAction.persistence.restore.Schema2RestoreValidationBridge;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

/** Generation and public-gate evidence for validation-only schema-2 publish. */
public class Schema2PublishValidationTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void publicGateAndSharedGenerationCorePreserveOldSessionOnStaleOrFailure() {
        GameSessionSnapshot source = schema2Source();
        try (GameSessionRuntime runtime = new GameSessionRuntime(new StockMarketModel(1001L, CLOCK));
                DetachedRestoredGameSession first = restore(source)) {
            StockMarketModel original = runtime.currentModel();
            SessionGeneration generationOne = runtime.currentGeneration();
            expectIllegalState(first::model);
            expectIllegalState(first::sourceSnapshot);
            expectIllegalState(first::restoredFingerprint);
            expectIllegalState(first::markPublished);
            try {
                runtime.publish(first, generationOne);
                fail("public schema-2 publish must remain closed");
            } catch (SessionPublishException expected) {
                assertEquals(SessionPublishException.Code.INVALID_DETACHED_SESSION, expected.code());
            }
            assertSame(original, runtime.currentModel());
            assertEquals(generationOne, runtime.currentGeneration());
            assertTrue(first.isDisposed());
            assertTrue(Schema2RestoreValidationBridge.modelClosedForTest(first));

            SessionGeneration generationTwo;
            try (DetachedRestoredGameSession accepted = restore(source)) {
                generationTwo = Schema2PublishValidationBridge.publish(
                        runtime, accepted, generationOne);
            }
            assertEquals(2L, generationTwo.value());
            assertNotSame(original, runtime.currentModel());

            try (DetachedRestoredGameSession stale = restore(source)) {
                StockMarketModel beforeStale = runtime.currentModel();
                try {
                    Schema2PublishValidationBridge.publish(runtime, stale, generationOne);
                    fail("stale generation must be rejected");
                } catch (SessionPublishException expected) {
                    assertEquals(SessionPublishException.Code.STALE_SESSION_GENERATION, expected.code());
                }
                assertSame(beforeStale, runtime.currentModel());
                assertEquals(generationTwo, runtime.currentGeneration());
                assertTrue(stale.isDisposed());
                assertTrue(Schema2RestoreValidationBridge.modelClosedForTest(stale));
            }

            try (DetachedRestoredGameSession failing = restore(source)) {
                StockMarketModel beforeFailure = runtime.currentModel();
                Schema2PublishValidationBridge.failBeforeCommit(runtime);
                try {
                    Schema2PublishValidationBridge.publish(runtime, failing, generationTwo);
                    fail("pre-commit failure must be surfaced");
                } catch (SessionPublishException expected) {
                    assertEquals(SessionPublishException.Code.PRE_COMMIT_FAILED, expected.code());
                } finally {
                    Schema2PublishValidationBridge.clearFailure(runtime);
                }
                assertSame(beforeFailure, runtime.currentModel());
                assertEquals(generationTwo, runtime.currentGeneration());
            }
        }
    }

    @Test
    public void recoverableErrorBeforeReferenceSwapKeepsOldSessionAndReleasesCandidateLease() {
        GameSessionSnapshot source = schema2Source();
        try (GameSessionRuntime runtime = new GameSessionRuntime(new StockMarketModel(1001L, CLOCK));
                DetachedRestoredGameSession candidate = restore(source)) {
            StockMarketModel original = runtime.currentModel();
            SessionGeneration generation = runtime.currentGeneration();
            runtime.setTestFailurePoint(
                    GameSessionRuntime.PublishFailurePoint.ERROR_AFTER_ACTIVATION_BEFORE_REFERENCE_SWAP);
            try {
                Schema2PublishValidationBridge.publish(runtime, candidate, generation);
                fail("the injected Error must be rethrown");
            } catch (AssertionError expected) {
                assertEquals("injected Error after activation before reference swap", expected.getMessage());
            } finally {
                runtime.setTestFailurePoint(GameSessionRuntime.PublishFailurePoint.NONE);
            }

            assertSame(original, runtime.currentModel());
            assertEquals(generation, runtime.currentGeneration());
            assertEquals(SessionLifecycleState.ACTIVE, runtime.lifecycleState());
            assertTrue(candidate.isDisposed());
            assertTrue(Schema2RestoreValidationBridge.modelClosedForTest(candidate));
            assertTrue(Schema2RestoreValidationBridge.validationClockReleasedForTest(candidate));
        }
    }

    @Test
    public void recoverableErrorAfterReferenceSwapCompletesCommitWithoutDisposingNewSession() {
        GameSessionSnapshot source = schema2Source();
        for (GameSessionRuntime.PublishFailurePoint point : new GameSessionRuntime.PublishFailurePoint[] {
                GameSessionRuntime.PublishFailurePoint.ERROR_AFTER_REFERENCE_SWAP_BEFORE_ROOT_STATE,
                GameSessionRuntime.PublishFailurePoint.ERROR_AFTER_GENERATION_UPDATE}) {
            try (GameSessionRuntime runtime = new GameSessionRuntime(new StockMarketModel(1001L, CLOCK));
                    DetachedRestoredGameSession candidate = restore(source)) {
                StockMarketModel original = runtime.currentModel();
                SessionGeneration generation = runtime.currentGeneration();
                runtime.setTestFailurePoint(point);
                try {
                    Schema2PublishValidationBridge.publish(runtime, candidate, generation);
                    fail("the injected post-swap Error must be rethrown");
                } catch (AssertionError expected) {
                    assertTrue(expected.getMessage().startsWith("injected Error"));
                } finally {
                    runtime.setTestFailurePoint(GameSessionRuntime.PublishFailurePoint.NONE);
                }

                assertNotSame(original, runtime.currentModel());
                assertEquals(new SessionGeneration(generation.value() + 1), runtime.currentGeneration());
                assertEquals(SessionLifecycleState.ACTIVE, runtime.lifecycleState());
                assertTrue(candidate.isPublished());
                assertTrue(original.isClosedForSession());
                assertTrue(Schema2RestoreValidationBridge.validationClockReleasedForTest(candidate));
            }
        }
    }

    @Test
    public void listenerErrorIsRethrownAfterEachListenerIsNotifiedOnce() {
        GameSessionSnapshot source = schema2Source();
        AtomicInteger firstListenerCalls = new AtomicInteger();
        AtomicInteger lastListenerCalls = new AtomicInteger();
        try (GameSessionRuntime runtime = new GameSessionRuntime(new StockMarketModel(1001L, CLOCK));
                DetachedRestoredGameSession candidate = restore(source)) {
            StockMarketModel original = runtime.currentModel();
            SessionGeneration generation = runtime.currentGeneration();
            runtime.addSessionListener((oldSession, newSession, nextGeneration) ->
                    firstListenerCalls.incrementAndGet());
            runtime.addSessionListener((oldSession, newSession, nextGeneration) -> {
                throw new AssertionError("injected listener Error");
            });
            runtime.addSessionListener((oldSession, newSession, nextGeneration) ->
                    lastListenerCalls.incrementAndGet());

            try {
                Schema2PublishValidationBridge.publish(runtime, candidate, generation);
                fail("the original listener Error must be rethrown after notifications");
            } catch (AssertionError expected) {
                assertEquals("injected listener Error", expected.getMessage());
            }

            assertNotSame(original, runtime.currentModel());
            assertEquals(new SessionGeneration(generation.value() + 1), runtime.currentGeneration());
            assertEquals(SessionLifecycleState.ACTIVE, runtime.lifecycleState());
            assertTrue(candidate.isPublished());
            assertTrue(original.isClosedForSession());
            assertEquals(1, firstListenerCalls.get());
            assertEquals(1, lastListenerCalls.get());
        }
    }

    @Test
    public void listenerErrorDoesNotReplacePostCommitPublishFailure() {
        GameSessionSnapshot source = schema2Source();
        AtomicInteger listenerCalls = new AtomicInteger();
        try (GameSessionRuntime runtime = new GameSessionRuntime(new StockMarketModel(1001L, CLOCK));
                DetachedRestoredGameSession candidate = restore(source)) {
            StockMarketModel original = runtime.currentModel();
            SessionGeneration generation = runtime.currentGeneration();
            runtime.addSessionListener((oldSession, newSession, nextGeneration) -> {
                listenerCalls.incrementAndGet();
                throw new AssertionError("injected listener Error");
            });
            Schema2PublishValidationBridge.failAfterSwap(runtime);
            try {
                try {
                    Schema2PublishValidationBridge.publish(runtime, candidate, generation);
                    fail("the post-commit publish failure must be preserved");
                } catch (SessionPublishException expected) {
                    assertEquals(SessionPublishException.Code.POST_COMMIT_CLEANUP_FAILED,
                            expected.code());
                    assertEquals(1, expected.getSuppressed().length);
                    assertEquals("injected listener Error",
                            expected.getSuppressed()[0].getMessage());
                }
            } finally {
                Schema2PublishValidationBridge.clearFailure(runtime);
            }

            assertNotSame(original, runtime.currentModel());
            assertEquals(new SessionGeneration(generation.value() + 1), runtime.currentGeneration());
            assertEquals(SessionLifecycleState.ACTIVE, runtime.lifecycleState());
            assertTrue(candidate.isPublished());
            assertTrue(original.isClosedForSession());
            assertEquals(1, listenerCalls.get());
        }
    }

    @Test
    public void fatalListenerErrorRemainsPrimaryAndRetainsPublishFailure() {
        GameSessionSnapshot source = schema2Source();
        AtomicInteger listenerCalls = new AtomicInteger();
        try (GameSessionRuntime runtime = new GameSessionRuntime(new StockMarketModel(1001L, CLOCK));
                DetachedRestoredGameSession candidate = restore(source)) {
            StockMarketModel original = runtime.currentModel();
            SessionGeneration generation = runtime.currentGeneration();
            runtime.addSessionListener((oldSession, newSession, nextGeneration) -> {
                listenerCalls.incrementAndGet();
                throw new ThreadDeath();
            });
            Schema2PublishValidationBridge.failAfterSwap(runtime);
            try {
                try {
                    Schema2PublishValidationBridge.publish(runtime, candidate, generation);
                    fail("fatal listener Error must remain primary");
                } catch (ThreadDeath expected) {
                    assertEquals(1, expected.getSuppressed().length);
                    assertTrue(expected.getSuppressed()[0] instanceof SessionPublishException);
                    assertEquals(SessionPublishException.Code.POST_COMMIT_CLEANUP_FAILED,
                            ((SessionPublishException) expected.getSuppressed()[0]).code());
                }
            } finally {
                Schema2PublishValidationBridge.clearFailure(runtime);
            }

            assertNotSame(original, runtime.currentModel());
            assertEquals(new SessionGeneration(generation.value() + 1), runtime.currentGeneration());
            assertEquals(SessionLifecycleState.ACTIVE, runtime.lifecycleState());
            assertTrue(candidate.isPublished());
            assertTrue(original.isClosedForSession());
            assertEquals(1, listenerCalls.get());
        }
    }

    @Test
    public void callerCannotCreateSchema2Token() {
        assertEquals("public detached-session constructors must remain unavailable",
                0, DetachedRestoredGameSession.class.getConstructors().length);
    }

    @Test
    public void commitRechecksLiveStateAndDisposesChangedCandidate() {
        GameSessionSnapshot source = schema2Source();
        try (GameSessionRuntime runtime = new GameSessionRuntime(new StockMarketModel(1001L, CLOCK));
                DetachedRestoredGameSession candidate = restore(source)) {
            StockMarketModel original = runtime.currentModel();
            SessionGeneration generation = runtime.currentGeneration();
            // A test-only reflective bridge simulates an illicit alias: ordinary
            // callers cannot obtain the model from a schema-2 token.
            Schema2RestoreValidationBridge.requestModeForTest(candidate, BeliefRuntimeMode.BELIEF_OFF);
            expectPublishFailure(runtime, candidate, generation,
                    SessionPublishException.Code.PRE_COMMIT_FAILED);
            assertSame(original, runtime.currentModel());
            assertEquals(generation, runtime.currentGeneration());
            assertTrue(candidate.isDisposed());
            assertTrue(Schema2RestoreValidationBridge.modelClosedForTest(candidate));
        }
    }

    @Test
    public void clockRemainsFrozenForAgeSensitiveRecaptureUntilCommit() {
        MutableClock clock = new MutableClock(CLOCK.millis());
        GameSessionSnapshot source = schema2SourceWithCommitAges(clock);
        assertTrue("test needs a journal record with a real relative age",
                source.transactionJournal().records().stream()
                        .anyMatch(record -> record.ageMillisAtCapture() >= 2_000L));
        assertTrue("test needs a tracked retail order age",
                source.actorRuntimes().stream().anyMatch(runtime ->
                        !runtime.continuation().trackedOrderAgesMillis().isEmpty()));
        assertTrue("test needs a market-maker relative age",
                source.actorRuntimes().stream().filter(runtime -> "MARKET_MAKER".equals(runtime.family()))
                        .anyMatch(runtime -> runtime.continuation().marketBehavior() != null
                                && runtime.continuation().marketBehavior().lastOrderAgeMillis() >= 0));
        long anchor = clock.millis();
        try (GameSessionRuntime runtime = new GameSessionRuntime(new StockMarketModel(1001L, clock));
                DetachedRestoredGameSession candidate = Schema2RestoreValidationBridge.restore(source, clock)) {
            clock.advance(5_000L);
            assertEquals(anchor, Schema2RestoreValidationBridge.modelClockMillisForTest(candidate));
            assertEquals(new SessionGeneration(2L), Schema2PublishValidationBridge.publish(
                    runtime, candidate, runtime.currentGeneration()));
            assertEquals(clock.millis(), runtime.currentModel().getClockMillisForSnapshot());
        }
    }

    @Test
    public void overflowAndFailureAfterActivationDisposeCandidateAndReleaseClock() {
        MutableClock clock = new MutableClock(CLOCK.millis());
        GameSessionSnapshot source = schema2SourceWithJournal(clock);
        try (GameSessionRuntime runtime = new GameSessionRuntime(new StockMarketModel(1001L, clock))) {
            StockMarketModel original = runtime.currentModel();
            SessionGeneration originalGeneration = runtime.currentGeneration();
            try (DetachedRestoredGameSession candidate = Schema2RestoreValidationBridge.restore(source, clock)) {
                Schema2PublishValidationBridge.failAfterActivation(runtime);
                try {
                    expectPublishFailure(runtime, candidate, originalGeneration,
                            SessionPublishException.Code.PRE_COMMIT_FAILED);
                } finally {
                    Schema2PublishValidationBridge.clearFailure(runtime);
                }
                clock.advance(3_000L);
                assertSame(original, runtime.currentModel());
                assertEquals(originalGeneration, runtime.currentGeneration());
                assertTrue(candidate.isDisposed());
                assertTrue(Schema2RestoreValidationBridge.modelClosedForTest(candidate));
                assertEquals(clock.millis(), Schema2RestoreValidationBridge.modelClockMillisForTest(candidate));
            }

            try (DetachedRestoredGameSession overflow = Schema2RestoreValidationBridge.restore(source, clock)) {
                Schema2PublishValidationBridge.exhaustGeneration(runtime);
                SessionGeneration exhausted = runtime.currentGeneration();
                expectPublishFailure(runtime, overflow, exhausted,
                        SessionPublishException.Code.PRE_COMMIT_FAILED);
                clock.advance(3_000L);
                assertSame(original, runtime.currentModel());
                assertEquals(exhausted, runtime.currentGeneration());
                assertTrue(overflow.isDisposed());
                assertTrue(Schema2RestoreValidationBridge.modelClosedForTest(overflow));
                assertEquals(clock.millis(), Schema2RestoreValidationBridge.modelClockMillisForTest(overflow));
            }
        }
    }

    @Test
    public void postSwapFailureKeepsNewSessionAndReleasesClock() {
        MutableClock clock = new MutableClock(CLOCK.millis());
        GameSessionSnapshot source = schema2SourceWithJournal(clock);
        try (GameSessionRuntime runtime = new GameSessionRuntime(new StockMarketModel(1001L, clock));
                DetachedRestoredGameSession candidate = Schema2RestoreValidationBridge.restore(source, clock)) {
            StockMarketModel original = runtime.currentModel();
            clock.advance(3_000L);
            Schema2PublishValidationBridge.failAfterSwap(runtime);
            try {
                expectPublishFailure(runtime, candidate, runtime.currentGeneration(),
                        SessionPublishException.Code.POST_COMMIT_CLEANUP_FAILED);
            } finally {
                Schema2PublishValidationBridge.clearFailure(runtime);
            }
            assertNotSame(original, runtime.currentModel());
            assertEquals(new SessionGeneration(2L), runtime.currentGeneration());
            assertTrue(candidate.isPublished());
            assertEquals(clock.millis(), runtime.currentModel().getClockMillisForSnapshot());
        }
    }

    private static void expectPublishFailure(GameSessionRuntime runtime,
            DetachedRestoredGameSession candidate, SessionGeneration generation,
            SessionPublishException.Code code) {
        try {
            Schema2PublishValidationBridge.publish(runtime, candidate, generation);
            fail("publish must fail: " + code);
        } catch (SessionPublishException expected) {
            assertEquals(code, expected.code());
        }
    }

    private static void expectIllegalState(Runnable action) {
        try {
            action.run();
            fail("schema-2 token must not expose or consume detached state");
        } catch (IllegalStateException expected) {
            // fixed gate
        }
    }

    private static GameSessionSnapshot schema2SourceWithJournal(MutableClock clock) {
        try (StockMarketModel model = new StockMarketModel(42L, clock)) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            model.runSimulationTick();
            double price = model.getStock().getPrice();
            Order sell = Order.createLimitSellOrder(price, 2, model.getMarketMakers().get(0));
            assertTrue(model.getOrderBook().submitSellOrderResult(sell, price).accepted());
            model.executeMarketBuyResult(2);
            clock.advance(2_000L);
            return Schema2SnapshotValidationBridge.capture(model);
        }
    }

    private static GameSessionSnapshot schema2SourceWithCommitAges(MutableClock clock) {
        try (StockMarketModel model = new StockMarketModel(42L, clock)) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            model.runSimulationTick();
            RetailInvestorAI retail = model.getRetailInvestors().get(0);
            double price = model.getStock().getPrice();
            Order trackedOrder = model.getOrderBook().createLimitOrder(
                    OrderSide.BUY, price - 0.50, 1, retail);
            assertTrue(model.getOrderBook().submitBuyOrderResult(trackedOrder, price).accepted());
            try {
                Field field = RetailInvestorAI.class.getDeclaredField("orderAges");
                field.setAccessible(true);
                ((OrderAgeTracker) field.get(retail)).track(trackedOrder.getId());
            } catch (ReflectiveOperationException exception) {
                throw new AssertionError("test could not track the retail order age", exception);
            }
            Order sell = Order.createLimitSellOrder(price, 2, model.getMarketMakers().get(0));
            assertTrue(model.getOrderBook().submitSellOrderResult(sell, price).accepted());
            model.executeMarketBuyResult(2);
            clock.advance(2_000L);
            return Schema2SnapshotValidationBridge.capture(model);
        }
    }

    private static final class MutableClock extends Clock {
        private final AtomicLong millis;
        private final ZoneId zone;

        MutableClock(long initialMillis) { this(new AtomicLong(initialMillis), ZoneOffset.UTC); }
        private MutableClock(AtomicLong millis, ZoneId zone) {
            this.millis = millis;
            this.zone = zone;
        }
        void advance(long amount) { millis.addAndGet(amount); }
        @Override public ZoneId getZone() { return zone; }
        @Override public Clock withZone(ZoneId value) { return new MutableClock(millis, value); }
        @Override public Instant instant() { return Instant.ofEpochMilli(millis()); }
        @Override public long millis() { return millis.get(); }
    }

    private static GameSessionSnapshot schema2Source() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            model.runSimulationTick();
            return Schema2SnapshotValidationBridge.capture(model);
        }
    }

    private static DetachedRestoredGameSession restore(GameSessionSnapshot source) {
        return Schema2RestoreValidationBridge.restore(source, CLOCK);
    }
}
