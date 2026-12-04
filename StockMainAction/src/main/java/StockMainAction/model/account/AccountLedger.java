package StockMainAction.model.account;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/** Owns all cash and stock transitions and retains a bounded audit trail. */
public final class AccountLedger {
    private static final int MAX_AUDIT_ENTRIES = 1_000;
    private static final AtomicLong LEDGER_SEQUENCE = new AtomicLong();

    private final long ledgerSequence = LEDGER_SEQUENCE.incrementAndGet();
    private final Object careerOwnerCaptureKey;
    private boolean careerAuditArchiveEnabled;
    private long availableCashCents;
    private long frozenCashCents;
    private int availableStocks;
    private int frozenStocks;
    private long auditSequence;
    private final Deque<AccountMutationResult> auditTrail = new ArrayDeque<>();
    /** Career-only immutable rows evicted from the bounded active audit tail. */
    private final ArrayList<AccountMutationResult> archivedAuditTrail = new ArrayList<>();
    /** Career-only exact settlement links, keyed by the audit row produced at commit. */
    private final ArrayList<CareerTradeAuditLink> careerTradeAuditLinks = new ArrayList<>();
    private boolean careerAuditArchiveComplete = true;

    public enum CareerTradeSide { BUY, SELL }

    /** Exact Career settlement identity for one account audit row. */
    public record CareerTradeAuditLink(long auditSequence,
            long transactionJournalSequence, CareerTradeSide side) {
        public CareerTradeAuditLink {
            if (auditSequence <= 0 || transactionJournalSequence <= 0 || side == null) {
                throw new IllegalArgumentException("invalid Career trade audit link");
            }
        }
    }

    public enum TradeSettlementStatus {
        SUCCESS,
        NOT_COMMITTED,
        COMMITTED_WITH_AUDIT_FAILURE,
        UNKNOWN
    }

    /** Typed account boundary for the trusted Career OrderBook settlement route. */
    public record TradeSettlementOutcome(TradeSettlementStatus status, Throwable failure,
            List<TradePositionReceipt> positionReceipts) {
        public TradeSettlementOutcome(TradeSettlementStatus status, Throwable failure) {
            this(status, failure, List.of());
        }

        public TradeSettlementOutcome {
            Objects.requireNonNull(status, "status");
            if ((status == TradeSettlementStatus.SUCCESS) != (failure == null)) {
                throw new IllegalArgumentException("settlement outcome and failure do not match");
            }
            positionReceipts = List.copyOf(Objects.requireNonNull(
                    positionReceipts, "positionReceipts"));
            if ((status == TradeSettlementStatus.NOT_COMMITTED
                    || status == TradeSettlementStatus.UNKNOWN)
                    && !positionReceipts.isEmpty()) {
                throw new IllegalArgumentException(
                        "unconfirmed settlement cannot publish position receipts");
            }
            for (int index = 0; index < positionReceipts.size(); index++) {
                if (positionReceipts.get(index).requestIndex() != index) {
                    throw new IllegalArgumentException(
                            "position receipts must match settlement request order");
                }
            }
        }

        public static TradeSettlementOutcome success() {
            return success(List.of());
        }

        public static TradeSettlementOutcome success(List<TradePositionReceipt> receipts) {
            return new TradeSettlementOutcome(TradeSettlementStatus.SUCCESS, null, receipts);
        }
    }

    /** Per-request account position transition captured during atomic settlement simulation. */
    public record TradePositionReceipt(int requestIndex, long buyerBefore, long buyerAfter,
            long sellerBefore, long sellerAfter, int quantity, boolean sameAccount) {
        public TradePositionReceipt {
            if (requestIndex < 0 || quantity <= 0 || buyerBefore < 0 || buyerAfter < 0
                    || sellerBefore < 0 || sellerAfter < 0) {
                throw new IllegalArgumentException("invalid trade position receipt");
            }
        }

        public PositionTransition buyerTransition() {
            return new PositionTransition(buyerBefore, buyerAfter);
        }

        public PositionTransition sellerTransition() {
            return new PositionTransition(sellerBefore, sellerAfter);
        }
    }

    /** Position values supplied to one side's committed-fill callback. */
    public record PositionTransition(long before, long after) {
        public PositionTransition {
            if (before < 0 || after < 0) {
                throw new IllegalArgumentException("position transition cannot be negative");
            }
        }
    }

    /** Career-only typed evidence for a single reservation/release mutation. */
    public record CareerMutationOutcome(
            TradeSettlementStatus status, AccountMutationResult mutation, Throwable failure) {
        public CareerMutationOutcome {
            Objects.requireNonNull(status, "status");
            if ((status == TradeSettlementStatus.SUCCESS) != (failure == null)) {
                throw new IllegalArgumentException("account mutation outcome and failure do not match");
            }
        }
    }

    public AccountLedger(double initialFunds, int initialStocks) {
        this(initialFunds, initialStocks, null);
    }

    /** The opaque key is retained by the owning account facade, never by a DTO. */
    public AccountLedger(double initialFunds, int initialStocks, Object careerOwnerCaptureKey) {
        this.careerOwnerCaptureKey = careerOwnerCaptureKey;
        availableCashCents = toCentsAllowZero(initialFunds, "initialFunds");
        if (initialStocks < 0) throw new IllegalArgumentException("initialStocks must not be negative");
        availableStocks = initialStocks;
    }

    /** Enables Career-only archive semantics after the account is bound to its trusted gate. */
    public synchronized void enableCareerAuditArchive(Object captureKey) {
        if (captureKey == null || captureKey != careerOwnerCaptureKey
                || auditSequence != 0 || !auditTrail.isEmpty() || !archivedAuditTrail.isEmpty()
                || careerAuditArchiveEnabled) {
            throw new IllegalStateException("Career audit archive cannot be enabled");
        }
        careerAuditArchiveEnabled = true;
    }

    public synchronized AccountMutationResult reserveFundsResult(double amount) {
        long cents = toPositiveCents(amount, "amount");
        prepareCareerAuditRecords(1);
        AccountSnapshot before = snapshot();
        if (availableCashCents < cents) {
            return record(AccountOperation.RESERVE_FUNDS, false, "insufficient available funds", before);
        }
        availableCashCents -= cents;
        frozenCashCents = Math.addExact(frozenCashCents, cents);
        return record(AccountOperation.RESERVE_FUNDS, true, null, before);
    }

    public synchronized AccountMutationResult reserveStocksResult(int quantity) {
        requirePositiveQuantity(quantity);
        prepareCareerAuditRecords(1);
        AccountSnapshot before = snapshot();
        if (availableStocks < quantity) {
            return record(AccountOperation.RESERVE_STOCKS, false, "insufficient available stocks", before);
        }
        availableStocks -= quantity;
        frozenStocks = Math.addExact(frozenStocks, quantity);
        return record(AccountOperation.RESERVE_STOCKS, true, null, before);
    }

