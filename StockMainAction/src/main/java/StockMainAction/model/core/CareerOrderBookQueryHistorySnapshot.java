package StockMainAction.model.core;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingDaySnapshot;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.RandomAccess;
import java.util.Set;
import java.util.function.LongPredicate;
import java.util.concurrent.atomic.AtomicReferenceArray;

/** Detached private record of Career consumers' exact OrderBook query results. */
public final class CareerOrderBookQueryHistorySnapshot implements AutoCloseable {
    public static final int REVISION = 7;

    public enum Coverage { POST_INSTALL_PREFIX }
    public enum FailureState { COMPLETE }
    public enum QueryKind {
        BUY_ORDERS, SELL_ORDERS, TOP_BUY_ORDERS, TOP_SELL_ORDERS,
        BUY_ORDERS_BY_TRADER_TYPE, SELL_ORDERS_BY_TRADER_TYPE,
        AVAILABLE_BUY_VOLUME, AVAILABLE_SELL_VOLUME,
        BUY_VOLUME_AT_PRICE, SELL_VOLUME_AT_PRICE
    }

    public record OrderInput(String id, long sequence, String traderType,
            String traderDisplayName, OrderSide side,
            OrderType orderType, OrderStatus status, double price, int originalVolume,
            int remainingVolume, long timestamp, long logicalPlacementTick,
            boolean simulation) {
        public OrderInput {
            id = Objects.requireNonNull(id, "id").strip();
            traderType = traderType == null ? "" : traderType;
            traderDisplayName = traderDisplayName == null ? "" : traderDisplayName.strip();
            Objects.requireNonNull(side, "side");
            Objects.requireNonNull(orderType, "orderType");
            Objects.requireNonNull(status, "status");
            if (id.isEmpty() || sequence <= 0 || !Double.isFinite(price) || price <= 0
                    || originalVolume <= 0 || remainingVolume <= 0
                    || remainingVolume > originalVolume || logicalPlacementTick < -1) {
                throw new IllegalArgumentException("Career OrderBook query order is invalid");
            }
        }
    }

    /** Trusted package-local list view used while an owner streams query results. */
    interface TrustedOrderList extends List<OrderInput> { }

    public record QueryRecord(long sequence, long consumerSequence, int ordinal,
            long quoteDepthSourceSequence, QueryKind kind, OrderSide side, int countLimit,
            double predicatePrice, double tolerance, String traderType, String callsite,
            List<OrderInput> returnedOrders, int intResult) {
        public QueryRecord {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(side, "side");
            traderType = traderType == null ? "" : traderType.strip();
            callsite = callsite == null ? "" : callsite.strip();
            Objects.requireNonNull(returnedOrders, "returnedOrders");
            if (!(returnedOrders instanceof TrustedOrderList)) {
                returnedOrders = List.copyOf(returnedOrders);
            }
            if (sequence < 0 || consumerSequence < 0 || ordinal < 0
                    || quoteDepthSourceSequence < 0 || countLimit < 0) {
                throw new IllegalArgumentException("Career OrderBook query record is invalid");
            }
        }
    }

    public record ConsumerRecord(long sequence, long passStamp, int ordinal,
            CareerPublicActivityLifecycleStamp lifecycleStamp, String consumerKind,
            String sourceProfile,
            int reservedQueryCapacity, long firstQuerySequence, long lastQuerySequence,
            int queryCount) {
        public ConsumerRecord {
            Objects.requireNonNull(lifecycleStamp, "lifecycleStamp");
            consumerKind = Objects.requireNonNull(consumerKind, "consumerKind").strip();
            sourceProfile = Objects.requireNonNull(sourceProfile, "sourceProfile").strip();
            if (sequence < 0 || passStamp <= 0 || ordinal < 0 || consumerKind.isEmpty()
                    || sourceProfile.isEmpty()
                    || reservedQueryCapacity < 0 || queryCount < 0
                    || queryCount > reservedQueryCapacity
                    || (queryCount == 0
                            ? firstQuerySequence != -1 || lastQuerySequence != -1
                            : firstQuerySequence < 0 || lastQuerySequence < firstQuerySequence
                                    || lastQuerySequence - firstQuerySequence + 1 != queryCount)) {
                throw new IllegalArgumentException("Career OrderBook consumer record is invalid");
            }
        }
    }

