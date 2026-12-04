package StockMainAction.model;

import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Detached revisioned copy of the bounded Career transaction and attribution owners. */
public final class CareerTransactionHistoryOwnerSnapshot {
    public static final int REVISION = 3;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";

    public enum OwnerKind { CAREER_TRANSACTION_HISTORY }
    public enum Capability { PRESENT }
    public enum ProductionContinuity { UNKNOWN_UNPROVEN }
    public enum HistoryCoverage { COMPLETE }
    public enum Origin { TRUSTED_FACTORY }

    public record CaptureIdentity(CareerId careerId, long generation, Origin origin,
            int day, CareerTradingPhase phase, int tradingTicksCompleted, long phaseEpoch,
            int simulationTick, String symbol) {
        public CaptureIdentity {
            Objects.requireNonNull(careerId, "careerId");
            Objects.requireNonNull(origin, "origin");
            Objects.requireNonNull(phase, "phase");
            symbol = Objects.requireNonNull(symbol, "symbol");
            if (generation <= 0 || day <= 0 || tradingTicksCompleted < 0
                    || tradingTicksCompleted > 1_200 || phaseEpoch < 0 || simulationTick < 0
                    || symbol.isBlank()) {
                throw new IllegalArgumentException("Career transaction history stamp is invalid");
            }
            validatePhaseTick(phase, tradingTicksCompleted);
        }
    }

    /** Stable E3B.4 roster slot, never a live Trader or UserAccount reference. */
    public record ParticipantReference(
            String participantInstanceId,
            CareerParticipantAccountOwnerSnapshot.ParticipantRole role,
            int ordinal,
            String accountInstanceId) {
        public ParticipantReference {
            Objects.requireNonNull(participantInstanceId, "participantInstanceId");
            Objects.requireNonNull(role, "role");
            Objects.requireNonNull(accountInstanceId, "accountInstanceId");
            if (!participantInstanceId.equals(role.participantId(ordinal))
                    || !accountInstanceId.equals("ACCOUNT:" + participantInstanceId)) {
                throw new IllegalArgumentException("Career transaction participant slot is invalid");
            }
        }
    }

    /** Scalar copy of the Order object embedded in a committed transaction. */
    public record OrderValue(
            String orderId,
            OrderSide side,
            OrderType orderType,
            double price,
            int originalVolume,
            int remainingVolume,
            long timestamp,
            long sequence,
            long logicalPlacementTick,
            boolean simulation,
            OrderStatus status,
            String traderType,
            String traderDisplayName,
            ParticipantReference participant) {
        public OrderValue {
            orderId = requireNonBlank(orderId, "orderId");
            Objects.requireNonNull(side, "side");
            Objects.requireNonNull(orderType, "orderType");
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(traderType, "traderType");
            Objects.requireNonNull(traderDisplayName, "traderDisplayName");
            Objects.requireNonNull(participant, "participant");
        }
    }

    public record FillValue(double price, int volume, String counterpartyType,
            long timestamp, int orderBookDepth) { }

    /** Full scalar Transaction value plus detached order and fill values. */
    public record TransactionValue(
            String transactionId,
            String buyerName,
            String sellerName,
            String restoredBuyerId,
            String restoredSellerId,
            String restoredBuyerAccountId,
            String restoredSellerAccountId,
            double price,
            int volume,
            long timestamp,
            String matchingMode,
            boolean buyerInitiated,
            Transaction.TransactionType transactionType,
            boolean marketOrder,
            String initiatingTraderType,
            String orderType,
            double estimatedPrice,
            double averagePrice,
            double slippage,
            double slippagePercentage,
            int requestedVolume,
            int actualVolume,
            boolean fullyFilled,
            String failureReason,
            long executionStartTime,
            long executionEndTime,
            double preTradePrice,
            double postTradePrice,
            int availableDepth,
            long simulationTick,
            OrderValue buyOrder,
            OrderValue sellOrder,
            List<FillValue> fills) {
        public TransactionValue {
            transactionId = requireNonBlank(transactionId, "transactionId");
            Objects.requireNonNull(transactionType, "transactionType");
            Objects.requireNonNull(buyOrder, "buyOrder");
            Objects.requireNonNull(sellOrder, "sellOrder");
            fills = List.copyOf(Objects.requireNonNull(fills, "fills"));
        }
    }

