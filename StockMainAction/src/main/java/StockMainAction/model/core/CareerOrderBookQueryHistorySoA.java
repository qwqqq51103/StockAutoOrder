package StockMainAction.model.core;

import StockMainAction.model.game.CareerTradingPhase;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReferenceArray;

/** Immutable primitive-column representation used by detached Career query history. */
final class CareerOrderBookQueryHistorySoA {
    static final long MAX_DECODED_BYTES = 256L * 1024L * 1024L;
    final long[] passStamps;
    final int[] passFirstConsumers;
    final int[] passConsumerCounts;
    final int[] passManifestIndexes;
    final int[] manifestOffsets;
    final int[] manifestKindStringIds;

    final long[] consumerPassStamps;
    final int[] consumerOrdinals;
    final long[] consumerFirstQueries;
    final long[] consumerLastQueries;
    final int[] consumerPayloadIndexes;
    final int[] consumerDays;
    final byte[] consumerPhases;
    final int[] consumerTradingTicks;
    final long[] consumerPhaseEpochs;
    final int[] consumerSimulationTicks;
    final int[] consumerKindStringIds;
    final int[] consumerProfileStringIds;
    final int[] consumerReservedCapacities;
    final int[] consumerQueryCounts;

    final long[] queryConsumerSequences;
    final int[] queryOrdinals;
    final long[] queryQuoteDepthSequences;
    final int[] queryPayloadIndexes;
    final byte[] queryKinds;
    final byte[] querySides;
    final int[] queryCountLimits;
    final long[] queryPredicatePriceBits;
    final long[] queryToleranceBits;
    final int[] queryTraderTypeStringIds;
    final int[] queryCallsiteStringIds;
    final int[] queryResultVectorIndexes;
    final int[] queryIntResults;

    final int[] orderIdStringIds;
    final long[] orderSequences;
    final int[] orderTraderTypeStringIds;
    final int[] orderDisplayNameStringIds;
    final byte[] orderSides;
    final byte[] orderTypes;
    final byte[] orderStatuses;
    final long[] orderPriceBits;
    final int[] orderOriginalVolumes;
    final int[] orderRemainingVolumes;
    final long[] orderTimestamps;
    final long[] orderLogicalPlacementTicks;
    final byte[] orderSimulation;

    final int[] resultVectorOffsets;
    final int[] resultOrderIndexes;
    final int[] stringOffsets;
    final byte[] stringUtf8;
    private final AtomicReferenceArray<String> decodedStrings;

    CareerOrderBookQueryHistorySoA(long[] passStamps, int[] passFirstConsumers,
            int[] passConsumerCounts, int[] passManifestIndexes, int[] manifestOffsets,
            int[] manifestKindStringIds, long[] consumerPassStamps, int[] consumerOrdinals,
            long[] consumerFirstQueries, long[] consumerLastQueries,
            int[] consumerPayloadIndexes, int[] consumerDays, byte[] consumerPhases,
            int[] consumerTradingTicks, long[] consumerPhaseEpochs,
            int[] consumerSimulationTicks, int[] consumerKindStringIds,
            int[] consumerProfileStringIds, int[] consumerReservedCapacities,
            int[] consumerQueryCounts, long[] queryConsumerSequences, int[] queryOrdinals,
            long[] queryQuoteDepthSequences, int[] queryPayloadIndexes, byte[] queryKinds,
            byte[] querySides, int[] queryCountLimits, long[] queryPredicatePriceBits,
            long[] queryToleranceBits, int[] queryTraderTypeStringIds,
            int[] queryCallsiteStringIds, int[] queryResultVectorIndexes,
            int[] queryIntResults, int[] orderIdStringIds, long[] orderSequences,
            int[] orderTraderTypeStringIds, int[] orderDisplayNameStringIds,
            byte[] orderSides, byte[] orderTypes, byte[] orderStatuses, long[] orderPriceBits,
            int[] orderOriginalVolumes, int[] orderRemainingVolumes, long[] orderTimestamps,
            long[] orderLogicalPlacementTicks, byte[] orderSimulation,
            int[] resultVectorOffsets, int[] resultOrderIndexes,
            int[] stringOffsets, byte[] stringUtf8) {
        this.passStamps = passStamps;
        this.passFirstConsumers = passFirstConsumers;
        this.passConsumerCounts = passConsumerCounts;
        this.passManifestIndexes = passManifestIndexes;
        this.manifestOffsets = manifestOffsets;
        this.manifestKindStringIds = manifestKindStringIds;
        this.consumerPassStamps = consumerPassStamps;
        this.consumerOrdinals = consumerOrdinals;
        this.consumerFirstQueries = consumerFirstQueries;
        this.consumerLastQueries = consumerLastQueries;
        this.consumerPayloadIndexes = consumerPayloadIndexes;
        this.consumerDays = consumerDays;
        this.consumerPhases = consumerPhases;
        this.consumerTradingTicks = consumerTradingTicks;
        this.consumerPhaseEpochs = consumerPhaseEpochs;
        this.consumerSimulationTicks = consumerSimulationTicks;
        this.consumerKindStringIds = consumerKindStringIds;
        this.consumerProfileStringIds = consumerProfileStringIds;
        this.consumerReservedCapacities = consumerReservedCapacities;
        this.consumerQueryCounts = consumerQueryCounts;
        this.queryConsumerSequences = queryConsumerSequences;
        this.queryOrdinals = queryOrdinals;
        this.queryQuoteDepthSequences = queryQuoteDepthSequences;
        this.queryPayloadIndexes = queryPayloadIndexes;
        this.queryKinds = queryKinds;
        this.querySides = querySides;
        this.queryCountLimits = queryCountLimits;
        this.queryPredicatePriceBits = queryPredicatePriceBits;
        this.queryToleranceBits = queryToleranceBits;
        this.queryTraderTypeStringIds = queryTraderTypeStringIds;
        this.queryCallsiteStringIds = queryCallsiteStringIds;
        this.queryResultVectorIndexes = queryResultVectorIndexes;
        this.queryIntResults = queryIntResults;
        this.orderIdStringIds = orderIdStringIds;
        this.orderSequences = orderSequences;
        this.orderTraderTypeStringIds = orderTraderTypeStringIds;
        this.orderDisplayNameStringIds = orderDisplayNameStringIds;
        this.orderSides = orderSides;
        this.orderTypes = orderTypes;
        this.orderStatuses = orderStatuses;
        this.orderPriceBits = orderPriceBits;
        this.orderOriginalVolumes = orderOriginalVolumes;
        this.orderRemainingVolumes = orderRemainingVolumes;
        this.orderTimestamps = orderTimestamps;
        this.orderLogicalPlacementTicks = orderLogicalPlacementTicks;
        this.orderSimulation = orderSimulation;
        this.resultVectorOffsets = resultVectorOffsets;
        this.resultOrderIndexes = resultOrderIndexes;
        this.stringOffsets = stringOffsets;
        this.stringUtf8 = stringUtf8;
        this.decodedStrings = new AtomicReferenceArray<>(stringOffsets.length - 1);
        validateColumnLengths();
    }