    public static final class PassRecord {
        private final long sequence;
        private final long passStamp;
        private final int firstConsumerSequence;
        private final int consumerCount;
        private final int manifestIndex;
        private final List<String> expectedConsumerKinds;

        public PassRecord(long sequence, long passStamp, int firstConsumerSequence,
                int consumerCount, List<String> expectedConsumerKinds) {
            this(sequence, passStamp, firstConsumerSequence, consumerCount, -1,
                    expectedConsumerKinds, false);
        }

        PassRecord(long sequence, long passStamp, int firstConsumerSequence,
                int consumerCount, int manifestIndex, List<String> expectedConsumerKinds,
                boolean sharedManifest) {
            this.sequence = sequence;
            this.passStamp = passStamp;
            this.firstConsumerSequence = firstConsumerSequence;
            this.consumerCount = consumerCount;
            this.manifestIndex = manifestIndex;
            List<String> kinds = Objects.requireNonNull(
                    expectedConsumerKinds, "expectedConsumerKinds");
            this.expectedConsumerKinds = sharedManifest ? kinds : List.copyOf(kinds);
            if (sequence < 0 || passStamp <= 0 || firstConsumerSequence < 0
                    || consumerCount <= 0 || this.expectedConsumerKinds.size() != consumerCount
                    || (manifestIndex < -1)
                    || this.expectedConsumerKinds.stream().anyMatch(
                            kind -> kind == null || kind.isBlank())) {
                throw new IllegalArgumentException("Career OrderBook query pass is invalid");
            }
        }

        private static PassRecord compact(PassOccurrence occurrence, PassManifest manifest) {
            return new PassRecord(occurrence.sequence(), occurrence.passStamp(),
                    occurrence.firstConsumerSequence(), occurrence.consumerCount(),
                    occurrence.manifestIndex(), manifest.expectedConsumerKinds(), true);
        }

        public long sequence() { return sequence; }
        public long passStamp() { return passStamp; }
        public int firstConsumerSequence() { return firstConsumerSequence; }
        public int consumerCount() { return consumerCount; }
        public int manifestIndex() { return manifestIndex; }
        public List<String> expectedConsumerKinds() { return expectedConsumerKinds; }

        @Override public boolean equals(Object value) {
            if (!(value instanceof PassRecord other)) return false;
            return sequence == other.sequence && passStamp == other.passStamp
                    && firstConsumerSequence == other.firstConsumerSequence
                    && consumerCount == other.consumerCount && manifestIndex == other.manifestIndex
                    && expectedConsumerKinds.equals(other.expectedConsumerKinds);
        }

        @Override public int hashCode() {
            return Objects.hash(sequence, passStamp, firstConsumerSequence, consumerCount,
                    manifestIndex, expectedConsumerKinds);
        }
    }

    record PassOccurrence(long sequence, long passStamp, int firstConsumerSequence,
            int consumerCount, int manifestIndex) {
        PassOccurrence {
            if (sequence < 0 || passStamp <= 0 || firstConsumerSequence < 0
                    || consumerCount <= 0 || manifestIndex < 0) {
                throw new IllegalArgumentException("Career OrderBook pass occurrence is invalid");
            }
        }
    }

    record PassManifest(List<String> expectedConsumerKinds) {
        PassManifest {
            expectedConsumerKinds = List.copyOf(Objects.requireNonNull(
                    expectedConsumerKinds, "expectedConsumerKinds"));
            if (expectedConsumerKinds.isEmpty() || expectedConsumerKinds.stream().anyMatch(
                    kind -> kind == null || kind.isBlank())) {
                throw new IllegalArgumentException("Career OrderBook pass manifest is invalid");
            }
        }
    }

