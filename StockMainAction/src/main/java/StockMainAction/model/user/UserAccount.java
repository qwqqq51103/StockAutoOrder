package StockMainAction.model.user;

import StockMainAction.model.account.AccountLedger;
import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.account.AccountMutationResult;
import StockMainAction.model.CareerParticipantAccountCapturePermit;
import StockMainAction.model.StockMarketModel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/** Backward-compatible account facade backed by the invariant-safe ledger. */
public class UserAccount {
    private final Object careerOwnerCaptureKey = new Object();
    private final AccountLedger ledger;
    private Runnable restoreMutationGuard = () -> { };
    private boolean restoreMutationGuardBound;
    private CareerAccountMutationGate careerMutationGate;
    private volatile boolean trustedCareerAccountWriteFence;
    private int activeMutations;

    public UserAccount(double initialFunds, int initialStocks) {
        this.ledger = new AccountLedger(initialFunds, initialStocks, careerOwnerCaptureKey);
    }

    public synchronized void bindRestoreMutationGuard(Runnable guard) {
        if (restoreMutationGuardBound) {
            throw new IllegalStateException("account restore guard is already bound");
        }
        restoreMutationGuard = java.util.Objects.requireNonNull(guard, "guard");
        restoreMutationGuardBound = true;
    }

    /** Bound once before a Career model is published; legacy accounts remain unbound. */
    public final synchronized void bindCareerMutationGate(CareerAccountMutationGate gate) {
        java.util.Objects.requireNonNull(gate, "gate");
        if (getClass() != UserAccount.class || careerMutationGate != null || activeMutations != 0) {
            throw new IllegalStateException("Career account gate cannot be bound");
        }
        ledger.enableCareerAuditArchive(careerOwnerCaptureKey);
        careerMutationGate = gate;
    }

    /** One-use trusted bootstrap binding; the capability is never exposed by the model. */
    public final synchronized void bindTrustedCareerMutationGate(CareerAccountMutationGate gate,
            StockMarketModel.CareerAccountWriterFenceCapability capability) {
        java.util.Objects.requireNonNull(gate, "gate");
        if (getClass() != UserAccount.class || careerMutationGate != null || activeMutations != 0
                || trustedCareerAccountWriteFence) {
            throw new IllegalStateException("Trusted Career account fence cannot be bound");
        }
        java.util.Objects.requireNonNull(capability, "capability").consumeFor(this, gate);
        ledger.enableCareerAuditArchive(careerOwnerCaptureKey);
        careerMutationGate = gate;
        trustedCareerAccountWriteFence = true;
    }

    synchronized boolean isBoundTo(CareerAccountMutationGate gate) {
        return careerMutationGate == gate;
    }

    private synchronized CareerAccountMutationGate beginMutation() {
        activeMutations = Math.addExact(activeMutations, 1);
        return careerMutationGate;
    }

    private synchronized void endMutation() {
        activeMutations--;
    }

    private void assertGenericMutationAllowed() {
        if (trustedCareerAccountWriteFence) {
            throw new IllegalStateException(
                    "Trusted Career account writes require an OrderBook authority");
        }
    }

    private <T> T mutateGeneric(Supplier<T> mutation) {
        assertGenericMutationAllowed();
        return mutateInternal(mutation);
    }

    private <T> T mutateInternal(Supplier<T> mutation) {
        CareerAccountMutationGate gate = beginMutation();
        try (CareerAccountMutationGate.MutationLease ignored =
                gate == null ? null : gate.acquireMutationLease()) {
            return mutation.get();
        } finally {
            endMutation();
        }
    }

    public boolean freezeFunds(double amount) {
        return mutateGeneric(() -> ledger.reserveFunds(amount));
    }
    public boolean freezeStocks(int quantity) {
        return mutateGeneric(() -> ledger.reserveStocks(quantity));
    }

