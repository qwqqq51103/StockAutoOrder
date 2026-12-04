package StockMainAction.model.core;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingDaySnapshot;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.intelligence.FactAvailability;
import StockMainAction.model.intelligence.PublicMarketOrderBookFacts;
import StockMainAction.util.qch1.Qch1AllocationBudget;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Explicit bounded binary schema for Career quote/depth and nested query histories. */
public final class CareerOrderBookQuoteDepthHistoryBinaryCodec {
    private static final int MAGIC = 0x434F5144; // COQD
    private static final int SCHEMA_REVISION = 5;
    private static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 256L * 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 1024 * 1024;
    private static final int MIN_RECORD_BYTES = 120;
    private static final int MIN_SUMMARY_BYTES = 80;
    private static final int MIN_ACTIVITY_LINK_BYTES = 56;
    private static final int DECODED_RECORD_BYTES = 512;
    private static final int DECODED_SUMMARY_BYTES = 192;
    private static final int DECODED_ACTIVITY_LINK_BYTES = 192;
    private static final int DECODED_FACT_LEVEL_BYTES = 96;
    private static final int DECODED_RETAIL_LEVEL_BYTES = 64;

    private CareerOrderBookQuoteDepthHistoryBinaryCodec() { }

    public static byte[] encode(CareerOrderBookQuoteDepthHistorySnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        try {
            BoundedOutput buffer = new BoundedOutput();
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                writeSnapshot(snapshot, output);
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory Career quote/depth encode failed", impossible);
        }
    }

    private static void writeSnapshot(CareerOrderBookQuoteDepthHistorySnapshot snapshot,
            DataOutputStream output) throws IOException {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupported(snapshot);
        output.writeInt(MAGIC);
        output.writeInt(SCHEMA_REVISION);
        writeText(output, snapshot.producerKind());
        writeText(output, snapshot.producerInstance());
        output.writeInt(snapshot.revision());
        output.writeByte(coverageCode(snapshot.coverage()));
        output.writeByte(failureCode(snapshot.failureState()));
        writeCareerId(output, snapshot.careerId());
        output.writeLong(snapshot.generation());
        output.writeInt(snapshot.installDay());
        output.writeByte(CareerOrderBookQuoteDepthHistorySnapshot
                .phaseCode(snapshot.installPhase()));
        output.writeInt(snapshot.installTradingTicksCompleted());
        output.writeLong(snapshot.installPhaseEpoch());
        output.writeInt(snapshot.installSimulationTick());
        output.writeLong(snapshot.baselineActivitySequence());
        output.writeInt(snapshot.day());
        output.writeByte(CareerOrderBookQuoteDepthHistorySnapshot
                .phaseCode(snapshot.phase()));
        output.writeInt(snapshot.tradingTicksCompleted());
        output.writeLong(snapshot.phaseEpoch());
        output.writeInt(snapshot.simulationTick());
        output.writeLong(snapshot.activityHighWater());
        output.writeLong(snapshot.ownerHighWater());
        output.writeInt(snapshot.pendingCount());
        output.writeInt(snapshot.compactRowCount());
        output.writeInt(snapshot.compactStampCount());
        for (int index = 0; index < snapshot.compactStampCount(); index++) {
            writeCompactStamp(output, snapshot.compactStampAt(index));
        }
        output.writeInt(snapshot.compactDisplayCount());
        writeCompactDisplayTable(output, snapshot.compactDisplayTable());
        output.writeInt(snapshot.compactActivityKindCount());
        for (int index = 0; index < snapshot.compactActivityKindCount(); index++) {
            output.writeByte(snapshot.compactActivityKindCodeAt(index));
        }
        for (int sequence = 0; sequence < snapshot.compactRowCount(); sequence++) {
            output.writeLong(snapshot.compactSequenceAt(sequence));
            output.writeInt(snapshot.compactStampIndexAt(sequence));
            output.writeByte(snapshot.compactOperationCodeAt(sequence));
            output.writeLong(snapshot.compactFirstActivityAt(sequence));
            output.writeLong(snapshot.compactLastActivityAt(sequence));
            output.writeInt(snapshot.compactDisplayIndexAt(sequence));
            output.writeInt(snapshot.compactActivityOffsetAt(sequence));
            output.writeInt(snapshot.compactActivityOffsetAt(sequence + 1));
            output.writeInt(snapshot.compactSummaryIndexAt(sequence));
        }
        output.writeInt(snapshot.compactSummaryCount());
        for (CareerOrderBookQuoteDepthHistorySnapshot.SummarySegment summary
                : snapshot.summaries()) {
            output.writeLong(summary.firstSourceSequence());
            output.writeLong(summary.lastSourceSequence());
            output.writeInt(summary.tradingDay());
            output.writeLong(summary.tickBucket());
            output.writeInt(summary.firstSimulationTick());
            output.writeInt(summary.lastSimulationTick());
            output.writeInt(summary.count());
            output.writeByte(CareerOrderBookQuoteDepthHistorySnapshot
                    .operationCode(summary.operationKind()));
            output.writeInt(snapshot.compactDisplayIndexAt(
                    Math.toIntExact(summary.firstSourceSequence())));
        }
        byte[] queryBytes = CareerOrderBookQueryHistoryBinaryCodec
                .encode(snapshot.queryHistory());
        output.writeInt(queryBytes.length);
        output.write(queryBytes);
    }

    public static CareerOrderBookQuoteDepthHistorySnapshot decode(byte[] encoded) {
        return decodeWithinBudget(encoded, MAX_DECODED_BYTES);
    }

    static CareerOrderBookQuoteDepthHistorySnapshot decodeWithinBudget(byte[] encoded,
            long decodedBudgetBytes) {
        return decodeWithinBudget(encoded, decodedBudgetBytes, null);
    }