    public synchronized AccountMutationResult releaseFundsResult(double amount) {
        long cents = toPositiveCents(amount, "amount");
        prepareCareerAuditRecords(1);
        AccountSnapshot before = snapshot();
        if (frozenCashCents < cents) {
            return record(AccountOperation.RELEASE_FUNDS, false, "insufficient frozen funds", before);
        }
        frozenCashCents -= cents;
        availableCashCents = Math.addExact(availableCashCents, cents);
        return record(AccountOperation.RELEASE_FUNDS, true, null, before);
    }

    public synchronized AccountMutationResult releaseStocksResult(int quantity) {
        requirePositiveQuantity(quantity);
        prepareCareerAuditRecords(1);
        AccountSnapshot before = snapshot();
        if (frozenStocks < quantity) {
            return record(AccountOperation.RELEASE_STOCKS, false, "insufficient frozen stocks", before);
        }
        frozenStocks -= quantity;
        availableStocks = Math.addExact(availableStocks, quantity);
        return record(AccountOperation.RELEASE_STOCKS, true, null, before);
    }

    public synchronized CareerMutationOutcome reserveFundsForCareerOrder(double amount,
            Object ownerKey) {
        assertCareerOrderMutationKey(ownerKey);
        AccountSnapshot before = snapshot();
        AccountSnapshot expected = null;
        try {
            long cents = toPositiveCents(amount, "amount");
            expected = new AccountSnapshot(before.availableCashCents() - cents,
                    Math.addExact(before.frozenCashCents(), cents),
                    before.availableStocks(), before.frozenStocks());
        } catch (RuntimeException | Error ignored) { }
        AccountSnapshot finalExpected = expected;
        return careerMutation(AccountOperation.RESERVE_FUNDS, before, finalExpected,
                () -> reserveFundsResult(amount));
    }

    public synchronized CareerMutationOutcome reserveStocksForCareerOrder(int quantity,
            Object ownerKey) {
        assertCareerOrderMutationKey(ownerKey);
        AccountSnapshot before = snapshot();
        AccountSnapshot expected = null;
        try {
            requirePositiveQuantity(quantity);
            expected = new AccountSnapshot(before.availableCashCents(), before.frozenCashCents(),
                    Math.subtractExact(before.availableStocks(), quantity),
                    Math.addExact(before.frozenStocks(), quantity));
        } catch (RuntimeException | Error ignored) { }
        AccountSnapshot finalExpected = expected;
        return careerMutation(AccountOperation.RESERVE_STOCKS, before, finalExpected,
                () -> reserveStocksResult(quantity));
    }

    public synchronized CareerMutationOutcome releaseFundsForCareerOrder(double amount,
            Object ownerKey) {
        assertCareerOrderMutationKey(ownerKey);
        AccountSnapshot before = snapshot();
        AccountSnapshot expected = null;
        try {
            long cents = toPositiveCents(amount, "amount");
            expected = new AccountSnapshot(Math.addExact(before.availableCashCents(), cents),
                    Math.subtractExact(before.frozenCashCents(), cents),
                    before.availableStocks(), before.frozenStocks());
        } catch (RuntimeException | Error ignored) { }
        AccountSnapshot finalExpected = expected;
        return careerMutation(AccountOperation.RELEASE_FUNDS, before, finalExpected,
                () -> releaseFundsResult(amount));
    }

    public synchronized CareerMutationOutcome releaseStocksForCareerOrder(int quantity,
            Object ownerKey) {
        assertCareerOrderMutationKey(ownerKey);
        AccountSnapshot before = snapshot();
        AccountSnapshot expected = null;
        try {
            requirePositiveQuantity(quantity);
            expected = new AccountSnapshot(before.availableCashCents(), before.frozenCashCents(),
                    Math.addExact(before.availableStocks(), quantity),
                    Math.subtractExact(before.frozenStocks(), quantity));
        } catch (RuntimeException | Error ignored) { }
        AccountSnapshot finalExpected = expected;
        return careerMutation(AccountOperation.RELEASE_STOCKS, before, finalExpected,
                () -> releaseStocksResult(quantity));
    }

    private void assertCareerOrderMutationKey(Object ownerKey) {
        if (ownerKey == null || ownerKey != careerOwnerCaptureKey) {
            throw new IllegalStateException("Career ledger mutation is not authorized");
        }
    }

    private CareerMutationOutcome careerMutation(AccountOperation operation,
            AccountSnapshot before, AccountSnapshot expected,
            Supplier<AccountMutationResult> mutationOperation) {
        prepareCareerAuditRecords(1);
        long auditBefore = auditSequence;
        AccountMutationResult tailBefore = auditTrail.peekLast();
        AccountMutationResult result;
        try {
            result = mutationOperation.get();
        } catch (RuntimeException | Error failure) {
            AccountSnapshot after;
            try {
                after = snapshot();
            } catch (RuntimeException | Error snapshotFailure) {
                markCareerAuditArchiveIncomplete();
                return new CareerMutationOutcome(TradeSettlementStatus.UNKNOWN, null, failure);
            }
            if (expected != null && after.equals(expected)) {
                markCareerAuditArchiveIncomplete();
                return new CareerMutationOutcome(
                        TradeSettlementStatus.COMMITTED_WITH_AUDIT_FAILURE, null, failure);
            }
            if (after.equals(before)
                    && auditSequence == auditBefore
                    && Objects.equals(auditTrail.peekLast(), tailBefore)) {
                return new CareerMutationOutcome(
                        TradeSettlementStatus.NOT_COMMITTED, null, failure);
            }
            if (after.equals(before) && hasCompleteFailedAudit(
                    operation, auditBefore, before)) {
                return new CareerMutationOutcome(
                        TradeSettlementStatus.NOT_COMMITTED, auditTrail.peekLast(), failure);
            }
            markCareerAuditArchiveIncomplete();
            return new CareerMutationOutcome(TradeSettlementStatus.UNKNOWN, null, failure);
        }
        AccountSnapshot after;
        try {
            after = snapshot();
        } catch (RuntimeException | Error failure) {
            markCareerAuditArchiveIncomplete();
            return new CareerMutationOutcome(TradeSettlementStatus.UNKNOWN, result, failure);
        }
        if (result == null || result.operation() != operation || result.before() == null
                || result.after() == null || !result.before().equals(before)
                || !result.after().equals(after) || result.sequence() != auditSequence
                || !result.equals(auditTrail.peekLast())) {
            markCareerAuditArchiveIncomplete();
            return new CareerMutationOutcome(TradeSettlementStatus.UNKNOWN, result,
                    new IllegalStateException("Career account audit result is not authoritative"));
        }
        if (result.success() && expected != null && after.equals(expected)) {
            return new CareerMutationOutcome(TradeSettlementStatus.SUCCESS, result, null);
        }
        if (!result.success() && after.equals(before)) {
            return new CareerMutationOutcome(TradeSettlementStatus.NOT_COMMITTED, result,
                    new IllegalStateException(result.failureReason()));
        }
        markCareerAuditArchiveIncomplete();
        return new CareerMutationOutcome(TradeSettlementStatus.UNKNOWN, result,
                new IllegalStateException("Career account mutation result is inconsistent"));
    }

