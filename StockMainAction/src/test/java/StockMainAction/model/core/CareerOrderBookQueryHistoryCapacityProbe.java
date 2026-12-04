package StockMainAction.model.core;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Bounded candidate-size probe for the E3C.9 slot-9 nested query capacity gate.
 * This class is test-scope only and does not define a production wire format.
 */
public final class CareerOrderBookQueryHistoryCapacityProbe {
    private static final int BLOCK_VALUES = 1_024;
    private static final int COLUMN_HEADER_BYTES = 12;
    private static final int BLOCK_HEADER_AND_INDEX_BYTES = 17;
    private static final int VECTOR_REFERENCE_RESET = 16;
    private static final int VECTOR_REFERENCE_WINDOW = 4;
    private static final int VECTOR_HEADER_BYTES = 26;
    private static final int VECTOR_GROUP_INDEX_BYTES = 8;
    private static final int DEFLATE_VECTOR_BLOCK_BYTES = 64 * 1024;
    private static final int DEFLATE_VECTOR_BLOCK_INDEX_BYTES = 17;

    public record ColumnReport(String name, long rawBytes, long xorVarintBytes,
            long deflateBytes, long blockCount) { }

    public record VectorReport(long vectorCount, long rawIndexBytes,
            long otherXorVarintBytes, long encodedVectorBytes,
            long totalQueryCandidateBytes, long approximate15xQueryBytes,
            long deflate64kVectorBytes, long deflate64kTotalQueryBytes,
            long deflate64kApproximate15xQueryBytes,
            long rawVectors, long prefixSuffixVectors, long positionBitmapVectors,
            int resetInterval, int referenceWindow) { }

    public record Report(long currentPayloadBytes, long rawPrimitiveColumnBytes,
            long xorVarintCandidateBytes, long deflateCandidateBytes,
            int columnCount, long blockCount, List<ColumnReport> columns,
            VectorReport vectorCandidate,
            String javaRuntime) {
        public Report {
            columns = List.copyOf(columns);
        }

        @Override
        public String toString() {
            List<ColumnReport> largest = columns.stream()
                    .sorted((left, right) -> Long.compare(right.rawBytes(), left.rawBytes()))
                    .limit(8)
                    .toList();
            return "Report[currentPayloadBytes=" + currentPayloadBytes
                    + ", rawPrimitiveColumnBytes=" + rawPrimitiveColumnBytes
                    + ", xorVarintCandidateBytes=" + xorVarintCandidateBytes
                    + ", deflateCandidateBytes=" + deflateCandidateBytes
                    + ", columnCount=" + columnCount + ", blockCount=" + blockCount
                    + ", largestColumns=" + largest + ", vectorCandidate=" + vectorCandidate
                    + ", javaRuntime=" + javaRuntime + "]";
        }
    }

    private record Column(String name, Object values) { }

    private CareerOrderBookQueryHistoryCapacityProbe() { }

