package StockMainAction.persistence.session;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.StockMarketModel;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import org.junit.Test;

public class GameSessionRuntimeCareerLifecyclePermitAcceptanceTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void wrongModelBindingConsumesPermitBeforeRejectingWithoutCallingOperation()
            throws Exception {
        try (StockMarketModel live = new StockMarketModel(1301L, CLOCK);
                StockMarketModel foreign = new StockMarketModel(1302L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(live)) {
            ReentrantLock rootLock = lifecycleLock(runtime);
            AtomicInteger calls = new AtomicInteger();
            rootLock.lock();
            try {
                GameSessionRuntime.RootModelLifecyclePermit permit =
                        issueActivePermitWhileLocked(runtime, live);

                expectIllegalState("invalid root model lifecycle permit binding",
                        () -> foreign.withRootOwnedLifecycle(permit, () -> {
                            calls.incrementAndGet();
                            return null;
                        }));
                expectIllegalState("inactive or used",
                        () -> live.withRootOwnedLifecycle(permit, () -> {
                            calls.incrementAndGet();
                            return null;
                        }));
                assertEquals(0, calls.get());
            } finally {
                rootLock.unlock();
            }
        }
    }

    @Test
    public void operationFailureStillConsumesCorrectlyBoundPermit() throws Exception {
        try (StockMarketModel live = new StockMarketModel(1303L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(live)) {
            ReentrantLock rootLock = lifecycleLock(runtime);
            IllegalArgumentException sentinel = new IllegalArgumentException("operation sentinel");
            rootLock.lock();
            try {
                GameSessionRuntime.RootModelLifecyclePermit permit =
                        issueActivePermitWhileLocked(runtime, live);

                try {
                    live.withRootOwnedLifecycle(permit, () -> {
                        throw sentinel;
                    });
                    fail("The operation sentinel must propagate from the lifecycle bridge");
                } catch (IllegalArgumentException actual) {
                    assertSame(sentinel, actual);
                }

                expectIllegalState("inactive or used",
                        () -> live.withRootOwnedLifecycle(permit, () -> null));
            } finally {
                rootLock.unlock();
            }
        }
    }

    @Test
    public void generationMismatchConsumesPermitBeforeRejectingWithoutCallingOperation()
            throws Exception {
        try (StockMarketModel live = new StockMarketModel(1304L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(live)) {
            ReentrantLock rootLock = lifecycleLock(runtime);
            AtomicInteger calls = new AtomicInteger();
            rootLock.lock();
            try {
                GameSessionRuntime.RootModelLifecyclePermit permit =
                        createPermitWithGenerationWhileLocked(runtime, live,
                                runtime.currentGeneration().next());

                expectIllegalState("root lifecycle permit model/generation is stale",
                        () -> live.withRootOwnedLifecycle(permit, () -> {
                            calls.incrementAndGet();
                            return null;
                        }));
                expectIllegalState("inactive or used",
                        () -> live.withRootOwnedLifecycle(permit, () -> {
                            calls.incrementAndGet();
                            return null;
                        }));
                assertEquals(0, calls.get());
            } finally {
                rootLock.unlock();
            }
        }
    }

    @Test
    public void wrongThreadConsumesPermitBeforeRejectingWithoutCallingOperation()
            throws Exception {
        try (StockMarketModel live = new StockMarketModel(1305L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(live)) {
            ReentrantLock rootLock = lifecycleLock(runtime);
            AtomicInteger calls = new AtomicInteger();
            GameSessionRuntime.RootModelLifecyclePermit permit;
            rootLock.lock();
            try {
                permit = issueActivePermitWhileLocked(runtime, live);
            } finally {
                rootLock.unlock();
            }

            FutureTask<String> workerAttempt = new FutureTask<>(() -> {
                rootLock.lock();
                try {
                    live.withRootOwnedLifecycle(permit, () -> {
                        calls.incrementAndGet();
                        return "operation executed";
                    });
                    return "operation executed";
                } catch (IllegalStateException expected) {
                    return expected.getMessage();
                } finally {
                    rootLock.unlock();
                }
            });
            Thread worker = new Thread(workerAttempt, "root-lifecycle-permit-negative-test");
            worker.setDaemon(true);
            worker.start();

            assertEquals("invalid root model lifecycle permit binding",
                    workerAttempt.get(5, TimeUnit.SECONDS));
            assertEquals(0, calls.get());

            rootLock.lock();
            try {
                expectIllegalState("inactive or used",
                        () -> live.withRootOwnedLifecycle(permit, () -> {
                            calls.incrementAndGet();
                            return null;
                        }));
                assertEquals(0, calls.get());
            } finally {
                rootLock.unlock();
            }
        }
    }

    @Test
    public void activePermitRejectsRetiredRootWhileModelRemainsOpen() throws Exception {
        try (StockMarketModel live = new StockMarketModel(1306L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(live)) {
            ReentrantLock rootLock = lifecycleLock(runtime);
            AtomicInteger calls = new AtomicInteger();
            rootLock.lock();
            try {
                GameSessionRuntime.RootModelLifecyclePermit permit =
                        issueActivePermitWhileLocked(runtime, live);
                setField(runtime, "lifecycleState", SessionLifecycleState.RETIRED);
                assertEquals(SessionLifecycleState.RETIRED, runtime.lifecycleState());
                assertFalse(live.isClosedForSession());
                assertFalse(live.isSessionRetired());

                expectIllegalState("root lifecycle is not active: RETIRED",
                        () -> live.withRootOwnedLifecycle(permit, () -> {
                            calls.incrementAndGet();
                            return null;
                        }));
                expectIllegalState("inactive or used",
                        () -> live.withRootOwnedLifecycle(permit, () -> {
                            calls.incrementAndGet();
                            return null;
                        }));
                assertEquals(0, calls.get());
            } finally {
                try {
                    setField(runtime, "lifecycleState", SessionLifecycleState.ACTIVE);
                } finally {
                    rootLock.unlock();
                }
            }
        }
    }

    private static GameSessionRuntime.RootModelLifecyclePermit issueActivePermitWhileLocked(
            GameSessionRuntime runtime, StockMarketModel model) throws Exception {
        Class<?> purposeType = Class.forName(
                GameSessionRuntime.class.getName() + "$RootModelLifecyclePurpose");
        Object activePurpose = activeOperationPurpose(purposeType);

        Method issuer = GameSessionRuntime.class.getDeclaredMethod(
                "issueRootModelLifecyclePermit", StockMarketModel.class, purposeType);
        issuer.setAccessible(true);
        try {
            return (GameSessionRuntime.RootModelLifecyclePermit) issuer.invoke(
                    runtime, model, activePurpose);
        } catch (InvocationTargetException wrapped) {
            Throwable cause = wrapped.getCause();
            if (cause instanceof Exception) throw (Exception) cause;
            if (cause instanceof Error) throw (Error) cause;
            throw new AssertionError(cause);
        }
    }

    private static GameSessionRuntime.RootModelLifecyclePermit createPermitWithGenerationWhileLocked(
            GameSessionRuntime runtime, StockMarketModel model, SessionGeneration generation)
            throws Exception {
        Class<?> purposeType = Class.forName(
                GameSessionRuntime.class.getName() + "$RootModelLifecyclePurpose");
        Object activePurpose = activeOperationPurpose(purposeType);
        Class<?> permitType = GameSessionRuntime.RootModelLifecyclePermit.class;
        java.lang.reflect.Constructor<?> constructor = permitType.getDeclaredConstructor(
                GameSessionRuntime.class, StockMarketModel.class,
                SessionGeneration.class, purposeType);
        constructor.setAccessible(true);
        try {
            return (GameSessionRuntime.RootModelLifecyclePermit) constructor.newInstance(
                    runtime, model, generation, activePurpose);
        } catch (InvocationTargetException wrapped) {
            Throwable cause = wrapped.getCause();
            if (cause instanceof Exception) throw (Exception) cause;
            if (cause instanceof Error) throw (Error) cause;
            throw new AssertionError(cause);
        }
    }

    private static Object activeOperationPurpose(Class<?> purposeType) {
        Object activePurpose = null;
        for (Object constant : purposeType.getEnumConstants()) {
            if (((Enum<?>) constant).name().equals("ACTIVE_OPERATION")) {
                activePurpose = constant;
                break;
            }
        }
        assertTrue("ACTIVE_OPERATION purpose must remain available", activePurpose != null);
        return activePurpose;
    }

    private static ReentrantLock lifecycleLock(GameSessionRuntime runtime) throws Exception {
        Field field = GameSessionRuntime.class.getDeclaredField("lifecycleLock");
        field.setAccessible(true);
        return (ReentrantLock) field.get(runtime);
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static void expectIllegalState(String messagePart, Runnable action) {
        try {
            action.run();
            fail("Expected root lifecycle permit rejection containing: " + messagePart);
        } catch (IllegalStateException expected) {
            assertTrue("Unexpected rejection: " + expected.getMessage(),
                    expected.getMessage().contains(messagePart));
        }
    }
}