    public record AttributionValue(String transactionId,
            Optional<String> buyerAgentId, Optional<String> sellerAgentId) {
        public AttributionValue {
            Objects.requireNonNull(transactionId, "transactionId");
            buyerAgentId = Objects.requireNonNull(buyerAgentId, "buyerAgentId");
            sellerAgentId = Objects.requireNonNull(sellerAgentId, "sellerAgentId");
        }
    }

    /** One immutable transaction value at its shared journal producer sequence. */
    public record TransactionHistoryEntry(long producerSequence, TransactionValue value) {
        public TransactionHistoryEntry {
            Objects.requireNonNull(value, "value");
            if (producerSequence <= 0) {
                throw new IllegalArgumentException("transaction history sequence is invalid");
            }
        }
    }

    /** Current mutable Transaction value for one retained journal identity. */
    public record RuntimeTransactionEntry(long producerSequence, TransactionValue value) {
        public RuntimeTransactionEntry {
            Objects.requireNonNull(value, "value");
            if (producerSequence <= 0) {
                throw new IllegalArgumentException("runtime transaction sequence is invalid");
            }
        }
    }

    /** One attribution value at the same producer sequence as its transaction. */
    public record AttributionHistoryEntry(long producerSequence, AttributionValue value) {
        public AttributionHistoryEntry {
            Objects.requireNonNull(value, "value");
            if (producerSequence <= 0) {
                throw new IllegalArgumentException("attribution history sequence is invalid");
            }
        }
    }

    private final CaptureIdentity captureIdentity;
    private final OwnerKind ownerKind = OwnerKind.CAREER_TRANSACTION_HISTORY;
    private final String stableInstanceId = STABLE_INSTANCE_ID;
    private final int revision = REVISION;
    private final Capability capability = Capability.PRESENT;
    private final ProductionContinuity productionContinuity =
            ProductionContinuity.UNKNOWN_UNPROVEN;
    private final HistoryCoverage historyCoverage = HistoryCoverage.COMPLETE;
    private final int transactionJournalCapacity;
    private final long transactionHighWater;
    private final List<TransactionHistoryEntry> archivedTransactions;
    private final List<TransactionHistoryEntry> transactions;
    private final List<RuntimeTransactionEntry> runtimeTransactions;
    private final int attributionCapacity;
    private final long attributionHighWater;
    private final List<AttributionHistoryEntry> archivedAttributions;
    private final List<AttributionHistoryEntry> attributions;