    static CareerOrderBookQueryHistorySoA fromCompact(
            CareerOrderBookQueryHistorySnapshot.CompactData data) {
        Objects.requireNonNull(data, "compactData");
        StringPool strings = new StringPool();
        int passCount = data.passOccurrences().size();
        int consumerCount = data.consumerOccurrences().size();
        int queryCount = data.queryOccurrences().size();
        int orderCount = data.orderRows().size();
        int vectorCount = data.resultVectors().size();
        int manifestCount = data.passManifests().size();
        int consumerPayloadCount = data.consumerPayloads().size();
        int queryPayloadCount = data.queryPayloads().size();
        int manifestKindCount = 0;
        for (CareerOrderBookQueryHistorySnapshot.PassManifest manifest
                : data.passManifests()) {
            manifestKindCount = Math.addExact(manifestKindCount,
                    manifest.expectedConsumerKinds().size());
        }
        int resultIndexCount = 0;
        for (CareerOrderBookQueryHistorySnapshot.ResultVector vector : data.resultVectors()) {
            resultIndexCount = Math.addExact(resultIndexCount,
                    vector.orderIndexes().size());
        }

        long[] passStamps = new long[passCount];
        int[] passFirst = new int[passCount];
        int[] passConsumers = new int[passCount];
        int[] passManifestIds = new int[passCount];
        int[] manifestOffsets = new int[manifestCount + 1];
        int[] manifestKinds = new int[manifestKindCount];
        int manifestCursor = 0;
        for (int i = 0; i < manifestCount; i++) {
            manifestOffsets[i] = manifestCursor;
            for (String kind : data.passManifests().get(i).expectedConsumerKinds()) {
                manifestKinds[manifestCursor++] = strings.intern(kind);
            }
        }
        manifestOffsets[manifestCount] = manifestCursor;
        for (int i = 0; i < passCount; i++) {
            CareerOrderBookQueryHistorySnapshot.PassOccurrence row =
                    data.passOccurrences().get(i);
            passStamps[i] = row.passStamp();
            passFirst[i] = row.firstConsumerSequence();
            passConsumers[i] = row.consumerCount();
            passManifestIds[i] = row.manifestIndex();
        }

        long[] consumerPasses = new long[consumerCount];
        int[] consumerOrdinals = new int[consumerCount];
        long[] consumerFirstQueries = new long[consumerCount];
        long[] consumerLastQueries = new long[consumerCount];
        int[] consumerPayloadIds = new int[consumerCount];
        for (int i = 0; i < consumerCount; i++) {
            CareerOrderBookQueryHistorySnapshot.ConsumerOccurrence row =
                    data.consumerOccurrences().get(i);
            consumerPasses[i] = row.passStamp();
            consumerOrdinals[i] = row.ordinal();
            consumerFirstQueries[i] = row.firstQuerySequence();
            consumerLastQueries[i] = row.lastQuerySequence();
            consumerPayloadIds[i] = row.payloadIndex();
        }
        int[] consumerDays = new int[consumerPayloadCount];
            byte[] consumerPhases = new byte[consumerPayloadCount];
        int[] consumerTicks = new int[consumerPayloadCount];
        long[] consumerEpochs = new long[consumerPayloadCount];
        int[] consumerSimulationTicks = new int[consumerPayloadCount];
        int[] consumerKinds = new int[consumerPayloadCount];
        int[] consumerProfiles = new int[consumerPayloadCount];
        int[] consumerCapacities = new int[consumerPayloadCount];
        int[] consumerQueryCounts = new int[consumerPayloadCount];
        for (int i = 0; i < consumerPayloadCount; i++) {
            CareerOrderBookQueryHistorySnapshot.ConsumerPayload row =
                    data.consumerPayloads().get(i);
            CareerPublicActivityLifecycleStamp stamp = row.lifecycleStamp();
            consumerDays[i] = stamp.day();
            consumerPhases[i] = (byte) phaseCode(stamp.phase());
            consumerTicks[i] = stamp.tradingTicksCompleted();
            consumerEpochs[i] = stamp.phaseEpoch();
            consumerSimulationTicks[i] = stamp.simulationTick();
            consumerKinds[i] = strings.intern(row.consumerKind());
            consumerProfiles[i] = strings.intern(row.sourceProfile());
            consumerCapacities[i] = row.reservedQueryCapacity();
            consumerQueryCounts[i] = row.queryCount();
        }

        long[] queryConsumers = new long[queryCount];
        int[] queryOrdinals = new int[queryCount];
        long[] queryQuoteSequences = new long[queryCount];
        int[] queryPayloadIds = new int[queryCount];
        for (int i = 0; i < queryCount; i++) {
            CareerOrderBookQueryHistorySnapshot.QueryOccurrence row =
                    data.queryOccurrences().get(i);
            queryConsumers[i] = row.consumerSequence();
            queryOrdinals[i] = row.ordinal();
            queryQuoteSequences[i] = row.quoteDepthSourceSequence();
            queryPayloadIds[i] = row.payloadIndex();
        }
        for (CareerOrderBookQueryHistorySnapshot.OrderInput row : data.orderRows()) {
            strings.intern(row.id());
            strings.intern(row.traderType());
            strings.intern(row.traderDisplayName());
        }
        byte[] queryKinds = new byte[queryPayloadCount];
        byte[] querySides = new byte[queryPayloadCount];
        int[] queryLimits = new int[queryPayloadCount];
        long[] queryPredicateBits = new long[queryPayloadCount];
        long[] queryToleranceBits = new long[queryPayloadCount];
        int[] queryTraderTypes = new int[queryPayloadCount];
        int[] queryCallsites = new int[queryPayloadCount];
        int[] queryVectors = new int[queryPayloadCount];
        int[] queryInts = new int[queryPayloadCount];
        for (int i = 0; i < queryPayloadCount; i++) {
            CareerOrderBookQueryHistorySnapshot.QueryPayload row = data.queryPayloads().get(i);
            queryKinds[i] = (byte) queryKindCode(row.kind());
            querySides[i] = (byte) sideCode(row.side());
            queryLimits[i] = row.countLimit();
            queryPredicateBits[i] = row.predicatePriceBits();
            queryToleranceBits[i] = row.toleranceBits();
            queryTraderTypes[i] = strings.intern(row.traderType());
            queryCallsites[i] = strings.intern(row.callsite());
            queryVectors[i] = row.resultVectorIndex();
            queryInts[i] = row.intResult();
        }

        int[] orderIds = new int[orderCount];
        long[] orderSequences = new long[orderCount];
        int[] orderTraderTypes = new int[orderCount];
        int[] orderDisplays = new int[orderCount];
        byte[] orderSides = new byte[orderCount];
        byte[] orderTypes = new byte[orderCount];
        byte[] orderStatuses = new byte[orderCount];
        long[] orderPrices = new long[orderCount];
        int[] orderOriginal = new int[orderCount];
        int[] orderRemaining = new int[orderCount];
        long[] orderTimestamps = new long[orderCount];
        long[] orderLogicalTicks = new long[orderCount];
        byte[] orderSimulation = new byte[orderCount];
        for (int i = 0; i < orderCount; i++) {
            CareerOrderBookQueryHistorySnapshot.OrderInput row = data.orderRows().get(i);
            orderIds[i] = strings.intern(row.id());
            orderSequences[i] = row.sequence();
            orderTraderTypes[i] = strings.intern(row.traderType());
            orderDisplays[i] = strings.intern(row.traderDisplayName());
            orderSides[i] = (byte) sideCode(row.side());
            orderTypes[i] = (byte) orderTypeCode(row.orderType());
            orderStatuses[i] = (byte) orderStatusCode(row.status());
            orderPrices[i] = Double.doubleToRawLongBits(row.price());
            orderOriginal[i] = row.originalVolume();
            orderRemaining[i] = row.remainingVolume();
            orderTimestamps[i] = row.timestamp();
            orderLogicalTicks[i] = row.logicalPlacementTick();
            orderSimulation[i] = (byte) (row.simulation() ? 1 : 0);
        }

        int[] vectorOffsets = new int[vectorCount + 1];
        int[] resultIndexes = new int[resultIndexCount];
        int resultCursor = 0;
        for (int i = 0; i < vectorCount; i++) {
            vectorOffsets[i] = resultCursor;
            for (int orderIndex : data.resultVectors().get(i).orderIndexes()) {
                resultIndexes[resultCursor++] = orderIndex;
            }
        }
        vectorOffsets[vectorCount] = resultCursor;
        return new CareerOrderBookQueryHistorySoA(passStamps, passFirst, passConsumers,
                passManifestIds, manifestOffsets, manifestKinds, consumerPasses,
                consumerOrdinals, consumerFirstQueries, consumerLastQueries,
                consumerPayloadIds, consumerDays, consumerPhases, consumerTicks,
                consumerEpochs, consumerSimulationTicks, consumerKinds, consumerProfiles,
                consumerCapacities, consumerQueryCounts, queryConsumers, queryOrdinals,
                queryQuoteSequences, queryPayloadIds, queryKinds, querySides, queryLimits,
                queryPredicateBits, queryToleranceBits, queryTraderTypes, queryCallsites,
                queryVectors, queryInts, orderIds, orderSequences, orderTraderTypes,
                orderDisplays, orderSides, orderTypes, orderStatuses, orderPrices,
                orderOriginal, orderRemaining, orderTimestamps, orderLogicalTicks,
                orderSimulation, vectorOffsets, resultIndexes, strings.offsets(), strings.bytes());
    }

    static CareerOrderBookQueryHistorySoA fromSource(
            List<CareerOrderBookQueryHistorySnapshot.PassRecord> passes,
            List<CareerOrderBookQueryHistorySnapshot.ConsumerRecord> consumers,
            List<CareerOrderBookQueryHistorySnapshot.QueryRecord> queries) {
        preflightSource(passes, consumers, queries);
        SourcePlan plan = SourcePlan.create(passes, consumers, queries);
        CareerOrderBookQueryHistorySoA columns = plan.toColumns(passes, consumers, queries);
        if (columns.estimatedBytes() > MAX_DECODED_BYTES) {
            throw new IllegalArgumentException("Career query-history source exceeds decoded budget");
        }
        return columns;
    }

    private record SourceConsumerPayload(CareerPublicActivityLifecycleStamp lifecycleStamp,
            String consumerKind, String sourceProfile, int reservedQueryCapacity,
            int queryCount) { }

    private record SourceQueryPayload(CareerOrderBookQueryHistorySnapshot.QueryKind kind,
            OrderSide side, int countLimit, long predicatePriceBits, long toleranceBits,
            String traderType, String callsite, int vectorIndex, int intResult) { }

    private static final class SourceMapSlot {
        private int capacity;
        private long steadyBytes;
    }

    /** Charges retained map entries and the old/new bucket arrays during resize. */
    private static final class SourceMapBudget {
        private long steadyBytes = 4_096L;

        void inserted(SourceMapSlot slot, int newSize) {
            int nextCapacity = slot.capacity == 0 ? 16 : slot.capacity;
            while (newSize > (int) (nextCapacity * 0.75)) {
                if (nextCapacity >= 1 << 30) {
                    throw new IllegalArgumentException("Career source index table is too large");
                }
                nextCapacity <<= 1;
            }
            long entryCharge = array(newSize, 192);
            long tableCharge = array(nextCapacity, Long.BYTES);
            long nextSteady = add(entryCharge, tableCharge);
            long resizeOverlap = slot.capacity > 0 && nextCapacity > slot.capacity
                    ? array(slot.capacity, Long.BYTES) : 0L;
            long peak = add(nextSteady, resizeOverlap);
            long withoutOld = steadyBytes - slot.steadyBytes;
            if (peak == Long.MAX_VALUE || withoutOld > MAX_DECODED_BYTES - peak) {
                throw new IllegalArgumentException(
                        "Career source compaction indexes exceed decoded budget");
            }
            steadyBytes = add(withoutOld, nextSteady);
            slot.capacity = nextCapacity;
            slot.steadyBytes = nextSteady;
        }

        long steadyBytes() { return steadyBytes; }
    }

    /** Source record indexes only; no per-occurrence wrapper lists are retained. */
    private static final class SourcePlan {
        private final SourceMapBudget budget = new SourceMapBudget();
        private final SourceMapSlot manifestSlot = new SourceMapSlot();
        private final SourceMapSlot consumerPayloadSlot = new SourceMapSlot();
        private final SourceMapSlot orderSlot = new SourceMapSlot();
        private final SourceMapSlot vectorSlot = new SourceMapSlot();
        private final SourceMapSlot queryPayloadSlot = new SourceMapSlot();
        private final SourceMapSlot stringSlot = new SourceMapSlot();
        private final LinkedHashMap<List<String>, Integer> manifests = new LinkedHashMap<>();
        private final LinkedHashMap<SourceConsumerPayload, Integer> consumerPayloads =
                new LinkedHashMap<>();
        private final LinkedHashMap<CareerOrderBookQueryHistorySnapshot.OrderInput, Integer> orders =
                new LinkedHashMap<>();
        private final LinkedHashMap<List<CareerOrderBookQueryHistorySnapshot.OrderInput>, Integer>
                vectors = new LinkedHashMap<>();
        private final LinkedHashMap<SourceQueryPayload, Integer> queryPayloads =
                new LinkedHashMap<>();
        private final LinkedHashMap<String, Integer> strings = new LinkedHashMap<>();
        private long stringByteCount;
        private int manifestKindCount;
        private long resultIndexCount;

