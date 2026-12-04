package StockMainAction.model;

import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.Trader;
import StockMainAction.model.testing.CareerModelTestAccess;
import StockMainAction.model.user.CareerAccountMutationGate;
import StockMainAction.model.user.UserAccount;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.junit.Test;
import static org.junit.Assert.*;

public class CareerCapturePermitTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void permitRejectsWrongBookThreadGenerationAndReuse() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(9104L, CLOCK);
                StockMarketModel wrongBookModel = StockMarketModel.createCareerSession(9105L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            Field gateField = StockMarketModel.class.getDeclaredField("careerAccountMutationGate");
            gateField.setAccessible(true);
            CareerAccountMutationGate gate = (CareerAccountMutationGate) gateField.get(model);
            Field rootPermitField = GameSessionRuntime.class.getDeclaredField("careerRootPermit");
            rootPermitField.setAccessible(true);
            StockMarketModel.CareerRootPermit rootPermit =
                    (StockMarketModel.CareerRootPermit) rootPermitField.get(runtime);
            Field orderBookLockField = StockMarketModel.class.getDeclaredField("orderBookLock");
            orderBookLockField.setAccessible(true);
            ReentrantLock orderBookLock = (ReentrantLock) orderBookLockField.get(model);
            OrderBook orderBook = CareerModelTestAccess.orderBook(model);
            SessionGeneration generation = runtime.currentGeneration();
            ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
                Thread thread = new Thread(task, "career-wrong-thread-permit-test");
                thread.setDaemon(true);
                return thread;
            });
            try {
                withRootModelLifecycle(runtime, model, () -> {
                    expectFailure(IllegalStateException.class, runtime::currentModel);
                    orderBookLock.lock();
                    try {
                        CareerCapturePermit permit = new CareerCapturePermit(
                                model, rootPermit, orderBook, gate,
                                participantAccounts(model), generation.value(),
                                model.getCareerTradingDaySnapshot().day(),
                                model.getCareerTradingDaySnapshot().phase(),
                                model.getCareerTradingDaySnapshot().tradingTicksCompleted(),
                                model.getTimeStep());
                        OrderBook wrongBook = CareerModelTestAccess.orderBook(wrongBookModel);
                        expectFailure(IllegalStateException.class,
                                () -> wrongBook.captureCareerCore(permit, generation.value()));
                        expectFailure(IllegalStateException.class,
                                () -> orderBook.captureCareerCore(permit, generation.next().value()));

                        Future<?> wrongThread = worker.submit(() ->
                                orderBook.captureCareerCore(permit, generation.value()));
                        ExecutionException wrongThreadFailure = expectFailure(ExecutionException.class,
                                () -> wrongThread.get(5, TimeUnit.SECONDS));
                        assertTrue(wrongThreadFailure.getCause() instanceof IllegalStateException);

                        OrderBook.CareerCoreCaptureFrame frame =
                                orderBook.captureCareerCore(permit, generation.value());
                        assertEquals(participantAccounts(model).size(),
                                frame.participantAccounts().size());
                        expectFailure(IllegalStateException.class,
                                () -> orderBook.captureCareerCore(permit, generation.value()));
                        return null;
                    } finally {
                        orderBookLock.unlock();
                    }
                });
            } finally {
                worker.shutdownNow();
                assertTrue(worker.awaitTermination(5, TimeUnit.SECONDS));
            }
        }
    }

    @Test
    public void permitIsConsumedWhenPendingGateRejectsExclusiveAdmission() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(9106L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            Field gateField = StockMarketModel.class.getDeclaredField("careerAccountMutationGate");
            gateField.setAccessible(true);
            CareerAccountMutationGate gate = (CareerAccountMutationGate) gateField.get(model);
            Field rootPermitField = GameSessionRuntime.class.getDeclaredField("careerRootPermit");
            rootPermitField.setAccessible(true);
            StockMarketModel.CareerRootPermit rootPermit =
                    (StockMarketModel.CareerRootPermit) rootPermitField.get(runtime);
            Field orderBookLockField = StockMarketModel.class.getDeclaredField("orderBookLock");
            orderBookLockField.setAccessible(true);
            ReentrantLock orderBookLock = (ReentrantLock) orderBookLockField.get(model);
            OrderBook orderBook = CareerModelTestAccess.orderBook(model);
            SessionGeneration generation = runtime.currentGeneration();

            withRootModelLifecycle(runtime, model, () -> {
                orderBookLock.lock();
                try {
                    var day = model.getCareerTradingDaySnapshot();
                    CareerCapturePermit permit = new CareerCapturePermit(
                            model, rootPermit, orderBook, gate, participantAccounts(model),
                            generation.value(), day.day(), day.phase(),
                            day.tradingTicksCompleted(), model.getTimeStep());
                    var orderState = orderBook.snapshot();
                    var sequenceState = orderBook.captureOrderSequenceState();
                    var accountState = participantAccounts(model).stream()
                            .map(UserAccount::snapshot).toList();
                    CareerAccountMutationGate.CheckpointToken token;
                    try (CareerAccountMutationGate.CaptureLease lease =
                            gate.acquireExclusiveCaptureLease()) {
                        token = lease.beginCheckpointPending();
                    }

                    IllegalStateException pendingFailure = expectFailure(IllegalStateException.class,
                            () -> orderBook.captureCareerCore(permit, generation.value()));
                    assertTrue(pendingFailure.getMessage().contains("CHECKPOINT_PENDING"));
                    gate.completeCheckpoint(token);
                    IllegalStateException reuseFailure = expectFailure(IllegalStateException.class,
                            () -> orderBook.captureCareerCore(permit, generation.value()));
                    assertTrue(reuseFailure.getMessage().contains("already consumed"));
                    assertEquals(orderState, orderBook.snapshot());
                    assertEquals(sequenceState, orderBook.captureOrderSequenceState());
                    assertEquals(accountState, participantAccounts(model).stream()
                            .map(UserAccount::snapshot).toList());
                    try (CareerAccountMutationGate.MutationLease ignored = gate.acquireMutationLease()) {
                        assertTrue(true);
                    }
                    return null;
                } finally {
                    orderBookLock.unlock();
                }
            });
        }
    }

    private static List<UserAccount> participantAccounts(StockMarketModel model) {
        List<Trader> actors = new ArrayList<>();
        actors.addAll(CareerModelTestAccess.allTraders(model));
        Set<UserAccount> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        List<UserAccount> accounts = new ArrayList<>();
        for (Trader actor : actors) {
            if (seen.add(actor.getAccount())) accounts.add(actor.getAccount());
        }
        return List.copyOf(accounts);
    }

    private static <T> T withRootModelLifecycle(
            GameSessionRuntime runtime, StockMarketModel model, Supplier<T> operation) {
        try {
            Field rootLockField = GameSessionRuntime.class.getDeclaredField("lifecycleLock");
            rootLockField.setAccessible(true);
            ReentrantLock rootLock = (ReentrantLock) rootLockField.get(runtime);
            Field modelLockField = StockMarketModel.class.getDeclaredField("simulationLifecycleLock");
            modelLockField.setAccessible(true);
            Object modelLock = modelLockField.get(model);
            rootLock.lock();
            try {
                synchronized (modelLock) {
                    return operation.get();
                }
            } finally {
                rootLock.unlock();
            }
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("test root/model lifecycle fixture failed", failure);
        }
    }

    private static <T extends Throwable> T expectFailure(Class<T> expected, ThrowingRunnable action) {
        try {
            action.run();
        } catch (Throwable failure) {
            if (expected.isInstance(failure)) return expected.cast(failure);
            throw new AssertionError("expected " + expected.getSimpleName() + " but got " + failure,
                    failure);
        }
        throw new AssertionError("expected " + expected.getSimpleName());
    }

    @FunctionalInterface
    private interface ThrowingRunnable { void run() throws Exception; }
}