    CareerTransactionHistoryOwnerSnapshot(CaptureIdentity captureIdentity,
            int transactionJournalCapacity, long transactionHighWater,
            List<TransactionHistoryEntry> archivedTransactions,
            List<TransactionHistoryEntry> transactions,
            List<RuntimeTransactionEntry> runtimeTransactions,
            int attributionCapacity, long attributionHighWater,
            List<AttributionHistoryEntry> archivedAttributions,
            List<AttributionHistoryEntry> attributions) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.archivedTransactions = List.copyOf(
                Objects.requireNonNull(archivedTransactions, "archivedTransactions"));
        this.transactions = List.copyOf(Objects.requireNonNull(transactions, "transactions"));
        this.runtimeTransactions = List.copyOf(Objects.requireNonNull(
                runtimeTransactions, "runtimeTransactions"));
        this.archivedAttributions = List.copyOf(
                Objects.requireNonNull(archivedAttributions, "archivedAttributions"));
        this.attributions = List.copyOf(Objects.requireNonNull(attributions, "attributions"));
        if (transactionJournalCapacity <= 0 || transactionJournalCapacity != 1_000
                || this.transactions.size() > transactionJournalCapacity
                || this.runtimeTransactions.size() != this.transactions.size()
                || attributionCapacity <= 0 || attributionCapacity != 1_000
                || this.attributions.size() > attributionCapacity
                || transactionHighWater != (long) this.archivedTransactions.size()
                        + this.transactions.size()
                || attributionHighWater != (long) this.archivedAttributions.size()
                        + this.attributions.size()
                || this.transactions.size() != Math.min(
                        transactionHighWater, transactionJournalCapacity)
                || this.attributions.size() != Math.min(attributionHighWater, attributionCapacity)) {
            throw new IllegalArgumentException("Career transaction history capacity is invalid");
        }
        this.transactionJournalCapacity = transactionJournalCapacity;
        this.transactionHighWater = transactionHighWater;
        this.attributionCapacity = attributionCapacity;
        this.attributionHighWater = attributionHighWater;
        validateHistoryEntries();
    }

    public CaptureIdentity captureIdentity() { return captureIdentity; }
    public OwnerKind ownerKind() { return ownerKind; }
    public String stableInstanceId() { return stableInstanceId; }
    public int revision() { return revision; }
    public Capability capability() { return capability; }
    public ProductionContinuity productionContinuity() { return productionContinuity; }
    public HistoryCoverage historyCoverage() { return historyCoverage; }
    public int transactionJournalCapacity() { return transactionJournalCapacity; }
    public long transactionHighWater() { return transactionHighWater; }
    public List<TransactionHistoryEntry> archivedTransactions() { return archivedTransactions; }
    public List<TransactionHistoryEntry> transactions() { return transactions; }
    public List<RuntimeTransactionEntry> runtimeTransactions() { return runtimeTransactions; }
    public int attributionCapacity() { return attributionCapacity; }
    public long attributionHighWater() { return attributionHighWater; }
    public List<AttributionHistoryEntry> archivedAttributions() { return archivedAttributions; }
    public List<AttributionHistoryEntry> attributions() { return attributions; }

    /** Exact encoded value comparison used to rebind detached identity proof. */
    public boolean hasSameEncodedValues(CareerTransactionHistoryOwnerSnapshot other) {
        return other != null && CareerTransactionHistoryOwnerBinaryCodec.hasSameEncoding(
                this, other);
    }

    private void validateHistoryEntries() {
        java.util.HashSet<String> transactionIds = new java.util.HashSet<>();
        long expectedSequence = 1L;
        for (TransactionHistoryEntry entry : archivedTransactions) {
            validateTransactionEntry(entry, expectedSequence++, transactionIds);
        }
        for (TransactionHistoryEntry entry : transactions) {
            validateTransactionEntry(entry, expectedSequence++, transactionIds);
        }
        if (expectedSequence - 1L != transactionHighWater) {
            throw new IllegalArgumentException("Career transaction history high-water differs");
        }
        for (int index = 0; index < runtimeTransactions.size(); index++) {
            RuntimeTransactionEntry runtime = runtimeTransactions.get(index);
            TransactionHistoryEntry fact = transactions.get(index);
            if (runtime == null || runtime.producerSequence() != fact.producerSequence()
                    || !sameTransactionFactsExceptOrderRuntimeState(
                            fact.value(), runtime.value())) {
                throw new IllegalArgumentException(
                        "Career runtime transaction tail differs from its immutable facts");
            }
        }

        java.util.HashSet<String> attributionIds = new java.util.HashSet<>();
        expectedSequence = 1L;
        for (AttributionHistoryEntry entry : archivedAttributions) {
            validateAttributionEntry(entry, expectedSequence++, attributionIds);
        }
        for (AttributionHistoryEntry entry : attributions) {
            validateAttributionEntry(entry, expectedSequence++, attributionIds);
        }
        if (expectedSequence - 1L != attributionHighWater
                || transactionHighWater != attributionHighWater
                || archivedTransactions.size() != archivedAttributions.size()
                || transactions.size() != attributions.size()) {
            throw new IllegalArgumentException("Career transaction/attribution coverage differs");
        }
        for (int index = 0; index < archivedTransactions.size(); index++) {
            requireMatchingAttribution(archivedTransactions.get(index),
                    archivedAttributions.get(index));
        }
        for (int index = 0; index < transactions.size(); index++) {
            requireMatchingAttribution(transactions.get(index), attributions.get(index));
        }
    }

    private static void validateTransactionEntry(TransactionHistoryEntry entry,
            long expectedSequence, java.util.Set<String> ids) {
        if (entry == null || entry.producerSequence() != expectedSequence
                || !ids.add(entry.value().transactionId())) {
            throw new IllegalArgumentException("Career transaction history prefix is invalid");
        }
    }

    private static void validateAttributionEntry(AttributionHistoryEntry entry,
            long expectedSequence, java.util.Set<String> ids) {
        if (entry == null || entry.producerSequence() != expectedSequence
                || entry.value().transactionId().isBlank()
                || !ids.add(entry.value().transactionId())) {
            throw new IllegalArgumentException("Career attribution history prefix is invalid");
        }
    }

    private static void requireMatchingAttribution(TransactionHistoryEntry transaction,
            AttributionHistoryEntry attribution) {
        if (transaction.producerSequence() != attribution.producerSequence()
                || !transaction.value().transactionId().equals(attribution.value().transactionId())) {
            throw new IllegalArgumentException("Career transaction attribution join differs");
        }
    }

    private static boolean sameTransactionFactsExceptOrderRuntimeState(
            TransactionValue facts, TransactionValue runtime) {
        return facts.transactionId().equals(runtime.transactionId())
                && Objects.equals(facts.buyerName(), runtime.buyerName())
                && Objects.equals(facts.sellerName(), runtime.sellerName())
                && Objects.equals(facts.restoredBuyerId(), runtime.restoredBuyerId())
                && Objects.equals(facts.restoredSellerId(), runtime.restoredSellerId())
                && Objects.equals(facts.restoredBuyerAccountId(), runtime.restoredBuyerAccountId())
                && Objects.equals(facts.restoredSellerAccountId(), runtime.restoredSellerAccountId())
                && Double.compare(facts.price(), runtime.price()) == 0
                && facts.volume() == runtime.volume()
                && facts.timestamp() == runtime.timestamp()
                && Objects.equals(facts.matchingMode(), runtime.matchingMode())
                && facts.buyerInitiated() == runtime.buyerInitiated()
                && facts.transactionType() == runtime.transactionType()
                && facts.marketOrder() == runtime.marketOrder()
                && Objects.equals(facts.initiatingTraderType(), runtime.initiatingTraderType())
                && Objects.equals(facts.orderType(), runtime.orderType())
                && Double.compare(facts.estimatedPrice(), runtime.estimatedPrice()) == 0
                && Double.compare(facts.averagePrice(), runtime.averagePrice()) == 0
                && Double.compare(facts.slippage(), runtime.slippage()) == 0
                && Double.compare(facts.slippagePercentage(), runtime.slippagePercentage()) == 0
                && facts.requestedVolume() == runtime.requestedVolume()
                && facts.actualVolume() == runtime.actualVolume()
                && facts.fullyFilled() == runtime.fullyFilled()
                && Objects.equals(facts.failureReason(), runtime.failureReason())
                && facts.executionStartTime() == runtime.executionStartTime()
                && facts.executionEndTime() == runtime.executionEndTime()
                && Double.compare(facts.preTradePrice(), runtime.preTradePrice()) == 0
                && Double.compare(facts.postTradePrice(), runtime.postTradePrice()) == 0
                && facts.availableDepth() == runtime.availableDepth()
                && facts.simulationTick() == runtime.simulationTick()
                && facts.fills().equals(runtime.fills())
                && sameOrderExceptRuntimeState(facts.buyOrder(), runtime.buyOrder())
                && sameOrderExceptRuntimeState(facts.sellOrder(), runtime.sellOrder());
    }

    private static boolean sameOrderExceptRuntimeState(OrderValue facts, OrderValue runtime) {
        return facts.orderId().equals(runtime.orderId())
                && facts.side() == runtime.side()
                && facts.orderType() == runtime.orderType()
                && Double.compare(facts.price(), runtime.price()) == 0
                && facts.originalVolume() == runtime.originalVolume()
                && facts.timestamp() == runtime.timestamp()
                && facts.sequence() == runtime.sequence()
                && facts.logicalPlacementTick() == runtime.logicalPlacementTick()
                && facts.simulation() == runtime.simulation()
                && facts.traderType().equals(runtime.traderType())
                && facts.traderDisplayName().equals(runtime.traderDisplayName())
                && facts.participant().equals(runtime.participant());
    }

    private static void validatePhaseTick(CareerTradingPhase phase, int ticks) {
        boolean valid = switch (phase) {
            case PRE_MARKET -> ticks == 0;
            case OPEN -> ticks <= 179;
            case INTRADAY -> ticks >= 180 && ticks <= 959;
            case LATE -> ticks >= 960 && ticks <= 1_199;
            case CLOSE_PENDING, AFTER_MARKET -> ticks == 1_200;
        };
        if (!valid || phase == CareerTradingPhase.CLOSE_PENDING) {
            throw new IllegalArgumentException("Career phase/tick state is not capturable");
        }
    }

    private static String requireNonBlank(String value, String field) {
        String raw = Objects.requireNonNull(value, field);
        if (raw.isBlank()) throw new IllegalArgumentException(field + " is blank");
        return raw;
    }
}