        static SourcePlan create(
                List<CareerOrderBookQueryHistorySnapshot.PassRecord> passes,
                List<CareerOrderBookQueryHistorySnapshot.ConsumerRecord> consumers,
                List<CareerOrderBookQueryHistorySnapshot.QueryRecord> queries) {
            SourcePlan plan = new SourcePlan();
            for (CareerOrderBookQueryHistorySnapshot.PassRecord pass : passes) {
                Objects.requireNonNull(pass, "pass");
                List<String> expectedKinds = pass.expectedConsumerKinds();
                plan.index(plan.manifests, plan.manifestSlot, expectedKinds);
                for (String kind : expectedKinds) plan.internString(kind);
            }
            for (CareerOrderBookQueryHistorySnapshot.ConsumerRecord consumer : consumers) {
                Objects.requireNonNull(consumer, "consumer");
                SourceConsumerPayload key = new SourceConsumerPayload(
                        consumer.lifecycleStamp(), consumer.consumerKind(),
                        consumer.sourceProfile(), consumer.reservedQueryCapacity(),
                        consumer.queryCount());
                plan.index(plan.consumerPayloads, plan.consumerPayloadSlot, key);
                plan.internString(consumer.consumerKind());
                plan.internString(consumer.sourceProfile());
            }
            for (CareerOrderBookQueryHistorySnapshot.QueryRecord query : queries) {
                Objects.requireNonNull(query, "query");
                List<CareerOrderBookQueryHistorySnapshot.OrderInput> returned =
                        query.returnedOrders();
                for (CareerOrderBookQueryHistorySnapshot.OrderInput order : returned) {
                    Objects.requireNonNull(order, "returnedOrder");
                    plan.index(plan.orders, plan.orderSlot, order);
                }
                plan.index(plan.vectors, plan.vectorSlot, returned);
            }
            for (CareerOrderBookQueryHistorySnapshot.OrderInput order : plan.orders.keySet()) {
                plan.internString(order.id());
                plan.internString(order.traderType());
                plan.internString(order.traderDisplayName());
            }
            for (CareerOrderBookQueryHistorySnapshot.QueryRecord query : queries) {
                int vectorIndex = plan.requiredIndex(plan.vectors, query.returnedOrders(),
                        "result vector");
                SourceQueryPayload key = queryKey(query, vectorIndex);
                plan.index(plan.queryPayloads, plan.queryPayloadSlot, key);
                plan.internString(query.traderType());
                plan.internString(query.callsite());
            }
            for (List<String> manifest : plan.manifests.keySet()) {
                plan.manifestKindCount = Math.addExact(plan.manifestKindCount, manifest.size());
            }
            for (List<CareerOrderBookQueryHistorySnapshot.OrderInput> vector
                    : plan.vectors.keySet()) {
                plan.resultIndexCount = Math.addExact(plan.resultIndexCount, vector.size());
                if (plan.resultIndexCount > Integer.MAX_VALUE) {
                    throw new IllegalArgumentException(
                            "Career query-history result index count is invalid");
                }
            }
            if (plan.manifests.size() > Integer.MAX_VALUE
                    || plan.consumerPayloads.size() > Integer.MAX_VALUE
                    || plan.orders.size() > Integer.MAX_VALUE
                    || plan.vectors.size() > Integer.MAX_VALUE
                    || plan.queryPayloads.size() > Integer.MAX_VALUE
                    || plan.strings.size() > Integer.MAX_VALUE
                    || plan.stringByteCount > Integer.MAX_VALUE) {
                throw new IllegalArgumentException("Career query-history source count is invalid");
            }
            return plan;
        }

        private static SourceQueryPayload queryKey(
                CareerOrderBookQueryHistorySnapshot.QueryRecord query, int vectorIndex) {
            return new SourceQueryPayload(query.kind(), query.side(), query.countLimit(),
                    Double.doubleToRawLongBits(query.predicatePrice()),
                    Double.doubleToRawLongBits(query.tolerance()), query.traderType(),
                    query.callsite(), vectorIndex, query.intResult());
        }

        private <K> int index(LinkedHashMap<K, Integer> table, SourceMapSlot slot, K key) {
            Objects.requireNonNull(key, "source index key");
            Integer existing = table.get(key);
            if (existing != null) return existing;
            int next = table.size();
            budget.inserted(slot, Math.addExact(next, 1));
            table.put(key, next);
            return next;
        }

        private <K> int requiredIndex(Map<K, Integer> table, K key, String label) {
            Integer index = table.get(key);
            if (index == null) throw new IllegalArgumentException(
                    "Career query-history " + label + " index is missing");
            return index;
        }

        private int internString(String value) {
            Objects.requireNonNull(value, "text");
            Integer existing = strings.get(value);
            if (existing != null) return existing;
            int encodedLength = strictUtf8Length(value);
            if (encodedLength > 1_048_576) {
                throw new IllegalArgumentException("Career query-history text is too long");
            }
            long nextBytes = Math.addExact(stringByteCount, encodedLength);
            if (nextBytes > Integer.MAX_VALUE) {
                throw new IllegalArgumentException("Career query-history string table is too large");
            }
            int index = index(strings, stringSlot, value);
            stringByteCount = nextBytes;
            return index;
        }

        private CareerOrderBookQueryHistorySoA toColumns(
                List<CareerOrderBookQueryHistorySnapshot.PassRecord> passes,
                List<CareerOrderBookQueryHistorySnapshot.ConsumerRecord> consumers,
                List<CareerOrderBookQueryHistorySnapshot.QueryRecord> queries) {
            int passCount = passes.size();
            int consumerCount = consumers.size();
            int queryCount = queries.size();
            int manifestCount = manifests.size();
            int consumerPayloadCount = consumerPayloads.size();
            int orderCount = orders.size();
            int vectorCount = vectors.size();
            int queryPayloadCount = queryPayloads.size();
            int stringsCount = strings.size();
            int stringBytes = Math.toIntExact(stringByteCount);
            int resultIndexesCount = Math.toIntExact(resultIndexCount);
            long columnsCost = estimateDecodedBytes(passCount, manifestCount,
                    manifestKindCount, consumerCount, consumerPayloadCount,
                    queryCount, queryPayloadCount, orderCount, vectorCount,
                    resultIndexesCount, stringsCount, stringBytes);
            if (columnsCost == Long.MAX_VALUE
                    || budget.steadyBytes() > MAX_DECODED_BYTES - columnsCost) {
                throw new IllegalArgumentException(
                        "Career source compaction and SoA exceed decoded budget");
            }

            long[] passStamps = new long[passCount];
            int[] passFirst = new int[passCount];
            int[] passConsumers = new int[passCount];
            int[] passManifestIds = new int[passCount];
            int[] manifestOffsets = new int[manifestCount + 1];
            int[] manifestKinds = new int[manifestKindCount];
            int manifestCursor = 0;
            for (Map.Entry<List<String>, Integer> entry : manifests.entrySet()) {
                int row = entry.getValue();
                manifestOffsets[row] = manifestCursor;
                for (String kind : entry.getKey()) {
                    manifestKinds[manifestCursor++] = requiredIndex(strings, kind, "string");
                }
            }
            manifestOffsets[manifestCount] = manifestCursor;
            for (int index = 0; index < passCount; index++) {
                CareerOrderBookQueryHistorySnapshot.PassRecord pass = passes.get(index);
                passStamps[index] = pass.passStamp();
                passFirst[index] = pass.firstConsumerSequence();
                passConsumers[index] = pass.consumerCount();
                passManifestIds[index] = requiredIndex(manifests,
                        pass.expectedConsumerKinds(), "manifest");
            }

            long[] consumerPasses = new long[consumerCount];
            int[] consumerOrdinals = new int[consumerCount];
            long[] consumerFirstQueries = new long[consumerCount];
            long[] consumerLastQueries = new long[consumerCount];
            int[] consumerPayloadIds = new int[consumerCount];
            int[] consumerDays = new int[consumerPayloadCount];
            byte[] consumerPhases = new byte[consumerPayloadCount];
            int[] consumerTicks = new int[consumerPayloadCount];
            long[] consumerEpochs = new long[consumerPayloadCount];
            int[] consumerSimulationTicks = new int[consumerPayloadCount];
            int[] consumerKinds = new int[consumerPayloadCount];
            int[] consumerProfiles = new int[consumerPayloadCount];
            int[] consumerCapacities = new int[consumerPayloadCount];
            int[] consumerQueryCounts = new int[consumerPayloadCount];
            for (int index = 0; index < consumerCount; index++) {
                CareerOrderBookQueryHistorySnapshot.ConsumerRecord consumer =
                        consumers.get(index);
                SourceConsumerPayload key = new SourceConsumerPayload(
                        consumer.lifecycleStamp(), consumer.consumerKind(),
                        consumer.sourceProfile(), consumer.reservedQueryCapacity(),
                        consumer.queryCount());
                consumerPasses[index] = consumer.passStamp();
                consumerOrdinals[index] = consumer.ordinal();
                consumerFirstQueries[index] = consumer.firstQuerySequence();
                consumerLastQueries[index] = consumer.lastQuerySequence();
                consumerPayloadIds[index] = requiredIndex(consumerPayloads, key,
                        "consumer payload");
            }
            for (Map.Entry<SourceConsumerPayload, Integer> entry : consumerPayloads.entrySet()) {
                SourceConsumerPayload payload = entry.getKey();
                int index = entry.getValue();
                CareerPublicActivityLifecycleStamp stamp = payload.lifecycleStamp();
                consumerDays[index] = stamp.day();
                consumerPhases[index] = (byte) phaseCode(stamp.phase());
                consumerTicks[index] = stamp.tradingTicksCompleted();
                consumerEpochs[index] = stamp.phaseEpoch();
                consumerSimulationTicks[index] = stamp.simulationTick();
                consumerKinds[index] = requiredIndex(strings, payload.consumerKind(), "string");
                consumerProfiles[index] = requiredIndex(strings, payload.sourceProfile(), "string");
                consumerCapacities[index] = payload.reservedQueryCapacity();
                consumerQueryCounts[index] = payload.queryCount();
            }

            long[] queryConsumers = new long[queryCount];
            int[] queryOrdinals = new int[queryCount];
            long[] queryQuoteSequences = new long[queryCount];
            int[] queryPayloadIds = new int[queryCount];
            byte[] queryKinds = new byte[queryPayloadCount];
            byte[] querySides = new byte[queryPayloadCount];
            int[] queryLimits = new int[queryPayloadCount];
            long[] queryPredicateBits = new long[queryPayloadCount];
            long[] queryToleranceBits = new long[queryPayloadCount];
            int[] queryTraderTypes = new int[queryPayloadCount];
            int[] queryCallsites = new int[queryPayloadCount];
            int[] queryVectors = new int[queryPayloadCount];
            int[] queryInts = new int[queryPayloadCount];
            for (int index = 0; index < queryCount; index++) {
                CareerOrderBookQueryHistorySnapshot.QueryRecord query = queries.get(index);
                int vectorIndex = requiredIndex(vectors, query.returnedOrders(), "result vector");
                queryConsumers[index] = query.consumerSequence();
                queryOrdinals[index] = query.ordinal();
                queryQuoteSequences[index] = query.quoteDepthSourceSequence();
                queryPayloadIds[index] = requiredIndex(queryPayloads,
                        queryKey(query, vectorIndex), "query payload");
            }
            for (Map.Entry<SourceQueryPayload, Integer> entry : queryPayloads.entrySet()) {
                SourceQueryPayload payload = entry.getKey();
                int index = entry.getValue();
                queryKinds[index] = (byte) queryKindCode(payload.kind());
                querySides[index] = (byte) sideCode(payload.side());
                queryLimits[index] = payload.countLimit();
                queryPredicateBits[index] = payload.predicatePriceBits();
                queryToleranceBits[index] = payload.toleranceBits();
                queryTraderTypes[index] = requiredIndex(strings, payload.traderType(), "string");
                queryCallsites[index] = requiredIndex(strings, payload.callsite(), "string");
                queryVectors[index] = payload.vectorIndex();
                queryInts[index] = payload.intResult();
            }

            int[] orderIds = new int[orderCount];
            long[] orderSequences = new long[orderCount];
            int[] orderTraderTypes = new int[orderCount];
            int[] orderDisplays = new int[orderCount];
            byte[] orderSides = new byte[orderCount];
            byte[] orderTypes = new byte[orderCount];
            byte[] orderStatuses = new byte[orderCount];
            long[] orderPrices = new long[orderCount];
            int[] orderOriginal = new int[orderCount];
            int[] orderRemaining = new int[orderCount];
            long[] orderTimestamps = new long[orderCount];
            long[] orderLogicalTicks = new long[orderCount];
            byte[] orderSimulation = new byte[orderCount];
            for (Map.Entry<CareerOrderBookQueryHistorySnapshot.OrderInput, Integer> entry
                    : orders.entrySet()) {
                CareerOrderBookQueryHistorySnapshot.OrderInput row = entry.getKey();
                int index = entry.getValue();
                orderIds[index] = requiredIndex(strings, row.id(), "string");
                orderSequences[index] = row.sequence();
                orderTraderTypes[index] = requiredIndex(strings, row.traderType(), "string");
                orderDisplays[index] = requiredIndex(strings, row.traderDisplayName(), "string");
                orderSides[index] = (byte) sideCode(row.side());
                orderTypes[index] = (byte) orderTypeCode(row.orderType());
                orderStatuses[index] = (byte) orderStatusCode(row.status());
                orderPrices[index] = Double.doubleToRawLongBits(row.price());
                orderOriginal[index] = row.originalVolume();
                orderRemaining[index] = row.remainingVolume();
                orderTimestamps[index] = row.timestamp();
                orderLogicalTicks[index] = row.logicalPlacementTick();
                orderSimulation[index] = (byte) (row.simulation() ? 1 : 0);
            }

            int[] vectorOffsets = new int[vectorCount + 1];
            int[] resultOrderIndexes = new int[resultIndexesCount];
            int resultCursor = 0;
            for (Map.Entry<List<CareerOrderBookQueryHistorySnapshot.OrderInput>, Integer> entry
                    : vectors.entrySet()) {
                int vector = entry.getValue();
                vectorOffsets[vector] = resultCursor;
                for (CareerOrderBookQueryHistorySnapshot.OrderInput order : entry.getKey()) {
                    resultOrderIndexes[resultCursor++] = requiredIndex(orders, order, "order");
                }
            }
            vectorOffsets[vectorCount] = resultCursor;

            int[] stringOffsets = new int[stringsCount + 1];
            byte[] stringUtf8 = new byte[stringBytes];
            int stringCursor = 0;
            for (Map.Entry<String, Integer> entry : strings.entrySet()) {
                stringOffsets[entry.getValue()] = stringCursor;
                byte[] encoded = strictUtf8(entry.getKey());
                System.arraycopy(encoded, 0, stringUtf8, stringCursor, encoded.length);
                stringCursor = Math.addExact(stringCursor, encoded.length);
            }
            stringOffsets[stringsCount] = stringCursor;

            return new CareerOrderBookQueryHistorySoA(passStamps, passFirst, passConsumers,
                    passManifestIds, manifestOffsets, manifestKinds, consumerPasses,
                    consumerOrdinals, consumerFirstQueries, consumerLastQueries,
                    consumerPayloadIds, consumerDays, consumerPhases, consumerTicks,
                    consumerEpochs, consumerSimulationTicks, consumerKinds, consumerProfiles,
                    consumerCapacities, consumerQueryCounts, queryConsumers, queryOrdinals,
                    queryQuoteSequences, queryPayloadIds, queryKinds, querySides, queryLimits,
                    queryPredicateBits, queryToleranceBits, queryTraderTypes, queryCallsites,
                    queryVectors, queryInts, orderIds, orderSequences, orderTraderTypes,
                    orderDisplays, orderSides, orderTypes, orderStatuses, orderPrices,
                    orderOriginal, orderRemaining, orderTimestamps, orderLogicalTicks,
                    orderSimulation, vectorOffsets, resultOrderIndexes, stringOffsets, stringUtf8);
        }
    }

