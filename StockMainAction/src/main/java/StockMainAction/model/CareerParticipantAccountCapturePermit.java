package StockMainAction.model;

import StockMainAction.model.CareerParticipantAccountOwnerSnapshot.ParticipantAccount;
import StockMainAction.model.CareerParticipantAccountOwnerSnapshot.ParticipantRole;
import StockMainAction.model.account.AccountLedger;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.Trader;
import StockMainAction.model.game.CareerTradingDaySnapshot;
import StockMainAction.model.user.CareerAccountMutationGate;
import StockMainAction.model.user.UserAccount;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** One-use model/book/account authority for E3B account capture and same-cut OrderBook reconciliation. */
public final class CareerParticipantAccountCapturePermit {
    record AccountBinding(ParticipantRole role, int ordinal, Trader participant,
            UserAccount account) {
        AccountBinding {
            Objects.requireNonNull(role, "role").participantId(ordinal);
            Objects.requireNonNull(participant, "participant");
            Objects.requireNonNull(account, "account");
            if (participant.getAccount() != account) {
                throw new IllegalArgumentException("Career participant account binding differs");
            }
        }
    }

    private final StockMarketModel model;
    private final OrderBook book;
    private final CareerAccountMutationGate gate;
    private final GameSessionRuntime.CareerParticipantAccountOwnerCapturePermit rootPermit;
    private final GameSessionRuntime.CareerParticipantAccountOwnerCapturePermit.CaptureIdentity identity;
    private final CareerTradingDaySnapshot dayState;
    private final int simulationTick;
    private final List<AccountBinding> bindings;
    private final Thread issuingThread;
    private boolean active = true;
    private boolean consumed;
    private boolean capturing;
    private CareerAccountMutationGate.CaptureLease activeLease;
    private UserAccount activeAccount;

    CareerParticipantAccountCapturePermit(StockMarketModel model, OrderBook book,
            CareerAccountMutationGate gate,
            GameSessionRuntime.CareerParticipantAccountOwnerCapturePermit rootPermit,
            GameSessionRuntime.CareerParticipantAccountOwnerCapturePermit.CaptureIdentity identity,
            CareerTradingDaySnapshot dayState, int simulationTick,
            List<AccountBinding> bindings) {
        this.model = Objects.requireNonNull(model, "model");
        this.book = Objects.requireNonNull(book, "book");
        this.gate = Objects.requireNonNull(gate, "gate");
        this.rootPermit = Objects.requireNonNull(rootPermit, "rootPermit");
        this.identity = Objects.requireNonNull(identity, "identity");
        this.dayState = Objects.requireNonNull(dayState, "dayState");
        this.simulationTick = simulationTick;
        this.issuingThread = Thread.currentThread();
        this.bindings = List.copyOf(Objects.requireNonNull(bindings, "bindings"));
        if (!matchesStamp(dayState, simulationTick)
                || this.bindings.size() != CareerParticipantAccountOwnerSnapshot.PARTICIPANT_COUNT_V1) {
            throw new IllegalStateException("Career account owner capture stamp/roster is invalid");
        }
        Set<UserAccount> accounts = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<Trader> participants = Collections.newSetFromMap(new IdentityHashMap<>());
        int index = 0;
        for (ParticipantRole role : ParticipantRole.values()) {
            for (int ordinal = 1; ordinal <= role.count(); ordinal++) {
                AccountBinding binding = this.bindings.get(index++);
                if (binding.role() != role || binding.ordinal() != ordinal
                        || !accounts.add(binding.account())
                        || !participants.add(binding.participant())) {
                    throw new IllegalStateException("Career account owner roster is not unique");
                }
                gate.assertOwns(binding.account());
            }
        }
    }

    /** Called only by the bound OrderBook while its engine lock is held. */
    public CareerParticipantAccountOwnerSnapshot captureUnderEngineLock(OrderBook candidate) {
        consumeUnderEngineLock(candidate);
        try (CareerAccountMutationGate.CaptureLease lease = gate.acquireExclusiveCaptureLease()) {
            capturing = true;
            activeLease = lease;
            try {
                return captureParticipantAccounts(lease);
            } finally {
                activeAccount = null;
                activeLease = null;
                capturing = false;
            }
        }
    }