    record ConsumerOccurrence(long sequence, long passStamp, int ordinal,
            long firstQuerySequence, long lastQuerySequence, int payloadIndex) {
        ConsumerOccurrence {
            if (sequence < 0 || passStamp <= 0 || ordinal < 0 || payloadIndex < 0) {
                throw new IllegalArgumentException(
                        "Career OrderBook consumer occurrence is invalid");
            }
        }
    }

    record ConsumerPayload(CareerPublicActivityLifecycleStamp lifecycleStamp,
            String consumerKind, String sourceProfile, int reservedQueryCapacity,
            int queryCount) {
        ConsumerPayload {
            Objects.requireNonNull(lifecycleStamp, "lifecycleStamp");
            consumerKind = Objects.requireNonNull(consumerKind, "consumerKind").strip();
            sourceProfile = Objects.requireNonNull(sourceProfile, "sourceProfile").strip();
            if (consumerKind.isEmpty() || sourceProfile.isEmpty()
                    || reservedQueryCapacity < 0 || queryCount < 0
                    || queryCount > reservedQueryCapacity) {
                throw new IllegalArgumentException(
                        "Career OrderBook consumer payload is invalid");
            }
        }
    }

    /** Per-occurrence identity remains separate from shared immutable query payloads. */
    record QueryOccurrence(long sequence, long consumerSequence, int ordinal,
            long quoteDepthSourceSequence, int payloadIndex) {
        QueryOccurrence {
            if (sequence < 0 || consumerSequence < 0 || ordinal < 0
                    || quoteDepthSourceSequence < 0 || payloadIndex < 0) {
                throw new IllegalArgumentException("Career OrderBook query occurrence is invalid");
            }
        }
    }

    /** Query fields and scalar result, excluding occurrence identity. */
    record QueryPayload(QueryKind kind, OrderSide side, int countLimit,
            long predicatePriceBits, long toleranceBits, String traderType, String callsite,
            int resultVectorIndex, int intResult) {
        QueryPayload {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(side, "side");
            traderType = traderType == null ? "" : traderType.strip();
            callsite = callsite == null ? "" : callsite.strip();
            if (countLimit < 0 || resultVectorIndex < 0) {
                throw new IllegalArgumentException("Career OrderBook query payload is invalid");
            }
        }

        double predicatePrice() { return Double.longBitsToDouble(predicatePriceBits); }
        double tolerance() { return Double.longBitsToDouble(toleranceBits); }
    }

    /** Ordered order-row indexes shared by query payloads. */
    static final class ResultVector {
        private final List<Integer> orderIndexes;

        private ResultVector(List<Integer> orderIndexes) {
            this.orderIndexes = List.copyOf(Objects.requireNonNull(orderIndexes, "orderIndexes"));
        }

        List<Integer> orderIndexes() { return orderIndexes; }
    }

    private static final class SharedOrderList extends AbstractList<OrderInput>
            implements RandomAccess, TrustedOrderList {
        private final CareerOrderBookQueryHistorySnapshot snapshot;
        private final int vectorIndex;

        private SharedOrderList(CareerOrderBookQueryHistorySnapshot snapshot, int vectorIndex) {
            this.snapshot = snapshot;
            this.vectorIndex = vectorIndex;
        }

        @Override public OrderInput get(int index) {
            int rowIndex = snapshot.columns.resultOrderIndexes[
                    snapshot.columns.resultVectorOffsets[vectorIndex] + index];
            return snapshot.order(rowIndex);
        }

        @Override public int size() {
            return snapshot.columns.resultVectorOffsets[vectorIndex + 1]
                    - snapshot.columns.resultVectorOffsets[vectorIndex];
        }
    }

    record CompactData(List<PassOccurrence> passOccurrences,
            List<PassManifest> passManifests,
            List<ConsumerOccurrence> consumerOccurrences,
            List<ConsumerPayload> consumerPayloads,
            List<QueryOccurrence> queryOccurrences, List<QueryPayload> queryPayloads,
            List<OrderInput> orderRows, List<ResultVector> resultVectors) { }