    public AccountLedger.CareerMutationOutcome reserveFundsForCareerLimitOrder(
            double amount, StockMainAction.model.StockMarketModel.CareerOrderBookTradePublicationAuthority
                    authority,
            StockMainAction.model.core.OrderBook candidate,
            StockMainAction.model.core.Trader actor) {
        java.util.Objects.requireNonNull(authority, "authority")
                .assertCareerAccountOrderMutation(candidate, actor, this);
        return careerAccountMutation(
                () -> ledger.reserveFundsForCareerOrder(amount, careerOwnerCaptureKey));
    }

    public AccountLedger.CareerMutationOutcome reserveStocksForCareerLimitOrder(
            int quantity, StockMainAction.model.StockMarketModel.CareerOrderBookTradePublicationAuthority
                    authority,
            StockMainAction.model.core.OrderBook candidate,
            StockMainAction.model.core.Trader actor) {
        java.util.Objects.requireNonNull(authority, "authority")
                .assertCareerAccountOrderMutation(candidate, actor, this);
        return careerAccountMutation(
                () -> ledger.reserveStocksForCareerOrder(quantity, careerOwnerCaptureKey));
    }

    public AccountLedger.CareerMutationOutcome releaseFundsForCareerLimitOrder(
            double amount, StockMainAction.model.StockMarketModel.CareerOrderBookTradePublicationAuthority
                    authority,
            StockMainAction.model.core.OrderBook candidate,
            StockMainAction.model.core.Trader actor) {
        java.util.Objects.requireNonNull(authority, "authority")
                .assertCareerAccountOrderMutation(candidate, actor, this);
        return careerAccountMutation(
                () -> ledger.releaseFundsForCareerOrder(amount, careerOwnerCaptureKey));
    }

    public AccountLedger.CareerMutationOutcome releaseStocksForCareerLimitOrder(
            int quantity, StockMainAction.model.StockMarketModel.CareerOrderBookTradePublicationAuthority
                    authority,
            StockMainAction.model.core.OrderBook candidate,
            StockMainAction.model.core.Trader actor) {
        java.util.Objects.requireNonNull(authority, "authority")
                .assertCareerAccountOrderMutation(candidate, actor, this);
        return careerAccountMutation(
                () -> ledger.releaseStocksForCareerOrder(quantity, careerOwnerCaptureKey));
    }

    /** Close-only account release; the model capability preserves the normal history-owner gate. */
    public AccountLedger.CareerMutationOutcome releaseFundsForCareerCloseOrder(
            double amount,
            StockMainAction.model.StockMarketModel.CareerCloseCancellationAuthority authority,
            StockMainAction.model.core.OrderBook candidate,
            StockMainAction.model.core.Order order) {
        java.util.Objects.requireNonNull(authority, "authority");
        authority.assertAccountMutation(candidate, order, this);
        return careerAccountMutation(
                () -> ledger.releaseFundsForCareerOrder(amount, careerOwnerCaptureKey));
    }

    /** Close-only account release; the model capability preserves the normal history-owner gate. */
    public AccountLedger.CareerMutationOutcome releaseStocksForCareerCloseOrder(
            int quantity,
            StockMainAction.model.StockMarketModel.CareerCloseCancellationAuthority authority,
            StockMainAction.model.core.OrderBook candidate,
            StockMainAction.model.core.Order order) {
        java.util.Objects.requireNonNull(authority, "authority");
        authority.assertAccountMutation(candidate, order, this);
        return careerAccountMutation(
                () -> ledger.releaseStocksForCareerOrder(quantity, careerOwnerCaptureKey));
    }

    private AccountLedger.CareerMutationOutcome careerAccountMutation(
            Supplier<AccountLedger.CareerMutationOutcome> mutation) {
        try {
            return mutateInternal(mutation);
        } catch (RuntimeException | Error failure) {
            return new AccountLedger.CareerMutationOutcome(
                    AccountLedger.TradeSettlementStatus.UNKNOWN, null, failure);
        }
    }

    public double getAvailableFunds() { return ledger.getAvailableFunds(); }
    public int getStockInventory() { return ledger.getAvailableStocks(); }
    public int getFrozenStocks() { return ledger.getFrozenStocks(); }

    public void unfreezeStocks(int quantity) {
        mutateGeneric(() -> {
            if (!ledger.releaseStocks(quantity)) {
                throw new IllegalStateException("insufficient frozen stocks to release");
            }
            return null;
        });
    }