    /** Bounds source compaction before occurrence, vector, or SoA tables are allocated. */
    static long preflightSource(List<CareerOrderBookQueryHistorySnapshot.PassRecord> passes,
            List<CareerOrderBookQueryHistorySnapshot.ConsumerRecord> consumers,
            List<CareerOrderBookQueryHistorySnapshot.QueryRecord> queries) {
        Objects.requireNonNull(passes, "passes");
        Objects.requireNonNull(consumers, "consumers");
        Objects.requireNonNull(queries, "queries");
        SourcePreflightBudget scratch = new SourcePreflightBudget();
        BudgetedSet<String> uniqueStrings = new BudgetedSet<>(scratch);
        BudgetedSet<CareerOrderBookQueryHistorySnapshot.OrderInput> uniqueOrders =
                new BudgetedSet<>(scratch);
        BudgetedSet<List<CareerOrderBookQueryHistorySnapshot.OrderInput>> uniqueVectors =
                new BudgetedSet<>(scratch);
        int manifestKindCount = 0;
        for (CareerOrderBookQueryHistorySnapshot.PassRecord pass : passes) {
            manifestKindCount = Math.addExact(manifestKindCount,
                    pass.expectedConsumerKinds().size());
            for (String kind : pass.expectedConsumerKinds()) uniqueStrings.add(kind);
        }
        for (CareerOrderBookQueryHistorySnapshot.ConsumerRecord consumer : consumers) {
            uniqueStrings.add(consumer.consumerKind());
            uniqueStrings.add(consumer.sourceProfile());
        }
        long resultIndexCount = 0L;
        for (CareerOrderBookQueryHistorySnapshot.QueryRecord query : queries) {
            uniqueStrings.add(query.traderType());
            uniqueStrings.add(query.callsite());
            List<CareerOrderBookQueryHistorySnapshot.OrderInput> returned =
                    query.returnedOrders();
            uniqueVectors.add(returned);
            for (CareerOrderBookQueryHistorySnapshot.OrderInput order : returned) {
                uniqueOrders.add(order);
                uniqueStrings.add(order.id());
                uniqueStrings.add(order.traderType());
                uniqueStrings.add(order.traderDisplayName());
            }
        }
        for (List<CareerOrderBookQueryHistorySnapshot.OrderInput> vector : uniqueVectors.values()) {
            resultIndexCount = Math.addExact(resultIndexCount, vector.size());
            if (resultIndexCount > Integer.MAX_VALUE) {
                throw new IllegalArgumentException("Career query-history result index count is invalid");
            }
        }
        long stringBytes = 0L;
        for (String value : uniqueStrings.values()) {
            int byteCount = strictUtf8Length(value);
            if (byteCount > 1_048_576) {
                throw new IllegalArgumentException("Career query-history text is too long");
            }
            stringBytes = Math.addExact(stringBytes, byteCount);
        }
        if (passes.size() > Integer.MAX_VALUE || consumers.size() > Integer.MAX_VALUE
                || queries.size() > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Career query-history source count is invalid");
        }
        long arrays = estimateDecodedBytes(passes.size(), passes.size(), manifestKindCount,
                consumers.size(), consumers.size(), queries.size(), queries.size(),
                uniqueOrders.size(), uniqueVectors.size(), (int) resultIndexCount,
                uniqueStrings.size(), Math.toIntExact(stringBytes));
        long total = add(arrays, scratch.chargedBytes());
        if (total == Long.MAX_VALUE || total > MAX_DECODED_BYTES) {
            throw new IllegalArgumentException("Career query-history source exceeds decoded budget");
        }
        return arrays;
    }

    private static int strictUtf8Length(String value) {
        int bytes = 0;
        for (int index = 0; index < value.length(); index++) {
            char current = value.charAt(index);
            if (current <= 0x7f) {
                bytes = Math.addExact(bytes, 1);
            } else if (current <= 0x7ff) {
                bytes = Math.addExact(bytes, 2);
            } else if (Character.isHighSurrogate(current)) {
                if (index + 1 >= value.length()
                        || !Character.isLowSurrogate(value.charAt(index + 1))) {
                    throw new IllegalArgumentException("Career query-history text is malformed");
                }
                bytes = Math.addExact(bytes, 4);
                index++;
            } else if (Character.isLowSurrogate(current)) {
                throw new IllegalArgumentException("Career query-history text is malformed");
            } else {
                bytes = Math.addExact(bytes, 3);
            }
        }
        return bytes;
    }

    private static final class SourcePreflightBudget {
        private long charged = 192L;

        private long projectedSetCharge(int oldSize, int oldCapacity, int newSize) {
            int capacity = oldCapacity == 0 ? 16 : oldCapacity;
            while (newSize > (int) (capacity * 0.75)) {
                if (capacity >= 1 << 30) return Long.MAX_VALUE;
                capacity <<= 1;
            }
            long entryBytes = add(array(newSize, 8), 64L * newSize);
            long tableBytes = array(capacity, 8);
            long steady = add(entryBytes, tableBytes);
            long resizeOverlap = oldCapacity > 0 && capacity > oldCapacity
                    ? array(oldCapacity, 8) : 0L;
            return add(steady, resizeOverlap);
        }

        private void replaceSetCharge(long oldCharge, long newCharge) {
            if (newCharge == Long.MAX_VALUE || charged < oldCharge
                    || charged - oldCharge > MAX_DECODED_BYTES - newCharge) {
                throw new IllegalArgumentException(
                        "Career query-history source preflight exceeds decoded budget");
            }
            charged = charged - oldCharge + newCharge;
        }

        long chargedBytes() { return charged; }
    }

    private static final class BudgetedSet<T> {
        private final SourcePreflightBudget budget;
        private final HashSet<T> values = new HashSet<>();
        private long charged;
        private int capacity;

        private BudgetedSet(SourcePreflightBudget budget) { this.budget = budget; }