    private final CareerId careerId;
    private final long generation;
    private final CareerTradingDaySnapshot dayState;
    private final int day;
    private final CareerTradingPhase phase;
    private final int tradingTicksCompleted;
    private final long phaseEpoch;
    private final int simulationTick;
    private final long quoteDepthSourceHighWater;
    private final CareerOrderBookQueryHistorySoA columns;
    private final CareerOrderBookQueryHistoryEventStream eventStream;
    private final CareerOrderBookQueryHistoryOwner eventReader;
    private volatile CareerOrderBookQueryHistorySnapshot compactDelegate;
    private final AtomicReferenceArray<OrderInput> orderCache;
    private final List<PassOccurrence> passOccurrences;
    private final List<PassManifest> passManifests;
    private final List<PassRecord> passes;
    private final List<ConsumerRecord> consumers;
    private final List<ConsumerOccurrence> consumerOccurrences;
    private final List<ConsumerPayload> consumerPayloads;
    private final List<QueryOccurrence> occurrences;
    private final List<QueryPayload> payloads;
    private final List<OrderInput> orderRows;
    private final List<ResultVector> resultVectors;
    private final List<List<OrderInput>> sharedOrderLists;
    private final List<QueryRecord> queries;

    CareerOrderBookQueryHistorySnapshot(CareerId careerId, long generation,
            CareerTradingDaySnapshot dayState, int simulationTick,
            long quoteDepthSourceHighWater, List<PassRecord> passes,
            List<ConsumerRecord> consumers, List<QueryRecord> queries) {
        this(careerId, generation, dayState, simulationTick, quoteDepthSourceHighWater,
                compactSource(passes, consumers, queries));
    }

    private static CareerOrderBookQueryHistorySoA compactSource(List<PassRecord> passes,
            List<ConsumerRecord> consumers, List<QueryRecord> queries) {
        CareerOrderBookQueryHistorySoA columns =
                CareerOrderBookQueryHistorySoA.fromSource(passes, consumers, queries);
        if (columns.estimatedBytes() > CareerOrderBookQueryHistorySoA.MAX_DECODED_BYTES) {
            throw new IllegalArgumentException(
                    "Career query-history source exceeds decoded budget");
        }
        return columns;
    }

    static CareerOrderBookQueryHistorySnapshot fromCompact(CareerId careerId, long generation,
            CareerTradingDaySnapshot dayState, int simulationTick,
            long quoteDepthSourceHighWater, List<PassOccurrence> passOccurrences,
            List<PassManifest> passManifests,
            List<ConsumerOccurrence> consumerOccurrences,
            List<ConsumerPayload> consumerPayloads,
            List<QueryOccurrence> queryOccurrences, List<QueryPayload> queryPayloads,
            List<OrderInput> orderRows,
            List<List<Integer>> resultVectorIndexes) {
        List<ResultVector> vectors = new ArrayList<>(resultVectorIndexes.size());
        for (List<Integer> indexes : resultVectorIndexes) {
            vectors.add(new ResultVector(indexes));
        }
        return new CareerOrderBookQueryHistorySnapshot(careerId, generation, dayState,
                simulationTick, quoteDepthSourceHighWater,
                new CompactData(passOccurrences, passManifests, consumerOccurrences,
                        consumerPayloads, queryOccurrences, queryPayloads, orderRows, vectors));
    }

    static CareerOrderBookQueryHistorySnapshot fromColumns(CareerId careerId, long generation,
            CareerTradingDaySnapshot dayState, int simulationTick,
            long quoteDepthSourceHighWater, CareerOrderBookQueryHistorySoA columns) {
        return new CareerOrderBookQueryHistorySnapshot(careerId, generation, dayState,
                simulationTick, quoteDepthSourceHighWater, columns);
    }