    private boolean hasCompleteFailedAudit(AccountOperation operation,
            long auditBefore, AccountSnapshot unchangedState) {
        AccountMutationResult tail = auditTrail.peekLast();
        return auditBefore != Long.MAX_VALUE && auditSequence == auditBefore + 1L
                && tail != null && tail.sequence() == auditSequence
                && tail.operation() == operation && !tail.success()
                && tail.before().equals(unchangedState)
                && tail.after().equals(unchangedState)
                && tail.failureReason() != null;
    }

    public synchronized AccountMutationResult settleLimitBuyResult(
            double reservedAmount, double executionAmount, int quantity) {
        long reserved = toPositiveCents(reservedAmount, "reservedAmount");
        long executed = toPositiveCents(executionAmount, "executionAmount");
        requirePositiveQuantity(quantity);
        prepareCareerAuditRecords(1);
        AccountSnapshot before = snapshot();
        if (executed > reserved) {
            return record(AccountOperation.SETTLE_LIMIT_BUY, false,
                    "execution amount exceeds reservation", before);
        }
        if (frozenCashCents < reserved) {
            return record(AccountOperation.SETTLE_LIMIT_BUY, false,
                    "insufficient frozen funds", before);
        }
        frozenCashCents -= reserved;
        availableCashCents = Math.addExact(availableCashCents, reserved - executed);
        availableStocks = Math.addExact(availableStocks, quantity);
        return record(AccountOperation.SETTLE_LIMIT_BUY, true, null, before);
    }

    public synchronized AccountMutationResult settleLimitSellResult(int quantity, double proceeds) {
        requirePositiveQuantity(quantity);
        long proceedsCents = toPositiveCents(proceeds, "proceeds");
        prepareCareerAuditRecords(1);
        AccountSnapshot before = snapshot();
        if (frozenStocks < quantity) {
            return record(AccountOperation.SETTLE_LIMIT_SELL, false,
                    "insufficient frozen stocks", before);
        }
        frozenStocks -= quantity;
        availableCashCents = Math.addExact(availableCashCents, proceedsCents);
        return record(AccountOperation.SETTLE_LIMIT_SELL, true, null, before);
    }

    public synchronized AccountMutationResult settleMarketBuyResult(double cost, int quantity) {
        long costCents = toPositiveCents(cost, "cost");
        requirePositiveQuantity(quantity);
        prepareCareerAuditRecords(1);
        AccountSnapshot before = snapshot();
        if (availableCashCents < costCents) {
            return record(AccountOperation.SETTLE_MARKET_BUY, false,
                    "insufficient available funds", before);
        }
        availableCashCents -= costCents;
        availableStocks = Math.addExact(availableStocks, quantity);
        return record(AccountOperation.SETTLE_MARKET_BUY, true, null, before);
    }

    public synchronized AccountMutationResult settleMarketSellResult(int quantity, double proceeds) {
        requirePositiveQuantity(quantity);
        long proceedsCents = toPositiveCents(proceeds, "proceeds");
        prepareCareerAuditRecords(1);
        AccountSnapshot before = snapshot();
        if (availableStocks < quantity) {
            return record(AccountOperation.SETTLE_MARKET_SELL, false,
                    "insufficient available stocks", before);
        }
        availableStocks -= quantity;
        availableCashCents = Math.addExact(availableCashCents, proceedsCents);
        return record(AccountOperation.SETTLE_MARKET_SELL, true, null, before);
    }

    public synchronized boolean reserveFunds(double amount) { return reserveFundsResult(amount).success(); }
    public synchronized boolean reserveStocks(int quantity) { return reserveStocksResult(quantity).success(); }
    public synchronized boolean releaseFunds(double amount) { return releaseFundsResult(amount).success(); }
    public synchronized boolean releaseStocks(int quantity) { return releaseStocksResult(quantity).success(); }

    public synchronized void settleLimitBuy(double reservedAmount, double executionAmount, int quantity) {
        requireSuccess(settleLimitBuyResult(reservedAmount, executionAmount, quantity));
    }

    public synchronized void settleLimitSell(int quantity, double proceeds) {
        requireSuccess(settleLimitSellResult(quantity, proceeds));
    }

    public synchronized void settleMarketBuy(double cost, int quantity) {
        requireSuccess(settleMarketBuyResult(cost, quantity));
    }

    public synchronized void settleMarketSell(int quantity, double proceeds) {
        requireSuccess(settleMarketSellResult(quantity, proceeds));
    }

    public static void settleTrade(AccountLedger buyer, AccountLedger seller,
            double buyerReservedAmount, double executionAmount, int quantity,
            boolean buyerUsesReservation, boolean sellerUsesReservation) {
        settleTrades(List.of(new TradeRequest(buyer, seller, buyerReservedAmount,
                executionAmount, quantity, buyerUsesReservation, sellerUsesReservation)));
    }

    public static void settleTrades(List<TradeRequest> requests) {
        TradeSettlementOutcome outcome = settleTradesWithOutcome(requests);
        if (outcome.failure() != null) rethrowSettlementFailure(outcome.failure());
    }

    /** Commits the batch atomically and returns its immutable per-request position receipts. */
    public static List<TradePositionReceipt> settleTradesAndGetPositionReceipts(
            List<TradeRequest> requests) {
        TradeSettlementOutcome outcome = settleTradesWithOutcome(requests);
        if (outcome.failure() != null) rethrowSettlementFailure(outcome.failure());
        return outcome.positionReceipts();
    }

    /** Returns the account commit outcome without changing the existing throwing API. */
    public static TradeSettlementOutcome settleTradesWithOutcome(List<TradeRequest> requests) {
        SettlementProgress progress = new SettlementProgress();
        List<AccountLedger> ledgers = new ArrayList<>();
        try {
            List<TradeRequest> batch = List.copyOf(requests);
            if (batch.isEmpty()) {
                return new TradeSettlementOutcome(TradeSettlementStatus.NOT_COMMITTED,
                        new IllegalArgumentException("trade batch must not be empty"));
            }
            Set<AccountLedger> unique = new HashSet<>();
            for (TradeRequest request : batch) {
                unique.add(request.buyer());
                unique.add(request.seller());
            }
            ledgers.addAll(unique);
            ledgers.sort(Comparator.comparingLong(ledger -> ledger.ledgerSequence));
            TradeSettlementOutcome[] result = new TradeSettlementOutcome[1];
            withLedgerLocks(ledgers, 0,
                    () -> result[0] = settleTradesLocked(batch, ledgers, progress));
            return Objects.requireNonNull(result[0], "settlement result");
        } catch (RuntimeException | Error failure) {
            if (progress.accountWritesStarted) {
                for (AccountLedger ledger : ledgers) {
                    synchronized (ledger) {
                        ledger.markCareerAuditArchiveIncomplete();
                    }
                }
            }
            TradeSettlementStatus status = progress.accountWritesStarted
                    ? TradeSettlementStatus.UNKNOWN : TradeSettlementStatus.NOT_COMMITTED;
            return new TradeSettlementOutcome(status, failure);
        }
    }