    /**
     * Captures the account and OrderBook owners without releasing the exclusive account lease
     * between their copies. Called only by the bound book while its engine lock is held.
     */
    public CareerOrderBookAccountCaptureCut captureOrderBookAccountCutUnderEngineLock(
            OrderBook candidate) {
        consumeUnderEngineLock(candidate);
        try (CareerAccountMutationGate.CaptureLease lease = gate.acquireExclusiveCaptureLease()) {
            capturing = true;
            activeLease = lease;
            try {
                CareerParticipantAccountOwnerSnapshot accounts = captureParticipantAccounts(lease);
                CareerOrderBookOwnerSnapshot bookSnapshot =
                        candidate.captureCareerOrderBookOwnerSnapshot(this, identity, simulationTick);
                bookSnapshot.assertReservationsMatch(accounts);
                return new CareerOrderBookAccountCaptureCut(accounts, bookSnapshot);
            } finally {
                activeAccount = null;
                activeLease = null;
                capturing = false;
            }
        }
    }

    private void consumeUnderEngineLock(OrderBook candidate) {
        if (Thread.currentThread() != issuingThread || candidate != book
                || !book.isCareerParticipantAccountCaptureEngineLockHeldByCurrentThread(this)) {
            throw new IllegalStateException("Career account owner capture requires its bound engine lock");
        }
        model.assertCareerParticipantAccountCapturePermitBoundary(this);
        rootPermit.assertConsumedActiveFor(model, dayState, simulationTick);
        synchronized (this) {
            if (!active || consumed) {
                throw new IllegalStateException("Career account owner permit is inactive or used");
            }
            consumed = true;
        }
    }

    private CareerParticipantAccountOwnerSnapshot captureParticipantAccounts(
            CareerAccountMutationGate.CaptureLease lease) {
        List<ParticipantAccount> rows = new ArrayList<>(bindings.size());
        for (AccountBinding binding : bindings) {
            activeAccount = binding.account();
            AccountLedger.CareerOwnerState ledger =
                    lease.captureCareerOwnerState(activeAccount, this);
            rows.add(ParticipantAccount.from(binding.role(), binding.ordinal(), ledger));
            activeAccount = null;
        }
        return new CareerParticipantAccountOwnerSnapshot(identity, rows);
    }

    /** Fixed-use validation for an OrderBook owner copy inside this same capture cut. */
    public void assertOrderBookCaptureAllowed(OrderBook candidate) {
        if (!active || !capturing || !consumed || activeLease == null || activeAccount != null
                || Thread.currentThread() != issuingThread || candidate != book
                || !book.isCareerParticipantAccountCaptureEngineLockHeldByCurrentThread(this)) {
            throw new IllegalStateException("Career OrderBook copy is outside its owner capture cut");
        }
        model.assertCareerParticipantAccountCapturePermitBoundary(this);
        rootPermit.assertConsumedActiveFor(model, dayState, simulationTick);
    }

    /** Resolves a live participant only while the joint book/account capture cut is active. */
    public String participantInstanceIdForOrder(OrderBook candidate, Order order) {
        assertOrderBookCaptureAllowed(candidate);
        Objects.requireNonNull(order, "order");
        Trader trader = order.getTrader();
        UserAccount account = order.getTraderAccount();
        if (trader == null || account == null || trader.getAccount() != account) {
            throw new IllegalStateException("Career order participant/account binding is invalid");
        }
        for (AccountBinding binding : bindings) {
            if (binding.participant() == trader && binding.account() == account) {
                return binding.role().participantId(binding.ordinal());
            }
        }
        throw new IllegalStateException("Career order participant is outside the fixed roster");
    }

    /** Fixed-purpose lease validation; it never returns an account or gate alias. */
    public void assertAccountCaptureAllowed(CareerAccountMutationGate candidateGate,
            CareerAccountMutationGate.CaptureLease lease, UserAccount account) {
        if (!active || !capturing || !consumed || Thread.currentThread() != issuingThread
                || candidateGate != gate || lease != activeLease || account != activeAccount
                || !book.isCareerParticipantAccountCaptureEngineLockHeldByCurrentThread(this)) {
            throw new IllegalStateException("Career account owner ledger read is outside its lease");
        }
        model.assertCareerParticipantAccountCapturePermitBoundary(this);
        rootPermit.assertConsumedActiveFor(model, dayState, simulationTick);
    }

    /** Identity-only check used by the bound OrderBook. */
    public boolean isBoundTo(StockMarketModel candidateModel, OrderBook candidateBook) {
        return model == candidateModel && book == candidateBook;
    }

    void revoke() {
        synchronized (this) { active = false; }
    }

    boolean matchesStamp(CareerTradingDaySnapshot candidateDay, int candidateTick) {
        return dayState.equals(candidateDay) && simulationTick == candidateTick
                && identity.day() == candidateDay.day()
                && identity.phase() == candidateDay.phase()
                && identity.tradingTicksCompleted() == candidateDay.tradingTicksCompleted()
                && identity.phaseEpoch() == candidateDay.phaseEpoch()
                && identity.simulationTick() == candidateTick;
    }
}