    public double getFrozenFunds() { return ledger.getFrozenFunds(); }

    public boolean unfreezeFunds(double amount) {
        return mutateGeneric(() -> ledger.releaseFunds(amount));
    }
    public double getTotalFunds() { return ledger.snapshot().totalCashCents() / 100.0; }
    public int getTotalStocks() { return ledger.snapshot().totalStocks(); }
    public AccountSnapshot snapshot() { return ledger.snapshot(); }
    public List<AccountMutationResult> auditTrail() { return ledger.auditTrail(); }

    /** The account facade never exposes its ledger or its capture key. */
    final AccountLedger.CareerOwnerState captureCareerOwnerState(
            CareerAccountMutationGate.CaptureLease lease,
            CareerParticipantAccountCapturePermit permit) {
        java.util.Objects.requireNonNull(lease, "lease")
                .assertCareerOwnerRead(this, permit);
        return ledger.captureCareerOwnerState(careerOwnerCaptureKey);
    }

    /** Restore-only facade over the one writable accounting truth. */
    public void restoreState(AccountSnapshot state, long auditSequence,
            List<AccountMutationResult> restoredAuditTrail) {
        // The model guard runs before the account lease to preserve lock ordering.
        restoreMutationGuard.run();
        mutateGeneric(() -> {
            ledger.restoreState(state, auditSequence, restoredAuditTrail);
            return null;
        });
    }

    /** Convenience restore overload when the retained audit tail is authoritative. */
    public void restoreState(AccountSnapshot state, List<AccountMutationResult> restoredAuditTrail) {
        restoreMutationGuard.run();
        mutateGeneric(() -> {
            ledger.restoreState(state, restoredAuditTrail);
            return null;
        });
    }

    /** Restore-only Career path; the target model issues an account-specific one-use permit. */
    public final void restoreCareerDetachedState(AccountSnapshot state, long auditSequence,
            List<AccountMutationResult> restoredArchivedAuditTrail,
            List<AccountMutationResult> restoredAuditTrail,
            StockMarketModel.CareerAccountRestorePermit permit) {
        restoreCareerDetachedState(state, auditSequence, restoredArchivedAuditTrail,
                restoredAuditTrail, List.of(), permit);
    }

    /** Restore-only Career path preserving account trade-to-journal audit links. */
    public final void restoreCareerDetachedState(AccountSnapshot state, long auditSequence,
            List<AccountMutationResult> restoredArchivedAuditTrail,
            List<AccountMutationResult> restoredAuditTrail,
            List<AccountLedger.CareerTradeAuditLink> restoredCareerTradeAuditLinks,
            StockMarketModel.CareerAccountRestorePermit permit) {
        java.util.Objects.requireNonNull(state, "state");
        java.util.Objects.requireNonNull(restoredArchivedAuditTrail, "restoredArchivedAuditTrail");
        java.util.Objects.requireNonNull(restoredAuditTrail, "restoredAuditTrail");
        java.util.Objects.requireNonNull(restoredCareerTradeAuditLinks,
                "restoredCareerTradeAuditLinks");
        java.util.Objects.requireNonNull(permit, "permit");
        restoreMutationGuard.run();
        synchronized (this) {
            if (getClass() != UserAccount.class || careerMutationGate == null
                    || !trustedCareerAccountWriteFence || activeMutations != 0) {
                throw new IllegalStateException(
                        "Career detached account restore requires a quiescent trusted account");
            }
            permit.consumeFor(this, careerMutationGate);
            mutateInternal(() -> {
                ledger.restoreState(state, auditSequence,
                        restoredArchivedAuditTrail, restoredAuditTrail,
                        restoredCareerTradeAuditLinks);
                AccountLedger.CareerOwnerState actual =
                        ledger.captureCareerOwnerState(careerOwnerCaptureKey);
                if (!actual.equals(new AccountLedger.CareerOwnerState(
                        state, auditSequence, restoredArchivedAuditTrail, restoredAuditTrail,
                        restoredCareerTradeAuditLinks))) {
                    throw new IllegalStateException(
                            "Career detached account raw-state readback failed");
                }
                return null;
            });
        }
    }