    private static void withLedgerLocks(List<AccountLedger> ledgers, int index, Runnable action) {
        if (index == ledgers.size()) {
            action.run();
            return;
        }
        synchronized (ledgers.get(index)) {
            withLedgerLocks(ledgers, index + 1, action);
        }
    }

    private static TradeSettlementOutcome settleTradesLocked(List<TradeRequest> requests,
            List<AccountLedger> ledgers, SettlementProgress progress) {
        Map<AccountLedger, LedgerState> states = new HashMap<>();
        Map<AccountLedger, AccountSnapshot> initialStates = new HashMap<>();
        List<SettlementMutation> mutations;
        List<TradePositionReceipt> positionReceipts = new ArrayList<>(requests.size());
        try {
            for (AccountLedger ledger : ledgers) {
                AccountSnapshot snapshot = ledger.snapshot();
                initialStates.put(ledger, snapshot);
                states.put(ledger, new LedgerState(snapshot));
            }
            mutations = new ArrayList<>(requests.size() * 2);
            long previousJournalSequence = 0L;
            for (int requestIndex = 0; requestIndex < requests.size(); requestIndex++) {
                TradeRequest request = requests.get(requestIndex);
                boolean careerSettlement = request.buyer().careerAuditArchiveEnabled
                        || request.seller().careerAuditArchiveEnabled;
                if (careerSettlement) {
                    if (!request.buyer().careerAuditArchiveEnabled
                            || !request.seller().careerAuditArchiveEnabled
                            || request.transactionJournalSequence() <= previousJournalSequence) {
                        throw new IllegalStateException(
                                "Career trade requires an ordered prepared journal sequence");
                    }
                    previousJournalSequence = request.transactionJournalSequence();
                } else if (request.transactionJournalSequence() != 0L) {
                    throw new IllegalStateException(
                            "non-Career trade cannot carry a Career journal sequence");
                }
                AccountSnapshot buyerBefore = states.get(request.buyer()).snapshot();
                AccountSnapshot sellerBefore = states.get(request.seller()).snapshot();
                simulateTrade(request, states);
                AccountSnapshot buyerAfter = states.get(request.buyer()).snapshot();
                AccountSnapshot sellerAfter = states.get(request.seller()).snapshot();
                positionReceipts.add(new TradePositionReceipt(requestIndex,
                        buyerBefore.totalStocks(), buyerAfter.totalStocks(),
                        sellerBefore.totalStocks(), sellerAfter.totalStocks(),
                        request.quantity(), request.buyer() == request.seller()));
                mutations.add(new SettlementMutation(request.buyer(),
                        request.buyerUsesReservation()
                                ? AccountOperation.SETTLE_LIMIT_BUY : AccountOperation.SETTLE_MARKET_BUY,
                        buyerBefore, buyerAfter, request.transactionJournalSequence(),
                        CareerTradeSide.BUY));
                mutations.add(new SettlementMutation(request.seller(),
                        request.sellerUsesReservation()
                                ? AccountOperation.SETTLE_LIMIT_SELL : AccountOperation.SETTLE_MARKET_SELL,
                        request.buyer() == request.seller() ? buyerAfter : sellerBefore, sellerAfter,
                        request.transactionJournalSequence(), CareerTradeSide.SELL));
            }
            Map<AccountLedger, AccountSnapshot> finalStates = new HashMap<>();
            for (AccountLedger ledger : ledgers) {
                finalStates.put(ledger, states.get(ledger).snapshot());
            }
            List<SettlementMutation> scopedMutations = new ArrayList<>(mutations.size());
            for (SettlementMutation mutation : mutations) {
                if (mutation.ledger().careerAuditArchiveEnabled) {
                    scopedMutations.add(mutation);
                } else {
                    scopedMutations.add(new SettlementMutation(mutation.ledger(),
                            mutation.operation(), initialStates.get(mutation.ledger()),
                            finalStates.get(mutation.ledger()), mutation.transactionJournalSequence(),
                            mutation.side()));
                }
            }
            mutations = scopedMutations;
            Map<AccountLedger, Integer> rowsPerLedger = new HashMap<>();
            Map<AccountLedger, Integer> linksPerLedger = new HashMap<>();
            for (SettlementMutation mutation : mutations) {
                rowsPerLedger.merge(mutation.ledger(), 1, Math::addExact);
                if (mutation.transactionJournalSequence() > 0) {
                    linksPerLedger.merge(mutation.ledger(), 1, Math::addExact);
                }
            }
            for (AccountLedger ledger : ledgers) {
                ledger.prepareCareerAuditRecords(rowsPerLedger.getOrDefault(ledger, 0),
                        linksPerLedger.getOrDefault(ledger, 0));
            }
        } catch (RuntimeException | Error failure) {
            return new TradeSettlementOutcome(TradeSettlementStatus.NOT_COMMITTED, failure);
        }

        progress.accountWritesStarted = true;
        try {
            for (AccountLedger ledger : ledgers) {
                LedgerState state = states.get(ledger);
                ledger.availableCashCents = state.availableCashCents;
                ledger.frozenCashCents = state.frozenCashCents;
                ledger.availableStocks = state.availableStocks;
                ledger.frozenStocks = state.frozenStocks;
            }
        } catch (RuntimeException | Error failure) {
            markCareerAuditArchivesIncomplete(ledgers);
            return new TradeSettlementOutcome(TradeSettlementStatus.UNKNOWN, failure);
        }

        try {
            for (SettlementMutation mutation : mutations) {
                AccountMutationResult row = mutation.ledger().record(mutation.operation(), true,
                        null, mutation.before(), mutation.after());
                if (mutation.transactionJournalSequence() > 0) {
                    mutation.ledger().recordCareerTradeAuditLink(row.sequence(),
                            mutation.transactionJournalSequence(), mutation.side());
                }
            }
        } catch (RuntimeException | Error failure) {
            markCareerAuditArchivesIncomplete(ledgers);
            return new TradeSettlementOutcome(
                    TradeSettlementStatus.COMMITTED_WITH_AUDIT_FAILURE, failure,
                    positionReceipts);
        }
        return TradeSettlementOutcome.success(positionReceipts);
    }

    private static void rethrowSettlementFailure(Throwable failure) {
        if (failure instanceof RuntimeException runtimeFailure) throw runtimeFailure;
        if (failure instanceof Error errorFailure) throw errorFailure;
        throw new IllegalStateException("account settlement failed", failure);
    }

    private static final class SettlementProgress {
        private boolean accountWritesStarted;
    }