    static CareerOrderBookQueryHistorySnapshot fromEventStream(CareerId careerId,
            long generation, CareerTradingDaySnapshot dayState, int simulationTick,
            long quoteDepthSourceHighWater,
            CareerOrderBookQueryHistoryEventStream eventStream,
            CareerOrderBookQueryHistoryOwner eventReader) {
        return new CareerOrderBookQueryHistorySnapshot(careerId, generation, dayState,
                simulationTick, quoteDepthSourceHighWater, eventStream, eventReader);
    }

    private CareerOrderBookQueryHistorySnapshot(CareerId careerId, long generation,
            CareerTradingDaySnapshot dayState, int simulationTick,
            long quoteDepthSourceHighWater, CompactData compact) {
        this(careerId, generation, dayState, simulationTick, quoteDepthSourceHighWater,
                CareerOrderBookQueryHistorySoA.fromCompact(compact));
    }

    private CareerOrderBookQueryHistorySnapshot(CareerId careerId, long generation,
            CareerTradingDaySnapshot dayState, int simulationTick,
            long quoteDepthSourceHighWater, CareerOrderBookQueryHistorySoA columns) {
        this.careerId = Objects.requireNonNull(careerId, "careerId");
        this.dayState = Objects.requireNonNull(dayState, "dayState");
        this.columns = Objects.requireNonNull(columns, "columns");
        this.eventStream = null;
        this.eventReader = null;
        this.compactDelegate = null;
        this.orderCache = new AtomicReferenceArray<>(columns.orderCount());
        List<PassManifest> manifestValues = new ArrayList<>(columns.manifestCount());
        for (int index = 0; index < columns.manifestCount(); index++) {
            manifestValues.add(columns.manifest(index));
        }
        this.passManifests = Collections.unmodifiableList(manifestValues);
        this.passOccurrences = new AbstractList<>() {
            @Override public PassOccurrence get(int index) { return columns.pass(index); }
            @Override public int size() { return columns.passCount(); }
        };
        this.passes = new AbstractList<>() {
            @Override public PassRecord get(int index) {
                PassOccurrence occurrence = CareerOrderBookQueryHistorySnapshot.this
                        .passOccurrences.get(index);
                return PassRecord.compact(occurrence, CareerOrderBookQueryHistorySnapshot.this
                        .passManifests.get(occurrence.manifestIndex()));
            }

            @Override public int size() {
                return CareerOrderBookQueryHistorySnapshot.this.passOccurrences.size();
            }
        };
        this.consumerOccurrences = new AbstractList<>() {
            @Override public ConsumerOccurrence get(int index) {
                return columns.consumerOccurrence(index);
            }
            @Override public int size() { return columns.consumerCount(); }
        };
        this.consumerPayloads = new AbstractList<>() {
            @Override public ConsumerPayload get(int index) {
                return columns.consumerPayload(index);
            }
            @Override public int size() { return columns.consumerPayloadCount(); }
        };
        this.occurrences = new AbstractList<>() {
            @Override public QueryOccurrence get(int index) {
                return columns.queryOccurrence(index);
            }
            @Override public int size() { return columns.queryCount(); }
        };
        this.payloads = new AbstractList<>() {
            @Override public QueryPayload get(int index) { return columns.queryPayload(index); }
            @Override public int size() { return columns.queryPayloadCount(); }
        };
        this.orderRows = new AbstractList<>() {
            @Override public OrderInput get(int index) { return order(index); }
            @Override public int size() { return columns.orderCount(); }
        };
        this.resultVectors = new AbstractList<>() {
            @Override public ResultVector get(int index) {
                return new ResultVector(columns.vectorIndexes(index));
            }
            @Override public int size() { return columns.vectorCount(); }
        };
        List<List<OrderInput>> sharedLists = new ArrayList<>(columns.vectorCount());
        for (int index = 0; index < columns.vectorCount(); index++) {
            sharedLists.add(new SharedOrderList(this, index));
        }
        this.sharedOrderLists = Collections.unmodifiableList(sharedLists);
        this.consumers = new AbstractList<>() {
            @Override public ConsumerRecord get(int index) {
                ConsumerOccurrence occurrence = CareerOrderBookQueryHistorySnapshot.this
                        .consumerOccurrences.get(index);
                ConsumerPayload payload = CareerOrderBookQueryHistorySnapshot.this
                        .consumerPayloads.get(occurrence.payloadIndex());
                return new ConsumerRecord(occurrence.sequence(), occurrence.passStamp(),
                        occurrence.ordinal(), payload.lifecycleStamp(), payload.consumerKind(),
                        payload.sourceProfile(), payload.reservedQueryCapacity(),
                        occurrence.firstQuerySequence(), occurrence.lastQuerySequence(),
                        payload.queryCount());
            }

            @Override public int size() { return CareerOrderBookQueryHistorySnapshot.this
                    .consumerOccurrences.size(); }
        };
        if (generation <= 0 || simulationTick < 0 || quoteDepthSourceHighWater < 0) {
            throw new IllegalArgumentException("Career OrderBook query-history identity is invalid");
        }
        validateCanonicalTables();
        int expectedConsumerSequence = 0;
        long previousPassStamp = 0;
        for (int index = 0; index < this.passes.size(); index++) {
            PassRecord pass = Objects.requireNonNull(this.passes.get(index), "pass");
            if (pass.sequence() != index || pass.passStamp() <= previousPassStamp
                    || pass.firstConsumerSequence() != expectedConsumerSequence
                    || (long) expectedConsumerSequence + pass.consumerCount()
                            > this.consumers.size()) {
                throw new IllegalArgumentException("Career OrderBook pass prefix is invalid");
            }
            for (int ordinal = 0; ordinal < pass.consumerCount(); ordinal++) {
                ConsumerRecord consumer = this.consumers.get(
                        Math.addExact(expectedConsumerSequence, ordinal));
                if (consumer.passStamp() != pass.passStamp() || consumer.ordinal() != ordinal
                        || !consumer.consumerKind().equals(pass.expectedConsumerKinds().get(ordinal))) {
                    throw new IllegalArgumentException(
                            "Career OrderBook pass consumer manifest differs");
                }
            }
            expectedConsumerSequence = Math.addExact(
                    expectedConsumerSequence, pass.consumerCount());
            previousPassStamp = pass.passStamp();
        }
        if (expectedConsumerSequence != this.consumers.size()) {
            throw new IllegalArgumentException(
                    "Career OrderBook consumer is outside the completed pass prefix");
        }
        long expectedQuery = 0;
        long previousPass = 0;
        int previousOrdinal = -1;
        for (int index = 0; index < this.consumers.size(); index++) {
            ConsumerRecord consumer = Objects.requireNonNull(this.consumers.get(index), "consumer");
            if (consumer.sequence() != index || consumer.passStamp() < previousPass
                    || (consumer.passStamp() == previousPass
                            ? consumer.ordinal() != previousOrdinal + 1
                            : consumer.ordinal() != 0)
                    || consumer.lifecycleStamp().simulationTick() > simulationTick) {
                throw new IllegalArgumentException("Career OrderBook consumer prefix is invalid");
            }
            previousPass = consumer.passStamp();
            previousOrdinal = consumer.ordinal();
            for (int ordinal = 0; ordinal < consumer.queryCount(); ordinal++) {
                QueryOccurrence query = this.occurrences.get(Math.toIntExact(expectedQuery));
                if (query.sequence() != expectedQuery || query.consumerSequence() != index
                        || query.ordinal() != ordinal
                        || query.quoteDepthSourceSequence() > quoteDepthSourceHighWater) {
                    throw new IllegalArgumentException("Career OrderBook query prefix is invalid");
                }
                expectedQuery = Math.addExact(expectedQuery, 1L);
            }
            if (consumer.queryCount() > 0
                    && (consumer.firstQuerySequence() != expectedQuery - consumer.queryCount()
                            || consumer.lastQuerySequence() != expectedQuery - 1)) {
                throw new IllegalArgumentException("Career OrderBook query link is invalid");
            }
        }
        if (expectedQuery != this.occurrences.size()) {
            throw new IllegalArgumentException("Career OrderBook query history has an orphan row");
        }
        this.generation = generation;
        this.day = dayState.day();
        this.phase = dayState.phase();
        this.tradingTicksCompleted = dayState.tradingTicksCompleted();
        this.phaseEpoch = dayState.phaseEpoch();
        this.simulationTick = simulationTick;
        this.quoteDepthSourceHighWater = quoteDepthSourceHighWater;
        this.queries = new AbstractList<>() {
            @Override public QueryRecord get(int index) {
                QueryOccurrence occurrence = CareerOrderBookQueryHistorySnapshot.this
                        .occurrences.get(index);
                QueryPayload payload = CareerOrderBookQueryHistorySnapshot.this
                        .payloads.get(occurrence.payloadIndex());
                return new QueryRecord(occurrence.sequence(), occurrence.consumerSequence(),
                        occurrence.ordinal(), occurrence.quoteDepthSourceSequence(),
                        payload.kind(), payload.side(), payload.countLimit(),
                        payload.predicatePrice(), payload.tolerance(), payload.traderType(),
                        payload.callsite(), CareerOrderBookQueryHistorySnapshot.this
                                .sharedOrderLists.get(payload.resultVectorIndex()),
                        payload.intResult());
            }

            @Override public int size() { return CareerOrderBookQueryHistorySnapshot.this
                    .occurrences.size(); }
        };
    }