        void add(T value) {
            Objects.requireNonNull(value, "source value");
            if (values.contains(value)) return;
            int nextSize = Math.addExact(values.size(), 1);
            long projected = budget.projectedSetCharge(values.size(), capacity, nextSize);
            budget.replaceSetCharge(charged, projected);
            values.add(value);
            if (capacity == 0) capacity = 16;
            while (nextSize > (int) (capacity * 0.75)) capacity <<= 1;
            charged = projected;
        }

        int size() { return values.size(); }
        Iterable<T> values() { return values; }
    }

    private void validateColumnLengths() {
        requireLength(passStamps.length, passFirstConsumers.length, passConsumerCounts.length,
                passManifestIndexes.length);
        requireLength(consumerPassStamps.length, consumerOrdinals.length,
                consumerFirstQueries.length, consumerLastQueries.length,
                consumerPayloadIndexes.length);
        requireLength(consumerDays.length, consumerPhases.length, consumerTradingTicks.length,
                consumerPhaseEpochs.length, consumerSimulationTicks.length,
                consumerKindStringIds.length, consumerProfileStringIds.length,
                consumerReservedCapacities.length, consumerQueryCounts.length);
        requireLength(queryConsumerSequences.length, queryOrdinals.length,
                queryQuoteDepthSequences.length, queryPayloadIndexes.length);
        requireLength(queryKinds.length, querySides.length, queryCountLimits.length,
                queryPredicatePriceBits.length, queryToleranceBits.length,
                queryTraderTypeStringIds.length, queryCallsiteStringIds.length,
                queryResultVectorIndexes.length, queryIntResults.length);
        requireLength(orderIdStringIds.length, orderSequences.length,
                orderTraderTypeStringIds.length, orderDisplayNameStringIds.length,
                orderSides.length, orderTypes.length, orderStatuses.length,
                orderPriceBits.length, orderOriginalVolumes.length,
                orderRemainingVolumes.length, orderTimestamps.length,
                orderLogicalPlacementTicks.length, orderSimulation.length);
        if (manifestOffsets.length == 0 || manifestOffsets[0] != 0
                || manifestOffsets[manifestOffsets.length - 1] != manifestKindStringIds.length
                || resultVectorOffsets.length == 0 || resultVectorOffsets[0] != 0
                || resultVectorOffsets[resultVectorOffsets.length - 1]
                        != resultOrderIndexes.length
                || stringOffsets.length == 0 || stringOffsets[0] != 0
                || stringOffsets[stringOffsets.length - 1] != stringUtf8.length) {
            throw new IllegalArgumentException("Career query-history offsets are invalid");
        }
        requireMonotonic(manifestOffsets);
        requireMonotonic(resultVectorOffsets);
        requireMonotonic(stringOffsets);
        for (int index = 0; index < passManifestIndexes.length; index++) {
            if (passManifestIndexes[index] < 0 || passManifestIndexes[index] >= manifestCount()) {
                throw new IllegalArgumentException("Career query-history pass manifest reference is invalid");
            }
        }
        for (int index : consumerPayloadIndexes) {
            if (index < 0 || index >= consumerPayloadCount()) {
                throw new IllegalArgumentException("Career query-history consumer reference is invalid");
            }
        }
        for (int index : queryPayloadIndexes) {
            if (index < 0 || index >= queryPayloadCount()) {
                throw new IllegalArgumentException("Career query-history query reference is invalid");
            }
        }
        for (int index : queryResultVectorIndexes) {
            if (index < 0 || index >= vectorCount()) {
                throw new IllegalArgumentException("Career query-history result vector reference is invalid");
            }
        }
        for (int index : resultOrderIndexes) {
            if (index < 0 || index >= orderCount()) {
                throw new IllegalArgumentException("Career query-history order reference is invalid");
            }
        }
        for (int value : manifestKindStringIds) requireStringId(value);
        for (int value : consumerKindStringIds) requireStringId(value);
        for (int value : consumerProfileStringIds) requireStringId(value);
        for (int value : queryTraderTypeStringIds) requireStringId(value);
        for (int value : queryCallsiteStringIds) requireStringId(value);
        for (int value : orderIdStringIds) requireStringId(value);
        for (int value : orderTraderTypeStringIds) requireStringId(value);
        for (int value : orderDisplayNameStringIds) requireStringId(value);
        for (int value : consumerPhases) phase(value);
        for (int value : queryKinds) queryKind(value);
        for (int value : querySides) side(value);
        for (int value : orderSides) side(value);
        for (int value : orderTypes) orderType(value);
        for (int value : orderStatuses) orderStatus(value);
        for (byte value : orderSimulation) {
            if (value != 0 && value != 1) {
                throw new IllegalArgumentException("Career query-history boolean is invalid");
            }
        }
    }

    void validateCanonical() {
        int largest = Math.max(Math.max(manifestCount(), consumerPayloadCount()),
                Math.max(Math.max(orderCount(), vectorCount()),
                        Math.max(queryPayloadCount(), stringCount())));
        int[] hashSlots = new int[nextPowerOfTwo(Math.max(2L, (long) largest * 2L))];
        int[] seen = new int[largest];
        requireUnique(stringCount(), hashSlots, this::stringHash, this::sameString,
                "Career query-history string table is not canonical");
        requireUnique(manifestCount(), hashSlots, this::manifestHash, this::sameManifest,
                "Career OrderBook pass manifest table is not canonical");
        requireUnique(consumerPayloadCount(), hashSlots, this::consumerPayloadHash,
                this::sameConsumerPayload,
                "Career OrderBook consumer table is not canonical");
        requireUnique(orderCount(), hashSlots, this::orderHash, this::sameOrder,
                "Career OrderBook order table is not canonical");
        requireUnique(vectorCount(), hashSlots, this::vectorHash, this::sameVector,
                "Career OrderBook result table is not canonical");
        requireUnique(queryPayloadCount(), hashSlots, this::queryPayloadHash,
                this::sameQueryPayload,
                "Career OrderBook query table is not canonical");

        Arrays.fill(seen, -1);
        int nextString = 0;
        for (int stringId : manifestKindStringIds) {
            nextString = requireFirstStringUse(seen, stringId, nextString);
        }
        for (int row = 0; row < consumerPayloadCount(); row++) {
            nextString = requireFirstStringUse(seen, consumerKindStringIds[row], nextString);
            nextString = requireFirstStringUse(seen, consumerProfileStringIds[row], nextString);
        }
        for (int row = 0; row < orderCount(); row++) {
            nextString = requireFirstStringUse(seen, orderIdStringIds[row], nextString);
            nextString = requireFirstStringUse(seen, orderTraderTypeStringIds[row], nextString);
            nextString = requireFirstStringUse(seen, orderDisplayNameStringIds[row], nextString);
        }
        for (int row = 0; row < queryPayloadCount(); row++) {
            nextString = requireFirstStringUse(seen, queryTraderTypeStringIds[row], nextString);
            nextString = requireFirstStringUse(seen, queryCallsiteStringIds[row], nextString);
        }
        if (nextString != stringCount()) {
            throw new IllegalArgumentException("Career OrderBook string table has orphan rows");
        }

        Arrays.fill(seen, -1);
        int nextManifest = 0;
        for (int row = 0; row < passCount(); row++) {
            int manifest = passManifestIndexes[row];
            if (manifestOffsets[manifest + 1] - manifestOffsets[manifest]
                    != passConsumerCounts[row]) {
                throw new IllegalArgumentException("Career OrderBook pass manifest count differs");
            }
            if (seen[manifest] == -1) {
                if (manifest != nextManifest++) {
                    throw new IllegalArgumentException("Career OrderBook pass manifest order is non-canonical");
                }
                seen[manifest] = row;
            }
        }
        if (nextManifest != manifestCount()) {
            throw new IllegalArgumentException("Career OrderBook pass manifest table has orphan rows");
        }
        Arrays.fill(seen, -1);
        int nextConsumerPayload = 0;
        for (int payload : consumerPayloadIndexes) {
            if (seen[payload] == -1) {
                if (payload != nextConsumerPayload++) {
                    throw new IllegalArgumentException("Career OrderBook consumer table order is non-canonical");
                }
                seen[payload] = 0;
            }
        }
        if (nextConsumerPayload != consumerPayloadCount()) {
            throw new IllegalArgumentException("Career OrderBook consumer table has orphan rows");
        }
        Arrays.fill(seen, -1);
        int nextOrder = 0;
        int nextPayload = 0;
        for (int payload : queryPayloadIndexes) {
            if (seen[payload] == -1) {
                if (payload != nextPayload++) {
                    throw new IllegalArgumentException("Career OrderBook query table order is non-canonical");
                }
                seen[payload] = 0;
            }
        }
        if (nextPayload != queryPayloadCount()) {
            throw new IllegalArgumentException("Career OrderBook query table has orphan rows");
        }
        Arrays.fill(seen, -1);
        int nextVector = 0;
        for (int payload : queryPayloadIndexes) {
            int vector = queryResultVectorIndexes[payload];
            if (seen[vector] == -1) {
                if (vector != nextVector++) {
                    throw new IllegalArgumentException("Career OrderBook result table order is non-canonical");
                }
                seen[vector] = 0;
            }
        }
        if (nextVector != vectorCount()) {
            throw new IllegalArgumentException("Career OrderBook result table has orphan rows");
        }
        Arrays.fill(seen, -1);
        for (int vector = 0; vector < vectorCount(); vector++) {
            for (int item = resultVectorOffsets[vector];
                    item < resultVectorOffsets[vector + 1]; item++) {
                int order = resultOrderIndexes[item];
                if (seen[order] == -1) {
                    if (order != nextOrder++) {
                        throw new IllegalArgumentException("Career OrderBook order table order is non-canonical");
                    }
                    seen[order] = 0;
                }
            }
        }
        if (nextOrder != orderCount()) {
            throw new IllegalArgumentException("Career OrderBook compact table has orphan rows");
        }
    }

    private static int requireFirstStringUse(int[] seen, int stringId, int nextString) {
        if (seen[stringId] == -1) {
            if (stringId != nextString++) {
                throw new IllegalArgumentException("Career OrderBook string table order is non-canonical");
            }
            seen[stringId] = 0;
        }
        return nextString;
    }

    private int stringCount() { return stringOffsets.length - 1; }

    private static void requireUnique(int count, int[] slots, IntHash hash,
            IntEquality equality, String message) {
        Arrays.fill(slots, 0);
        int mask = slots.length - 1;
        for (int row = 0; row < count; row++) {
            int slot = hash.hash(row) & mask;
            while (slots[slot] != 0) {
                if (equality.same(row, slots[slot] - 1)) {
                    throw new IllegalArgumentException(message);
                }
                slot = (slot + 1) & mask;
            }
            slots[slot] = row + 1;
        }
    }