    private record SettlementMutation(
            AccountLedger ledger,
            AccountOperation operation,
            AccountSnapshot before,
            AccountSnapshot after,
            long transactionJournalSequence,
            CareerTradeSide side) { }

    private static void simulateTrade(TradeRequest request, Map<AccountLedger, LedgerState> states) {
        requirePositiveQuantity(request.quantity());
        long executed = toPositiveCents(request.executionAmount(), "executionAmount");
        long reserved = request.buyerUsesReservation()
                ? toPositiveCents(request.buyerReservedAmount(), "buyerReservedAmount") : 0;
        LedgerState buyer = states.get(request.buyer());
        LedgerState seller = states.get(request.seller());
        if (request.buyerUsesReservation() && executed > reserved) {
            throw new IllegalStateException("execution amount exceeds reservation");
        }
        if (request.buyerUsesReservation() && buyer.frozenCashCents < reserved) {
            throw new IllegalStateException("insufficient buyer frozen funds");
        }
        if (!request.buyerUsesReservation() && buyer.availableCashCents < executed) {
            throw new IllegalStateException("insufficient buyer available funds");
        }
        if (request.sellerUsesReservation() && seller.frozenStocks < request.quantity()) {
            throw new IllegalStateException("insufficient seller frozen stocks");
        }
        if (!request.sellerUsesReservation() && seller.availableStocks < request.quantity()) {
            throw new IllegalStateException("insufficient seller available stocks");
        }

        if (buyer == seller) {
            long buyerCashDelta = request.buyerUsesReservation() ? reserved - executed : -executed;
            long availableCashAfter = Math.addExact(buyer.availableCashCents,
                    Math.addExact(buyerCashDelta, executed));
            long frozenCashAfter = request.buyerUsesReservation()
                    ? buyer.frozenCashCents - reserved : buyer.frozenCashCents;
            int availableStocksAfter = request.sellerUsesReservation()
                    ? Math.addExact(buyer.availableStocks, request.quantity()) : buyer.availableStocks;
            int frozenStocksAfter = request.sellerUsesReservation()
                    ? buyer.frozenStocks - request.quantity() : buyer.frozenStocks;
            buyer.set(availableCashAfter, frozenCashAfter, availableStocksAfter, frozenStocksAfter);
            return;
        }

        long buyerCashAfter = request.buyerUsesReservation()
                ? Math.addExact(buyer.availableCashCents, reserved - executed)
                : buyer.availableCashCents - executed;
        int buyerStocksAfter = Math.addExact(buyer.availableStocks, request.quantity());
        long sellerCashAfter = Math.addExact(seller.availableCashCents, executed);
        int sellerAvailableStocksAfter = request.sellerUsesReservation()
                ? seller.availableStocks : seller.availableStocks - request.quantity();
        long buyerFrozenAfter = request.buyerUsesReservation()
                ? buyer.frozenCashCents - reserved : buyer.frozenCashCents;
        int sellerFrozenAfter = request.sellerUsesReservation()
                ? seller.frozenStocks - request.quantity() : seller.frozenStocks;
        buyer.set(buyerCashAfter, buyerFrozenAfter, buyerStocksAfter, buyer.frozenStocks);
        seller.set(sellerCashAfter, seller.frozenCashCents,
                sellerAvailableStocksAfter, sellerFrozenAfter);
    }

    public record TradeRequest(AccountLedger buyer, AccountLedger seller,
            double buyerReservedAmount, double executionAmount, int quantity,
            boolean buyerUsesReservation, boolean sellerUsesReservation,
            long transactionJournalSequence) {
        public TradeRequest(AccountLedger buyer, AccountLedger seller,
                double buyerReservedAmount, double executionAmount, int quantity,
                boolean buyerUsesReservation, boolean sellerUsesReservation) {
            this(buyer, seller, buyerReservedAmount, executionAmount, quantity,
                    buyerUsesReservation, sellerUsesReservation, 0L);
        }

        public TradeRequest {
            Objects.requireNonNull(buyer, "buyer");
            Objects.requireNonNull(seller, "seller");
            if (transactionJournalSequence < 0) {
                throw new IllegalArgumentException("transaction journal sequence must not be negative");
            }
        }
    }

    private static final class LedgerState {
        private long availableCashCents;
        private long frozenCashCents;
        private int availableStocks;
        private int frozenStocks;

        private LedgerState(AccountSnapshot snapshot) {
            set(snapshot.availableCashCents(), snapshot.frozenCashCents(),
                    snapshot.availableStocks(), snapshot.frozenStocks());
        }

        private void set(long availableCashCents, long frozenCashCents,
                int availableStocks, int frozenStocks) {
            this.availableCashCents = availableCashCents;
            this.frozenCashCents = frozenCashCents;
            this.availableStocks = availableStocks;
            this.frozenStocks = frozenStocks;
        }

        private AccountSnapshot snapshot() {
            return new AccountSnapshot(availableCashCents, frozenCashCents,
                    availableStocks, frozenStocks);
        }
    }

    public synchronized boolean consumeFrozenFunds(double amount) {
        long cents = toPositiveCents(amount, "amount");
        prepareCareerAuditRecords(1);
        AccountSnapshot before = snapshot();
        if (frozenCashCents < cents) {
            record(AccountOperation.CONSUME_FROZEN_FUNDS, false, "insufficient frozen funds", before);
            return false;
        }
        frozenCashCents -= cents;
        record(AccountOperation.CONSUME_FROZEN_FUNDS, true, null, before);
        return true;
    }

    public synchronized void consumeFrozenStocks(int quantity) {
        requirePositiveQuantity(quantity);
        prepareCareerAuditRecords(1);
        AccountSnapshot before = snapshot();
        if (frozenStocks < quantity) {
            AccountMutationResult result = record(AccountOperation.CONSUME_FROZEN_STOCKS,
                    false, "insufficient frozen stocks", before);
            requireSuccess(result);
        }
        frozenStocks -= quantity;
        record(AccountOperation.CONSUME_FROZEN_STOCKS, true, null, before);
    }

    public synchronized void addFunds(double amount) {
        prepareCareerAuditRecords(1);
        AccountSnapshot before = snapshot();
        availableCashCents = Math.addExact(availableCashCents, toPositiveCents(amount, "amount"));
        record(AccountOperation.ADD_FUNDS, true, null, before);
    }

    public synchronized void subtractFunds(double amount) {
        long cents = toPositiveCents(amount, "amount");
        prepareCareerAuditRecords(1);
        AccountSnapshot before = snapshot();
        if (availableCashCents < cents) {
            requireSuccess(record(AccountOperation.SUBTRACT_FUNDS, false,
                    "insufficient available funds", before));
        }
        availableCashCents -= cents;
        record(AccountOperation.SUBTRACT_FUNDS, true, null, before);
    }

