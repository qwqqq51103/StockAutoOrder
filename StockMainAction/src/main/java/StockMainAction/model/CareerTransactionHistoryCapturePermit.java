package StockMainAction.model;

import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.game.CareerTradingDaySnapshot;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.util.List;
import java.util.Objects;

/** One-use model/book authority for a same-cut Career transaction-history copy. */
public final class CareerTransactionHistoryCapturePermit {
    private final StockMarketModel model;
    private final OrderBook book;
    private final GameSessionRuntime.CareerTransactionHistoryOwnerCapturePermit rootPermit;
    private final CareerTransactionHistoryOwnerSnapshot.CaptureIdentity identity;
    private final CareerTradingDaySnapshot dayState;
    private final int simulationTick;
    private final List<CareerParticipantAccountCapturePermit.AccountBinding> bindings;
    private final Thread issuingThread;
    private boolean active = true;
    private boolean consumed;

    CareerTransactionHistoryCapturePermit(StockMarketModel model, OrderBook book,
            GameSessionRuntime.CareerTransactionHistoryOwnerCapturePermit rootPermit,
            CareerTransactionHistoryOwnerSnapshot.CaptureIdentity identity,
            CareerTradingDaySnapshot dayState, int simulationTick,
            List<CareerParticipantAccountCapturePermit.AccountBinding> bindings) {
        this.model = Objects.requireNonNull(model, "model");
        this.book = Objects.requireNonNull(book, "book");
        this.rootPermit = Objects.requireNonNull(rootPermit, "rootPermit");
        this.identity = Objects.requireNonNull(identity, "identity");
        this.dayState = Objects.requireNonNull(dayState, "dayState");
        this.simulationTick = simulationTick;
        this.bindings = List.copyOf(Objects.requireNonNull(bindings, "bindings"));
        this.issuingThread = Thread.currentThread();
        if (!matchesStamp(dayState, simulationTick)
                || this.bindings.size()
                        != CareerParticipantAccountOwnerSnapshot.PARTICIPANT_COUNT_V1) {
            throw new IllegalStateException("Career transaction-history permit stamp/roster is invalid");
        }
    }

    /** Called by the exact OrderBook while its engine lock is held. */
    public CareerTransactionHistoryOwnerSnapshot captureUnderEngineLock(
            OrderBook candidate, java.util.Set<Order> activeOrders) {
        assertBoundEngineLock(candidate);
        Objects.requireNonNull(activeOrders, "activeOrders");
        model.assertCareerTransactionHistoryCapturePermitBoundary(this);
        rootPermit.assertConsumedActiveFor(model, dayState, simulationTick);
        synchronized (this) {
            if (!active || consumed) {
                throw new IllegalStateException("Career transaction-history permit is inactive or used");
            }
            consumed = true;
        }
        return model.captureCareerTransactionHistoryOwnerWhileBookLocked(this, activeOrders);
    }

    void bindIdentitySidecar(CareerTransactionHistoryOwnerSnapshot ownerSnapshot,
            List<Order> sourceOrdersInJournalOrder, java.util.Set<Order> activeSourceBookOrders,
            StockMainAction.model.core.TransactionJournal.CaptureState journalState,
            StockMainAction.model.agent.TransactionAttributionIndex.CaptureState attributionState) {
        assertOwnerSnapshotCaptureAllowed(book, ownerSnapshot.captureIdentity());
        rootPermit.bindIdentitySidecar(ownerSnapshot, sourceOrdersInJournalOrder,
                activeSourceBookOrders, journalState, attributionState);
    }

    /** Verifies the exact one-use permit before a detached journal copy is created. */
    public void assertOwnerSnapshotCaptureAllowed(OrderBook candidate,
            CareerTransactionHistoryOwnerSnapshot.CaptureIdentity candidateIdentity) {
        synchronized (this) {
            if (!active || !consumed) {
                throw new IllegalStateException("Career transaction-history permit is inactive");
            }
        }
        assertBoundEngineLock(candidate);
        model.assertCareerTransactionHistoryCapturePermitBoundary(this);
        rootPermit.assertConsumedActiveFor(model, dayState, simulationTick);
        if (!identity.equals(candidateIdentity)) {
            throw new IllegalStateException("Career transaction-history owner stamp differs");
        }
    }

