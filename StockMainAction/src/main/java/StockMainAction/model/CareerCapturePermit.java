package StockMainAction.model;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.user.CareerAccountMutationGate;
import StockMainAction.model.user.UserAccount;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Internal, single-use authority for the Career OrderBook/account capture seam.
 * The permit carries account owners privately and only returns detached snapshots.
 */
public final class CareerCapturePermit {
    private final StockMarketModel model;
    private final StockMarketModel.CareerRootPermit rootPermit;
    private final OrderBook orderBook;
    private final CareerAccountMutationGate mutationGate;
    private final List<UserAccount> accountInventory;
    private final long generation;
    private final int dayNumber;
    private final StockMainAction.model.game.CareerTradingPhase phase;
    private final int tradingTicksCompleted;
    private final long simulationTick;
    private final Thread issuingThread;
    private boolean consumed;

    CareerCapturePermit(StockMarketModel model, StockMarketModel.CareerRootPermit rootPermit,
            OrderBook orderBook,
            CareerAccountMutationGate mutationGate, List<UserAccount> accountInventory,
            long generation, int dayNumber,
            StockMainAction.model.game.CareerTradingPhase phase,
            int tradingTicksCompleted, long simulationTick) {
        this.model = Objects.requireNonNull(model, "model");
        this.rootPermit = Objects.requireNonNull(rootPermit, "rootPermit");
        this.orderBook = Objects.requireNonNull(orderBook, "orderBook");
        this.mutationGate = Objects.requireNonNull(mutationGate, "mutationGate");
        if (generation <= 0) throw new IllegalArgumentException("generation must be positive");
        if (dayNumber <= 0 || tradingTicksCompleted < 0 || simulationTick < 0) {
            throw new IllegalArgumentException("Career capture state is invalid");
        }
        this.generation = generation;
        this.dayNumber = dayNumber;
        this.phase = Objects.requireNonNull(phase, "phase");
        this.tradingTicksCompleted = tradingTicksCompleted;
        this.simulationTick = simulationTick;
        this.issuingThread = Thread.currentThread();
        this.accountInventory = List.copyOf(accountInventory);
        if (this.accountInventory.isEmpty()) {
            throw new IllegalArgumentException("Career account inventory is empty");
        }
        for (UserAccount account : this.accountInventory) {
            this.mutationGate.assertOwns(account);
        }
    }

    /** Called only from the fixed OrderBook capture method after engineLock is held. */
    public AccountCaptureLease acquireAccountCaptureLease(OrderBook candidateBook,
            long candidateGeneration) {
        Objects.requireNonNull(candidateBook, "candidateBook");
        if (Thread.currentThread() != issuingThread) {
            throw new IllegalStateException("Career capture permit belongs to another thread");
        }
        if (candidateBook != orderBook) {
            throw new IllegalStateException("Career capture permit belongs to another OrderBook");
        }
        if (candidateGeneration != generation) {
            throw new IllegalStateException("Career capture permit generation is stale");
        }
        model.assertCareerCapturePermitBoundary(this);
        if (!candidateBook.isCareerCaptureEngineLockHeldByCurrentThread(this)) {
            throw new IllegalStateException("Career capture requires the bound OrderBook engine lock");
        }
        synchronized (this) {
            if (consumed) throw new IllegalStateException("Career capture permit was already consumed");
            consumed = true;
        }
        CareerAccountMutationGate.CaptureLease lease = mutationGate.acquireExclusiveCaptureLease();
        return new AccountCaptureLease(this, candidateBook, lease);
    }

    /** Identity check used by the bound OrderBook while its private engine lock is held. */
    public boolean isBoundTo(StockMarketModel candidateModel, OrderBook candidateBook) {
        return model == candidateModel && orderBook == candidateBook;
    }

    public boolean isBoundToRootPermit(StockMarketModel.CareerRootPermit candidate) {
        return rootPermit == candidate;
    }

    boolean isBoundToCaptureState(int candidateDayNumber,
            StockMainAction.model.game.CareerTradingPhase candidatePhase,
            int candidateTradingTicksCompleted, long candidateSimulationTick) {
        return dayNumber == candidateDayNumber && phase == candidatePhase
                && tradingTicksCompleted == candidateTradingTicksCompleted
                && simulationTick == candidateSimulationTick;
    }

    public static final class AccountCaptureLease implements AutoCloseable {
        private final CareerCapturePermit permit;
        private final OrderBook orderBook;
        private final CareerAccountMutationGate.CaptureLease gateLease;
        private boolean active = true;
        private boolean snapshotsTaken;

        private AccountCaptureLease(CareerCapturePermit permit, OrderBook orderBook,
                CareerAccountMutationGate.CaptureLease gateLease) {
            this.permit = permit;
            this.orderBook = orderBook;
            this.gateLease = gateLease;
        }

        /** Copies every model-owned participant account; never returns account aliases. */
        public List<AccountSnapshot> captureAccountSnapshots() {
            requireActiveOwner();
            if (snapshotsTaken) {
                throw new IllegalStateException("Career account snapshots were already captured");
            }
            if (!orderBook.isCareerCaptureEngineLockHeldByCurrentThread(permit)) {
                throw new IllegalStateException("Career account capture lost the OrderBook engine lock");
            }
            snapshotsTaken = true;
            List<AccountSnapshot> snapshots = new ArrayList<>(permit.accountInventory.size());
            for (UserAccount account : permit.accountInventory) snapshots.add(account.snapshot());
            return List.copyOf(snapshots);
        }

        @Override
        public void close() {
            requireActiveOwner();
            active = false;
            gateLease.close();
        }

        private void requireActiveOwner() {
            if (!active || Thread.currentThread() != permit.issuingThread) {
                throw new IllegalStateException("Career account capture lease is inactive or foreign");
            }
        }
    }
}