    public synchronized void addStocks(int quantity) {
        requirePositiveQuantity(quantity);
        prepareCareerAuditRecords(1);
        AccountSnapshot before = snapshot();
        availableStocks = Math.addExact(availableStocks, quantity);
        record(AccountOperation.ADD_STOCKS, true, null, before);
    }

    public synchronized void subtractStocks(int quantity) {
        requirePositiveQuantity(quantity);
        prepareCareerAuditRecords(1);
        AccountSnapshot before = snapshot();
        if (availableStocks < quantity) {
            requireSuccess(record(AccountOperation.SUBTRACT_STOCKS, false,
                    "insufficient available stocks", before));
        }
        availableStocks -= quantity;
        record(AccountOperation.SUBTRACT_STOCKS, true, null, before);
    }

    public synchronized AccountSnapshot snapshot() {
        return new AccountSnapshot(availableCashCents, frozenCashCents, availableStocks, frozenStocks);
    }

    public synchronized List<AccountMutationResult> auditTrail() {
        return List.copyOf(new ArrayList<>(auditTrail));
    }

    /** Detached bounded owner data; the high-water is the ledger's actual private sequence. */
    public record CareerOwnerState(AccountSnapshot accountState, long auditSequenceHighWater,
            List<AccountMutationResult> archivedAuditEntries,
            List<AccountMutationResult> auditEntries,
            List<CareerTradeAuditLink> careerTradeAuditLinks) {
        public CareerOwnerState(AccountSnapshot accountState, long auditSequenceHighWater,
                List<AccountMutationResult> archivedAuditEntries,
                List<AccountMutationResult> auditEntries) {
            this(accountState, auditSequenceHighWater, archivedAuditEntries, auditEntries, List.of());
        }

        public CareerOwnerState {
            Objects.requireNonNull(accountState, "accountState");
            archivedAuditEntries = List.copyOf(Objects.requireNonNull(
                    archivedAuditEntries, "archivedAuditEntries"));
            auditEntries = List.copyOf(Objects.requireNonNull(auditEntries, "auditEntries"));
            careerTradeAuditLinks = List.copyOf(Objects.requireNonNull(
                    careerTradeAuditLinks, "careerTradeAuditLinks"));
        }
    }

    /**
     * Account-facade-only continuation copy. State, high-water and tail are read
     * under this single ledger monitor; the key cannot be obtained from the ledger.
     */
    public synchronized CareerOwnerState captureCareerOwnerState(Object captureKey) {
        if (captureKey == null || captureKey != careerOwnerCaptureKey
                || !careerAuditArchiveEnabled) {
            throw new IllegalStateException("Career ledger owner capture is not authorized");
        }
        if (!careerAuditArchiveEnabled || !careerAuditArchiveComplete) {
            throw new IllegalStateException("Career account audit archive is incomplete");
        }
        AccountSnapshot state = new AccountSnapshot(
                availableCashCents, frozenCashCents, availableStocks, frozenStocks);
        validateState(state);
        List<AccountMutationResult> entries = List.copyOf(auditTrail);
        List<AccountMutationResult> archived = List.copyOf(archivedAuditTrail);
        List<CareerTradeAuditLink> tradeLinks = List.copyOf(careerTradeAuditLinks);
        if (auditSequence < 0 || entries.size() > MAX_AUDIT_ENTRIES
                || (entries.isEmpty() != (auditSequence == 0))) {
            throw new IllegalStateException("Career ledger audit high-water is inconsistent");
        }
        long previousSequence = 0;
        AccountSnapshot previousAfter = null;
        for (AccountMutationResult entry : archived) {
            if (entry.operation() == null || entry.before() == null || entry.after() == null
                    || entry.sequence() != Math.incrementExact(previousSequence)
                    || (previousAfter != null && !previousAfter.equals(entry.before()))) {
                throw new IllegalStateException("Career ledger archived audit chain is inconsistent");
            }
            validateState(entry.before());
            validateState(entry.after());
            previousSequence = entry.sequence();
            previousAfter = entry.after();
        }
        for (AccountMutationResult entry : entries) {
            if (entry.operation() == null || entry.before() == null || entry.after() == null
                    || entry.sequence() != Math.incrementExact(previousSequence)
                    || (previousAfter != null && !previousAfter.equals(entry.before()))) {
                throw new IllegalStateException("Career ledger audit chain is inconsistent");
            }
            validateState(entry.before());
            validateState(entry.after());
            previousSequence = entry.sequence();
            previousAfter = entry.after();
        }
        if (!entries.isEmpty()
                && (previousSequence != auditSequence || !state.equals(previousAfter))) {
            throw new IllegalStateException("Career ledger state differs from its audit tail");
        }
        validateCareerTradeAuditLinks(auditSequence, archived, entries, tradeLinks);
        return new CareerOwnerState(state, auditSequence, archived, entries, tradeLinks);
    }

    /**
     * Restore-only account seam.  It replaces the existing ledger state
     * directly and deliberately does not record a synthetic mutation.
     */
    public synchronized void restoreState(
            AccountSnapshot state, long restoredAuditSequence,
            List<AccountMutationResult> restoredAuditTrail) {
        restoreState(state, restoredAuditSequence, List.of(), restoredAuditTrail);
    }

    /** Restore-only Career path preserving the evicted audit prefix separately. */
    public synchronized void restoreState(AccountSnapshot state, long restoredAuditSequence,
            List<AccountMutationResult> restoredArchivedAuditTrail,
            List<AccountMutationResult> restoredAuditTrail) {
        restoreState(state, restoredAuditSequence, restoredArchivedAuditTrail,
                restoredAuditTrail, List.of());
    }

