package StockMainAction.model.core;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingDaySnapshot;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.util.qch1.Qch1StreamingContainer;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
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

/** Explicit bounded binary schema for the Career OrderBook query-history owner. */
public final class CareerOrderBookQueryHistoryBinaryCodec {
    private static final int MAGIC = 0x434F5148; // COQH
    private static final int SCHEMA_REVISION = 4;
    private static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 256L * 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 1024 * 1024;
    private static final long FIXED_HEADER_BYTES = 13L * Integer.BYTES + 5L * Long.BYTES;

    private CareerOrderBookQueryHistoryBinaryCodec() { }

    public static byte[] encode(CareerOrderBookQueryHistorySnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        try {
            BoundedOutput buffer = new BoundedOutput();
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                writeSnapshot(snapshot, output);
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory Career query-history encode failed",
                    impossible);
        }
    }

    private static void writeSnapshot(CareerOrderBookQueryHistorySnapshot snapshot,
            DataOutputStream output) throws IOException {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupported(snapshot);
        CareerOrderBookQueryHistoryEventStream data = snapshot.eventStream();
        long containerLength = data.qchContainerLength(
                MAX_ENCODED_BYTES - FIXED_HEADER_BYTES);
        if (containerLength < 0L || containerLength > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Career query-history QCH1 length is invalid");
        }
        output.writeInt(MAGIC);
        output.writeInt(SCHEMA_REVISION);
        output.writeInt(snapshot.revision());
        output.writeInt(0); // POST_INSTALL_PREFIX
        output.writeInt(0); // COMPLETE
        writeCareerId(output, snapshot.careerId());
        output.writeLong(snapshot.generation());
        output.writeInt(snapshot.day());
        output.writeInt(CareerOrderBookQueryHistorySoA.phaseCode(snapshot.phase()));
        output.writeInt(snapshot.tradingTicksCompleted());
        output.writeLong(snapshot.phaseEpoch());
        output.writeInt(snapshot.simulationTick());
        output.writeLong(snapshot.quoteDepthSourceHighWater());
        output.writeInt(data.size(CareerOrderBookQueryHistoryEventStream.Type.PASS));
        output.writeInt(data.size(CareerOrderBookQueryHistoryEventStream.Type.CONSUMER));
        output.writeInt(data.size(CareerOrderBookQueryHistoryEventStream.Type.QUERY));
        output.writeInt(Math.toIntExact(containerLength));
        data.writeQchContainer(output, MAX_ENCODED_BYTES - FIXED_HEADER_BYTES);
    }

    public static CareerOrderBookQueryHistorySnapshot decode(byte[] encoded) {
        return decodeWithinBudget(encoded, MAX_DECODED_BYTES);
    }

    static CareerOrderBookQueryHistorySnapshot decodeWithinBudget(byte[] encoded,
            long decodedBudgetBytes) {
        return decodeWithinBudget(encoded, decodedBudgetBytes, false);
    }

    static CareerOrderBookQueryHistorySnapshot decodeWithinBudget(byte[] encoded,
            long decodedBudgetBytes, boolean encodedBytesAlreadyCounted) {
        Objects.requireNonNull(encoded, "encoded");
        return decodeWithinBudget(encoded, 0, encoded.length, decodedBudgetBytes,
                encodedBytesAlreadyCounted);
    }

    static CareerOrderBookQueryHistorySnapshot decodeWithinBudget(byte[] encoded,
            int offset, int length, long decodedBudgetBytes,
            boolean encodedBytesAlreadyCounted) {
        return decodeWithinBudget(encoded, offset, length, decodedBudgetBytes,
                encodedBytesAlreadyCounted, null);
    }

    static CareerOrderBookQueryHistorySnapshot decodeWithinBudget(byte[] encoded,
            int offset, int length, long decodedBudgetBytes,
            boolean encodedBytesAlreadyCounted,
            CareerOrderBookSlot9LifecycleBudget sourcePool) {
        Objects.requireNonNull(encoded, "encoded");
        if (offset < 0 || length <= 0 || length > MAX_ENCODED_BYTES
                || offset > encoded.length - length) {
            throw new IllegalArgumentException("Career query-history payload length is invalid");
        }
        if (decodedBudgetBytes < 0 || decodedBudgetBytes > MAX_DECODED_BYTES) {
            throw new IllegalArgumentException("Career query-history budget is invalid");
        }
        CareerOrderBookQueryHistoryEventStream eventStream = null;
        CareerOrderBookQueryHistoryOwner eventReader = null;
        try (DataInputStream input = new DataInputStream(
                new ByteArrayInputStream(encoded, offset, length))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career query-history schema is unsupported");
            }
            int revision = input.readInt();
            int coverageCode = input.readInt();
            int failureCode = input.readInt();
            CareerId careerId = readCareerId(input);
            long generation = input.readLong();
            int day = input.readInt();
            CareerTradingPhase phase = CareerOrderBookQueryHistorySoA.phase(input.readInt());
            int tradingTicks = input.readInt();
            long phaseEpoch = input.readLong();
            int simulationTick = input.readInt();
            long quoteDepthSourceHighWater = input.readLong();
            int passCount = readCount(input, "pass");
            int consumerCount = readCount(input, "consumer");
            int queryCount = readCount(input, "query");
            int containerLength = readCount(input, "QCH1 container byte");
            if (revision != CareerOrderBookQueryHistorySnapshot.REVISION
                    || coverageCode != 0 || failureCode != 0
                    || containerLength < 20 || containerLength != input.available()) {
                throw new IllegalArgumentException(
                        "Career query-history owner header is unsupported");
            }
            int containerOffset = Math.addExact(offset, Math.toIntExact(length
                    - input.available()));
            long rawBytes = qchRawLength(encoded, containerOffset, containerLength);
            long estimated = CareerOrderBookQueryHistoryEventStream.estimateLogicalBytes(
                    rawBytes, passCount, consumerCount, queryCount);
            if (rawBytes < 0L || estimated == Long.MAX_VALUE
                    || estimated > decodedBudgetBytes || estimated > MAX_DECODED_BYTES
                    || (!encodedBytesAlreadyCounted
                            && length > decodedBudgetBytes - estimated)) {
                throw new IllegalArgumentException(
                        "Career query-history decoded budget exceeded");
            }

            CareerOrderBookSlot9LifecycleBudget lifecycleBudget = sourcePool == null
                    ? new CareerOrderBookSlot9LifecycleBudget(careerId) : sourcePool;
            if (!careerId.equals(lifecycleBudget.careerId())) {
                throw new IllegalArgumentException(
                        "Career query-history source pool belongs to another Career");
            }
            Qch1StreamingContainer container = Qch1StreamingContainer.decode(encoded,
                    containerOffset, containerLength, lifecycleBudget);
            try {
                eventStream = CareerOrderBookQueryHistoryEventStream.fromQchContainer(
                        container, lifecycleBudget, passCount, consumerCount, queryCount);
                container = null;
            } finally {
                if (container != null) container.close();
            }
            CareerOrderBookSlot9LifecycleHandle handle =
                    CareerOrderBookSlot9LifecycleHandle.standalone(careerId,
                            generation, lifecycleBudget);
            eventReader = CareerOrderBookQueryHistoryOwner.snapshotReader(careerId, generation,
                            simulationTick, handle, eventStream);
            CareerTradingDaySnapshot dayState = new CareerTradingDaySnapshot(day, phase,
                    tradingTicks, phaseEpoch, false, "");
            CareerOrderBookQueryHistorySnapshot snapshot =
                    CareerOrderBookQueryHistorySnapshot.fromEventStream(careerId, generation,
                            dayState, simulationTick, quoteDepthSourceHighWater,
                            eventStream, eventReader);
            validateEventRecords(snapshot);
            requireSupported(snapshot);
            eventStream = null;
            eventReader = null;
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            closeDecodeResources(eventReader, eventStream, failure);
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career query-history payload is malformed", failure);
        } catch (Error failure) {
            closeDecodeResources(eventReader, eventStream, failure);
            throw failure;
        }
    }

    private static void closeDecodeResources(CareerOrderBookQueryHistoryOwner eventReader,
            CareerOrderBookQueryHistoryEventStream eventStream, Throwable failure) {
        try {
            if (eventReader != null) {
                eventReader.close();
            } else if (eventStream != null) {
                eventStream.close();
            }
        } catch (RuntimeException | Error closeFailure) {
            failure.addSuppressed(closeFailure);
        }
    }

    public static CareerOrderBookQueryHistorySnapshot roundTrip(
            CareerOrderBookQueryHistorySnapshot snapshot) {
        return decode(encode(snapshot));
    }

    public static boolean hasSameEncoding(CareerOrderBookQueryHistorySnapshot left,
            CareerOrderBookQueryHistorySnapshot right) {
        byte[] expected = encode(left);
        try {
            requireSupported(right);
            ComparingOutput comparison = new ComparingOutput(expected);
            try (DataOutputStream output = new DataOutputStream(comparison)) {
                writeSnapshot(right, output);
            } catch (IOException impossible) {
                throw new IllegalStateException(
                        "in-memory Career query-history comparison failed", impossible);
            }
            return comparison.matches();
        } finally {
            Arrays.fill(expected, (byte) 0);
        }
    }

    private static void requireSupported(CareerOrderBookQueryHistorySnapshot snapshot) {
        if (!"CAREER_ORDER_BOOK_QUERY_HISTORY".equals(snapshot.producerKind())
                || !"ORDER_BOOK:PRIMARY".equals(snapshot.producerInstance())
                || snapshot.revision() != CareerOrderBookQueryHistorySnapshot.REVISION
                || snapshot.coverage()
                        != CareerOrderBookQueryHistorySnapshot.Coverage.POST_INSTALL_PREFIX
                || snapshot.failureState()
                        != CareerOrderBookQueryHistorySnapshot.FailureState.COMPLETE
                || snapshot.pendingCount() != 0
                || snapshot.phase() != CareerTradingPhase.AFTER_MARKET
                || snapshot.tradingTicksCompleted() != 1_200
                || estimateDecodedBytes(snapshot) > MAX_DECODED_BYTES) {
            throw new IllegalArgumentException("Career query-history owner scope is unsupported");
        }
    }

    static long decodedCost(CareerOrderBookQueryHistorySnapshot snapshot) {
        return estimateDecodedBytes(snapshot);
    }

    static long encodedSize(CareerOrderBookQueryHistorySnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        try {
            return Math.addExact(FIXED_HEADER_BYTES, snapshot.eventStream()
                    .qchContainerLength(MAX_ENCODED_BYTES - FIXED_HEADER_BYTES));
        } catch (ArithmeticException overflow) {
            return Long.MAX_VALUE;
        }
    }

    private static long estimateDecodedBytes(CareerOrderBookQueryHistorySnapshot snapshot) {
        return snapshot.estimatedLogicalBytes();
    }

    private static long qchRawLength(byte[] encoded, int offset, int length) {
        if (offset < 0 || length < 20 || offset > encoded.length - length) return -1L;
        return ByteBuffer.wrap(encoded, offset, length).slice()
                .order(java.nio.ByteOrder.BIG_ENDIAN).getLong(8);
    }

    private static void validateEventRecords(
            CareerOrderBookQueryHistorySnapshot snapshot) {
        int expectedConsumerSequence = 0;
        long previousPassStamp = 0L;
        for (int index = 0; index < snapshot.passes().size(); index++) {
            CareerOrderBookQueryHistorySnapshot.PassRecord pass =
                    snapshot.passes().get(index);
            if (pass.sequence() != index || pass.passStamp() <= previousPassStamp
                    || pass.firstConsumerSequence() != expectedConsumerSequence
                    || pass.consumerCount() < 0
                    || (long) expectedConsumerSequence + pass.consumerCount()
                            > snapshot.consumers().size()
                    || pass.expectedConsumerKinds().size() != pass.consumerCount()) {
                throw new IllegalArgumentException("Career query pass prefix is invalid");
            }
            for (int ordinal = 0; ordinal < pass.consumerCount(); ordinal++) {
                CareerOrderBookQueryHistorySnapshot.ConsumerRecord consumer =
                        snapshot.consumers().get(Math.addExact(expectedConsumerSequence, ordinal));
                if (consumer.passStamp() != pass.passStamp()
                        || consumer.ordinal() != ordinal
                        || !consumer.consumerKind().equals(
                                pass.expectedConsumerKinds().get(ordinal))) {
                    throw new IllegalArgumentException(
                            "Career query pass consumer manifest differs");
                }
            }
            expectedConsumerSequence = Math.addExact(
                    expectedConsumerSequence, pass.consumerCount());
            previousPassStamp = pass.passStamp();
        }
        if (expectedConsumerSequence != snapshot.consumers().size()) {
            throw new IllegalArgumentException(
                    "Career query consumer is outside the completed pass prefix");
        }

        long expectedQuery = 0L;
        long previousPass = 0L;
        int previousOrdinal = -1;
        for (int index = 0; index < snapshot.consumers().size(); index++) {
            CareerOrderBookQueryHistorySnapshot.ConsumerRecord consumer =
                    snapshot.consumers().get(index);
            if (consumer.sequence() != index || consumer.passStamp() < previousPass
                    || consumer.queryCount() < 0
                    || (consumer.passStamp() == previousPass
                            ? consumer.ordinal() != previousOrdinal + 1
                            : consumer.ordinal() != 0)
                    || consumer.lifecycleStamp().simulationTick() > snapshot.simulationTick()) {
                throw new IllegalArgumentException("Career query consumer prefix is invalid");
            }
            previousPass = consumer.passStamp();
            previousOrdinal = consumer.ordinal();
            for (int ordinal = 0; ordinal < consumer.queryCount(); ordinal++) {
                if (expectedQuery >= snapshot.queries().size()) {
                    throw new IllegalArgumentException("Career query history is truncated");
                }
                CareerOrderBookQueryHistorySnapshot.QueryRecord query =
                        snapshot.queries().get(Math.toIntExact(expectedQuery));
                if (query.sequence() != expectedQuery
                        || query.consumerSequence() != index
                        || query.ordinal() != ordinal
                        || query.quoteDepthSourceSequence()
                                > snapshot.quoteDepthSourceHighWater()) {
                    throw new IllegalArgumentException("Career query prefix is invalid");
                }
                expectedQuery = Math.addExact(expectedQuery, 1L);
            }
            if (consumer.queryCount() > 0
                    && (consumer.firstQuerySequence()
                            != expectedQuery - consumer.queryCount()
                            || consumer.lastQuerySequence() != expectedQuery - 1L)) {
                throw new IllegalArgumentException("Career query link is invalid");
            }
        }
        if (expectedQuery != snapshot.queries().size()) {
            throw new IllegalArgumentException("Career query history has an orphan row");
        }
    }

    private static int readCount(DataInputStream input, String label) throws IOException {
        int count = input.readInt();
        if (count < 0) {
            throw new IllegalArgumentException("Career query-history " + label + " count is invalid");
        }
        return count;
    }

    private static long expectedWireBytes(int passes, int manifests, int manifestKinds,
            int consumers, int consumerPayloads, int queries, int queryPayloads,
            int orders, int vectors, int resultIndexes, int strings, int stringBytes) {
        try {
            long bytes = 0;
            bytes = Math.addExact(bytes, Math.multiplyExact((long) passes, 20L));
            bytes = Math.addExact(bytes, Math.multiplyExact((long) manifests + 1L, 4L));
            bytes = Math.addExact(bytes, Math.multiplyExact((long) manifestKinds, 4L));
            bytes = Math.addExact(bytes, Math.multiplyExact((long) consumers, 32L));
            bytes = Math.addExact(bytes, Math.multiplyExact((long) consumerPayloads, 37L));
            bytes = Math.addExact(bytes, Math.multiplyExact((long) queries, 24L));
            bytes = Math.addExact(bytes, Math.multiplyExact((long) queryPayloads, 38L));
            bytes = Math.addExact(bytes, Math.multiplyExact((long) orders, 56L));
            bytes = Math.addExact(bytes, Math.multiplyExact((long) vectors + 1L, 4L));
            bytes = Math.addExact(bytes, Math.multiplyExact((long) resultIndexes, 4L));
            bytes = Math.addExact(bytes, Math.multiplyExact((long) strings + 1L, 4L));
            return Math.addExact(bytes, stringBytes);
        } catch (ArithmeticException overflow) {
            return Long.MAX_VALUE;
        }
    }

    private static int[] readInts(DataInputStream input, int count) throws IOException {
        int[] values = new int[count];
        for (int i = 0; i < count; i++) values[i] = input.readInt();
        return values;
    }

    private static long[] readLongs(DataInputStream input, int count) throws IOException {
        long[] values = new long[count];
        for (int i = 0; i < count; i++) values[i] = input.readLong();
        return values;
    }

    private static byte[] readBytes(DataInputStream input, int count) throws IOException {
        byte[] values = input.readNBytes(count);
        if (values.length != count) throw new EOFException();
        return values;
    }

    private static void writeInts(DataOutputStream output, int[] values) throws IOException {
        for (int value : values) output.writeInt(value);
    }

    private static void writeLongs(DataOutputStream output, long[] values) throws IOException {
        for (long value : values) output.writeLong(value);
    }

    private static void validateStringTable(int[] offsets, byte[] bytes) {
        if (offsets.length == 0 || offsets[0] != 0
                || offsets[offsets.length - 1] != bytes.length) {
            throw new IllegalArgumentException("Career query-history string offsets are invalid");
        }
        int previous = 0;
        for (int index = 1; index < offsets.length; index++) {
            int offset = offsets[index];
            if (offset < previous || offset > bytes.length
                    || offset - previous > MAX_TEXT_BYTES) {
                throw new IllegalArgumentException("Career query-history string length is invalid");
            }
            try {
                StandardCharsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(bytes, previous, offset - previous));
            } catch (CharacterCodingException malformed) {
                throw new IllegalArgumentException("Career query-history text is malformed", malformed);
            }
            previous = offset;
        }
    }

    private static long addCost(long estimate, long addition) {
        if (estimate == Long.MAX_VALUE || addition < 0
                || estimate > Long.MAX_VALUE - addition) return Long.MAX_VALUE;
        return estimate + addition;
    }

    private static CareerOrderBookQueryHistorySnapshot.OrderInput readOrder(
            DataInputStream input, DecodeBudget budget) throws IOException {
        String id = readText(input, budget);
        long sequence = input.readLong();
        String traderType = readText(input, budget);
        String traderDisplayName = readText(input, budget);
        OrderSide side = readEnum(input, OrderSide.class, budget);
        OrderType orderType = readEnum(input, OrderType.class, budget);
        OrderStatus status = readEnum(input, OrderStatus.class, budget);
        double price = Double.longBitsToDouble(input.readLong());
        int originalVolume = input.readInt();
        int remainingVolume = input.readInt();
        long timestamp = input.readLong();
        long logicalPlacementTick = input.readLong();
        int simulationByte = input.readUnsignedByte();
        if (simulationByte > 1) {
            throw new IllegalArgumentException("Career query-history boolean is invalid");
        }
        return new CareerOrderBookQueryHistorySnapshot.OrderInput(id, sequence, traderType,
                traderDisplayName, side, orderType, status, price, originalVolume,
                remainingVolume, timestamp, logicalPlacementTick, simulationByte == 1);
    }

    private static void writeOrder(DataOutputStream output,
            CareerOrderBookQueryHistorySnapshot.OrderInput order) throws IOException {
        writeText(output, order.id());
        output.writeLong(order.sequence());
        writeText(output, order.traderType());
        writeText(output, order.traderDisplayName());
        writeEnum(output, order.side());
        writeEnum(output, order.orderType());
        writeEnum(output, order.status());
        output.writeLong(Double.doubleToRawLongBits(order.price()));
        output.writeInt(order.originalVolume());
        output.writeInt(order.remainingVolume());
        output.writeLong(order.timestamp());
        output.writeLong(order.logicalPlacementTick());
        output.writeByte(order.simulation() ? 1 : 0);
    }

    private static void writeLifecycleStamp(DataOutputStream output,
            CareerPublicActivityLifecycleStamp stamp) throws IOException {
        output.writeInt(stamp.day());
        writeEnum(output, stamp.phase());
        output.writeInt(stamp.tradingTicksCompleted());
        output.writeLong(stamp.phaseEpoch());
        output.writeInt(stamp.simulationTick());
    }

    private static CareerPublicActivityLifecycleStamp readLifecycleStamp(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerPublicActivityLifecycleStamp(input.readInt(),
                readEnum(input, CareerTradingPhase.class, budget), input.readInt(),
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

    private static void writeEnum(DataOutputStream output, Enum<?> value) throws IOException {
        writeText(output, Objects.requireNonNull(value, "enum").name());
    }

    private static <E extends Enum<E>> E readEnum(DataInputStream input, Class<E> type,
            DecodeBudget budget) throws IOException {
        String name = readText(input, budget);
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("Career query-history enum is unsupported", invalid);
        }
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
            throw new IllegalArgumentException("Career query-history text is malformed", malformed);
        }
        if (bytes.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException("Career query-history text is too long");
        }
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length < 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career query-history text length is invalid");
        }
        budget.consume(textCost(length));
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career query-history text is malformed", malformed);
        }
    }

    private static long textCost(String value) {
        return textCost(value.getBytes(StandardCharsets.UTF_8).length);
    }

    private static long textCost(int utf8Length) {
        return 64L + 2L * utf8Length;
    }

    private static int readCount(DataInputStream input, DecodeBudget budget, String label,
            int minimumBytes, int decodedBytesPerItem) throws IOException {
        int count = input.readInt();
        if (count < 0 || count > input.available() / minimumBytes) {
            throw new IllegalArgumentException("Career query-history " + label + " count is invalid");
        }
        budget.consume(decodedBytesPerItem * (long) count);
        return count;
    }

    private static final class DecodeBudget {
        private long remaining;

        private DecodeBudget(long bytes) {
            if (bytes < 0 || bytes > MAX_DECODED_BYTES) {
                throw new IllegalArgumentException("Career query-history budget is invalid");
            }
            remaining = bytes;
        }

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException("Career query-history decoded budget exceeded");
            }
            remaining -= bytes;
        }
    }

    private static final class BoundedOutput extends ByteArrayOutputStream {
        private void reserve(int additional) throws IOException {
            if (additional < 0 || (long) size() + additional > MAX_ENCODED_BYTES) {
                throw new IOException("Career query-history encoded budget exceeded");
            }
        }

        @Override
        public synchronized void write(int value) {
            if (size() >= MAX_ENCODED_BYTES) {
                throw new IllegalStateException("Career query-history encoded budget exceeded");
            }
            super.write(value);
        }

        @Override
        public synchronized void write(byte[] bytes, int offset, int length) {
            if (length < 0 || (long) size() + length > MAX_ENCODED_BYTES) {
                throw new IllegalStateException("Career query-history encoded budget exceeded");
            }
            super.write(bytes, offset, length);
        }

        private byte[] toByteArrayBounded() throws IOException {
            reserve(0);
            return toByteArray();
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
                throw new IllegalStateException("Career query-history encoded budget exceeded");
            }
        }
    }
}