    @FunctionalInterface private interface IntHash { int hash(int row); }
    @FunctionalInterface private interface IntEquality { boolean same(int left, int right); }

    private int stringHash(int row) {
        int hash = 1;
        for (int i = stringOffsets[row]; i < stringOffsets[row + 1]; i++) {
            hash = 31 * hash + stringUtf8[i];
        }
        return hash;
    }

    private boolean sameString(int left, int right) {
        int leftLength = stringOffsets[left + 1] - stringOffsets[left];
        int rightLength = stringOffsets[right + 1] - stringOffsets[right];
        return leftLength == rightLength && rangeEquals(stringUtf8, stringOffsets[left],
                stringOffsets[right], leftLength);
    }

    private int manifestHash(int row) {
        int hash = 1;
        for (int i = manifestOffsets[row]; i < manifestOffsets[row + 1]; i++) {
            hash = 31 * hash + manifestKindStringIds[i];
        }
        return hash;
    }

    private boolean sameManifest(int left, int right) {
        int leftStart = manifestOffsets[left];
        int leftLength = manifestOffsets[left + 1] - leftStart;
        int rightStart = manifestOffsets[right];
        if (leftLength != manifestOffsets[right + 1] - rightStart) return false;
        for (int i = 0; i < leftLength; i++) {
            if (manifestKindStringIds[leftStart + i]
                    != manifestKindStringIds[rightStart + i]) return false;
        }
        return true;
    }

    private int consumerPayloadHash(int row) {
        int hash = 1;
        hash = 31 * hash + consumerDays[row];
        hash = 31 * hash + consumerPhases[row];
        hash = 31 * hash + consumerTradingTicks[row];
        hash = 31 * hash + Long.hashCode(consumerPhaseEpochs[row]);
        hash = 31 * hash + consumerSimulationTicks[row];
        hash = 31 * hash + consumerKindStringIds[row];
        hash = 31 * hash + consumerProfileStringIds[row];
        hash = 31 * hash + consumerReservedCapacities[row];
        return 31 * hash + consumerQueryCounts[row];
    }

    private boolean sameConsumerPayload(int a, int b) {
        return consumerDays[a] == consumerDays[b] && consumerPhases[a] == consumerPhases[b]
                && consumerTradingTicks[a] == consumerTradingTicks[b]
                && consumerPhaseEpochs[a] == consumerPhaseEpochs[b]
                && consumerSimulationTicks[a] == consumerSimulationTicks[b]
                && consumerKindStringIds[a] == consumerKindStringIds[b]
                && consumerProfileStringIds[a] == consumerProfileStringIds[b]
                && consumerReservedCapacities[a] == consumerReservedCapacities[b]
                && consumerQueryCounts[a] == consumerQueryCounts[b];
    }

    private int orderHash(int row) {
        int hash = 1;
        hash = 31 * hash + orderIdStringIds[row];
        hash = 31 * hash + Long.hashCode(orderSequences[row]);
        hash = 31 * hash + orderTraderTypeStringIds[row];
        hash = 31 * hash + orderDisplayNameStringIds[row];
        hash = 31 * hash + orderSides[row];
        hash = 31 * hash + orderTypes[row];
        hash = 31 * hash + orderStatuses[row];
        hash = 31 * hash + Long.hashCode(orderPriceBits[row]);
        hash = 31 * hash + orderOriginalVolumes[row];
        hash = 31 * hash + orderRemainingVolumes[row];
        hash = 31 * hash + Long.hashCode(orderTimestamps[row]);
        hash = 31 * hash + Long.hashCode(orderLogicalPlacementTicks[row]);
        return 31 * hash + orderSimulation[row];
    }

    private boolean sameOrder(int a, int b) {
        return orderIdStringIds[a] == orderIdStringIds[b]
                && orderSequences[a] == orderSequences[b]
                && orderTraderTypeStringIds[a] == orderTraderTypeStringIds[b]
                && orderDisplayNameStringIds[a] == orderDisplayNameStringIds[b]
                && orderSides[a] == orderSides[b] && orderTypes[a] == orderTypes[b]
                && orderStatuses[a] == orderStatuses[b]
                && orderPriceBits[a] == orderPriceBits[b]
                && orderOriginalVolumes[a] == orderOriginalVolumes[b]
                && orderRemainingVolumes[a] == orderRemainingVolumes[b]
                && orderTimestamps[a] == orderTimestamps[b]
                && orderLogicalPlacementTicks[a] == orderLogicalPlacementTicks[b]
                && orderSimulation[a] == orderSimulation[b];
    }

    private int vectorHash(int row) {
        int hash = 1;
        for (int i = resultVectorOffsets[row]; i < resultVectorOffsets[row + 1]; i++) {
            hash = 31 * hash + resultOrderIndexes[i];
        }
        return hash;
    }

    private boolean sameVector(int a, int b) {
        int left = resultVectorOffsets[a];
        int right = resultVectorOffsets[b];
        int leftLength = resultVectorOffsets[a + 1] - left;
        if (leftLength != resultVectorOffsets[b + 1] - right) return false;
        return rangeEquals(resultOrderIndexes, left, right, leftLength);
    }

    private int queryPayloadHash(int row) {
        int hash = 1;
        hash = 31 * hash + queryKinds[row];
        hash = 31 * hash + querySides[row];
        hash = 31 * hash + queryCountLimits[row];
        hash = 31 * hash + Long.hashCode(queryPredicatePriceBits[row]);
        hash = 31 * hash + Long.hashCode(queryToleranceBits[row]);
        hash = 31 * hash + queryTraderTypeStringIds[row];
        hash = 31 * hash + queryCallsiteStringIds[row];
        hash = 31 * hash + queryResultVectorIndexes[row];
        return 31 * hash + queryIntResults[row];
    }

    private boolean sameQueryPayload(int a, int b) {
        return queryKinds[a] == queryKinds[b] && querySides[a] == querySides[b]
                && queryCountLimits[a] == queryCountLimits[b]
                && queryPredicatePriceBits[a] == queryPredicatePriceBits[b]
                && queryToleranceBits[a] == queryToleranceBits[b]
                && queryTraderTypeStringIds[a] == queryTraderTypeStringIds[b]
                && queryCallsiteStringIds[a] == queryCallsiteStringIds[b]
                && queryResultVectorIndexes[a] == queryResultVectorIndexes[b]
                && queryIntResults[a] == queryIntResults[b];
    }

    private static boolean rangeEquals(int[] values, int left, int right, int length) {
        for (int i = 0; i < length; i++) if (values[left + i] != values[right + i]) return false;
        return true;
    }

    private static boolean rangeEquals(byte[] values, int left, int right, int length) {
        for (int i = 0; i < length; i++) if (values[left + i] != values[right + i]) return false;
        return true;
    }

    record EstimatedCostBreakdown(long fixedOverheadBytes,
            long primitiveColumnsAndStringBlobBytes,
            long decodedStringViewBytes,
            long canonicalLookupBytes,
            long requiredScratchBytes,
            long totalBytes) { }

    long estimatedBytes() {
        return estimatedCostBreakdown().totalBytes();
    }

    EstimatedCostBreakdown estimatedCostBreakdown() {
        long columns = 0L;
        columns = add(columns, array(passStamps.length, Long.BYTES));
        columns = add(columns, array(passFirstConsumers.length, Integer.BYTES));
        columns = add(columns, array(passConsumerCounts.length, Integer.BYTES));
        columns = add(columns, array(passManifestIndexes.length, Integer.BYTES));
        columns = add(columns, array(manifestOffsets.length, Integer.BYTES));
        columns = add(columns, array(manifestKindStringIds.length, Integer.BYTES));
        columns = add(columns, array(consumerPassStamps.length, Long.BYTES));
        columns = add(columns, array(consumerOrdinals.length, Integer.BYTES));
        columns = add(columns, array(consumerFirstQueries.length, Long.BYTES));
        columns = add(columns, array(consumerLastQueries.length, Long.BYTES));
        columns = add(columns, array(consumerPayloadIndexes.length, Integer.BYTES));
        columns = add(columns, array(consumerDays.length, Integer.BYTES));
        columns = add(columns, array(consumerPhases.length, Byte.BYTES));
        columns = add(columns, array(consumerTradingTicks.length, Integer.BYTES));
        columns = add(columns, array(consumerPhaseEpochs.length, Long.BYTES));
        columns = add(columns, array(consumerSimulationTicks.length, Integer.BYTES));
        columns = add(columns, array(consumerKindStringIds.length, Integer.BYTES));
        columns = add(columns, array(consumerProfileStringIds.length, Integer.BYTES));
        columns = add(columns, array(consumerReservedCapacities.length, Integer.BYTES));
        columns = add(columns, array(consumerQueryCounts.length, Integer.BYTES));
        columns = add(columns, array(queryConsumerSequences.length, Long.BYTES));
        columns = add(columns, array(queryOrdinals.length, Integer.BYTES));
        columns = add(columns, array(queryQuoteDepthSequences.length, Long.BYTES));
        columns = add(columns, array(queryPayloadIndexes.length, Integer.BYTES));
        columns = add(columns, array(queryKinds.length, Byte.BYTES));
        columns = add(columns, array(querySides.length, Byte.BYTES));
        columns = add(columns, array(queryCountLimits.length, Integer.BYTES));
        columns = add(columns, array(queryPredicatePriceBits.length, Long.BYTES));
        columns = add(columns, array(queryToleranceBits.length, Long.BYTES));
        columns = add(columns, array(queryTraderTypeStringIds.length, Integer.BYTES));
        columns = add(columns, array(queryCallsiteStringIds.length, Integer.BYTES));
        columns = add(columns, array(queryResultVectorIndexes.length, Integer.BYTES));
        columns = add(columns, array(queryIntResults.length, Integer.BYTES));
        columns = add(columns, array(orderIdStringIds.length, Integer.BYTES));
        columns = add(columns, array(orderSequences.length, Long.BYTES));
        columns = add(columns, array(orderTraderTypeStringIds.length, Integer.BYTES));
        columns = add(columns, array(orderDisplayNameStringIds.length, Integer.BYTES));
        columns = add(columns, array(orderSides.length, Byte.BYTES));
        columns = add(columns, array(orderTypes.length, Byte.BYTES));
        columns = add(columns, array(orderStatuses.length, Byte.BYTES));
        columns = add(columns, array(orderPriceBits.length, Long.BYTES));
        columns = add(columns, array(orderOriginalVolumes.length, Integer.BYTES));
        columns = add(columns, array(orderRemainingVolumes.length, Integer.BYTES));
        columns = add(columns, array(orderTimestamps.length, Long.BYTES));
        columns = add(columns, array(orderLogicalPlacementTicks.length, Long.BYTES));
        columns = add(columns, array(orderSimulation.length, Byte.BYTES));
        columns = add(columns, array(resultVectorOffsets.length, Integer.BYTES));
        columns = add(columns, array(resultOrderIndexes.length, Integer.BYTES));
        columns = add(columns, array(stringOffsets.length, Integer.BYTES));
        columns = add(columns, array(stringUtf8.length, Byte.BYTES));

        long stringViews = array(stringOffsets.length - 1L, Long.BYTES);
        stringViews = add(stringViews, 64L * (stringOffsets.length - 1L)
                + 2L * stringUtf8.length);

        long lookups = array(orderIdStringIds.length, Long.BYTES);
        lookups = add(lookups, 96L * orderIdStringIds.length);
        lookups = add(lookups, array(resultVectorOffsets.length - 1L, Long.BYTES));
        lookups = add(lookups, 128L + 64L * (resultVectorOffsets.length - 1L));
        lookups = add(lookups, array(manifestOffsets.length - 1L, Long.BYTES));
        lookups = add(lookups, array(manifestKindStringIds.length, Long.BYTES));
        lookups = add(lookups, 48L * (manifestOffsets.length - 1L));

        long largestTable = Math.max(Math.max(queryKinds.length, queryResultVectorIndexes.length),
                Math.max(Math.max(orderIdStringIds.length, consumerDays.length),
                        Math.max(manifestOffsets.length - 1L, stringOffsets.length - 1L)));
        long scratch = array(nextPowerOfTwo(Math.max(2L, largestTable * 2L)),
                Integer.BYTES);
        long seenRows = Math.max(Math.max(orderIdStringIds.length,
                resultVectorOffsets.length - 1L), Math.max(queryResultVectorIndexes.length,
                Math.max(manifestOffsets.length - 1L,
                        Math.max(consumerDays.length, stringOffsets.length - 1L))));
        scratch = add(scratch, array(Math.max(1L, seenRows), Integer.BYTES));
        scratch = add(scratch, 2L * 1_048_576L);

        long fixed = 4_096L;
        long total = add(fixed, columns);
        total = add(total, stringViews);
        total = add(total, lookups);
        total = add(total, scratch);
        return new EstimatedCostBreakdown(fixed, columns, stringViews, lookups, scratch, total);
    }