    /** Restore-only Career path preserving audit rows and exact settlement links. */
    public synchronized void restoreState(AccountSnapshot state, long restoredAuditSequence,
            List<AccountMutationResult> restoredArchivedAuditTrail,
            List<AccountMutationResult> restoredAuditTrail,
            List<CareerTradeAuditLink> restoredCareerTradeAuditLinks) {
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(restoredArchivedAuditTrail, "restoredArchivedAuditTrail");
        Objects.requireNonNull(restoredAuditTrail, "restoredAuditTrail");
        Objects.requireNonNull(restoredCareerTradeAuditLinks, "restoredCareerTradeAuditLinks");
        validateState(state);
        if (restoredAuditSequence < 0) {
            throw new IllegalArgumentException("audit sequence must not be negative");
        }
        List<AccountMutationResult> archived = List.copyOf(restoredArchivedAuditTrail);
        List<AccountMutationResult> audit = List.copyOf(restoredAuditTrail);
        List<CareerTradeAuditLink> tradeLinks = List.copyOf(restoredCareerTradeAuditLinks);
        if (!careerAuditArchiveEnabled && !archived.isEmpty()) {
            throw new IllegalArgumentException("Career audit archive requires a Career ledger");
        }
        if (!careerAuditArchiveEnabled && !tradeLinks.isEmpty()) {
            throw new IllegalArgumentException("Career trade links require a Career ledger");
        }
        long previousSequence = 0L;
        AccountSnapshot previousAfter = null;
        for (AccountMutationResult result : archived) {
            if (result == null || result.operation() == null || result.before() == null
                    || result.after() == null
                    || result.sequence() != Math.incrementExact(previousSequence)) {
                throw new IllegalArgumentException("invalid restored archived account audit prefix");
            }
            validateState(result.before());
            validateState(result.after());
            if (careerAuditArchiveEnabled && previousAfter != null
                    && !previousAfter.equals(result.before())) {
                throw new IllegalArgumentException("restored archived account audit is discontinuous");
            }
            previousSequence = result.sequence();
            previousAfter = result.after();
        }
        for (AccountMutationResult result : audit) {
            if (result == null || result.operation() == null || result.before() == null
                    || result.after() == null
                    || result.sequence() <= previousSequence
                    || (careerAuditArchiveEnabled
                            && result.sequence() != Math.incrementExact(previousSequence))
                    || result.sequence() > restoredAuditSequence) {
                throw new IllegalArgumentException("invalid restored account audit trail");
            }
            validateState(result.before());
            validateState(result.after());
            if (careerAuditArchiveEnabled && previousAfter != null
                    && !previousAfter.equals(result.before())) {
                throw new IllegalArgumentException("restored account audit chain is discontinuous");
            }
            previousSequence = result.sequence();
            previousAfter = result.after();
        }
        if (audit.isEmpty() && restoredAuditSequence != 0L) {
            throw new IllegalArgumentException("audit high-water mark has no retained trail");
        }
        if (careerAuditArchiveEnabled
                && (audit.isEmpty() != (archived.isEmpty() && restoredAuditSequence == 0L)
                || (!audit.isEmpty() && audit.size() > MAX_AUDIT_ENTRIES)
                || previousSequence != restoredAuditSequence)) {
            throw new IllegalArgumentException("Career account archive and tail are incomplete");
        }
        if (!audit.isEmpty() && !state.equals(audit.get(audit.size() - 1).after())) {
            throw new IllegalArgumentException("account state differs from audit tail");
        }
        if (careerAuditArchiveEnabled) {
            validateCareerTradeAuditLinks(restoredAuditSequence, archived, audit, tradeLinks);
        }
        availableCashCents = state.availableCashCents();
        frozenCashCents = state.frozenCashCents();
        availableStocks = state.availableStocks();
        frozenStocks = state.frozenStocks();
        auditSequence = restoredAuditSequence;
        archivedAuditTrail.clear();
        archivedAuditTrail.addAll(archived);
        auditTrail.clear();
        auditTrail.addAll(audit);
        careerTradeAuditLinks.clear();
        careerTradeAuditLinks.addAll(tradeLinks);
        careerAuditArchiveComplete = true;
    }

    /** Convenience overload for callers whose audit high-water is the tail. */
    public synchronized void restoreState(
            AccountSnapshot state, List<AccountMutationResult> restoredAuditTrail) {
        long highWater = restoredAuditTrail == null || restoredAuditTrail.isEmpty()
                ? 0L : restoredAuditTrail.get(restoredAuditTrail.size() - 1).sequence();
        restoreState(state, highWater, restoredAuditTrail);
    }

    public synchronized double getAvailableFunds() { return fromCents(availableCashCents); }
    public synchronized double getFrozenFunds() { return fromCents(frozenCashCents); }
    public synchronized int getAvailableStocks() { return availableStocks; }
    public synchronized int getFrozenStocks() { return frozenStocks; }

    private AccountMutationResult record(AccountOperation operation, boolean success,
            String failureReason, AccountSnapshot before) {
        try {
            return record(operation, success, failureReason, before, snapshot());
        } catch (RuntimeException | Error failure) {
            markCareerAuditArchiveIncomplete();
            throw failure;
        }
    }

    private AccountMutationResult record(AccountOperation operation, boolean success,
            String failureReason, AccountSnapshot before, AccountSnapshot after) {
        try {
            long nextSequence = !careerAuditArchiveEnabled
                    ? auditSequence + 1L : Math.incrementExact(auditSequence);
            AccountMutationResult result = new AccountMutationResult(nextSequence, operation,
                    success, failureReason, before, after);
            if (auditTrail.size() == MAX_AUDIT_ENTRIES) {
                if (careerAuditArchiveEnabled) {
                    archivedAuditTrail.add(Objects.requireNonNull(auditTrail.peekFirst(),
                            "evicted Career audit row"));
                }
                auditTrail.removeFirst();
            }
            auditTrail.addLast(result);
            auditSequence = nextSequence;
            return result;
        } catch (RuntimeException | Error failure) {
            if (careerAuditArchiveEnabled) careerAuditArchiveComplete = false;
            throw failure;
        }
    }

    /** Reserves Career archive storage before the associated account write begins. */
    private void prepareCareerAuditRecords(int count) {
        prepareCareerAuditRecords(count, 0);
    }

    private void prepareCareerAuditRecords(int count, int tradeLinkCount) {
        if (count <= 0 || !careerAuditArchiveEnabled) return;
        if (tradeLinkCount < 0 || tradeLinkCount > count) {
            throw new IllegalArgumentException("Career trade link reservation count is invalid");
        }
        if (!careerAuditArchiveComplete) {
            throw new IllegalStateException("Career account audit archive is incomplete");
        }
        Math.addExact(auditSequence, count);
        int rowsToArchive = Math.max(0, auditTrail.size() + count - MAX_AUDIT_ENTRIES);
        if (rowsToArchive > 0) {
            long required = (long) archivedAuditTrail.size() + rowsToArchive;
            if (required > Integer.MAX_VALUE - 8L) {
                throw new IllegalStateException("Career account audit archive is too large");
            }
            archivedAuditTrail.ensureCapacity((int) required);
        }
        long requiredLinks = (long) careerTradeAuditLinks.size() + tradeLinkCount;
        if (requiredLinks > Integer.MAX_VALUE - 8L) {
            throw new IllegalStateException("Career account trade link archive is too large");
        }
        careerTradeAuditLinks.ensureCapacity((int) requiredLinks);
    }

    private void recordCareerTradeAuditLink(long rowSequence, long journalSequence,
            CareerTradeSide side) {
        try {
            if (!careerAuditArchiveEnabled || rowSequence <= 0 || journalSequence <= 0
                    || side == null || rowSequence != auditSequence
                    || (!careerTradeAuditLinks.isEmpty()
                            && rowSequence <= careerTradeAuditLinks.get(
                                    careerTradeAuditLinks.size() - 1).auditSequence())) {
                throw new IllegalStateException("Career settlement audit link is invalid");
            }
            careerTradeAuditLinks.add(new CareerTradeAuditLink(
                    rowSequence, journalSequence, side));
        } catch (RuntimeException | Error failure) {
            markCareerAuditArchiveIncomplete();
            throw failure;
        }
    }

