package StockMainAction.persistence.session;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.testing.CareerModelTestAccess;
import StockMainAction.model.MarketBehavior;
import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.core.CommittedTradePublicationException;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.OrderBookSnapshot;
import StockMainAction.model.core.Trader;
import StockMainAction.model.game.CareerTradingDaySnapshot;
import StockMainAction.model.user.CareerAccountMutationGate;
import StockMainAction.model.user.UserAccount;
import StockMainAction.persistence.capture.SnapshotCaptureException;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.junit.Test;
import static org.junit.Assert.*;

public class GameSessionRuntimeCareerCaptureTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void rootCaptureCopiesTheFullAccountInventoryWithoutOpeningCareerPersistence() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(9101L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            SessionGeneration generation = runtime.currentGeneration();
            GameSessionRuntime.CareerCaptureExpectation expectation =
                    runtime.careerCoreProbeExpectation(generation);
            assertTrue(CareerModelTestAccess.orderBook(model).getBuyOrders().isEmpty());
            assertTrue(CareerModelTestAccess.orderBook(model).getSellOrders().isEmpty());
            StockMarketModel.CareerCoreCaptureFrame frame =
                    runtime.captureCareerCoreProbe(expectation);

            List<UserAccount> expectedAccounts = participantAccounts(model);
            assertTrue("the model inventory must include multiple participants", expectedAccounts.size() > 1);
            List<AccountSnapshot> captured = frame.orderBookAndAccounts().participantAccounts();
            assertEquals(expectedAccounts.size(), captured.size());
            for (int i = 0; i < expectedAccounts.size(); i++) {
                assertEquals(expectedAccounts.get(i).snapshot(), captured.get(i));
            }
            assertEquals(runtime.currentGeneration().value(), frame.generation());
            assertEquals(model.getCareerTradingDaySnapshot().day(), frame.dayNumber());
            assertFalse(model.isSnapshotCaptureSupported());
            expectFailure(IllegalStateException.class, runtime::assertCurrentSessionPersistenceAllowed);
            expectFailure(IllegalStateException.class, runtime::assertCurrentCareerPersistenceUnsupported);
            expectFailure(SnapshotCaptureException.class, runtime::captureSnapshot);
            expectFailure(UnsupportedOperationException.class, () -> captured.add(captured.get(0)));
        }
    }

    @Test
    public void staleGenerationIsRejectedBeforeCareerCapture() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(9102L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            SessionGeneration stale = runtime.currentGeneration().next();
            expectFailure(SessionPublishException.class,
                    () -> runtime.careerCoreProbeExpectation(stale));
            assertEquals(1L, runtime.currentGeneration().value());
            SessionGeneration current = runtime.currentGeneration();
            GameSessionRuntime.CareerCaptureExpectation currentExpectation =
                    runtime.careerCoreProbeExpectation(current);
            GameSessionRuntime.CareerCaptureExpectation staleExpectation =
                    new GameSessionRuntime.CareerCaptureExpectation(stale,
                            currentExpectation.tradingDayState(), currentExpectation.simulationTick());
            expectFailure(SessionPublishException.class,
                    () -> runtime.captureCareerCoreProbe(staleExpectation));
            assertEquals(1, runtime.captureCareerCoreProbe(
                    runtime.careerCoreProbeExpectation(current)).dayNumber());
        }
    }

    @Test
    public void closedRootCannotRunCoreProbe() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(9108L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            GameSessionRuntime.CareerCaptureExpectation expectation =
                    runtime.careerCoreProbeExpectation(runtime.currentGeneration());
            runtime.close();
            expectFailure(SessionPublishException.class,
                    () -> runtime.captureCareerCoreProbe(expectation));
        }
    }

    @Test
    public void staleDayPhaseAndSimulationPointAreRejectedWithoutChangingState() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(9104L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            SessionGeneration generation = runtime.currentGeneration();
            GameSessionRuntime.CareerCaptureExpectation requested =
                    runtime.careerCoreProbeExpectation(generation);

            assertTrue(runtime.openCareerMarket(generation, 1));
            CareerTradingDaySnapshot changedDayState = model.getCareerTradingDaySnapshot();
            int changedSimulationTick = model.getTimeStep();
            long sequence = CareerModelTestAccess.orderBook(model).currentOrderSequence();
            List<AccountSnapshot> accountsBefore = accountSnapshots(participantAccounts(model));

            expectFailure(IllegalStateException.class,
                    () -> runtime.captureCareerCoreProbe(requested));

            CareerTradingDaySnapshot mismatchedDay = new CareerTradingDaySnapshot(
                    changedDayState.day() + 1, changedDayState.phase(),
                    changedDayState.tradingTicksCompleted(), changedDayState.phaseEpoch(),
                    changedDayState.tradingFrozen(), changedDayState.freezeReason());
            GameSessionRuntime.CareerCaptureExpectation staleDay =
                    new GameSessionRuntime.CareerCaptureExpectation(generation, mismatchedDay,
                            changedSimulationTick);
            expectFailure(IllegalStateException.class,
                    () -> runtime.captureCareerCoreProbe(staleDay));
            GameSessionRuntime.CareerCaptureExpectation staleSimulationStep =
                    new GameSessionRuntime.CareerCaptureExpectation(generation, changedDayState,
                            changedSimulationTick + 1);
            expectFailure(IllegalStateException.class,
                    () -> runtime.captureCareerCoreProbe(staleSimulationStep));

            assertEquals(changedDayState, model.getCareerTradingDaySnapshot());
            assertEquals(changedSimulationTick, model.getTimeStep());
            assertEquals(sequence, CareerModelTestAccess.orderBook(model).currentOrderSequence());
            assertEquals(accountsBefore, accountSnapshots(participantAccounts(model)));
            StockMarketModel.CareerCoreCaptureFrame frame = runtime.captureCareerCoreProbe(
                    runtime.careerCoreProbeExpectation(generation));
            assertEquals(changedDayState.day(), frame.dayNumber());
        }
    }

    @Test
    public void committedPublicationFailureCannotProduceCoreFrameAndReleasesLocks() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(9105L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            assertTrue(runtime.openCareerMarket(runtime.currentGeneration(), 1));
            OrderBook book = CareerModelTestAccess.orderBook(model);
            Trader player = CareerModelTestAccess.userInvestor(model);
            double price = CareerModelTestAccess.stock(model).getPrice();
            MarketBehavior unregisteredSeller = new MarketBehavior(
                    price, 100_000, 5, model, book, new Random(9105L), CLOCK);
            Method bindAccount = StockMarketModel.class.getDeclaredMethod(
                    "bindAccountRestoreMutationGuard", UserAccount.class);
            bindAccount.setAccessible(true);
            bindAccount.invoke(model, unregisteredSeller.getAccount());

            long orderSequenceBefore = book.currentOrderSequence();
            expectFailure(CommittedTradePublicationException.class, () -> withTickAdmission(model, () -> {
                assertTrue(book.submitBuyOrderResult(
                        Order.createLimitBuyOrder(price, 1, player), price).accepted());
                assertTrue(book.submitSellOrderResult(
                        Order.createLimitSellOrder(price, 1, unregisteredSeller), price).accepted());
                book.processOrders(CareerModelTestAccess.stock(model));
                return null;
            }));

            OrderBookProbe stateAfterPublicationFailure = probeOrderBook(book);
            long sequenceAfterPublicationFailure = stateAfterPublicationFailure.sequence();
            AccountSnapshot accountAfterPublicationFailure = player.getAccount().snapshot();
            GameSessionRuntime.CareerCaptureExpectation expectation =
                    runtime.careerCoreProbeExpectation(runtime.currentGeneration());
            expectFailure(IllegalStateException.class,
                    () -> runtime.captureCareerCoreProbe(expectation));

            assertEquals(orderSequenceBefore + 2, sequenceAfterPublicationFailure);
            assertEquals(accountAfterPublicationFailure, player.getAccount().snapshot());
            assertEquals(0, model.getCareerTradingDaySnapshot().tradingTicksCompleted());
            assertEquals(stateAfterPublicationFailure, probeOrderBook(book));
            CareerAccountMutationGate gate = careerGate(model);
            assertTrue(gateResponsiveFromAnotherThread(gate));
        }
    }

    @Test
    public void checkpointPendingRejectsCoreCaptureAndReleasesEngineLock() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(9106L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            CareerAccountMutationGate gate = careerGate(model);
            OrderBook book = CareerModelTestAccess.orderBook(model);
            SessionGeneration generation = runtime.currentGeneration();
            assertTrue(runtime.openCareerMarket(generation, 1));
            double marketPrice = CareerModelTestAccess.stock(model).getPrice();
            double bid = marketPrice - book.getTickSize(marketPrice);
            assertTrue(runtime.executeLimitBuyResult(generation, 1, bid).accepted());
            GameSessionRuntime.CareerCaptureExpectation expectation =
                    runtime.careerCoreProbeExpectation(generation);
            OrderBookProbe stateBefore = probeOrderBook(book);
            assertFalse(stateBefore.snapshot().buys().isEmpty());
            List<AccountSnapshot> accountsBefore = accountSnapshots(participantAccounts(model));
            CareerAccountMutationGate.CheckpointToken token;
            try (CareerAccountMutationGate.CaptureLease lease =
                    gate.acquireExclusiveCaptureLease()) {
                token = lease.beginCheckpointPending();
            }

            expectFailure(IllegalStateException.class,
                    () -> runtime.captureCareerCoreProbe(expectation));
            assertEquals(stateBefore, probeOrderBook(book));
            assertEquals(accountsBefore, accountSnapshots(participantAccounts(model)));
            expectFailure(IllegalStateException.class, gate::acquireMutationLease);

            gate.completeCheckpoint(token);
            assertTrue(gateResponsiveFromAnotherThread(gate));
            StockMarketModel.CareerCoreCaptureFrame frame = runtime.captureCareerCoreProbe(
                    runtime.careerCoreProbeExpectation(generation));
            assertEquals(stateBefore.sequence(),
                    frame.orderBookAndAccounts().orderSequence().lastAllocatedSequence());
            assertEquals(stateBefore.snapshot(), frame.orderBookAndAccounts().orderBook());
        }
    }

    @Test
    public void closeAdmissionAndNonQuiescentStatesRejectCoreProbe() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(9107L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            SessionGeneration generation = runtime.currentGeneration();
            GameSessionRuntime.CareerCaptureExpectation expectation =
                    runtime.careerCoreProbeExpectation(generation);
            for (String fieldName : List.of("careerCloseInProgress", "careerCloseInDoubt")) {
                Field field = StockMarketModel.class.getDeclaredField(fieldName);
                field.setAccessible(true);
                field.setBoolean(model, true);
                try {
                    expectFailure(IllegalStateException.class,
                            () -> runtime.captureCareerCoreProbe(expectation));
                } finally {
                    field.setBoolean(model, false);
                }
            }

            Field receiptsField = StockMarketModel.class.getDeclaredField(
                    "careerInFlightAdmissionReceipts");
            receiptsField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<Object, Object> receipts = (Map<Object, Object>) receiptsField.get(model);
            receipts.put(-1L, new Object());
            try {
                expectFailure(IllegalStateException.class,
                        () -> runtime.captureCareerCoreProbe(expectation));
            } finally {
                receipts.remove(-1L);
            }

            Field boundaryField = StockMarketModel.class.getDeclaredField("snapshotCaptureBoundary");
            boundaryField.setAccessible(true);
            boundaryField.setBoolean(model, false);
            try {
                expectFailure(IllegalStateException.class,
                        () -> runtime.captureCareerCoreProbe(expectation));
            } finally {
                boundaryField.setBoolean(model, true);
            }

            assertEquals(expectation.simulationTick(), model.getTimeStep());
            assertEquals(expectation.tradingDayState(), model.getCareerTradingDaySnapshot());
            assertEquals(0, probeOrderBook(CareerModelTestAccess.orderBook(model)).sequence());
            assertNotNull(runtime.captureCareerCoreProbe(
                    runtime.careerCoreProbeExpectation(generation)));
        }
    }

    @Test
    public void engineLockIsHeldWhileCaptureWaitsForAccountExclusiveGate() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(9103L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            Field gateField = StockMarketModel.class.getDeclaredField("careerAccountMutationGate");
            gateField.setAccessible(true);
            CareerAccountMutationGate gate = (CareerAccountMutationGate) gateField.get(model);
            assertNotNull(gate);

            ExecutorService captureWorker = daemonExecutor("career-capture-order-test");
            ExecutorService orderBookProbe = daemonExecutor("career-engine-lock-probe");
            AtomicReference<Thread> captureThread = new AtomicReference<>();
            AtomicReference<Thread> probeThread = new AtomicReference<>();
            CountDownLatch captureStarted = new CountDownLatch(1);
            CountDownLatch probeStarted = new CountDownLatch(1);
            try {
                Future<StockMarketModel.CareerCoreCaptureFrame> capture;
                CareerAccountMutationGate.MutationLease shared = gate.acquireMutationLease();
                boolean sharedReleased = false;
                try {
                    capture = captureWorker.submit(() -> {
                        captureThread.set(Thread.currentThread());
                        captureStarted.countDown();
                        SessionGeneration generation = runtime.currentGeneration();
                        GameSessionRuntime.CareerCaptureExpectation expectation =
                                runtime.careerCoreProbeExpectation(generation);
                        return runtime.captureCareerCoreProbe(expectation);
                    });
                    assertTrue(captureStarted.await(5, TimeUnit.SECONDS));
                    awaitWaiting(captureThread.get(), 5, TimeUnit.SECONDS);
                    assertFalse(capture.isDone());

                    Future<Long> probe = orderBookProbe.submit(() -> {
                        probeThread.set(Thread.currentThread());
                        probeStarted.countDown();
                        return CareerModelTestAccess.orderBook(model).currentOrderSequence();
                    });
                    assertTrue(probeStarted.await(5, TimeUnit.SECONDS));
                    awaitWaiting(probeThread.get(), 5, TimeUnit.SECONDS);
                    assertFalse(probe.isDone());
                    shared.close();
                    sharedReleased = true;
                    capture.get(5, TimeUnit.SECONDS);
                    probe.get(5, TimeUnit.SECONDS);
                } finally {
                    if (!sharedReleased) shared.close();
                }
            } finally {
                captureWorker.shutdownNow();
                orderBookProbe.shutdownNow();
                assertTrue(captureWorker.awaitTermination(5, TimeUnit.SECONDS));
                assertTrue(orderBookProbe.awaitTermination(5, TimeUnit.SECONDS));
            }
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

    private static CareerAccountMutationGate careerGate(StockMarketModel model) throws Exception {
        Field gateField = StockMarketModel.class.getDeclaredField("careerAccountMutationGate");
        gateField.setAccessible(true);
        return (CareerAccountMutationGate) gateField.get(model);
    }

    private static OrderBookProbe probeOrderBook(OrderBook book) throws Exception {
        ExecutorService worker = daemonExecutor("career-orderbook-release-probe");
        try {
            Future<OrderBookProbe> probe = worker.submit(() -> new OrderBookProbe(
                    book.currentOrderSequence(), book.snapshot()));
            return probe.get(5, TimeUnit.SECONDS);
        } finally {
            worker.shutdownNow();
            assertTrue(worker.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private static boolean gateResponsiveFromAnotherThread(CareerAccountMutationGate gate)
            throws Exception {
        ExecutorService worker = daemonExecutor("career-account-gate-release-probe");
        try {
            Future<Boolean> probe = worker.submit(() -> {
                try (CareerAccountMutationGate.MutationLease ignored = gate.acquireMutationLease()) {
                    return true;
                }
            });
            return probe.get(5, TimeUnit.SECONDS);
        } finally {
            worker.shutdownNow();
            assertTrue(worker.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private record OrderBookProbe(long sequence, OrderBookSnapshot snapshot) { }

    private static List<AccountSnapshot> accountSnapshots(List<UserAccount> accounts) {
        return accounts.stream().map(UserAccount::snapshot).toList();
    }

    private static ExecutorService daemonExecutor(String name) {
        return Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, name);
            thread.setDaemon(true);
            return thread;
        });
    }

    private static <T> T withTickAdmission(StockMarketModel model, Supplier<T> action) {
        try {
            Class<?> purposeType = Class.forName(
                    "StockMainAction.model.StockMarketModel$CareerAdmissionPurpose");
            Object tickPurpose = Arrays.stream(purposeType.getEnumConstants())
                    .filter(value -> "TICK".equals(value.toString()))
                    .findFirst().orElseThrow();
            Method admission = StockMarketModel.class.getDeclaredMethod(
                    "withCareerOrderAdmission", purposeType, Supplier.class);
            admission.setAccessible(true);
            Field lifecycleField = StockMarketModel.class.getDeclaredField("simulationLifecycleLock");
            lifecycleField.setAccessible(true);
            Object lifecycleLock = lifecycleField.get(model);
            synchronized (lifecycleLock) {
                try {
                    @SuppressWarnings("unchecked")
                    T result = (T) admission.invoke(model, tickPurpose, action);
                    return result;
                } catch (InvocationTargetException failure) {
                    Throwable cause = failure.getCause();
                    if (cause instanceof RuntimeException runtime) throw runtime;
                    if (cause instanceof Error error) throw error;
                    throw new IllegalStateException(cause);
                }
            }
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static void awaitWaiting(Thread thread, long timeout, TimeUnit unit)
            throws InterruptedException {
        assertNotNull(thread);
        long deadline = System.nanoTime() + unit.toNanos(timeout);
        while (System.nanoTime() < deadline) {
            Thread.State state = thread.getState();
            if (state == Thread.State.WAITING) return;
            if (state == Thread.State.TERMINATED) fail("worker terminated before blocking");
            Thread.yield();
        }
        fail("worker did not block; state=" + thread.getState());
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