    static long estimateDecodedBytes(int passes, int manifests, int manifestKinds,
            int consumers, int consumerPayloads, int queries, int queryPayloads,
            int orders, int vectors, int resultIndexes, int strings, int stringBytes) {
        long largest = Math.max(Math.max(manifests, consumerPayloads),
                Math.max(Math.max(orders, vectors), Math.max(queryPayloads, strings)));
        long estimate = 4_096L;
        estimate = add(estimate, array(passes, Long.BYTES));
        for (int i = 0; i < 3; i++) estimate = add(estimate, array(passes, Integer.BYTES));
        estimate = add(estimate, array((long) manifests + 1L, Integer.BYTES));
        estimate = add(estimate, array(manifestKinds, Integer.BYTES));
        for (int i = 0; i < 3; i++) estimate = add(estimate, array(consumers, Long.BYTES));
        for (int i = 0; i < 2; i++) estimate = add(estimate, array(consumers, Integer.BYTES));
        estimate = add(estimate, array(consumerPayloads, Long.BYTES));
        for (int i = 0; i < 7; i++) {
            estimate = add(estimate, array(consumerPayloads, Integer.BYTES));
        }
        estimate = add(estimate, array(consumerPayloads, Byte.BYTES));
        for (int i = 0; i < 2; i++) {
            estimate = add(estimate, array(queries, Long.BYTES));
            estimate = add(estimate, array(queries, Integer.BYTES));
        }
        for (int i = 0; i < 2; i++) {
            estimate = add(estimate, array(queryPayloads, Long.BYTES));
        }
        for (int i = 0; i < 5; i++) {
            estimate = add(estimate, array(queryPayloads, Integer.BYTES));
        }
        for (int i = 0; i < 2; i++) {
            estimate = add(estimate, array(queryPayloads, Byte.BYTES));
        }
        for (int i = 0; i < 4; i++) estimate = add(estimate, array(orders, Long.BYTES));
        for (int i = 0; i < 5; i++) estimate = add(estimate, array(orders, Integer.BYTES));
        for (int i = 0; i < 3; i++) estimate = add(estimate, array(orders, Byte.BYTES));
        estimate = add(estimate, array(orders, Byte.BYTES));
        estimate = add(estimate, array((long) vectors + 1L, Integer.BYTES));
        estimate = add(estimate, array(resultIndexes, Integer.BYTES));
        estimate = add(estimate, array((long) strings + 1L, Integer.BYTES));
        estimate = add(estimate, array(stringBytes, Byte.BYTES));
        estimate = add(estimate, array(strings, Long.BYTES));
        estimate = add(estimate, 64L * strings + 2L * stringBytes);
        estimate = add(estimate, array(orders, Long.BYTES));
        estimate = add(estimate, 96L * orders);
        estimate = add(estimate, array(vectors, Long.BYTES));
        estimate = add(estimate, 128L + 64L * vectors);
        estimate = add(estimate, array(manifests, Long.BYTES));
        estimate = add(estimate, array(manifestKinds, Long.BYTES));
        estimate = add(estimate, 48L * manifests);
        estimate = add(estimate, array(nextPowerOfTwo(Math.max(2L, largest * 2L)),
                Integer.BYTES));
        estimate = add(estimate, array(Math.max(1L, largest), Integer.BYTES));
        return add(estimate, 2L * 1_048_576L);
    }

    int passCount() { return passStamps.length; }
    int manifestCount() { return manifestOffsets.length - 1; }
    int consumerCount() { return consumerPassStamps.length; }
    int consumerPayloadCount() { return consumerDays.length; }
    int queryCount() { return queryConsumerSequences.length; }
    int orderCount() { return orderIdStringIds.length; }
    int vectorCount() { return resultVectorOffsets.length - 1; }
    int queryPayloadCount() { return queryKinds.length; }

    String string(int id) {
        requireStringId(id);
        String cached = decodedStrings.get(id);
        if (cached != null) return cached;
        String decoded = new String(stringUtf8, stringOffsets[id],
                stringOffsets[id + 1] - stringOffsets[id], StandardCharsets.UTF_8);
        if (decodedStrings.compareAndSet(id, null, decoded)) return decoded;
        return decodedStrings.get(id);
    }

    CareerOrderBookQueryHistorySnapshot.PassOccurrence pass(int index) {
        return new CareerOrderBookQueryHistorySnapshot.PassOccurrence(index,
                passStamps[index], passFirstConsumers[index], passConsumerCounts[index],
                passManifestIndexes[index]);
    }

    CareerOrderBookQueryHistorySnapshot.PassManifest manifest(int index) {
        int start = manifestOffsets[index];
        int end = manifestOffsets[index + 1];
        List<String> kinds = new AbstractList<>() {
            @Override public String get(int item) { return string(manifestKindStringIds[start + item]); }
            @Override public int size() { return end - start; }
        };
        return new CareerOrderBookQueryHistorySnapshot.PassManifest(kinds);
    }

    CareerOrderBookQueryHistorySnapshot.ConsumerOccurrence consumerOccurrence(int index) {
        return new CareerOrderBookQueryHistorySnapshot.ConsumerOccurrence(index,
                consumerPassStamps[index], consumerOrdinals[index],
                consumerFirstQueries[index], consumerLastQueries[index],
                consumerPayloadIndexes[index]);
    }

    CareerOrderBookQueryHistorySnapshot.ConsumerPayload consumerPayload(int index) {
        return new CareerOrderBookQueryHistorySnapshot.ConsumerPayload(
                new CareerPublicActivityLifecycleStamp(consumerDays[index],
                        phase(consumerPhases[index]), consumerTradingTicks[index],
                        consumerPhaseEpochs[index], consumerSimulationTicks[index]),
                string(consumerKindStringIds[index]), string(consumerProfileStringIds[index]),
                consumerReservedCapacities[index], consumerQueryCounts[index]);
    }

    CareerOrderBookQueryHistorySnapshot.QueryOccurrence queryOccurrence(int index) {
        return new CareerOrderBookQueryHistorySnapshot.QueryOccurrence(index,
                queryConsumerSequences[index], queryOrdinals[index],
                queryQuoteDepthSequences[index], queryPayloadIndexes[index]);
    }

    CareerOrderBookQueryHistorySnapshot.QueryPayload queryPayload(int index) {
        return new CareerOrderBookQueryHistorySnapshot.QueryPayload(
                queryKind(queryKinds[index]), side(querySides[index]), queryCountLimits[index],
                queryPredicatePriceBits[index], queryToleranceBits[index],
                string(queryTraderTypeStringIds[index]), string(queryCallsiteStringIds[index]),
                queryResultVectorIndexes[index], queryIntResults[index]);
    }

    CareerOrderBookQueryHistorySnapshot.OrderInput order(int index) {
        if (orderSimulation[index] != 0 && orderSimulation[index] != 1) {
            throw new IllegalArgumentException("Career query-history boolean is invalid");
        }
        return new CareerOrderBookQueryHistorySnapshot.OrderInput(
                string(orderIdStringIds[index]), orderSequences[index],
                string(orderTraderTypeStringIds[index]), string(orderDisplayNameStringIds[index]),
                side(orderSides[index]), orderType(orderTypes[index]),
                orderStatus(orderStatuses[index]), Double.longBitsToDouble(orderPriceBits[index]),
                orderOriginalVolumes[index], orderRemainingVolumes[index],
                orderTimestamps[index], orderLogicalPlacementTicks[index],
                orderSimulation[index] == 1);
    }

    List<Integer> vectorIndexes(int vectorIndex) {
        int start = resultVectorOffsets[vectorIndex];
        int end = resultVectorOffsets[vectorIndex + 1];
        return new AbstractList<>() {
            @Override public Integer get(int item) { return resultOrderIndexes[start + item]; }
            @Override public int size() { return end - start; }
        };
    }