    static CareerOrderBookQuoteDepthHistorySnapshot decodeWithinBudget(byte[] encoded,
            long decodedBudgetBytes, CareerOrderBookSlot9LifecycleBudget sourcePool) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career quote/depth payload length is invalid");
        }
        if (decodedBudgetBytes < 0 || decodedBudgetBytes > MAX_DECODED_BYTES) {
            throw new IllegalArgumentException("Career quote/depth decoded budget is invalid");
        }
        DecodeBudget budget = new DecodeBudget(decodedBudgetBytes);
        budget.consume(1_024L);
        CareerOrderBookQuoteDepthHistorySnapshot.CompactPayload compactPayload = null;
        CareerOrderBookQueryHistorySnapshot querySnapshot = null;
        CareerOrderBookQuoteDepthHistorySnapshot snapshot = null;
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career quote/depth schema is unsupported");
            }
            String producerKind = readText(input, budget);
            String producerInstance = readText(input, budget);
            int revision = input.readInt();
            CareerOrderBookQuoteDepthHistorySnapshot.Coverage coverage =
                    coverageFromCode(input.readUnsignedByte());
            CareerOrderBookQuoteDepthHistorySnapshot.FailureState failureState =
                    failureFromCode(input.readUnsignedByte());
            CareerId careerId = readCareerId(input);
            if (sourcePool != null && !sourcePool.careerId().equals(careerId)) {
                throw new IllegalArgumentException(
                        "Career quote/depth source pool belongs to another Career");
            }
            long generation = input.readLong();
            int installDay = input.readInt();
            CareerTradingPhase installPhase = CareerOrderBookQuoteDepthHistorySnapshot
                    .phaseFromCode(input.readUnsignedByte());
            int installTicks = input.readInt();
            long installPhaseEpoch = input.readLong();
            int installSimulationTick = input.readInt();
            long baselineActivitySequence = input.readLong();
            int day = input.readInt();
            CareerTradingPhase phase = CareerOrderBookQuoteDepthHistorySnapshot
                    .phaseFromCode(input.readUnsignedByte());
            int tradingTicks = input.readInt();
            long phaseEpoch = input.readLong();
            int simulationTick = input.readInt();
            long activityHighWater = input.readLong();
            long ownerHighWater = input.readLong();
            int pendingCount = input.readInt();
            compactPayload = readCompactPayload(input, budget, ownerHighWater, sourcePool);
            long validationScratch = compactPayload.validationScratchBytes();
            budget.consume(validationScratch);
            Qch1AllocationBudget.Lease validationScratchLease = null;
            try {
                if (sourcePool != null) {
                    validationScratchLease = sourcePool.reserve(validationScratch);
                }
                compactPayload.validateAndRetain();
            } finally {
                try {
                    budget.release(validationScratch);
                } finally {
                    closeLease(validationScratchLease);
                }
            }
            int queryLength = input.readInt();
            if (queryLength <= 0 || queryLength > MAX_ENCODED_BYTES
                    || queryLength > input.available()) {
                throw new IllegalArgumentException("Career nested query payload length is invalid");
            }
            int queryOffset = encoded.length - input.available();
            querySnapshot = CareerOrderBookQueryHistoryBinaryCodec.decodeWithinBudget(
                            encoded, queryOffset, queryLength, budget.remaining(), true,
                            sourcePool);
            input.skipNBytes(queryLength);
            budget.consume(CareerOrderBookQueryHistoryBinaryCodec.decodedCost(querySnapshot));
            if (input.read() != -1) {
                throw new IllegalArgumentException("Career quote/depth payload has trailing bytes");
            }
            if (!"CAREER_PUBLIC_MARKET_QUOTE_DEPTH".equals(producerKind)
                    || !"ORDER_BOOK:PRIMARY".equals(producerInstance)
                    || revision != CareerOrderBookQuoteDepthHistorySnapshot.REVISION
                    || coverage != CareerOrderBookQuoteDepthHistorySnapshot.Coverage.POST_INSTALL_PREFIX
                    || failureState != CareerOrderBookQuoteDepthHistorySnapshot.FailureState.COMPLETE) {
                throw new IllegalArgumentException("Career quote/depth owner is unsupported");
            }
            CareerPublicActivityLifecycleStamp installStamp =
                    new CareerPublicActivityLifecycleStamp(installDay, installPhase,
                            installTicks, installPhaseEpoch, installSimulationTick);
            CareerTradingDaySnapshot dayState = new CareerTradingDaySnapshot(day, phase,
                    tradingTicks, phaseEpoch, false, "");
            snapshot = CareerOrderBookQuoteDepthHistorySnapshot.fromCompactPayload(
                            careerId, generation,
                            installStamp, installSimulationTick, baselineActivitySequence,
                            dayState, simulationTick, activityHighWater, ownerHighWater,
                            pendingCount, compactPayload, querySnapshot);
            requireSupported(snapshot);
            CareerOrderBookQuoteDepthHistorySnapshot result = snapshot;
            snapshot = null;
            compactPayload = null;
            querySnapshot = null;
            return result;
        } catch (IOException | RuntimeException | Error failure) {
            if (snapshot != null) {
                closeOnFailure(snapshot, failure);
            } else {
                closeOnFailure(querySnapshot, failure);
                closeOnFailure(compactPayload, failure);
            }
            if (failure instanceof Error error) throw error;
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career quote/depth payload is malformed", failure);
        }
    }

    private static CareerOrderBookQuoteDepthHistorySnapshot.CompactPayload readCompactPayload(
            DataInputStream input, DecodeBudget budget, long ownerHighWater,
            CareerOrderBookSlot9LifecycleBudget sourcePool) throws IOException {
        Qch1AllocationBudget.Lease storageLease = null;
        try {
            if (sourcePool != null) {
                long bytes = measureCompactStorageBytes(input, ownerHighWater);
                storageLease = sourcePool.reserve(bytes);
            }
            return readCompactPayloadReserved(input, budget, ownerHighWater, storageLease);
        } catch (IOException | RuntimeException | Error failure) {
            closeLease(storageLease);
            throw failure;
        }
    }

    private static CareerOrderBookQuoteDepthHistorySnapshot.CompactPayload
            readCompactPayloadReserved(DataInputStream input, DecodeBudget budget,
                    long ownerHighWater, Qch1AllocationBudget.Lease storageLease)
                    throws IOException {
        int rowCount = readCount(input, budget, "compact row", 45, 0);
        budget.consume(compactRowColumnsBytes(rowCount));
        if (ownerHighWater < 0 || ownerHighWater == Long.MAX_VALUE
                || rowCount != ownerHighWater + 1L) {
            throw new IllegalArgumentException("Career compact row count differs from high-water");
        }
        int stampCount = readCount(input, budget, "compact stamp", 21, 0);
        budget.consume(stampTableBytes(stampCount));
        CareerPublicActivityLifecycleStamp[] stamps =
                new CareerPublicActivityLifecycleStamp[stampCount];
        for (int index = 0; index < stampCount; index++) {
            stamps[index] = readCompactStamp(input);
        }
        int displayCount = readCount(input, budget, "compact display", 53, 0);
        CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable displays =
                readCompactDisplayTable(input, budget, displayCount);
        int activityKindCount = readCount(input, budget, "compact activity kind", 1, 0);
        budget.consume(CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
                .primitiveArrayBytes(Byte.BYTES, activityKindCount));
        byte[] activityKinds = new byte[activityKindCount];
        for (int index = 0; index < activityKindCount; index++) {
            int code = input.readUnsignedByte();
            CareerOrderBookQuoteDepthHistorySnapshot.activityKindFromCode(code);
            activityKinds[index] = (byte) code;
        }
        long[] sequences = new long[rowCount];
        int[] stampIndexes = new int[rowCount];
        byte[] operationKinds = new byte[rowCount];
        long[] firstActivitySequences = new long[rowCount];
        long[] lastActivitySequences = new long[rowCount];
        int[] displayIndexes = new int[rowCount];
        int[] summaryIndexes = new int[rowCount];
        int[] activityOffsets = new int[Math.addExact(rowCount, 1)];
        int expectedActivityOffset = 0;
        for (int sequence = 0; sequence < rowCount; sequence++) {
            sequences[sequence] = input.readLong();
            if (sequences[sequence] != sequence) {
                throw new IllegalArgumentException("Career compact source sequence is invalid");
            }
            stampIndexes[sequence] = input.readInt();
            operationKinds[sequence] = input.readByte();
            CareerOrderBookQuoteDepthHistorySnapshot.operationFromCode(
                    Byte.toUnsignedInt(operationKinds[sequence]));
            firstActivitySequences[sequence] = input.readLong();
            lastActivitySequences[sequence] = input.readLong();
            displayIndexes[sequence] = input.readInt();
            int firstKind = input.readInt();
            int lastKind = input.readInt();
            summaryIndexes[sequence] = input.readInt();
            if (firstKind != expectedActivityOffset || lastKind < firstKind
                    || lastKind > activityKindCount) {
                throw new IllegalArgumentException(
                        "Career compact activity offsets are invalid");
            }
            activityOffsets[sequence] = firstKind;
            activityOffsets[sequence + 1] = lastKind;
            expectedActivityOffset = lastKind;
        }
        if (expectedActivityOffset != activityKindCount) {
            throw new IllegalArgumentException(
                    "Career compact activity offsets do not cover their table");
        }
        int rawSequenceCount = 0;
        for (int summaryIndex : summaryIndexes) if (summaryIndex == -1) rawSequenceCount++;
        budget.consume(CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
                .primitiveArrayBytes(Long.BYTES, rawSequenceCount));
        int summaryCount = readCount(input, budget, "compact summary", 45,
                DECODED_SUMMARY_BYTES);
        CareerOrderBookQuoteDepthHistorySnapshot.CompactSummaryMeta[] summaries =
                new CareerOrderBookQuoteDepthHistorySnapshot.CompactSummaryMeta[summaryCount];
        for (int index = 0; index < summaryCount; index++) {
            long firstSequence = input.readLong();
            long lastSequence = input.readLong();
            int tradingDay = input.readInt();
            long tickBucket = input.readLong();
            int firstTick = input.readInt();
            int lastTick = input.readInt();
            int count = input.readInt();
            int operationCode = input.readUnsignedByte();
            int displayIndex = input.readInt();
            CareerOrderBookQuoteDepthHistorySnapshot.OperationKind operation =
                    CareerOrderBookQuoteDepthHistorySnapshot.operationFromCode(operationCode);
            summaries[index] = new CareerOrderBookQuoteDepthHistorySnapshot.CompactSummaryMeta(
                    firstSequence, lastSequence, tradingDay, tickBucket, firstTick, lastTick,
                    count, operation, displayIndex);
        }
        return new CareerOrderBookQuoteDepthHistorySnapshot.CompactPayload(rowCount, sequences,
                stampIndexes, operationKinds, firstActivitySequences, lastActivitySequences,
                displayIndexes, summaryIndexes, activityOffsets, activityKinds,
                stamps, displays, summaries, storageLease);
    }

    private static long measureCompactStorageBytes(DataInputStream input, long ownerHighWater)
            throws IOException {
        if (!input.markSupported()) {
            throw new IllegalStateException("Career quote/depth input must support a count pass");
        }
        input.mark(input.available());
        try {
            int rowCount = readStorageCount(input, "compact row", 45);
            if (ownerHighWater < 0L || ownerHighWater == Long.MAX_VALUE
                    || rowCount != ownerHighWater + 1L) {
                throw new IllegalArgumentException(
                        "Career compact row count differs from high-water");
            }
            long total = compactRowColumnsBytes(rowCount);

            int stampCount = readStorageCount(input, "compact stamp", 21);
            if (stampCount <= 0 || stampCount > rowCount) {
                throw new IllegalArgumentException("Career compact stamp count is invalid");
            }
            total = addCost(total, stampTableBytes(stampCount));
            input.skipNBytes(Math.multiplyExact((long) stampCount, 21L));

            int displayCount = readStorageCount(input, "compact display", 53);
            if (displayCount <= 0 || displayCount > rowCount) {
                throw new IllegalArgumentException("Career compact display count is invalid");
            }
            total = addCost(total,
                    CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
                            .displayColumnsBytes(displayCount));
            input.skipNBytes(Math.multiplyExact((long) displayCount, 53L));

            int factVectorCount = readStorageCount(input, "fact vector", Integer.BYTES);
            if (factVectorCount <= 0 || factVectorCount > 2L * displayCount) {
                throw new IllegalArgumentException("Career compact fact vector count is invalid");
            }
            total = addCost(total,
                    CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
                            .factVectorTableBytes(factVectorCount));
            for (int vectorIndex = 0; vectorIndex < factVectorCount; vectorIndex++) {
                int levelCount = readStorageCount(input, "fact level", 20);
                if (levelCount > 5) {
                    throw new IllegalArgumentException(
                            "Career compact fact vector exceeds top five");
                }
                total = addCost(total,
                        CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
                                .factVectorBytes(levelCount));
                input.skipNBytes(Math.multiplyExact((long) levelCount, 20L));
            }

            int retailVectorCount = readStorageCount(input, "retail vector", Integer.BYTES);
            if (retailVectorCount <= 0 || retailVectorCount > 2L * displayCount) {
                throw new IllegalArgumentException("Career compact retail vector count is invalid");
            }
            total = addCost(total,
                    CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
                            .retailVectorTableBytes(retailVectorCount));
            for (int vectorIndex = 0; vectorIndex < retailVectorCount; vectorIndex++) {
                int levelCount = readStorageCount(input, "retail level", 12);
                if (levelCount > 5) {
                    throw new IllegalArgumentException(
                            "Career compact retail vector exceeds top five");
                }
                total = addCost(total,
                        CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
                                .retailVectorBytes(levelCount));
                input.skipNBytes(Math.multiplyExact((long) levelCount, 12L));
            }

            int activityKindCount = readStorageCount(input, "compact activity kind", 1);
            total = addCost(total,
                    CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
                            .primitiveArrayBytes(Byte.BYTES, activityKindCount));
            input.skipNBytes(activityKindCount);

            int rawSequenceCount = 0;
            for (int sequence = 0; sequence < rowCount; sequence++) {
                input.skipNBytes(41L);
                if (input.readInt() == -1) rawSequenceCount++;
            }
            total = addCost(total,
                    CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
                            .primitiveArrayBytes(Long.BYTES, rawSequenceCount));

            int summaryCount = readStorageCount(input, "compact summary", 45);
            if (summaryCount > rowCount / 2) {
                throw new IllegalArgumentException("Career compact summary count is invalid");
            }
            total = addCost(total, multiplyCost(summaryCount, DECODED_SUMMARY_BYTES));
            input.skipNBytes(Math.multiplyExact((long) summaryCount, 45L));
            return addCost(total, 256L);
        } finally {
            input.reset();
        }
    }

    private static int readStorageCount(DataInputStream input, String label, int minimumBytes)
            throws IOException {
        int count = input.readInt();
        if (count < 0 || count > input.available() / minimumBytes) {
            throw new IllegalArgumentException(
                    "Career quote/depth " + label + " count is invalid");
        }
        return count;
    }

    private static void closeLease(Qch1AllocationBudget.Lease lease) {
        if (lease != null) lease.close();
    }

    private static void closeOnFailure(AutoCloseable owned, Throwable failure) {
        if (owned == null) return;
        try {
            owned.close();
        } catch (Exception | Error closeFailure) {
            failure.addSuppressed(closeFailure);
        }
    }

    private static CareerPublicActivityLifecycleStamp readCompactStamp(DataInputStream input)
            throws IOException {
        int day = input.readInt();
        CareerTradingPhase phase = CareerOrderBookQuoteDepthHistorySnapshot
                .phaseFromCode(input.readUnsignedByte());
        return new CareerPublicActivityLifecycleStamp(day,
                phase, input.readInt(),
                input.readLong(), input.readInt());
    }

    private static CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
            readCompactDisplayTable(DataInputStream input, DecodeBudget budget, int count)
                    throws IOException {
        budget.consume(CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
                .displayColumnsBytes(count));
        long[] quoteBits = new long[count];
        byte[] tickAvailability = new byte[count];
        long[] tickBits = new long[count];
        byte[] bidSides = new byte[count];
        byte[] bidAvailability = new byte[count];
        long[] bidDepth = new long[count];
        int[] bidFacts = new int[count];
        int[] bidRetail = new int[count];
        byte[] askSides = new byte[count];
        byte[] askAvailability = new byte[count];
        long[] askDepth = new long[count];
        int[] askFacts = new int[count];
        int[] askRetail = new int[count];
        for (int index = 0; index < count; index++) {
            quoteBits[index] = input.readLong();
            tickAvailability[index] = input.readByte();
            tickBits[index] = input.readLong();
            bidSides[index] = input.readByte();
            bidAvailability[index] = input.readByte();
            bidDepth[index] = input.readLong();
            bidFacts[index] = input.readInt();
            bidRetail[index] = input.readInt();
            askSides[index] = input.readByte();
            askAvailability[index] = input.readByte();
            askDepth[index] = input.readLong();
            askFacts[index] = input.readInt();
            askRetail[index] = input.readInt();
        }
        int factVectorCount = readCount(input, budget, "fact vector", Integer.BYTES, 0);
        if (factVectorCount == 0) {
            throw new IllegalArgumentException("Career compact fact vector table is empty");
        }
        budget.consume(CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
                .factVectorTableBytes(factVectorCount));
        CareerOrderBookQuoteDepthHistorySnapshot.FactVector[] factVectors =
                new CareerOrderBookQuoteDepthHistorySnapshot.FactVector[factVectorCount];
        for (int vectorIndex = 0; vectorIndex < factVectorCount; vectorIndex++) {
            int levelCount = readCount(input, budget, "fact level", 20, 0);
            if (levelCount > 5) {
                throw new IllegalArgumentException("Career compact fact vector exceeds top five");
            }
            budget.consume(CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
                    .factVectorBytes(levelCount));
            long[] prices = new long[levelCount];
            long[] volumes = new long[levelCount];
            int[] orderCounts = new int[levelCount];
            for (int level = 0; level < levelCount; level++) {
                prices[level] = input.readLong();
                volumes[level] = input.readLong();
                orderCounts[level] = input.readInt();
            }
            factVectors[vectorIndex] = new CareerOrderBookQuoteDepthHistorySnapshot.FactVector(
                    prices, volumes, orderCounts);
        }
        int retailVectorCount = readCount(input, budget, "retail vector", Integer.BYTES, 0);
        if (retailVectorCount == 0) {
            throw new IllegalArgumentException("Career compact retail vector table is empty");
        }
        budget.consume(CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
                .retailVectorTableBytes(retailVectorCount));
        CareerOrderBookQuoteDepthHistorySnapshot.RetailVector[] retailVectors =
                new CareerOrderBookQuoteDepthHistorySnapshot.RetailVector[retailVectorCount];
        for (int vectorIndex = 0; vectorIndex < retailVectorCount; vectorIndex++) {
            int levelCount = readCount(input, budget, "retail level", 12, 0);
            if (levelCount > 5) {
                throw new IllegalArgumentException("Career compact retail vector exceeds top five");
            }
            budget.consume(CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
                    .retailVectorBytes(levelCount));
            long[] prices = new long[levelCount];
            int[] volumes = new int[levelCount];
            for (int level = 0; level < levelCount; level++) {
                prices[level] = input.readLong();
                volumes[level] = input.readInt();
            }
            retailVectors[vectorIndex] = new CareerOrderBookQuoteDepthHistorySnapshot.RetailVector(
                    prices, volumes);
        }
        return new CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable(
                quoteBits, tickAvailability, tickBits, bidSides, bidAvailability, bidDepth,
                bidFacts, bidRetail, askSides, askAvailability, askDepth, askFacts, askRetail,
                factVectors, retailVectors);
    }

    private static void writeCompactDisplayTable(DataOutputStream output,
            CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable table)
                    throws IOException {
        for (int index = 0; index < table.size(); index++) {
            output.writeLong(table.quotePriceBits[index]);
            output.writeByte(table.tickAvailability[index]);
            output.writeLong(table.tickValueBits[index]);
            output.writeByte(table.bidSides[index]);
            output.writeByte(table.bidAvailability[index]);
            output.writeLong(table.bidVisibleDepth[index]);
            output.writeInt(table.bidFactVectorIndexes[index]);
            output.writeInt(table.bidRetailVectorIndexes[index]);
            output.writeByte(table.askSides[index]);
            output.writeByte(table.askAvailability[index]);
            output.writeLong(table.askVisibleDepth[index]);
            output.writeInt(table.askFactVectorIndexes[index]);
            output.writeInt(table.askRetailVectorIndexes[index]);
        }
        output.writeInt(table.factVectors.length);
        for (CareerOrderBookQuoteDepthHistorySnapshot.FactVector vector : table.factVectors) {
            output.writeInt(vector.size());
            for (int index = 0; index < vector.size(); index++) {
                output.writeLong(vector.priceBits[index]);
                output.writeLong(vector.remainingVolumes[index]);
                output.writeInt(vector.orderCounts[index]);
            }
        }
        output.writeInt(table.retailVectors.length);
        for (CareerOrderBookQuoteDepthHistorySnapshot.RetailVector vector : table.retailVectors) {
            output.writeInt(vector.size());
            for (int index = 0; index < vector.size(); index++) {
                output.writeLong(vector.priceBits[index]);
                output.writeInt(vector.remainingVolumes[index]);
            }
        }
    }

    public static CareerOrderBookQuoteDepthHistorySnapshot roundTrip(
            CareerOrderBookQuoteDepthHistorySnapshot snapshot) {
        return roundTrip(snapshot, null);
    }

    static CareerOrderBookQuoteDepthHistorySnapshot roundTrip(
            CareerOrderBookQuoteDepthHistorySnapshot snapshot,
            CareerOrderBookSlot9LifecycleBudget sourcePool) {
        byte[] encoded = encode(snapshot);
        try {
            return decodeWithinBudget(encoded, MAX_DECODED_BYTES, sourcePool);
        } finally {
            java.util.Arrays.fill(encoded, (byte) 0);
        }
    }

    public static boolean hasSameEncoding(CareerOrderBookQuoteDepthHistorySnapshot left,
            CareerOrderBookQuoteDepthHistorySnapshot right) {
        byte[] expected = encode(left);
        try {
            requireSupported(right);
            ComparingOutput comparison = new ComparingOutput(expected);
            try (DataOutputStream output = new DataOutputStream(comparison)) {
                writeSnapshot(right, output);
            } catch (IOException impossible) {
                throw new IllegalStateException(
                        "in-memory Career quote/depth comparison failed", impossible);
            }
            return comparison.matches();
        } finally {
            Arrays.fill(expected, (byte) 0);
        }
    }

    private static void requireSupported(CareerOrderBookQuoteDepthHistorySnapshot snapshot) {
        if (!"CAREER_PUBLIC_MARKET_QUOTE_DEPTH".equals(snapshot.producerKind())
                || !"ORDER_BOOK:PRIMARY".equals(snapshot.producerInstance())
                || snapshot.revision() != CareerOrderBookQuoteDepthHistorySnapshot.REVISION
                || snapshot.coverage()
                        != CareerOrderBookQuoteDepthHistorySnapshot.Coverage.POST_INSTALL_PREFIX
                || snapshot.failureState()
                        != CareerOrderBookQuoteDepthHistorySnapshot.FailureState.COMPLETE
                || snapshot.pendingCount() != 0
                || snapshot.phase() != CareerTradingPhase.AFTER_MARKET
                || snapshot.tradingTicksCompleted() != 1_200
                || snapshot.day() < snapshot.installDay()
                || snapshot.phaseEpoch() < snapshot.installPhaseEpoch()
                || snapshot.simulationTick() < snapshot.installSimulationTick()
                || estimateDecodedBytes(snapshot) > MAX_DECODED_BYTES) {
            throw new IllegalArgumentException("Career quote/depth owner scope is unsupported");
        }
    }

    private static long estimateDecodedBytes(
            CareerOrderBookQuoteDepthHistorySnapshot snapshot) {
        long quoteDepth = addCost(1_024L, sumCosts(textCost(snapshot.producerKind()),
                textCost(snapshot.producerInstance())));
        quoteDepth = addCost(quoteDepth, snapshot.compactLogicalDecodedBytes());
        long queryBytes = CareerOrderBookQueryHistoryBinaryCodec
                .decodedCost(snapshot.queryHistory());
        return addCost(quoteDepth, Math.max(queryBytes,
                snapshot.compactValidationScratchBytes()));
    }

    private static long compactRowColumnsBytes(int rowCount) {
        long bytes = 64L;
        bytes = addCost(bytes, CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
                .primitiveArrayBytes(Long.BYTES, rowCount));
        bytes = addCost(bytes, CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
                .primitiveArrayBytes(Integer.BYTES, rowCount));
        bytes = addCost(bytes, CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
                .primitiveArrayBytes(Byte.BYTES, rowCount));
        bytes = addCost(bytes, multiplyCost(2L,
                CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
                        .primitiveArrayBytes(Long.BYTES, rowCount)));
        bytes = addCost(bytes, multiplyCost(2L,
                CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
                        .primitiveArrayBytes(Integer.BYTES, rowCount)));
        return addCost(bytes, CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
                .primitiveArrayBytes(Integer.BYTES, Math.addExact(rowCount, 1L)));
    }

    private static long stampTableBytes(int stampCount) {
        return addCost(32L, addCost(
                CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
                        .primitiveArrayBytes(Long.BYTES, stampCount),
                multiplyCost(stampCount, 48L)));
    }

    static long decodedCost(CareerOrderBookQuoteDepthHistorySnapshot snapshot) {
        return estimateDecodedBytes(snapshot);
    }

    private static void writeSummary(DataOutputStream output,
            CareerOrderBookQuoteDepthHistorySnapshot.SummarySegment summary) throws IOException {
        output.writeLong(summary.firstSourceSequence());
        output.writeLong(summary.lastSourceSequence());
        output.writeInt(summary.tradingDay());
        output.writeLong(summary.tickBucket());
        output.writeInt(summary.firstSimulationTick());
        output.writeInt(summary.lastSimulationTick());
        output.writeInt(summary.count());
        output.writeByte(CareerOrderBookQuoteDepthHistorySnapshot
                .operationCode(summary.operationKind()));
        output.writeLong(Double.doubleToRawLongBits(summary.display().quotePrice()));
        writeFacts(output, summary.display().facts());
        writeRetailDepth(output, summary.display().retailQuoteDepth());
        output.writeInt(summary.activityLinks().size());
        for (CareerOrderBookQuoteDepthHistorySnapshot.ActivityLink link
                : summary.activityLinks()) {
            writeActivityLink(output, link);
        }
    }

    private static CareerOrderBookQuoteDepthHistorySnapshot.SummarySegment readSummary(
            DataInputStream input, DecodeBudget budget) throws IOException {
        long firstSequence = input.readLong();
        long lastSequence = input.readLong();
        int tradingDay = input.readInt();
        long tickBucket = input.readLong();
        int firstTick = input.readInt();
        int lastTick = input.readInt();
        int count = input.readInt();
        CareerOrderBookQuoteDepthHistorySnapshot.OperationKind operation =
                CareerOrderBookQuoteDepthHistorySnapshot.operationFromCode(
                        input.readUnsignedByte());
        double quotePrice = Double.longBitsToDouble(input.readLong());
        PublicMarketOrderBookFacts facts = readFacts(input, budget);
        CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth retail =
                readRetailDepth(input, budget);
        int linkCount = readCount(input, budget, "summary activity link",
                MIN_ACTIVITY_LINK_BYTES, DECODED_ACTIVITY_LINK_BYTES);
        if (linkCount != count) {
            throw new IllegalArgumentException(
                    "Career quote/depth summary link count differs from its row count");
        }
        List<CareerOrderBookQuoteDepthHistorySnapshot.ActivityLink> links =
                new ArrayList<>(linkCount);
        for (int index = 0; index < linkCount; index++) {
            links.add(readActivityLink(input, budget));
        }
        return new CareerOrderBookQuoteDepthHistorySnapshot.SummarySegment(firstSequence,
                lastSequence, tradingDay, tickBucket, firstTick, lastTick, count, operation,
                new CareerOrderBookQuoteDepthHistorySnapshot.DisplayValue(
                        quotePrice, facts, retail), links);
    }

    private static void writeActivityLink(DataOutputStream output,
            CareerOrderBookQuoteDepthHistorySnapshot.ActivityLink link) throws IOException {
        output.writeLong(link.sourceSequence());
        writeLifecycleStamp(output, link.lifecycleStamp());
        output.writeByte(CareerOrderBookQuoteDepthHistorySnapshot
                .operationCode(link.operationKind()));
        output.writeLong(link.firstActivitySequence());
        output.writeLong(link.lastActivitySequence());
        output.writeInt(link.activityKinds().size());
        for (PublicMarketActivityEvent.Kind kind : link.activityKinds()) {
            output.writeByte(CareerOrderBookQuoteDepthHistorySnapshot.activityKindCode(kind));
        }
    }

    private static CareerOrderBookQuoteDepthHistorySnapshot.ActivityLink readActivityLink(
            DataInputStream input, DecodeBudget budget) throws IOException {
        long sourceSequence = input.readLong();
        CareerPublicActivityLifecycleStamp stamp = readLifecycleStamp(input, budget);
        CareerOrderBookQuoteDepthHistorySnapshot.OperationKind operation =
                CareerOrderBookQuoteDepthHistorySnapshot.operationFromCode(
                        input.readUnsignedByte());
        long firstActivity = input.readLong();
        long lastActivity = input.readLong();
        int kindCount = input.readInt();
        if (kindCount < 0 || kindCount > input.available() / Integer.BYTES) {
            throw new IllegalArgumentException(
                    "Career quote/depth summary activity-kind count is invalid");
        }
        budget.consume(64L * kindCount);
        List<PublicMarketActivityEvent.Kind> kinds = new ArrayList<>(kindCount);
        for (int index = 0; index < kindCount; index++) {
            kinds.add(CareerOrderBookQuoteDepthHistorySnapshot.activityKindFromCode(
                    input.readUnsignedByte()));
        }
        return new CareerOrderBookQuoteDepthHistorySnapshot.ActivityLink(sourceSequence,
                stamp, operation, firstActivity, lastActivity, kinds);
    }

    private static long sumCosts(long... costs) {
        long total = 0L;
        for (long cost : costs) total = addCost(total, cost);
        return total;
    }

    private static long addCost(long current, long addition) {
        if (current == Long.MAX_VALUE || addition < 0
                || current > Long.MAX_VALUE - addition) return Long.MAX_VALUE;
        return current + addition;
    }

    private static long multiplyCost(long count, long unitCost) {
        try {
            return Math.multiplyExact(count, unitCost);
        } catch (ArithmeticException overflow) {
            throw new IllegalArgumentException(
                    "Career quote/depth decoded cost overflowed", overflow);
        }
    }

    private static void writeQuoteDepthRecord(DataOutputStream output,
            CareerOrderBookQuoteDepthHistorySnapshot.QuoteDepthRecord record) throws IOException {
        output.writeLong(record.sequence());
        writeLifecycleStamp(output, record.lifecycleStamp());
        output.writeByte(CareerOrderBookQuoteDepthHistorySnapshot
                .operationCode(record.operationKind()));
        output.writeLong(record.firstActivitySequence());
        output.writeLong(record.lastActivitySequence());
        output.writeInt(record.activityKinds().size());
        for (PublicMarketActivityEvent.Kind kind : record.activityKinds()) {
            output.writeByte(CareerOrderBookQuoteDepthHistorySnapshot.activityKindCode(kind));
        }
        output.writeLong(Double.doubleToRawLongBits(record.quotePrice()));
        writeFacts(output, record.facts());
        writeRetailDepth(output, record.retailQuoteDepth());
    }

    private static CareerOrderBookQuoteDepthHistorySnapshot.QuoteDepthRecord readQuoteDepthRecord(
            DataInputStream input, DecodeBudget budget) throws IOException {
        long sequence = input.readLong();
        CareerPublicActivityLifecycleStamp stamp = readLifecycleStamp(input, budget);
        CareerOrderBookQuoteDepthHistorySnapshot.OperationKind operation =
                CareerOrderBookQuoteDepthHistorySnapshot.operationFromCode(
                        input.readUnsignedByte());
        long firstActivity = input.readLong();
        long lastActivity = input.readLong();
        int kindCount = input.readInt();
        if (kindCount < 0 || kindCount > input.available() / Integer.BYTES) {
            throw new IllegalArgumentException("Career quote/depth activity-kind count is invalid");
        }
        budget.consume(64L * kindCount);
        List<PublicMarketActivityEvent.Kind> kinds = new ArrayList<>(kindCount);
        for (int index = 0; index < kindCount; index++) {
            kinds.add(CareerOrderBookQuoteDepthHistorySnapshot.activityKindFromCode(
                    input.readUnsignedByte()));
        }
        double quotePrice = Double.longBitsToDouble(input.readLong());
        PublicMarketOrderBookFacts facts = readFacts(input, budget);
        CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth retail =
                readRetailDepth(input, budget);
        return new CareerOrderBookQuoteDepthHistorySnapshot.QuoteDepthRecord(sequence, stamp,
                operation, firstActivity, lastActivity, kinds, quotePrice, facts, retail);
    }

    private static void writeFacts(DataOutputStream output, PublicMarketOrderBookFacts facts)
            throws IOException {
        output.writeByte(CareerOrderBookQuoteDepthHistorySnapshot
                .availabilityCode(facts.tickSize().availability()));
        output.writeLong(Double.doubleToRawLongBits(facts.tickSize().value()));
        writeSideFacts(output, facts.bids());
        writeSideFacts(output, facts.asks());
    }

    private static PublicMarketOrderBookFacts readFacts(DataInputStream input,
            DecodeBudget budget) throws IOException {
        FactAvailability tickAvailability = CareerOrderBookQuoteDepthHistorySnapshot
                .availabilityFromCode(input.readUnsignedByte());
        double tickValue = Double.longBitsToDouble(input.readLong());
        return new PublicMarketOrderBookFacts(
                new PublicMarketOrderBookFacts.TickSizeFacts(tickAvailability, tickValue),
                readSideFacts(input, budget), readSideFacts(input, budget));
    }

    private static void writeSideFacts(DataOutputStream output,
            PublicMarketOrderBookFacts.SideFacts side) throws IOException {
        output.writeByte(CareerOrderBookQuoteDepthHistorySnapshot.sideCode(side.side()));
        output.writeByte(CareerOrderBookQuoteDepthHistorySnapshot
                .availabilityCode(side.availability()));
        output.writeInt(side.levels().size());
        for (PublicMarketOrderBookFacts.Level level : side.levels()) {
            output.writeLong(Double.doubleToRawLongBits(level.price()));
            output.writeLong(level.remainingVolume());
            output.writeInt(level.orderCount());
        }
        output.writeLong(side.visibleDepth());
    }

    private static PublicMarketOrderBookFacts.SideFacts readSideFacts(DataInputStream input,
            DecodeBudget budget) throws IOException {
        OrderSide side = CareerOrderBookQuoteDepthHistorySnapshot
                .sideFromCode(input.readUnsignedByte());
        FactAvailability availability = CareerOrderBookQuoteDepthHistorySnapshot
                .availabilityFromCode(input.readUnsignedByte());
        int levelCount = input.readInt();
        if (levelCount < 0 || levelCount > 5 || levelCount > input.available() / 20) {
            throw new IllegalArgumentException("Career public fact level count is invalid");
        }
        budget.consume(DECODED_FACT_LEVEL_BYTES * (long) levelCount);
        List<PublicMarketOrderBookFacts.Level> levels = new ArrayList<>(levelCount);
        for (int index = 0; index < levelCount; index++) {
            levels.add(new PublicMarketOrderBookFacts.Level(
                    Double.longBitsToDouble(input.readLong()), input.readLong(), input.readInt()));
        }
        return new PublicMarketOrderBookFacts.SideFacts(side, availability, levels,
                input.readLong());
    }

    private static void writeRetailDepth(DataOutputStream output,
            CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth depth) throws IOException {
        writeRetailSide(output, depth.bids());
        writeRetailSide(output, depth.asks());
    }

    private static CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth readRetailDepth(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth(
                readRetailSide(input, budget), readRetailSide(input, budget));
    }

    private static void writeRetailSide(DataOutputStream output,
            List<CareerOrderBookQuoteDepthHistorySnapshot.TopOrderDepth> levels)
            throws IOException {
        output.writeInt(levels.size());
        for (CareerOrderBookQuoteDepthHistorySnapshot.TopOrderDepth level : levels) {
            output.writeLong(Double.doubleToRawLongBits(level.price()));
            output.writeInt(level.remainingVolume());
        }
    }

    private static List<CareerOrderBookQuoteDepthHistorySnapshot.TopOrderDepth> readRetailSide(
            DataInputStream input, DecodeBudget budget) throws IOException {
        int count = input.readInt();
        if (count < 0 || count > 5 || count > input.available() / 12) {
            throw new IllegalArgumentException("Career retail depth count is invalid");
        }
        budget.consume(DECODED_RETAIL_LEVEL_BYTES * (long) count);
        List<CareerOrderBookQuoteDepthHistorySnapshot.TopOrderDepth> levels =
                new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            levels.add(new CareerOrderBookQuoteDepthHistorySnapshot.TopOrderDepth(
                    Double.longBitsToDouble(input.readLong()), input.readInt()));
        }
        return levels;
    }

    private static void writeLifecycleStamp(DataOutputStream output,
            CareerPublicActivityLifecycleStamp stamp) throws IOException {
        output.writeInt(stamp.day());
        output.writeByte(CareerOrderBookQuoteDepthHistorySnapshot.phaseCode(stamp.phase()));
        output.writeInt(stamp.tradingTicksCompleted());
        output.writeLong(stamp.phaseEpoch());
        output.writeInt(stamp.simulationTick());
    }

    private static void writeCompactStamp(DataOutputStream output,
            CareerPublicActivityLifecycleStamp stamp) throws IOException {
        output.writeInt(stamp.day());
        output.writeByte(CareerOrderBookQuoteDepthHistorySnapshot.phaseCode(stamp.phase()));
        output.writeInt(stamp.tradingTicksCompleted());
        output.writeLong(stamp.phaseEpoch());
        output.writeInt(stamp.simulationTick());
    }

    private static void writeDisplay(DataOutputStream output,
            CareerOrderBookQuoteDepthHistorySnapshot.DisplayValue display) throws IOException {
        output.writeLong(Double.doubleToRawLongBits(display.quotePrice()));
        writeFacts(output, display.facts());
        writeRetailDepth(output, display.retailQuoteDepth());
    }

    private static CareerPublicActivityLifecycleStamp readLifecycleStamp(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerPublicActivityLifecycleStamp(input.readInt(),
                CareerOrderBookQuoteDepthHistorySnapshot.phaseFromCode(input.readUnsignedByte()),
                input.readInt(),
                input.readLong(), input.readInt());
    }

    private static void writeCareerId(DataOutputStream output, CareerId careerId)
            throws IOException {
        UUID id = careerId.value();
        output.writeLong(id.getMostSignificantBits());
        output.writeLong(id.getLeastSignificantBits());
    }

    private static CareerId readCareerId(DataInputStream input) throws IOException {
        return new CareerId(new UUID(input.readLong(), input.readLong()));
    }

    private static int coverageCode(
            CareerOrderBookQuoteDepthHistorySnapshot.Coverage value) {
        return switch (Objects.requireNonNull(value, "coverage")) {
            case POST_INSTALL_PREFIX -> 1;
        };
    }

    private static CareerOrderBookQuoteDepthHistorySnapshot.Coverage coverageFromCode(int code) {
        return switch (code) {
            case 1 -> CareerOrderBookQuoteDepthHistorySnapshot.Coverage.POST_INSTALL_PREFIX;
            default -> throw new IllegalArgumentException("Career quote/depth coverage is unsupported");
        };
    }

    private static int failureCode(
            CareerOrderBookQuoteDepthHistorySnapshot.FailureState value) {
        return switch (Objects.requireNonNull(value, "failureState")) {
            case COMPLETE -> 1;
        };
    }

    private static CareerOrderBookQuoteDepthHistorySnapshot.FailureState failureFromCode(int code) {
        return switch (code) {
            case 1 -> CareerOrderBookQuoteDepthHistorySnapshot.FailureState.COMPLETE;
            default -> throw new IllegalArgumentException("Career quote/depth failure state is unsupported");
        };
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        byte[] bytes;
        try {
            ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(CharBuffer.wrap(Objects.requireNonNull(value, "text")));
            bytes = new byte[encoded.remaining()];
            encoded.get(bytes);
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career quote/depth text is malformed", malformed);
        }
        if (bytes.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException("Career quote/depth text is too long");
        }
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length < 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career quote/depth text length is invalid");
        }
        budget.consume(64L + 2L * length);
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career quote/depth text is malformed", malformed);
        }
    }

    private static long textCost(String value) {
        return 64L + 2L * value.getBytes(StandardCharsets.UTF_8).length;
    }

    private static int readCount(DataInputStream input, DecodeBudget budget, String label,
            int minimumBytes, int decodedBytesPerItem) throws IOException {
        int count = input.readInt();
        if (count < 0 || count > input.available() / minimumBytes) {
            throw new IllegalArgumentException("Career quote/depth " + label + " count is invalid");
        }
        budget.consume(decodedBytesPerItem * (long) count);
        return count;
    }

    private static final class DecodeBudget {
        private long remaining;

        private DecodeBudget(long decodedBudgetBytes) {
            remaining = decodedBudgetBytes;
        }

        private long remaining() {
            return remaining;
        }

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException("Career quote/depth decoded budget exceeded");
            }
            remaining -= bytes;
        }

        private void release(long bytes) {
            if (bytes < 0 || remaining > MAX_DECODED_BYTES - bytes) {
                throw new IllegalStateException(
                        "Career quote/depth decoded budget release is invalid");
            }
            remaining += bytes;
        }
    }

    private static final class BoundedOutput extends ByteArrayOutputStream {
        @Override
        public synchronized void write(int value) {
            if (size() >= MAX_ENCODED_BYTES) {
                throw new IllegalStateException("Career quote/depth encoded budget exceeded");
            }
            super.write(value);
        }

        @Override
        public synchronized void write(byte[] bytes, int offset, int length) {
            if (length < 0 || (long) size() + length > MAX_ENCODED_BYTES) {
                throw new IllegalStateException("Career quote/depth encoded budget exceeded");
            }
            super.write(bytes, offset, length);
        }
    }

    private static final class ComparingOutput extends java.io.OutputStream {
        private final byte[] expected;
        private long count;
        private boolean equal = true;

        private ComparingOutput(byte[] expected) {
            this.expected = Objects.requireNonNull(expected, "expected");
        }

        @Override
        public void write(int value) {
            requireCapacity(1);
            if (count >= expected.length || expected[(int) count] != (byte) value) equal = false;
            count++;
        }

        @Override
        public void write(byte[] values, int offset, int length) {
            Objects.requireNonNull(values, "values");
            if (offset < 0 || length < 0 || length > values.length - offset) {
                throw new IndexOutOfBoundsException();
            }
            requireCapacity(length);
            int comparableLength = (int) Math.min((long) length,
                    Math.max(0L, (long) expected.length - count));
            for (int index = 0; index < comparableLength; index++) {
                if (expected[(int) count + index] != values[offset + index]) equal = false;
            }
            if (comparableLength != length) equal = false;
            count += length;
        }

        private boolean matches() {
            return equal && count == expected.length;
        }

        private void requireCapacity(int addition) {
            if (addition < 0 || count + (long) addition > MAX_ENCODED_BYTES) {
                throw new IllegalStateException("Career quote/depth encoded budget exceeded");
            }
        }
    }
}