    private CareerOrderBookQueryHistorySnapshot(CareerId careerId, long generation,
            CareerTradingDaySnapshot dayState, int simulationTick,
            long quoteDepthSourceHighWater,
            CareerOrderBookQueryHistoryEventStream eventStream,
            CareerOrderBookQueryHistoryOwner eventReader) {
        this.careerId = Objects.requireNonNull(careerId, "careerId");
        this.dayState = Objects.requireNonNull(dayState, "dayState");
        this.generation = generation;
        this.day = dayState.day();
        this.phase = dayState.phase();
        this.tradingTicksCompleted = dayState.tradingTicksCompleted();
        this.phaseEpoch = dayState.phaseEpoch();
        this.simulationTick = simulationTick;
        this.quoteDepthSourceHighWater = quoteDepthSourceHighWater;
        this.columns = null;
        this.eventStream = Objects.requireNonNull(eventStream, "eventStream");
        this.eventReader = Objects.requireNonNull(eventReader, "eventReader");
        this.compactDelegate = null;
        this.orderCache = null;
        this.passOccurrences = null;
        this.passManifests = null;
        this.consumerOccurrences = null;
        this.consumerPayloads = null;
        this.occurrences = null;
        this.payloads = null;
        this.orderRows = null;
        this.resultVectors = null;
        this.sharedOrderLists = null;
        this.passes = eventReader.passesView();
        this.consumers = eventReader.consumersView();
        this.queries = eventReader.queriesView();
        if (generation <= 0 || simulationTick < 0 || quoteDepthSourceHighWater < 0) {
            throw new IllegalArgumentException(
                    "Career OrderBook query-history identity is invalid");
        }
    }