    boolean sameValues(CareerOrderBookQueryHistorySoA other) {
        return other != null
                && Arrays.equals(passStamps, other.passStamps)
                && Arrays.equals(passFirstConsumers, other.passFirstConsumers)
                && Arrays.equals(passConsumerCounts, other.passConsumerCounts)
                && Arrays.equals(passManifestIndexes, other.passManifestIndexes)
                && Arrays.equals(manifestOffsets, other.manifestOffsets)
                && Arrays.equals(manifestKindStringIds, other.manifestKindStringIds)
                && Arrays.equals(consumerPassStamps, other.consumerPassStamps)
                && Arrays.equals(consumerOrdinals, other.consumerOrdinals)
                && Arrays.equals(consumerFirstQueries, other.consumerFirstQueries)
                && Arrays.equals(consumerLastQueries, other.consumerLastQueries)
                && Arrays.equals(consumerPayloadIndexes, other.consumerPayloadIndexes)
                && Arrays.equals(consumerDays, other.consumerDays)
                && Arrays.equals(consumerPhases, other.consumerPhases)
                && Arrays.equals(consumerTradingTicks, other.consumerTradingTicks)
                && Arrays.equals(consumerPhaseEpochs, other.consumerPhaseEpochs)
                && Arrays.equals(consumerSimulationTicks, other.consumerSimulationTicks)
                && Arrays.equals(consumerKindStringIds, other.consumerKindStringIds)
                && Arrays.equals(consumerProfileStringIds, other.consumerProfileStringIds)
                && Arrays.equals(consumerReservedCapacities, other.consumerReservedCapacities)
                && Arrays.equals(consumerQueryCounts, other.consumerQueryCounts)
                && Arrays.equals(queryConsumerSequences, other.queryConsumerSequences)
                && Arrays.equals(queryOrdinals, other.queryOrdinals)
                && Arrays.equals(queryQuoteDepthSequences, other.queryQuoteDepthSequences)
                && Arrays.equals(queryPayloadIndexes, other.queryPayloadIndexes)
                && Arrays.equals(queryKinds, other.queryKinds)
                && Arrays.equals(querySides, other.querySides)
                && Arrays.equals(queryCountLimits, other.queryCountLimits)
                && Arrays.equals(queryPredicatePriceBits, other.queryPredicatePriceBits)
                && Arrays.equals(queryToleranceBits, other.queryToleranceBits)
                && Arrays.equals(queryTraderTypeStringIds, other.queryTraderTypeStringIds)
                && Arrays.equals(queryCallsiteStringIds, other.queryCallsiteStringIds)
                && Arrays.equals(queryResultVectorIndexes, other.queryResultVectorIndexes)
                && Arrays.equals(queryIntResults, other.queryIntResults)
                && Arrays.equals(orderIdStringIds, other.orderIdStringIds)
                && Arrays.equals(orderSequences, other.orderSequences)
                && Arrays.equals(orderTraderTypeStringIds, other.orderTraderTypeStringIds)
                && Arrays.equals(orderDisplayNameStringIds, other.orderDisplayNameStringIds)
                && Arrays.equals(orderSides, other.orderSides)
                && Arrays.equals(orderTypes, other.orderTypes)
                && Arrays.equals(orderStatuses, other.orderStatuses)
                && Arrays.equals(orderPriceBits, other.orderPriceBits)
                && Arrays.equals(orderOriginalVolumes, other.orderOriginalVolumes)
                && Arrays.equals(orderRemainingVolumes, other.orderRemainingVolumes)
                && Arrays.equals(orderTimestamps, other.orderTimestamps)
                && Arrays.equals(orderLogicalPlacementTicks, other.orderLogicalPlacementTicks)
                && Arrays.equals(orderSimulation, other.orderSimulation)
                && Arrays.equals(resultVectorOffsets, other.resultVectorOffsets)
                && Arrays.equals(resultOrderIndexes, other.resultOrderIndexes)
                && Arrays.equals(stringOffsets, other.stringOffsets)
                && Arrays.equals(stringUtf8, other.stringUtf8);
    }

    private void requireStringId(int id) {
        if (id < 0 || id >= stringOffsets.length - 1) {
            throw new IllegalArgumentException("Career query-history string reference is invalid");
        }
    }

    private static void requireLength(int expected, int... actual) {
        for (int length : actual) {
            if (length != expected) {
                throw new IllegalArgumentException("Career query-history SoA columns differ");
            }
        }
    }

    private static void requireMonotonic(int[] offsets) {
        int previous = 0;
        for (int offset : offsets) {
            if (offset < previous) {
                throw new IllegalArgumentException("Career query-history offsets are invalid");
            }
            previous = offset;
        }
    }

    private static long array(long count, int width) {
        if (count < 0 || count > (Long.MAX_VALUE - 32L) / width) return Long.MAX_VALUE;
        long raw = 32L + width * count;
        return (raw + 7L) & ~7L;
    }

    private static long add(long left, long right) {
        if (left == Long.MAX_VALUE || right == Long.MAX_VALUE
                || right < 0 || left > Long.MAX_VALUE - right) return Long.MAX_VALUE;
        return left + right;
    }

    private static int nextPowerOfTwo(long requested) {
        if (requested > (1L << 30)) return Integer.MAX_VALUE;
        int result = 1;
        while (result < requested) result <<= 1;
        return result;
    }

    static int phaseCode(CareerTradingPhase phase) {
        return switch (Objects.requireNonNull(phase, "phase")) {
            case PRE_MARKET -> 0;
            case OPEN -> 1;
            case INTRADAY -> 2;
            case LATE -> 3;
            case CLOSE_PENDING -> 4;
            case AFTER_MARKET -> 5;
        };
    }

    static CareerTradingPhase phase(int code) {
        return switch (code) {
            case 0 -> CareerTradingPhase.PRE_MARKET;
            case 1 -> CareerTradingPhase.OPEN;
            case 2 -> CareerTradingPhase.INTRADAY;
            case 3 -> CareerTradingPhase.LATE;
            case 4 -> CareerTradingPhase.CLOSE_PENDING;
            case 5 -> CareerTradingPhase.AFTER_MARKET;
            default -> throw new IllegalArgumentException("Career query-history phase code is invalid");
        };
    }

    static int queryKindCode(CareerOrderBookQueryHistorySnapshot.QueryKind kind) {
        return switch (Objects.requireNonNull(kind, "queryKind")) {
            case BUY_ORDERS -> 0;
            case SELL_ORDERS -> 1;
            case TOP_BUY_ORDERS -> 2;
            case TOP_SELL_ORDERS -> 3;
            case BUY_ORDERS_BY_TRADER_TYPE -> 4;
            case SELL_ORDERS_BY_TRADER_TYPE -> 5;
            case AVAILABLE_BUY_VOLUME -> 6;
            case AVAILABLE_SELL_VOLUME -> 7;
            case BUY_VOLUME_AT_PRICE -> 8;
            case SELL_VOLUME_AT_PRICE -> 9;
        };
    }

    static CareerOrderBookQueryHistorySnapshot.QueryKind queryKind(int code) {
        return switch (code) {
            case 0 -> CareerOrderBookQueryHistorySnapshot.QueryKind.BUY_ORDERS;
            case 1 -> CareerOrderBookQueryHistorySnapshot.QueryKind.SELL_ORDERS;
            case 2 -> CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_BUY_ORDERS;
            case 3 -> CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_SELL_ORDERS;
            case 4 -> CareerOrderBookQueryHistorySnapshot.QueryKind.BUY_ORDERS_BY_TRADER_TYPE;
            case 5 -> CareerOrderBookQueryHistorySnapshot.QueryKind.SELL_ORDERS_BY_TRADER_TYPE;
            case 6 -> CareerOrderBookQueryHistorySnapshot.QueryKind.AVAILABLE_BUY_VOLUME;
            case 7 -> CareerOrderBookQueryHistorySnapshot.QueryKind.AVAILABLE_SELL_VOLUME;
            case 8 -> CareerOrderBookQueryHistorySnapshot.QueryKind.BUY_VOLUME_AT_PRICE;
            case 9 -> CareerOrderBookQueryHistorySnapshot.QueryKind.SELL_VOLUME_AT_PRICE;
            default -> throw new IllegalArgumentException("Career query-history kind code is invalid");
        };
    }

    static int sideCode(OrderSide side) {
        return switch (Objects.requireNonNull(side, "side")) {
            case BUY -> 0;
            case SELL -> 1;
        };
    }

    static OrderSide side(int code) {
        return switch (code) {
            case 0 -> OrderSide.BUY;
            case 1 -> OrderSide.SELL;
            default -> throw new IllegalArgumentException("Career query-history side code is invalid");
        };
    }

    static int orderTypeCode(OrderType type) {
        return switch (Objects.requireNonNull(type, "orderType")) {
            case LIMIT -> 0;
            case MARKET -> 1;
            case FOK -> 2;
        };
    }

    static OrderType orderType(int code) {
        return switch (code) {
            case 0 -> OrderType.LIMIT;
            case 1 -> OrderType.MARKET;
            case 2 -> OrderType.FOK;
            default -> throw new IllegalArgumentException("Career query-history order type code is invalid");
        };
    }

    static int orderStatusCode(OrderStatus status) {
        return switch (Objects.requireNonNull(status, "orderStatus")) {
            case NEW -> 0;
            case OPEN -> 1;
            case PARTIALLY_FILLED -> 2;
            case FILLED -> 3;
            case CANCELLED -> 4;
            case REJECTED -> 5;
        };
    }

    static OrderStatus orderStatus(int code) {
        return switch (code) {
            case 0 -> OrderStatus.NEW;
            case 1 -> OrderStatus.OPEN;
            case 2 -> OrderStatus.PARTIALLY_FILLED;
            case 3 -> OrderStatus.FILLED;
            case 4 -> OrderStatus.CANCELLED;
            case 5 -> OrderStatus.REJECTED;
            default -> throw new IllegalArgumentException("Career query-history order status code is invalid");
        };
    }

    private static final class StringPool {
        private final Map<String, Integer> ids = new HashMap<>();
        private final List<Integer> offsets = new ArrayList<>(List.of(0));
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();

        private int intern(String value) {
            String normalized = Objects.requireNonNull(value, "text");
            Integer existing = ids.get(normalized);
            if (existing != null) return existing;
            byte[] encoded = strictUtf8(normalized);
            if (encoded.length > 1_048_576 || bytes.size() > 256 * 1024 * 1024 - encoded.length) {
                throw new IllegalArgumentException("Career query-history string table is too large");
            }
            int id = ids.size();
            ids.put(normalized, id);
            bytes.writeBytes(encoded);
            offsets.add(bytes.size());
            return id;
        }

        private int[] offsets() {
            int[] result = new int[offsets.size()];
            for (int index = 0; index < result.length; index++) result[index] = offsets.get(index);
            return result;
        }

        private byte[] bytes() { return bytes.toByteArray(); }
    }

    static byte[] strictUtf8(String value) {
        try {
            ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(java.nio.CharBuffer.wrap(value));
            byte[] result = new byte[encoded.remaining()];
            encoded.get(result);
            return result;
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career query-history text is malformed", malformed);
        }
    }
}
