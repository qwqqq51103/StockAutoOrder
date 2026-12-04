package StockMainAction.model.user;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.testing.CareerModelTestAccess;
import StockMainAction.model.account.AccountLedger;
import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.core.Trader;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;

public class CareerAccountMutationGateTest {
    @Test
    public void legacyAndCareerSettlementPreserveLedgerAndAuditSemantics() throws Exception {
        List<UserAccount> legacy = accounts(null);
        List<UserAccount> career = accounts(new CareerAccountMutationGate());
        long firstSequence = ledgerSequence(career.get(0));
        long secondSequence = ledgerSequence(career.get(1));
        assertTrue(firstSequence < secondSequence);

        transact(legacy);
        transact(career);

        for (int i = 0; i < 2; i++) {
            assertEquals(legacy.get(i).snapshot(), career.get(i).snapshot());
            assertEquals(legacy.get(i).auditTrail(), career.get(i).auditTrail());
            assertEquals(4, career.get(i).auditTrail().size());
            assertEquals(4L, career.get(i).auditTrail().get(3).sequence());
        }
        assertEquals(firstSequence, ledgerSequence(career.get(0)));
        assertEquals(secondSequence, ledgerSequence(career.get(1)));
    }

    @Test
    public void careerModelBindsEveryPublishedActorAccountToSamePrivateGate() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        try (StockMarketModel model = StockMarketModel.createCareerSession(710L, clock)) {
            List<Trader> actors = new ArrayList<>();
            actors.addAll(CareerModelTestAccess.allTraders(model));
            assertTrue(actors.size() > 2);
            Field gateField = UserAccount.class.getDeclaredField("careerMutationGate");
            gateField.setAccessible(true);
            Object expectedGate = gateField.get(actors.get(0).getAccount());
            assertNotNull(expectedGate);
            for (Trader actor : actors) {
                assertNotNull(actor.getAccount());
                assertSame(expectedGate, gateField.get(actor.getAccount()));
                expectFailure(IllegalStateException.class,
                        () -> actor.getAccount().bindCareerMutationGate(new CareerAccountMutationGate()));
            }
        }
    }

    @Test
    public void mixedAndCrossGateBatchesRejectBeforeAnyLedgerChange() {
        UserAccount careerBuyer = accounts(new CareerAccountMutationGate()).get(0);
        UserAccount otherCareerSeller = accounts(new CareerAccountMutationGate()).get(1);
        UserAccount legacySeller = accounts(null).get(1);
        AccountSnapshot buyerBefore = careerBuyer.snapshot();
        AccountSnapshot otherBefore = otherCareerSeller.snapshot();
        AccountSnapshot legacyBefore = legacySeller.snapshot();

        expectFailure(IllegalStateException.class, () -> UserAccount.settleTrade(
                careerBuyer, legacySeller, 0, 10, 1, false, false));
        expectFailure(IllegalStateException.class, () -> UserAccount.settleTrades(List.of(
                trade(careerBuyer, careerBuyer), trade(careerBuyer, otherCareerSeller))));

        assertEquals(buyerBefore, careerBuyer.snapshot());
        assertEquals(otherBefore, otherCareerSeller.snapshot());
        assertEquals(legacyBefore, legacySeller.snapshot());
        assertTrue(careerBuyer.auditTrail().isEmpty());
        assertTrue(otherCareerSeller.auditTrail().isEmpty());
        assertTrue(legacySeller.auditTrail().isEmpty());
    }

    @Test
    public void unknownSubclassAndRebindingAreRejected() {
        CareerAccountMutationGate gate = new CareerAccountMutationGate();
        UserAccount subclass = new UserAccount(100, 1) { };
        expectFailure(IllegalStateException.class, () -> subclass.bindCareerMutationGate(gate));
        UserAccount account = new UserAccount(100, 1);
        account.bindCareerMutationGate(gate);
        expectFailure(IllegalStateException.class, () -> account.bindCareerMutationGate(gate));
        assertTrue(subclass.freezeFunds(1));
    }

    @Test
    public void pendingRejectsAllFacadeMutationsAndConfirmedCompletionReopens() {
        CareerAccountMutationGate gate = new CareerAccountMutationGate();
        List<UserAccount> pair = accounts(gate);
        UserAccount buyer = pair.get(0);
        UserAccount seller = pair.get(1);
        assertTrue(buyer.freezeFunds(20));
        assertTrue(seller.freezeStocks(2));
        AccountSnapshot buyerBefore = buyer.snapshot();
        AccountSnapshot sellerBefore = seller.snapshot();
        var buyerAuditBefore = buyer.auditTrail();
        var sellerAuditBefore = seller.auditTrail();

        CareerAccountMutationGate.CheckpointToken token;
        try (CareerAccountMutationGate.CaptureLease lease = gate.acquireExclusiveCaptureLease()) {
            token = lease.beginCheckpointPending();
            expectFailure(IllegalStateException.class, () -> gate.completeCheckpoint(token));
        }
        expectFailure(IllegalStateException.class, () -> buyer.freezeFunds(1));
        expectFailure(IllegalStateException.class, () -> seller.freezeStocks(1));
        expectFailure(IllegalStateException.class, () -> buyer.unfreezeFunds(1));
        expectFailure(IllegalStateException.class, () -> seller.unfreezeStocks(1));
        expectFailure(IllegalStateException.class, () -> buyer.restoreState(buyerBefore, 1L, buyerAuditBefore));
        expectFailure(IllegalStateException.class, () -> buyer.restoreState(buyerBefore, buyerAuditBefore));
        expectFailure(IllegalStateException.class, () -> UserAccount.settleTrade(
                buyer, seller, 0, 1, 1, false, false));
        expectFailure(IllegalStateException.class, () -> UserAccount.settleTrades(List.of(trade(buyer, seller))));
        assertEquals(buyerBefore, buyer.snapshot());
        assertEquals(sellerBefore, seller.snapshot());
        assertEquals(buyerAuditBefore, buyer.auditTrail());
        assertEquals(sellerAuditBefore, seller.auditTrail());
        gate.completeCheckpoint(token);
        assertTrue(buyer.unfreezeFunds(1));
        expectFailure(IllegalStateException.class, () -> gate.completeCheckpoint(token));
    }

    @Test
    public void exclusiveLeaseWaitsForAndRejectsMutationWhenCheckpointBecomesPending() throws Exception {
        CareerAccountMutationGate gate = new CareerAccountMutationGate();
        UserAccount account = accounts(gate).get(0);
        AccountSnapshot before = account.snapshot();
        ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "career-exclusive-lease-test");
            thread.setDaemon(true);
            return thread;
        });
        try {
            CountDownLatch started = new CountDownLatch(1);
            Future<Boolean> mutation;
            CareerAccountMutationGate.CheckpointToken token;
            try (CareerAccountMutationGate.CaptureLease lease = gate.acquireExclusiveCaptureLease()) {
                expectFailure(IllegalStateException.class, () -> account.freezeFunds(1));
                mutation = worker.submit(() -> {
                    started.countDown();
                    return account.freezeFunds(1);
                });
                assertTrue(started.await(5, TimeUnit.SECONDS));
                expectFailure(TimeoutException.class, () -> mutation.get(100, TimeUnit.MILLISECONDS));
                token = lease.beginCheckpointPending();
            }
            ExecutionException rejected = expectFailure(ExecutionException.class,
                    () -> mutation.get(5, TimeUnit.SECONDS));
            assertTrue(rejected.getCause() instanceof IllegalStateException);
            assertEquals(before, account.snapshot());
            assertTrue(account.auditTrail().isEmpty());
            gate.completeCheckpoint(token);
            assertTrue(account.freezeFunds(1));
        } finally {
            worker.shutdownNow();
        }
    }

    @Test
    public void exclusiveLeaseWaitsForAnExistingSharedMutationLease() throws Exception {
        CareerAccountMutationGate gate = new CareerAccountMutationGate();
        ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "career-shared-lease-test");
            thread.setDaemon(true);
            return thread;
        });
        try {
            CountDownLatch started = new CountDownLatch(1);
            CountDownLatch acquired = new CountDownLatch(1);
            AtomicReference<Thread> captureThread = new AtomicReference<>();
            Future<?> capture;
            try (CareerAccountMutationGate.MutationLease ignored = gate.acquireMutationLease()) {
                capture = worker.submit(() -> {
                    captureThread.set(Thread.currentThread());
                    started.countDown();
                    try (CareerAccountMutationGate.CaptureLease lease =
                            gate.acquireExclusiveCaptureLease()) {
                        acquired.countDown();
                    }
                    return null;
                });
                assertTrue(started.await(5, TimeUnit.SECONDS));
                awaitThreadState(captureThread.get(), Thread.State.WAITING, 5, TimeUnit.SECONDS);
                assertFalse(acquired.await(100, TimeUnit.MILLISECONDS));
            }
            capture.get(5, TimeUnit.SECONDS);
            assertTrue(acquired.await(5, TimeUnit.SECONDS));
        } finally {
            worker.shutdownNow();
        }
    }

    @Test
    public void retirementAdmissionRejectsCheckpointStatesAndPermanentlyClosesMutations() {
        CareerAccountMutationGate gate = new CareerAccountMutationGate();
        CareerAccountMutationGate.CheckpointToken token;
        try (CareerAccountMutationGate.CaptureLease capture = gate.acquireExclusiveCaptureLease()) {
            token = capture.beginCheckpointPending();
        }

        expectFailure(IllegalStateException.class, gate::acquireRetirementLease);
        gate.completeCheckpoint(token);
        try (CareerAccountMutationGate.MutationLease ignored = gate.acquireMutationLease()) {
            // The rejected retirement left the gate OPEN.
        }

        try (CareerAccountMutationGate.RetirementLease ignored = gate.acquireRetirementLease()) {
            expectFailure(IllegalStateException.class, gate::acquireMutationLease);
            expectFailure(IllegalStateException.class, gate::acquireExclusiveCaptureLease);
        }
        expectFailure(IllegalStateException.class, gate::acquireMutationLease);
        expectFailure(IllegalStateException.class, gate::acquireExclusiveCaptureLease);
        expectFailure(IllegalStateException.class, gate::acquireRetirementLease);
    }

    @Test
    public void sameThreadMutationLeaseCannotDeadlockByUpgradingToCaptureLease() throws Exception {
        CareerAccountMutationGate gate = new CareerAccountMutationGate();
        ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "career-same-thread-upgrade-test");
            thread.setDaemon(true);
            return thread;
        });
        try {
            Future<Boolean> attempt = worker.submit(() -> {
                CareerAccountMutationGate.MutationLease shared = gate.acquireMutationLease();
                try {
                    try (CareerAccountMutationGate.CaptureLease ignored =
                            gate.acquireExclusiveCaptureLease()) {
                        return false;
                    } catch (IllegalStateException expected) {
                        // Read-to-write upgrade must fail before waiting on this thread's read hold.
                    }
                } finally {
                    shared.close();
                }
                try (CareerAccountMutationGate.CaptureLease ignored =
                        gate.acquireExclusiveCaptureLease()) {
                    return true;
                }
            });
            assertTrue("same-thread capture upgrade should reject without hanging",
                    attempt.get(5, TimeUnit.SECONDS));
        } finally {
            worker.shutdownNow();
        }
    }

    @Test
    public void historyFailureRejectsMutationsBeforeAndAfterReadLeaseAcquisition() throws Exception {
        CareerAccountMutationGate gate = new CareerAccountMutationGate();
        UserAccount account = accounts(gate).get(0);
        AccountSnapshot before = account.snapshot();
        AtomicInteger checks = new AtomicInteger();
        bindHistoryFailureView(gate, () -> checks.incrementAndGet() >= 2);

        expectFailure(IllegalStateException.class, () -> account.freezeFunds(1));
        assertEquals("admission must recheck after acquiring the read lease", 2, checks.get());
        assertEquals(before, account.snapshot());

        expectFailure(IllegalStateException.class, () -> account.freezeStocks(1));
        expectFailure(IllegalStateException.class, gate::acquireExclusiveCaptureLease);
        assertEquals(before, account.snapshot());
        assertTrue(account.auditTrail().isEmpty());
    }

    @Test
    public void historyFailureDrainUsesNonblockingWriteBarrierUntilReadersLeave() throws Exception {
        CareerAccountMutationGate gate = new CareerAccountMutationGate();
        AtomicBoolean rejected = new AtomicBoolean(false);
        bindHistoryFailureView(gate, rejected::get);

        CareerAccountMutationGate.HistoryFailureDrainLease whileReaderActive;
        try (CareerAccountMutationGate.MutationLease ignored = gate.acquireMutationLease()) {
            rejected.set(true);
            whileReaderActive = gate.tryAcquireHistoryFailureDrainLease();
            assertNull("an admitted mutation lease must prevent the drain", whileReaderActive);
            expectFailure(IllegalStateException.class, gate::acquireMutationLease);
        }

        try (CareerAccountMutationGate.HistoryFailureDrainLease drained =
                gate.tryAcquireHistoryFailureDrainLease()) {
            assertNotNull("the barrier succeeds after the reader closes", drained);
        }
    }

    @Test
    public void drainValidationFailureAfterWriteLockDoesNotStrandTheBarrier() throws Exception {
        CareerAccountMutationGate gate = new CareerAccountMutationGate();
        AtomicInteger checks = new AtomicInteger();
        bindHistoryFailureView(gate, () -> {
            if (checks.incrementAndGet() == 2) {
                throw new OutOfMemoryError("injected post-lock validation failure");
            }
            return true;
        });

        try {
            gate.tryAcquireHistoryFailureDrainLease();
            fail("injected validation failure should escape the drain attempt");
        } catch (OutOfMemoryError expected) {
            // The gate must release the write lock before propagating the error.
        }

        ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "career-history-drain-retry-test");
            thread.setDaemon(true);
            return thread;
        });
        try {
            Future<Boolean> retried = worker.submit(() -> {
                CareerAccountMutationGate.HistoryFailureDrainLease lease =
                        gate.tryAcquireHistoryFailureDrainLease();
                if (lease == null) return false;
                lease.close();
                return true;
            });
            assertTrue("a later root-owned attempt must acquire the released barrier",
                    retried.get(5, TimeUnit.SECONDS));
        } finally {
            worker.shutdownNow();
            assertTrue(worker.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    public void mutationAdmissionFailureAfterReadLockDoesNotStrandTheBarrier() throws Exception {
        CareerAccountMutationGate gate = new CareerAccountMutationGate();
        AtomicInteger checks = new AtomicInteger();
        bindHistoryFailureView(gate, () -> {
            if (checks.incrementAndGet() == 2) {
                throw new OutOfMemoryError("injected post-lock admission failure");
            }
            return false;
        });

        try {
            gate.acquireMutationLease();
            fail("injected admission failure should escape the mutation lease");
        } catch (OutOfMemoryError expected) {
            // The rejected attempt must release its read lock before propagating.
        }

        ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "career-mutation-admission-retry-test");
            thread.setDaemon(true);
            return thread;
        });
        try {
            Future<Boolean> captured = worker.submit(() -> {
                try (CareerAccountMutationGate.CaptureLease ignored =
                        gate.acquireExclusiveCaptureLease()) {
                    return true;
                }
            });
            assertTrue("a later exclusive lease must not be blocked by the failed reader",
                    captured.get(5, TimeUnit.SECONDS));
        } finally {
            worker.shutdownNow();
            assertTrue(worker.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    @Test
    public void historyFailureDoesNotOverwriteCheckpointOrBlockRootRetirement() throws Exception {
        CareerAccountMutationGate gate = new CareerAccountMutationGate();
        AtomicBoolean rejected = new AtomicBoolean(false);
        bindHistoryFailureView(gate, rejected::get);
        CareerAccountMutationGate.CheckpointToken token;
        try (CareerAccountMutationGate.CaptureLease capture =
                gate.acquireExclusiveCaptureLease()) {
            token = capture.beginCheckpointPending();
            rejected.set(true);
        }

        gate.completeCheckpoint(token);
        try (CareerAccountMutationGate.RetirementLease ignored =
                gate.acquireRetirementLease()) {
            expectFailure(IllegalStateException.class, gate::acquireMutationLease);
        }
        expectFailure(IllegalStateException.class, gate::acquireExclusiveCaptureLease);
    }

    @Test
    public void historyFailureRejectsAccountSettlementAndReservationRelease() throws Exception {
        CareerAccountMutationGate gate = new CareerAccountMutationGate();
        List<UserAccount> pair = accounts(gate);
        UserAccount buyer = pair.get(0);
        UserAccount seller = pair.get(1);
        assertTrue(buyer.freezeFunds(20));
        assertTrue(seller.freezeStocks(1));
        AccountSnapshot buyerBefore = buyer.snapshot();
        AccountSnapshot sellerBefore = seller.snapshot();
        AtomicBoolean rejected = new AtomicBoolean(false);
        bindHistoryFailureView(gate, rejected::get);

        rejected.set(true);
        expectFailure(IllegalStateException.class, () -> UserAccount.settleTrade(
                buyer, seller, 10, 10, 1, true, true));
        expectFailure(IllegalStateException.class, () -> buyer.unfreezeFunds(1));
        expectFailure(IllegalStateException.class, () -> seller.unfreezeStocks(1));

        assertEquals(buyerBefore, buyer.snapshot());
        assertEquals(sellerBefore, seller.snapshot());
    }

    private static void bindHistoryFailureView(CareerAccountMutationGate gate,
            CareerHistoryFailureView view) throws Exception {
        Field field = CareerAccountMutationGate.class.getDeclaredField("historyFailureView");
        field.setAccessible(true);
        field.set(gate, view);
    }

    private static void awaitThreadState(
            Thread thread, Thread.State expected, long timeout, TimeUnit unit) throws InterruptedException {
        assertNotNull(thread);
        long deadline = System.nanoTime() + unit.toNanos(timeout);
        while (System.nanoTime() < deadline) {
            Thread.State actual = thread.getState();
            if (actual == expected) return;
            if (actual == Thread.State.TERMINATED) {
                fail("worker terminated before reaching " + expected);
            }
            Thread.yield();
        }
        fail("worker did not reach " + expected + "; actual=" + thread.getState());
    }

    @Test
    public void concurrentReverseOrderSettlementBatchesPreserveSequenceLockOrder() throws Exception {
        CareerAccountMutationGate gate = new CareerAccountMutationGate();
        List<UserAccount> pair = accounts(gate);
        AccountSnapshot firstBefore = pair.get(0).snapshot();
        AccountSnapshot secondBefore = pair.get(1).snapshot();
        ExecutorService workers = Executors.newFixedThreadPool(2, task -> {
            Thread thread = new Thread(task, "career-reverse-settlement-test");
            thread.setDaemon(true);
            return thread;
        });
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<?> forward = workers.submit(() -> settleSymmetricBatches(
                    pair.get(0), pair.get(1), false, ready, start));
            Future<?> reverse = workers.submit(() -> settleSymmetricBatches(
                    pair.get(0), pair.get(1), true, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            forward.get(5, TimeUnit.SECONDS);
            reverse.get(5, TimeUnit.SECONDS);

            assertEquals(firstBefore, pair.get(0).snapshot());
            assertEquals(secondBefore, pair.get(1).snapshot());
        } finally {
            start.countDown();
            workers.shutdownNow();
            assertTrue(workers.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private static void settleSymmetricBatches(
            UserAccount first, UserAccount second, boolean reverse,
            CountDownLatch ready, CountDownLatch start) {
        ready.countDown();
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError("settlement workers did not start");
            }
            for (int i = 0; i < 100; i++) {
                UserAccount.TradeSettlement firstBuys = trade(first, second);
                UserAccount.TradeSettlement secondBuys = trade(second, first);
                UserAccount.settleTrades(reverse
                        ? List.of(secondBuys, firstBuys)
                        : List.of(firstBuys, secondBuys));
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError("settlement worker was interrupted", exception);
        }
    }

    @Test
    public void commitUnknownStaysClosedAndTokenCannotBeUsedAcrossGates() {
        CareerAccountMutationGate gate = new CareerAccountMutationGate();
        UserAccount account = accounts(gate).get(0);
        CareerAccountMutationGate.CheckpointToken token;
        try (CareerAccountMutationGate.CaptureLease lease = gate.acquireExclusiveCaptureLease()) {
            token = lease.beginCheckpointPending();
        }
        CareerAccountMutationGate other = new CareerAccountMutationGate();
        expectFailure(IllegalStateException.class, () -> other.completeCheckpoint(token));
        gate.markCommitUnknown(token);
        expectFailure(IllegalStateException.class, () -> account.freezeFunds(1));
        expectFailure(IllegalStateException.class, () -> gate.completeCheckpoint(token));
        expectFailure(IllegalStateException.class, gate::acquireExclusiveCaptureLease);
        assertTrue(account.auditTrail().isEmpty());
    }

    private static List<UserAccount> accounts(CareerAccountMutationGate gate) {
        UserAccount first = new UserAccount(100, 10);
        UserAccount second = new UserAccount(100, 10);
        if (gate != null) {
            first.bindCareerMutationGate(gate);
            second.bindCareerMutationGate(gate);
        }
        return List.of(first, second);
    }

    private static void transact(List<UserAccount> pair) {
        UserAccount buyer = pair.get(0);
        UserAccount seller = pair.get(1);
        assertTrue(buyer.freezeFunds(20));
        assertTrue(seller.freezeStocks(2));
        UserAccount.settleTrade(buyer, seller, 20, 18, 2, true, true);
        UserAccount.settleTrades(List.of(trade(buyer, seller), trade(seller, buyer)));
    }

    private static UserAccount.TradeSettlement trade(UserAccount buyer, UserAccount seller) {
        return new UserAccount.TradeSettlement(buyer, seller, 0, 1, 1, false, false);
    }

    private static long ledgerSequence(UserAccount account) throws Exception {
        Field ledgerField = UserAccount.class.getDeclaredField("ledger");
        ledgerField.setAccessible(true);
        Field sequenceField = AccountLedger.class.getDeclaredField("ledgerSequence");
        sequenceField.setAccessible(true);
        return sequenceField.getLong(ledgerField.get(account));
    }

    private static <T extends Throwable> T expectFailure(Class<T> expected, ThrowingRunnable action) {
        try {
            action.run();
        } catch (Throwable failure) {
            if (expected.isInstance(failure)) return expected.cast(failure);
            throw new AssertionError("expected " + expected.getSimpleName() + " but got " + failure, failure);
        }
        throw new AssertionError("expected " + expected.getSimpleName());
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