    TransactionCopyPermit issueTransactionCopyPermit(Transaction transaction,
            Order buyOrder, Order sellOrder,
            CareerTransactionHistoryOwnerSnapshot.ParticipantReference buyer,
            CareerTransactionHistoryOwnerSnapshot.ParticipantReference seller) {
        assertOwnerSnapshotCaptureAllowed(book, identity);
        Objects.requireNonNull(transaction, "transaction");
        Objects.requireNonNull(buyOrder, "buyOrder");
        Objects.requireNonNull(sellOrder, "sellOrder");
        Objects.requireNonNull(buyer, "buyer");
        Objects.requireNonNull(seller, "seller");
        if (transaction.getBuyOrder() != buyOrder || transaction.getSellOrder() != sellOrder
                || transaction.getBuyer() != buyOrder.getTrader()
                || transaction.getSeller() != sellOrder.getTrader()) {
            throw new IllegalStateException("Career transaction participant binding differs");
        }
        return new TransactionCopyPermit(this, transaction, buyOrder, sellOrder, buyer, seller);
    }

    public boolean isBoundTo(StockMarketModel candidateModel, OrderBook candidateBook) {
        return model == candidateModel && book == candidateBook;
    }

    List<CareerParticipantAccountCapturePermit.AccountBinding> participantBindings() {
        assertOwnerSnapshotCaptureAllowed(book, identity);
        return bindings;
    }

    CareerTransactionHistoryOwnerSnapshot.CaptureIdentity identity() { return identity; }

    void revoke() {
        synchronized (this) { active = false; }
    }

    private void assertBoundEngineLock(OrderBook candidate) {
        if (Thread.currentThread() != issuingThread || candidate != book
                || !book.isCareerTransactionHistoryCaptureEngineLockHeldByCurrentThread(this)) {
            throw new IllegalStateException(
                    "Career transaction-history capture requires its bound engine lock");
        }
    }

    private boolean matchesStamp(CareerTradingDaySnapshot candidateDay, int candidateTick) {
        return identity.day() == candidateDay.day()
                && identity.phase() == candidateDay.phase()
                && identity.tradingTicksCompleted() == candidateDay.tradingTicksCompleted()
                && identity.phaseEpoch() == candidateDay.phaseEpoch()
                && identity.simulationTick() == candidateTick;
    }

    /** Exact transaction/order binding consumed once by Transaction's detached copy seam. */
    public static final class TransactionCopyPermit {
        private final CareerTransactionHistoryCapturePermit ownerPermit;
        private final Transaction transaction;
        private final Order buyOrder;
        private final Order sellOrder;
        private final CareerTransactionHistoryOwnerSnapshot.ParticipantReference buyer;
        private final CareerTransactionHistoryOwnerSnapshot.ParticipantReference seller;
        private final Thread issuingThread;
        private boolean active = true;
        private boolean consumed;

        private TransactionCopyPermit(CareerTransactionHistoryCapturePermit ownerPermit,
                Transaction transaction, Order buyOrder, Order sellOrder,
                CareerTransactionHistoryOwnerSnapshot.ParticipantReference buyer,
                CareerTransactionHistoryOwnerSnapshot.ParticipantReference seller) {
            this.ownerPermit = ownerPermit;
            this.transaction = transaction;
            this.buyOrder = buyOrder;
            this.sellOrder = sellOrder;
            this.buyer = buyer;
            this.seller = seller;
            this.issuingThread = Thread.currentThread();
        }

        public ParticipantBindings consumeFor(Transaction candidate,
                Order candidateBuyOrder, Order candidateSellOrder) {
            synchronized (this) {
                if (!active || consumed) {
                    throw new IllegalStateException(
                            "Career transaction copy permit is inactive or used");
                }
                consumed = true;
            }
            ownerPermit.assertOwnerSnapshotCaptureAllowed(
                    ownerPermit.book, ownerPermit.identity);
            if (Thread.currentThread() != issuingThread || candidate != transaction
                    || candidateBuyOrder != buyOrder || candidateSellOrder != sellOrder) {
                throw new IllegalStateException("Career transaction copy permit binding differs");
            }
            return new ParticipantBindings(buyer, seller);
        }

        public void revoke() {
            synchronized (this) { active = false; }
        }
    }

    public record ParticipantBindings(
            CareerTransactionHistoryOwnerSnapshot.ParticipantReference buyer,
            CareerTransactionHistoryOwnerSnapshot.ParticipantReference seller) {
        public ParticipantBindings {
            Objects.requireNonNull(buyer, "buyer");
            Objects.requireNonNull(seller, "seller");
        }
    }
}