    public static Report measure(CareerOrderBookQueryHistorySnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        CareerOrderBookQueryHistorySoA data = snapshot.columns();
        List<Column> columns = columns(data);
        List<ColumnReport> columnReports = new ArrayList<>(columns.size());
        long rawBytes = 0L;
        long xorVarintBytes = 16L;
        long deflateBytes = 16L;
        long blocks = 0L;

        for (Column column : columns) {
            int length = length(column.values());
            int width = width(column.values());
            long columnRaw = Math.multiplyExact((long) length, width);
            long columnXor = COLUMN_HEADER_BYTES;
            long columnDeflate = COLUMN_HEADER_BYTES;
            long columnBlocks = 0L;
            rawBytes = Math.addExact(rawBytes, columnRaw);
            for (int start = 0; start < length;) {
                int count = Math.min(BLOCK_VALUES, length - start);
                long rawBlockBytes = Math.multiplyExact((long) count, width);
                byte[] raw = rawBlock(column.values(), start, count);
                long varintBytes = xorVarintPayloadBytes(column.values(), start, count);
                long xorBlock = Math.addExact(BLOCK_HEADER_AND_INDEX_BYTES,
                        varintBytes < rawBlockBytes ? varintBytes : rawBlockBytes);
                xorVarintBytes = Math.addExact(xorVarintBytes, xorBlock);
                columnXor = Math.addExact(columnXor, xorBlock);
                verifyXorVarintBlock(column.values(), start, count, raw, varintBytes);

                byte[] compressed = deflate(raw);
                long deflateBlock = Math.addExact(BLOCK_HEADER_AND_INDEX_BYTES,
                        compressed.length < raw.length ? compressed.length : raw.length);
                deflateBytes = Math.addExact(deflateBytes, deflateBlock);
                columnDeflate = Math.addExact(columnDeflate, deflateBlock);
                if (compressed.length < raw.length) {
                    if (!Arrays.equals(raw, inflate(compressed, raw.length))) {
                        throw new IllegalStateException("Deflate candidate did not round-trip");
                    }
                }
                blocks = Math.addExact(blocks, 1L);
                columnBlocks = Math.addExact(columnBlocks, 1L);
                start = Math.addExact(start, count);
            }
            columnReports.add(new ColumnReport(column.name(), columnRaw, columnXor,
                    columnDeflate, columnBlocks));
        }

        ColumnReport resultIndexes = columnReports.stream()
                .filter(column -> column.name().equals("resultOrderIndexes"))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("result index column is missing"));
        long otherXorBytes = Math.subtractExact(xorVarintBytes, resultIndexes.xorVarintBytes());
        VectorReport vectorCandidate = measureVectors(data, otherXorBytes);
        long currentPayload = CareerOrderBookQueryHistoryBinaryCodec.encode(snapshot).length;
        return new Report(currentPayload, rawBytes, xorVarintBytes, deflateBytes,
                columns.size(), blocks, columnReports, vectorCandidate,
                System.getProperty("java.runtime.version", "unknown"));
    }

    private enum VectorMode { RAW, PREFIX_SUFFIX, POSITION_BITMAP }

    private record VectorChoice(VectorMode mode, int reference, int prefix, int suffix,
            int bitWidth, long encodedBytes) { }

    private static VectorReport measureVectors(CareerOrderBookQueryHistorySoA data,
            long otherXorBytes) {
        int[] offsets = data.resultVectorOffsets;
        int[] indexes = data.resultOrderIndexes;
        if (offsets.length == 0 || offsets[0] != 0
                || offsets[offsets.length - 1] != indexes.length) {
            throw new IllegalStateException("Result vector offsets are not a complete prefix");
        }
        int vectorCount = offsets.length - 1;
        long rawIndexBytes = Math.multiplyExact((long) indexes.length, Integer.BYTES);
        long encodedVectorBytes = Math.multiplyExact(
                (vectorCount + (long) VECTOR_REFERENCE_RESET - 1L)
                        / VECTOR_REFERENCE_RESET,
                VECTOR_GROUP_INDEX_BYTES);
        ByteArrayOutputStream vectorStream = new ByteArrayOutputStream();
        long rawVectors = 0L;
        long prefixVectors = 0L;
        long bitmapVectors = 0L;

        for (int vector = 0; vector < vectorCount; vector++) {
            if (vector % VECTOR_REFERENCE_RESET == 0) {
                int groupStart = vector;
                int groupOffset = Math.addExact(vectorStream.size(),
                        VECTOR_GROUP_INDEX_BYTES);
                writeInt(vectorStream, groupStart);
                writeInt(vectorStream, groupOffset);
            }
            int start = offsets[vector];
            int end = offsets[vector + 1];
            if (start < 0 || end < start || end > indexes.length) {
                throw new IllegalStateException("Result vector offset is invalid");
            }
            int length = end - start;
            VectorChoice best = new VectorChoice(VectorMode.RAW, -1, 0, 0, 32,
                    Math.addExact(VECTOR_HEADER_BYTES,
                            Math.multiplyExact((long) length, Integer.BYTES)));
            int groupStart = vector - vector % VECTOR_REFERENCE_RESET;
            int firstReference = Math.max(groupStart, vector - VECTOR_REFERENCE_WINDOW);
            for (int reference = firstReference; reference < vector; reference++) {
                int referenceStart = offsets[reference];
                int referenceLength = offsets[reference + 1] - referenceStart;

                int prefix = commonPrefix(indexes, start, length,
                        referenceStart, referenceLength);
                int suffix = commonSuffix(indexes, start, length,
                        referenceStart, referenceLength, prefix);
                int middleStart = start + prefix;
                int middleCount = length - prefix - suffix;
                int middleWidth = bitWidth(indexes, middleStart, middleCount);
                if (middleWidth >= 0) {
                    long packed = packedLength(middleCount, middleWidth);
                    long cost = Math.addExact(VECTOR_HEADER_BYTES, packed);
                    if (cost < best.encodedBytes()) {
                        best = new VectorChoice(VectorMode.PREFIX_SUFFIX, reference,
                                prefix, suffix, middleWidth, cost);
                    }
                }

                if (referenceLength == length) {
                    int changedCount = changedCount(indexes, start, referenceStart, length);
                    int valueWidth = changedBitWidth(indexes, start, referenceStart, length);
                    if (valueWidth >= 0) {
                        long bitmapBytes = ((long) length + Byte.SIZE - 1L) / Byte.SIZE;
                        long valuesBytes = packedLength(changedCount, valueWidth);
                        long cost = Math.addExact(VECTOR_HEADER_BYTES,
                                Math.addExact(bitmapBytes, valuesBytes));
                        if (cost < best.encodedBytes()) {
                            best = new VectorChoice(VectorMode.POSITION_BITMAP, reference,
                                    0, 0, valueWidth, cost);
                        }
                    }
                }
            }

            verifyVectorChoice(indexes, offsets, vector, best);
            encodedVectorBytes = Math.addExact(encodedVectorBytes, best.encodedBytes());
            writeVectorRecord(vectorStream, indexes, offsets, vector, best);
            switch (best.mode()) {
                case RAW -> rawVectors = Math.addExact(rawVectors, 1L);
                case PREFIX_SUFFIX -> prefixVectors = Math.addExact(prefixVectors, 1L);
                case POSITION_BITMAP -> bitmapVectors = Math.addExact(bitmapVectors, 1L);
            }
        }

        if (vectorStream.size() != encodedVectorBytes) {
            throw new IllegalStateException("Vector stream size disagrees with its index budget");
        }
        long total = Math.addExact(otherXorBytes, encodedVectorBytes);
        long deflateVectorBytes = deflate64k(vectorStream.toByteArray());
        long deflateTotal = Math.addExact(otherXorBytes, deflateVectorBytes);
        return new VectorReport(vectorCount, rawIndexBytes, otherXorBytes,
                encodedVectorBytes, total, Math.multiplyExact(total, 15L),
                deflateVectorBytes, deflateTotal, Math.multiplyExact(deflateTotal, 15L),
                rawVectors, prefixVectors, bitmapVectors, VECTOR_REFERENCE_RESET,
                VECTOR_REFERENCE_WINDOW);
    }

    private static void writeVectorRecord(ByteArrayOutputStream output, int[] values,
            int[] offsets, int vector, VectorChoice choice) {
        int start = offsets[vector];
        int end = offsets[vector + 1];
        int length = end - start;
        byte[] payload;
        if (choice.mode() == VectorMode.RAW) {
            payload = rawBlock(values, start, length);
        } else if (choice.mode() == VectorMode.PREFIX_SUFFIX) {
            int middleStart = start + choice.prefix();
            int middleCount = length - choice.prefix() - choice.suffix();
            payload = pack(values, middleStart, middleCount, choice.bitWidth());
        } else {
            int referenceStart = offsets[choice.reference()];
            byte[] bitmap = new byte[Math.toIntExact(
                    ((long) length + Byte.SIZE - 1L) / Byte.SIZE)];
            int changed = 0;
            for (int index = 0; index < length; index++) {
                if (values[start + index] != values[referenceStart + index]) {
                    bitmap[index / Byte.SIZE] |= (byte) (1 << (index % Byte.SIZE));
                    changed++;
                }
            }
            int[] changedValues = new int[changed];
            int next = 0;
            for (int index = 0; index < length; index++) {
                if ((bitmap[index / Byte.SIZE] & (1 << (index % Byte.SIZE))) != 0) {
                    changedValues[next++] = values[start + index];
                }
            }
            byte[] packed = pack(changedValues, 0, changedValues.length, choice.bitWidth());
            ByteArrayOutputStream combined = new ByteArrayOutputStream(
                    Math.addExact(bitmap.length, packed.length));
            combined.write(bitmap, 0, bitmap.length);
            combined.write(packed, 0, packed.length);
            payload = combined.toByteArray();
        }

        output.write(choice.mode().ordinal());
        writeInt(output, choice.reference());
        writeInt(output, length);
        writeInt(output, choice.prefix());
        writeInt(output, choice.suffix());
        output.write(choice.bitWidth());
        writeInt(output, payload.length);
        writeInt(output, 0); // canonical reserved field
        output.write(payload, 0, payload.length);
    }

    private static void writeInt(ByteArrayOutputStream output, int value) {
        output.write((value >>> 24) & 0xff);
        output.write((value >>> 16) & 0xff);
        output.write((value >>> 8) & 0xff);
        output.write(value & 0xff);
    }

    private static long deflate64k(byte[] vectorStream) {
        long encodedBytes = 16L;
        for (int offset = 0; offset < vectorStream.length;) {
            int length = Math.min(DEFLATE_VECTOR_BLOCK_BYTES, vectorStream.length - offset);
            byte[] raw = Arrays.copyOfRange(vectorStream, offset, offset + length);
            byte[] compressed = deflate(raw);
            byte[] selected = compressed.length < raw.length ? compressed : raw;
            if (selected == compressed) {
                if (!Arrays.equals(raw, inflate(compressed, raw.length))) {
                    throw new IllegalStateException("64 KiB vector Deflate block did not round-trip");
                }
            } else if (!Arrays.equals(raw,
                    Arrays.copyOfRange(vectorStream, offset, offset + length))) {
                throw new IllegalStateException("Raw 64 KiB vector block changed bytes");
            }
            encodedBytes = Math.addExact(encodedBytes,
                    Math.addExact(DEFLATE_VECTOR_BLOCK_INDEX_BYTES, selected.length));
            offset = Math.addExact(offset, length);
        }
        return encodedBytes;
    }

    private static int commonPrefix(int[] values, int start, int length,
            int referenceStart, int referenceLength) {
        int limit = Math.min(length, referenceLength);
        int count = 0;
        while (count < limit && values[start + count] == values[referenceStart + count]) count++;
        return count;
    }

    private static int commonSuffix(int[] values, int start, int length,
            int referenceStart, int referenceLength, int prefix) {
        int limit = Math.min(length, referenceLength) - prefix;
        int count = 0;
        while (count < limit
                && values[start + length - count - 1]
                        == values[referenceStart + referenceLength - count - 1]) {
            count++;
        }
        return count;
    }

    private static int bitWidth(int[] values, int start, int count) {
        int max = 0;
        for (int index = start; index < start + count; index++) {
            if (values[index] < 0) return -1;
            max = Math.max(max, values[index]);
        }
        return Integer.SIZE - Integer.numberOfLeadingZeros(max);
    }

    private static int changedCount(int[] values, int start, int referenceStart, int length) {
        int count = 0;
        for (int index = 0; index < length; index++) {
            if (values[start + index] != values[referenceStart + index]) count++;
        }
        return count;
    }

    private static int changedBitWidth(int[] values, int start, int referenceStart, int length) {
        int max = 0;
        for (int index = 0; index < length; index++) {
            if (values[start + index] != values[referenceStart + index]) {
                if (values[start + index] < 0) return -1;
                max = Math.max(max, values[start + index]);
            }
        }
        return Integer.SIZE - Integer.numberOfLeadingZeros(max);
    }

    private static long packedLength(int count, int bitWidth) {
        long bits = Math.multiplyExact((long) count, bitWidth);
        return Math.addExact(bits, Byte.SIZE - 1L) / Byte.SIZE;
    }

    private static void verifyVectorChoice(int[] values, int[] offsets, int vector,
            VectorChoice choice) {
        int start = offsets[vector];
        int end = offsets[vector + 1];
        int length = end - start;
        if (choice.mode() == VectorMode.RAW) return;
        int referenceStart = offsets[choice.reference()];
        int referenceLength = offsets[choice.reference() + 1] - referenceStart;
        if (choice.mode() == VectorMode.PREFIX_SUFFIX) {
            int prefix = choice.prefix();
            int suffix = choice.suffix();
            int middleStart = start + prefix;
            int middleCount = length - prefix - suffix;
            byte[] packed = pack(values, middleStart, middleCount, choice.bitWidth());
            for (int index = 0; index < prefix; index++) {
                if (values[start + index] != values[referenceStart + index]) {
                    throw new IllegalStateException("Prefix candidate changed vector order");
                }
            }
            for (int index = 0; index < middleCount; index++) {
                if (readPacked(packed, index, choice.bitWidth()) != values[middleStart + index]) {
                    throw new IllegalStateException("Packed prefix middle changed a value");
                }
            }
            for (int index = 0; index < suffix; index++) {
                if (values[end - suffix + index]
                        != values[referenceStart + referenceLength - suffix + index]) {
                    throw new IllegalStateException("Suffix candidate changed vector order");
                }
            }
            return;
        }

        if (referenceLength != length) {
            throw new IllegalStateException("Position bitmap reference length differs");
        }
        byte[] bitmap = new byte[Math.toIntExact(
                ((long) length + Byte.SIZE - 1L) / Byte.SIZE)];
        int changed = 0;
        for (int index = 0; index < length; index++) {
            if (values[start + index] != values[referenceStart + index]) {
                bitmap[index / Byte.SIZE] |= (byte) (1 << (index % Byte.SIZE));
                changed++;
            }
        }
        int[] changedValues = new int[changed];
        int next = 0;
        for (int index = 0; index < length; index++) {
            if ((bitmap[index / Byte.SIZE] & (1 << (index % Byte.SIZE))) != 0) {
                changedValues[next++] = values[start + index];
            }
        }
        byte[] packed = pack(changedValues, 0, changedValues.length, choice.bitWidth());
        next = 0;
        for (int index = 0; index < length; index++) {
            int decoded = (bitmap[index / Byte.SIZE] & (1 << (index % Byte.SIZE))) == 0
                    ? values[referenceStart + index]
                    : readPacked(packed, next++, choice.bitWidth());
            if (decoded != values[start + index]) {
                throw new IllegalStateException("Position bitmap changed vector order/value");
            }
        }
    }

    private static byte[] pack(int[] values, int start, int count, int bitWidth) {
        long byteLength = packedLength(count, bitWidth);
        byte[] packed = new byte[Math.toIntExact(byteLength)];
        long bitOffset = 0L;
        for (int index = start; index < start + count; index++) {
            long value = Integer.toUnsignedLong(values[index]);
            for (int bit = 0; bit < bitWidth; bit++) {
                if (((value >>> bit) & 1L) != 0L) {
                    long target = bitOffset + bit;
                    packed[Math.toIntExact(target / Byte.SIZE)]
                            |= (byte) (1 << (target % Byte.SIZE));
                }
            }
            bitOffset += bitWidth;
        }
        return packed;
    }

    private static int readPacked(byte[] packed, int valueIndex, int bitWidth) {
        long bitOffset = Math.multiplyExact((long) valueIndex, bitWidth);
        int value = 0;
        for (int bit = 0; bit < bitWidth; bit++) {
            long source = bitOffset + bit;
            int next = (packed[Math.toIntExact(source / Byte.SIZE)] >>> (source % Byte.SIZE)) & 1;
            value |= next << bit;
        }
        return value;
    }

    private static List<Column> columns(CareerOrderBookQueryHistorySoA data) {
        List<Column> columns = new ArrayList<>();
        columns.add(new Column("consumerDays", data.consumerDays));
        columns.add(new Column("consumerFirstQueries", data.consumerFirstQueries));
        columns.add(new Column("consumerKindStringIds", data.consumerKindStringIds));
        columns.add(new Column("consumerOrdinals", data.consumerOrdinals));
        columns.add(new Column("consumerPassStamps", data.consumerPassStamps));
        columns.add(new Column("consumerPayloadIndexes", data.consumerPayloadIndexes));
        columns.add(new Column("consumerPhases", data.consumerPhases));
        columns.add(new Column("consumerProfileStringIds", data.consumerProfileStringIds));
        columns.add(new Column("consumerQueryCounts", data.consumerQueryCounts));
        columns.add(new Column("consumerReservedCapacities", data.consumerReservedCapacities));
        columns.add(new Column("consumerSimulationTicks", data.consumerSimulationTicks));
        columns.add(new Column("consumerTradingTicks", data.consumerTradingTicks));
        columns.add(new Column("consumerLastQueries", data.consumerLastQueries));
        columns.add(new Column("consumerPhaseEpochs", data.consumerPhaseEpochs));
        columns.add(new Column("manifestKindStringIds", data.manifestKindStringIds));
        columns.add(new Column("manifestOffsets", data.manifestOffsets));
        columns.add(new Column("orderDisplayNameStringIds", data.orderDisplayNameStringIds));
        columns.add(new Column("orderIdStringIds", data.orderIdStringIds));
        columns.add(new Column("orderLogicalPlacementTicks", data.orderLogicalPlacementTicks));
        columns.add(new Column("orderOriginalVolumes", data.orderOriginalVolumes));
        columns.add(new Column("orderPriceBits", data.orderPriceBits));
        columns.add(new Column("orderRemainingVolumes", data.orderRemainingVolumes));
        columns.add(new Column("orderSequences", data.orderSequences));
        columns.add(new Column("orderSides", data.orderSides));
        columns.add(new Column("orderSimulation", data.orderSimulation));
        columns.add(new Column("orderStatuses", data.orderStatuses));
        columns.add(new Column("orderTimestamps", data.orderTimestamps));
        columns.add(new Column("orderTraderTypeStringIds", data.orderTraderTypeStringIds));
        columns.add(new Column("orderTypes", data.orderTypes));
        columns.add(new Column("passConsumerCounts", data.passConsumerCounts));
        columns.add(new Column("passFirstConsumers", data.passFirstConsumers));
        columns.add(new Column("passManifestIndexes", data.passManifestIndexes));
        columns.add(new Column("passStamps", data.passStamps));
        columns.add(new Column("queryCallsiteStringIds", data.queryCallsiteStringIds));
        columns.add(new Column("queryConsumerSequences", data.queryConsumerSequences));
        columns.add(new Column("queryCountLimits", data.queryCountLimits));
        columns.add(new Column("queryIntResults", data.queryIntResults));
        columns.add(new Column("queryKinds", data.queryKinds));
        columns.add(new Column("queryOrdinals", data.queryOrdinals));
        columns.add(new Column("queryPayloadIndexes", data.queryPayloadIndexes));
        columns.add(new Column("queryPredicatePriceBits", data.queryPredicatePriceBits));
        columns.add(new Column("queryQuoteDepthSequences", data.queryQuoteDepthSequences));
        columns.add(new Column("queryResultVectorIndexes", data.queryResultVectorIndexes));
        columns.add(new Column("querySides", data.querySides));
        columns.add(new Column("queryToleranceBits", data.queryToleranceBits));
        columns.add(new Column("queryTraderTypeStringIds", data.queryTraderTypeStringIds));
        columns.add(new Column("resultOrderIndexes", data.resultOrderIndexes));
        columns.add(new Column("resultVectorOffsets", data.resultVectorOffsets));
        columns.add(new Column("stringOffsets", data.stringOffsets));
        columns.add(new Column("stringUtf8", data.stringUtf8));
        return List.copyOf(columns);
    }

    private static int length(Object values) {
        if (values instanceof int[] array) return array.length;
        if (values instanceof long[] array) return array.length;
        if (values instanceof byte[] array) return array.length;
        throw new IllegalArgumentException("Unsupported query-history column type");
    }

    private static int width(Object values) {
        if (values instanceof int[]) return Integer.BYTES;
        if (values instanceof long[]) return Long.BYTES;
        if (values instanceof byte[]) return Byte.BYTES;
        throw new IllegalArgumentException("Unsupported query-history column type");
    }

    private static byte[] rawBlock(Object values, int start, int count) {
        int width = width(values);
        ByteBuffer raw = ByteBuffer.allocate(Math.multiplyExact(count, width))
                .order(ByteOrder.BIG_ENDIAN);
        if (values instanceof int[] array) {
            for (int index = start; index < start + count; index++) raw.putInt(array[index]);
        } else if (values instanceof long[] array) {
            for (int index = start; index < start + count; index++) raw.putLong(array[index]);
        } else if (values instanceof byte[] array) {
            raw.put(array, start, count);
        }
        return raw.array();
    }

    private static long xorVarintPayloadBytes(Object values, int start, int count) {
        if (values instanceof byte[]) return Math.multiplyExact((long) count, Byte.BYTES);
        long bytes = 0L;
        long previous = 0L;
        for (int index = start; index < start + count; index++) {
            long current = values instanceof int[] ints
                    ? Integer.toUnsignedLong(ints[index]) : ((long[]) values)[index];
            bytes = Math.addExact(bytes, unsignedVarLongLength(current ^ previous));
            previous = current;
        }
        return bytes;
    }

    private static void verifyXorVarintBlock(Object values, int start, int count,
            byte[] raw, long encodedBytes) {
        if (values instanceof byte[]) {
            if (!Arrays.equals(raw, rawBlock(values, start, count))) {
                throw new IllegalStateException("Raw byte candidate changed a query column");
            }
            return;
        }
        ByteArrayOutputStream encoded = new ByteArrayOutputStream();
        long previous = 0L;
        for (int index = start; index < start + count; index++) {
            long current = values instanceof int[] ints
                    ? Integer.toUnsignedLong(ints[index]) : ((long[]) values)[index];
            writeUnsignedVarLong(encoded, current ^ previous);
            previous = current;
        }
        byte[] candidate = encoded.toByteArray();
        if (candidate.length != encodedBytes) {
            throw new IllegalStateException("Varint measurement length disagrees with encoder");
        }
        if (candidate.length >= raw.length) {
            if (!Arrays.equals(raw, rawBlock(values, start, count))) {
                throw new IllegalStateException("Raw fallback changed a query column");
            }
            return;
        }
        int cursor = 0;
        previous = 0L;
        for (int index = start; index < start + count; index++) {
            VarLong decoded = readUnsignedVarLong(candidate, cursor);
            cursor = decoded.nextOffset();
            long current = previous ^ decoded.value();
            if (values instanceof int[] ints) {
                if (current > 0xffff_ffffL || (int) current != ints[index]) {
                    throw new IllegalStateException("Varint candidate changed an int column");
                }
            } else if (current != ((long[]) values)[index]) {
                throw new IllegalStateException("Varint candidate changed a long column");
            }
            previous = current;
        }
        if (cursor != candidate.length) {
            throw new IllegalStateException("Varint candidate has trailing bytes");
        }
    }

    private static void writeUnsignedVarLong(ByteArrayOutputStream output, long value) {
        while ((value & ~0x7fL) != 0L) {
            output.write((int) (value & 0x7fL) | 0x80);
            value >>>= 7;
        }
        output.write((int) value);
    }

    private static long unsignedVarLongLength(long value) {
        long count = 1L;
        while ((value & ~0x7fL) != 0L) {
            value >>>= 7;
            count++;
        }
        return count;
    }

    private record VarLong(long value, int nextOffset) { }

    private static VarLong readUnsignedVarLong(byte[] bytes, int offset) {
        long value = 0L;
        int shift = 0;
        int cursor = offset;
        while (cursor < bytes.length && shift < Long.SIZE) {
            int next = bytes[cursor++] & 0xff;
            int payload = next & 0x7f;
            if (shift == 63 && payload > 1) {
                throw new IllegalStateException("Varint candidate overflows long");
            }
            value |= (long) payload << shift;
            if ((next & 0x80) == 0) {
                if (unsignedVarLongLength(value) != cursor - offset) {
                    throw new IllegalStateException("Varint candidate is not shortest form");
                }
                return new VarLong(value, cursor);
            }
            shift += 7;
        }
        throw new IllegalStateException("Varint candidate is truncated");
    }

    private static byte[] deflate(byte[] raw) {
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION, true);
        try {
            deflater.setStrategy(Deflater.DEFAULT_STRATEGY);
            deflater.setInput(raw);
            deflater.finish();
            ByteArrayOutputStream encoded = new ByteArrayOutputStream();
            byte[] buffer = new byte[4_096];
            while (!deflater.finished()) {
                int count = deflater.deflate(buffer);
                if (count <= 0) throw new IllegalStateException("Deflate candidate stalled");
                encoded.write(buffer, 0, count);
            }
            return encoded.toByteArray();
        } finally {
            deflater.end();
        }
    }

    private static byte[] inflate(byte[] encoded, int expectedLength) {
        Inflater inflater = new Inflater(true);
        try {
            inflater.setInput(encoded);
            byte[] decoded = new byte[expectedLength];
            int offset = 0;
            while (!inflater.finished() && offset < decoded.length) {
                int count;
                try {
                    count = inflater.inflate(decoded, offset, decoded.length - offset);
                } catch (DataFormatException exception) {
                    throw new IllegalStateException("Deflate candidate is invalid", exception);
                }
                if (count <= 0) {
                    if (inflater.needsDictionary() || inflater.needsInput()) break;
                    throw new IllegalStateException("Inflate candidate stalled");
                }
                offset += count;
            }
            if (!inflater.finished() || offset != expectedLength || inflater.getRemaining() != 0) {
                throw new IllegalStateException("Deflate candidate length is invalid");
            }
            return decoded;
        } finally {
            inflater.end();
        }
    }
}