    CareerOrderBookQueryHistorySoA columns() {
        return columns != null ? columns : compactDelegate().columns;
    }

    CareerOrderBookQueryHistoryEventStream eventStream() {
        return eventStream != null ? eventStream : compactDelegate().eventStream;
    }

    CareerOrderBookSlot9LifecycleBudget lifecycleBudget() {
        CareerOrderBookQueryHistoryEventStream stream = eventStream();
        return stream == null ? null : stream.lifecycleBudget();
    }

    @Override
    public void close() {
        if (eventReader != null) {
            eventReader.close();
        } else {
            CareerOrderBookQueryHistoryEventStream stream = eventStream();
            if (stream != null) stream.close();
        }
    }

    long estimatedLogicalBytes() {
        return eventStream != null ? eventStream.estimatedLogicalBytes()
                : columns.estimatedBytes();
    }

    private CareerOrderBookQueryHistorySnapshot compactDelegate() {
        if (columns != null) return this;
        CareerOrderBookQueryHistorySnapshot value = compactDelegate;
        if (value != null) return value;
        synchronized (this) {
            value = compactDelegate;
            if (value == null) {
                value = new CareerOrderBookQueryHistorySnapshot(careerId, generation,
                        dayState, simulationTick, quoteDepthSourceHighWater,
                        compactSource(passes, consumers, queries));
                compactDelegate = value;
            }
        }
        return value;
    }