    public static void settleTrade(UserAccount buyer, UserAccount seller,
            double buyerReservedAmount, double executionAmount, int quantity,
            boolean buyerUsesReservation, boolean sellerUsesReservation) {
        settleTradeWithPositionReceipt(buyer, seller, buyerReservedAmount, executionAmount,
                quantity, buyerUsesReservation, sellerUsesReservation);
    }

    public static AccountLedger.TradePositionReceipt settleTradeWithPositionReceipt(
            UserAccount buyer, UserAccount seller, double buyerReservedAmount,
            double executionAmount, int quantity, boolean buyerUsesReservation,
            boolean sellerUsesReservation) {
        if (buyer == null || seller == null) throw new IllegalArgumentException("accounts are required");
        List<AccountLedger.TradePositionReceipt> receipts = settleTradesWithPositionReceipts(
                List.of(new TradeSettlement(buyer, seller, buyerReservedAmount,
                        executionAmount, quantity, buyerUsesReservation, sellerUsesReservation)));
        if (receipts.size() != 1 || receipts.get(0).requestIndex() != 0) {
            throw new IllegalStateException("single trade settlement has no exact position receipt");
        }
        return receipts.get(0);
    }

    public static void settleTrades(List<TradeSettlement> settlements) {
        settleTradesWithPositionReceipts(settlements);
    }

    public static List<AccountLedger.TradePositionReceipt> settleTradesWithPositionReceipts(
            List<TradeSettlement> settlements) {
        List<TradeSettlement> batch = List.copyOf(settlements);
        for (TradeSettlement settlement : batch) {
            if (settlement.buyer.trustedCareerAccountWriteFence
                    || settlement.seller.trustedCareerAccountWriteFence) {
                throw new IllegalStateException(
                        "Trusted Career settlement requires an OrderBook authority");
            }
        }
        Set<UserAccount> uniqueAccounts = Collections.newSetFromMap(new IdentityHashMap<>());
        List<UserAccount> registered = new ArrayList<>();
        CareerAccountMutationGate sharedGate = null;
        boolean firstAccount = true;
        List<AccountLedger.TradePositionReceipt> positionReceipts = List.of();
        try {
            for (TradeSettlement settlement : batch) {
                for (UserAccount account : List.of(settlement.buyer, settlement.seller)) {
                    if (!uniqueAccounts.add(account)) continue;
                    CareerAccountMutationGate accountGate = account.beginMutation();
                    registered.add(account);
                    if (firstAccount) {
                        sharedGate = accountGate;
                        firstAccount = false;
                    } else if (sharedGate != accountGate) {
                        throw new IllegalStateException("settlement accounts must share one Career gate");
                    }
                }
            }
            try (CareerAccountMutationGate.MutationLease ignored =
                    sharedGate == null ? null : sharedGate.acquireMutationLease()) {
                positionReceipts = AccountLedger.settleTradesAndGetPositionReceipts(
                        batch.stream().map(settlement ->
                        new AccountLedger.TradeRequest(settlement.buyer.ledger, settlement.seller.ledger,
                                settlement.buyerReservedAmount, settlement.executionAmount,
                                settlement.quantity, settlement.buyerUsesReservation,
                                settlement.sellerUsesReservation)).toList());
            }
        } finally {
            for (UserAccount account : registered) account.endMutation();
        }
        return positionReceipts;
    }