    /** Validates that every retained trade audit row has one exact, correctly sided link. */
    public static void validateCareerTradeAuditLinks(long auditSequenceHighWater,
            List<AccountMutationResult> archivedAuditEntries,
            List<AccountMutationResult> auditEntries,
            List<CareerTradeAuditLink> links) {
        Objects.requireNonNull(archivedAuditEntries, "archivedAuditEntries");
        Objects.requireNonNull(auditEntries, "auditEntries");
        Objects.requireNonNull(links, "links");
        long previousLinkedAuditSequence = 0L;
        long previousJournalSequence = 0L;
        CareerTradeAuditLink previousLink = null;
        AccountMutationResult previousLinkedEntry = null;
        for (CareerTradeAuditLink link : links) {
            if (link == null || link.auditSequence() <= previousLinkedAuditSequence
                    || link.auditSequence() > auditSequenceHighWater) {
                throw new IllegalArgumentException("Career settlement audit links are unordered");
            }
            previousLinkedAuditSequence = link.auditSequence();
        }
        int linkIndex = 0;
        for (List<AccountMutationResult> rows : List.of(archivedAuditEntries, auditEntries)) {
            for (AccountMutationResult entry : rows) {
                if (entry == null) {
                    throw new IllegalArgumentException("Career account audit row is missing");
                }
                CareerTradeSide expectedSide = careerTradeSide(entry.operation());
                CareerTradeAuditLink link = linkIndex < links.size() ? links.get(linkIndex) : null;
                if (expectedSide == null) {
                    if (link != null && link.auditSequence() <= entry.sequence()) {
                        throw new IllegalArgumentException(
                                "Career non-trade audit row has a settlement link");
                    }
                    continue;
                }
                if (link == null || link.auditSequence() != entry.sequence()
                        || link.side() != expectedSide
                        || link.transactionJournalSequence() <= 0) {
                    throw new IllegalArgumentException(
                            "Career trade audit row is missing or mismatched with its journal link");
                }
                if (!entry.success() || entry.failureReason() != null) {
                    throw new IllegalArgumentException(
                            "Career settlement audit row cannot describe a failed fill");
                }
                long journalSequence = link.transactionJournalSequence();
                if (journalSequence < previousJournalSequence) {
                    throw new IllegalArgumentException(
                            "Career trade audit journal links are unordered");
                }
                boolean selfTradePair = previousLink != null
                        && previousLink.side() == CareerTradeSide.BUY
                        && link.side() == CareerTradeSide.SELL
                        && isValidCareerSelfTradePair(previousLinkedEntry, entry);
                if (selfTradePair && journalSequence != previousJournalSequence) {
                    throw new IllegalArgumentException(
                            "Career self-trade sides must share one journal sequence");
                }
                if (journalSequence == previousJournalSequence && !selfTradePair) {
                    throw new IllegalArgumentException(
                            "Repeated Career journal sequence is not a valid self-trade pair");
                }
                previousJournalSequence = journalSequence;
                previousLink = link;
                previousLinkedEntry = entry;
                linkIndex++;
            }
        }
        if (linkIndex != links.size()) {
            throw new IllegalArgumentException("Career settlement link has no audit row");
        }
    }

    private static boolean isValidCareerSelfTradePair(
            AccountMutationResult buyer, AccountMutationResult seller) {
        if (buyer == null || seller == null || !buyer.success() || !seller.success()
                || buyer.failureReason() != null || seller.failureReason() != null
                || buyer.sequence() == Long.MAX_VALUE
                || seller.sequence() != buyer.sequence() + 1L
                || buyer.after() == null || !buyer.after().equals(seller.before())
                || !seller.before().equals(seller.after())) {
            return false;
        }
        AccountSnapshot before = buyer.before();
        AccountSnapshot after = seller.after();
        boolean validBuy = switch (buyer.operation()) {
            case SETTLE_LIMIT_BUY -> before.frozenCashCents() > after.frozenCashCents()
                    && after.availableCashCents() > before.availableCashCents()
                    && after.availableCashCents() - before.availableCashCents()
                            == before.frozenCashCents() - after.frozenCashCents();
            case SETTLE_MARKET_BUY -> before.availableCashCents() == after.availableCashCents()
                    && before.frozenCashCents() == after.frozenCashCents();
            default -> false;
        };
        boolean validSell = switch (seller.operation()) {
            case SETTLE_LIMIT_SELL -> after.availableStocks() > before.availableStocks()
                    && before.frozenStocks() > after.frozenStocks()
                    && after.availableStocks() - before.availableStocks()
                            == before.frozenStocks() - after.frozenStocks();
            case SETTLE_MARKET_SELL -> before.availableStocks() == after.availableStocks()
                    && before.frozenStocks() == after.frozenStocks();
            default -> false;
        };
        boolean cashConserved = before.availableCashCents() - after.availableCashCents()
                == after.frozenCashCents() - before.frozenCashCents();
        boolean stocksConserved = (long) before.availableStocks() - after.availableStocks()
                == (long) after.frozenStocks() - before.frozenStocks();
        return validBuy && validSell && cashConserved && stocksConserved;
    }

    private static CareerTradeSide careerTradeSide(AccountOperation operation) {
        if (operation == null) return null;
        return switch (operation) {
            case SETTLE_LIMIT_BUY, SETTLE_MARKET_BUY -> CareerTradeSide.BUY;
            case SETTLE_LIMIT_SELL, SETTLE_MARKET_SELL -> CareerTradeSide.SELL;
            default -> null;
        };
    }

    private void markCareerAuditArchiveIncomplete() {
        if (careerAuditArchiveEnabled) careerAuditArchiveComplete = false;
    }

    private static void markCareerAuditArchivesIncomplete(List<AccountLedger> ledgers) {
        for (AccountLedger ledger : ledgers) ledger.markCareerAuditArchiveIncomplete();
    }

    private static void requireSuccess(AccountMutationResult result) {
        if (!result.success()) throw new IllegalStateException(result.failureReason());
    }

    private static long toPositiveCents(double amount, String name) {
        long cents = toCentsAllowZero(amount, name);
        if (cents <= 0) throw new IllegalArgumentException(name + " must be positive");
        return cents;
    }

    private static long toCentsAllowZero(double amount, String name) {
        if (!Double.isFinite(amount) || amount < 0) {
            throw new IllegalArgumentException(name + " must be finite and non-negative");
        }
        return BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP)
                .movePointRight(2).longValueExact();
    }

    private static double fromCents(long cents) { return BigDecimal.valueOf(cents, 2).doubleValue(); }

    private static void requirePositiveQuantity(int quantity) {
        if (quantity <= 0) throw new IllegalArgumentException("quantity must be positive");
    }

    private static void validateState(AccountSnapshot state) {
        if (state.availableCashCents() < 0 || state.frozenCashCents() < 0
                || state.availableStocks() < 0 || state.frozenStocks() < 0) {
            throw new IllegalArgumentException("account state must not be negative");
        }
    }
}