    private OrderInput order(int index) {
        OrderInput cached = orderCache.get(index);
        if (cached != null) return cached;
        OrderInput decoded = columns.order(index);
        if (orderCache.compareAndSet(index, null, decoded)) return decoded;
        return orderCache.get(index);
    }

    private void validateCanonicalTables() {
        columns.validateCanonical();
    }

    public CareerId careerId() { return careerId; }
    public String producerKind() { return "CAREER_ORDER_BOOK_QUERY_HISTORY"; }
    public String producerInstance() { return "ORDER_BOOK:PRIMARY"; }
    public int revision() { return REVISION; }
    public Coverage coverage() { return Coverage.POST_INSTALL_PREFIX; }
    public FailureState failureState() { return FailureState.COMPLETE; }
    public long generation() { return generation; }
    public int day() { return day; }
    public CareerTradingPhase phase() { return phase; }
    public int tradingTicksCompleted() { return tradingTicksCompleted; }
    public long phaseEpoch() { return phaseEpoch; }
    public int simulationTick() { return simulationTick; }
    public long quoteDepthSourceHighWater() { return quoteDepthSourceHighWater; }
    public long passHighWater() { return passes.size() - 1L; }
    public long consumerHighWater() { return consumers.size() - 1L; }
    public long queryHighWater() { return queries.size() - 1L; }
    public int pendingCount() { return 0; }
    public List<PassRecord> passes() { return passes; }
    public List<ConsumerRecord> consumers() { return consumers; }
    public List<QueryRecord> queries() { return queries; }

    public boolean allQueryQuoteDepthSequencesMatch(LongPredicate predicate) {
        Objects.requireNonNull(predicate, "predicate");
        for (QueryRecord query : queries) {
            if (!predicate.test(query.quoteDepthSourceSequence())) return false;
        }
        return true;
    }

    public boolean hasSameCompactValues(CareerOrderBookQueryHistorySnapshot other) {
        if (other == null || !careerId.equals(other.careerId)
                || generation != other.generation || revision() != other.revision()
                || coverage() != other.coverage() || failureState() != other.failureState()
                || day != other.day || phase != other.phase
                || tradingTicksCompleted != other.tradingTicksCompleted
                || phaseEpoch != other.phaseEpoch || simulationTick != other.simulationTick
                || quoteDepthSourceHighWater != other.quoteDepthSourceHighWater) return false;
        if (eventStream != null && other.eventStream != null) {
            return eventStream.hasSameRawValues(other.eventStream);
        }
        return columns().sameValues(other.columns());
    }

    List<QueryOccurrence> queryOccurrences() {
        return columns != null ? occurrences : compactDelegate().occurrences;
    }
    List<QueryPayload> queryPayloads() {
        return columns != null ? payloads : compactDelegate().payloads;
    }
    List<PassOccurrence> passOccurrences() {
        return columns != null ? passOccurrences : compactDelegate().passOccurrences;
    }
    List<PassManifest> passManifests() {
        return columns != null ? passManifests : compactDelegate().passManifests;
    }
    List<ConsumerOccurrence> consumerOccurrences() {
        return columns != null ? consumerOccurrences : compactDelegate().consumerOccurrences;
    }
    List<ConsumerPayload> consumerPayloads() {
        return columns != null ? consumerPayloads : compactDelegate().consumerPayloads;
    }
    List<OrderInput> orderRows() {
        return columns != null ? orderRows : compactDelegate().orderRows;
    }
    List<ResultVector> resultVectors() {
        return columns != null ? resultVectors : compactDelegate().resultVectors;
    }
}