    /**
     * Career-only settlement seam. The model-owned OrderBook authority validates the exact
     * admitted engine-lock route before this method reaches an account ledger.
     */
    public static AccountLedger.TradeSettlementOutcome settleCareerTradesWithOutcome(
            StockMarketModel.CareerOrderBookTradeSettlementPlanPermit plan,
            StockMarketModel.CareerOrderBookTradePublicationAuthority authority) {
        if (authority == null) {
            return notCommitted(new IllegalStateException("Career settlement authority is required"));
        }
        StockMarketModel.AuthorizedCareerSettlementBatch authorizedBatch;
        try {
            authorizedBatch = java.util.Objects.requireNonNull(plan, "plan")
                    .consumeAuthorizedFor(authority);
        } catch (RuntimeException | Error failure) {
            return notCommitted(failure);
        }
        List<TradeSettlement> batch = authorizedBatch.settlements();

        Set<UserAccount> uniqueAccounts = Collections.newSetFromMap(new IdentityHashMap<>());
        List<UserAccount> registered = new ArrayList<>();
        CareerAccountMutationGate sharedGate = null;
        boolean firstAccount = true;
        AccountLedger.TradeSettlementOutcome outcome = null;
        Throwable failure = null;
        boolean ledgerSettlementEntered = false;
        List<AccountLedger.TradeRequest> ledgerRequests;
        try {
            List<Long> journalSequences = authorizedBatch.transactionJournalSequences();
            List<AccountLedger.TradeRequest> requests = new ArrayList<>(batch.size());
            for (int index = 0; index < batch.size(); index++) {
                TradeSettlement settlement = batch.get(index);
                requests.add(new AccountLedger.TradeRequest(settlement.buyer.ledger,
                            settlement.seller.ledger, settlement.buyerReservedAmount,
                            settlement.executionAmount, settlement.quantity,
                            settlement.buyerUsesReservation,
                            settlement.sellerUsesReservation, journalSequences.get(index)));
            }
            ledgerRequests = List.copyOf(requests);
        } catch (RuntimeException | Error requestFailure) {
            return notCommitted(requestFailure);
        }
        try {
            for (TradeSettlement settlement : batch) {
                for (UserAccount account : List.of(settlement.buyer, settlement.seller)) {
                    if (!uniqueAccounts.add(account)) continue;
                    CareerAccountMutationGate accountGate = account.beginMutation();
                    registered.add(account);
                    if (firstAccount) {
                        sharedGate = accountGate;
                        firstAccount = false;
                    } else if (sharedGate != accountGate) {
                        throw new IllegalStateException(
                                "settlement accounts must share one Career gate");
                    }
                }
            }
            try (CareerAccountMutationGate.MutationLease ignored =
                    sharedGate == null ? null : sharedGate.acquireMutationLease()) {
                ledgerSettlementEntered = true;
                outcome = AccountLedger.settleTradesWithOutcome(ledgerRequests);
            }
        } catch (RuntimeException | Error settlementFailure) {
            failure = settlementFailure;
        } finally {
            for (UserAccount account : registered) {
                try {
                    account.endMutation();
                } catch (RuntimeException | Error cleanupFailure) {
                    if (failure == null) failure = cleanupFailure;
                    else if (failure != cleanupFailure) failure.addSuppressed(cleanupFailure);
                }
            }
        }
        if (failure != null) {
            if (outcome != null && outcome.status()
                    == AccountLedger.TradeSettlementStatus.COMMITTED_WITH_AUDIT_FAILURE) {
                return new AccountLedger.TradeSettlementOutcome(outcome.status(), failure,
                        outcome.positionReceipts());
            }
            return new AccountLedger.TradeSettlementOutcome(
                    outcome != null
                            && outcome.status() == AccountLedger.TradeSettlementStatus.NOT_COMMITTED
                            || outcome == null && !ledgerSettlementEntered
                            ? AccountLedger.TradeSettlementStatus.NOT_COMMITTED
                            : AccountLedger.TradeSettlementStatus.UNKNOWN,
                    failure);
        }
        return outcome == null
                ? notCommitted(new IllegalStateException("Career settlement produced no outcome"))
                : outcome;
    }

    private static AccountLedger.TradeSettlementOutcome notCommitted(Throwable failure) {
        return new AccountLedger.TradeSettlementOutcome(
                AccountLedger.TradeSettlementStatus.NOT_COMMITTED, failure);
    }

    public record TradeSettlement(UserAccount buyer, UserAccount seller,
            double buyerReservedAmount, double executionAmount, int quantity,
            boolean buyerUsesReservation, boolean sellerUsesReservation) {
        public TradeSettlement {
            if (buyer == null || seller == null) throw new IllegalArgumentException("accounts are required");
        }
    }
}
