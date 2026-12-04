package StockMainAction.model.core;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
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

/** Explicit bounded binary schema for the Career 36J.1 activity-history owner. */
public final class CareerOrderBookPublicActivityHistoryBinaryCodec {
    private static final int MAGIC = 0x434F4131; // COA1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 256L * 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 128;
    private static final int MIN_ACTIVITY_BYTES = 70;
    private static final int DECODED_BYTES_PER_ACTIVITY_RECORD = 128;

    private CareerOrderBookPublicActivityHistoryBinaryCodec() { }

    public static byte[] encode(CareerOrderBookPublicActivityHistorySnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        try {
            BoundedOutput buffer = new BoundedOutput();
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                writeSnapshot(snapshot, output);
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory Career activity-history encode failed",
                    impossible);
        }
    }

    private static void writeSnapshot(CareerOrderBookPublicActivityHistorySnapshot snapshot,
            DataOutputStream output) throws IOException {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupported(snapshot);
        output.writeInt(MAGIC);
        output.writeInt(SCHEMA_REVISION);
        writeText(output, snapshot.producerKind());
        writeText(output, snapshot.producerInstance());
        output.writeInt(snapshot.revision());
        writeEnum(output, snapshot.coverage());
        writeEnum(output, snapshot.failureState());
        UUID id = snapshot.careerId().value();
        output.writeLong(id.getMostSignificantBits());
        output.writeLong(id.getLeastSignificantBits());
        output.writeLong(snapshot.generation());
        output.writeInt(snapshot.installDay());
        writeEnum(output, snapshot.installPhase());
        output.writeInt(snapshot.installTradingTicksCompleted());
        output.writeLong(snapshot.installPhaseEpoch());
        output.writeInt(snapshot.installSimulationTick());
        output.writeLong(snapshot.baselineSourceSequence());
        output.writeInt(snapshot.day());
        writeEnum(output, snapshot.phase());
        output.writeInt(snapshot.tradingTicksCompleted());
        output.writeLong(snapshot.phaseEpoch());
        output.writeInt(snapshot.simulationTick());
        output.writeLong(snapshot.sourceHighWater());
        output.writeLong(snapshot.ownerHighWater());
        output.writeInt(snapshot.pendingEventCount());
        output.writeInt(snapshot.activities().size());
        for (CareerOrderBookPublicActivityHistorySnapshot.ActivityRecord record
                : snapshot.activities()) {
            writeEvent(output, record.event());
            writeLifecycleStamp(output, record.lifecycleStamp());
        }
    }

    public static CareerOrderBookPublicActivityHistorySnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career activity-history payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career activity-history schema is unsupported");
            }
            String producerKind = readText(input, budget);
            String producerInstance = readText(input, budget);
            int revision = input.readInt();
            CareerOrderBookPublicActivityHistorySnapshot.Coverage coverage = readEnum(input,
                    CareerOrderBookPublicActivityHistorySnapshot.Coverage.class, budget);
            CareerOrderBookPublicActivityHistorySnapshot.FailureState failureState = readEnum(
                    input, CareerOrderBookPublicActivityHistorySnapshot.FailureState.class, budget);
            CareerId careerId = new CareerId(new UUID(input.readLong(), input.readLong()));
            long generation = input.readLong();
            int installDay = input.readInt();
            CareerTradingPhase installPhase = readEnum(input, CareerTradingPhase.class, budget);
            int installTicks = input.readInt();
            long installPhaseEpoch = input.readLong();
            int installSimulationTick = input.readInt();
            long baselineSourceSequence = input.readLong();
            int day = input.readInt();
            CareerTradingPhase phase = readEnum(input, CareerTradingPhase.class, budget);
            int tradingTicks = input.readInt();
            long phaseEpoch = input.readLong();
            int simulationTick = input.readInt();
            long sourceHighWater = input.readLong();
            long ownerHighWater = input.readLong();
            int pendingEventCount = input.readInt();
            int activityCount = input.readInt();
            if (activityCount < 0 || activityCount > input.available() / MIN_ACTIVITY_BYTES) {
                throw new IllegalArgumentException(
                        "Career activity-history record count is invalid");
            }
            budget.consume((long) DECODED_BYTES_PER_ACTIVITY_RECORD * activityCount);
            List<CareerOrderBookPublicActivityHistorySnapshot.ActivityRecord> activities =
                    new ArrayList<>(activityCount);
            for (int index = 0; index < activityCount; index++) {
                activities.add(new CareerOrderBookPublicActivityHistorySnapshot.ActivityRecord(
                        readEvent(input, budget), readLifecycleStamp(input, budget)));
            }
            if (input.read() != -1) {
                throw new IllegalArgumentException(
                        "Career activity-history payload has trailing bytes");
            }
            if (!"CAREER_PUBLIC_MARKET_ACTIVITY".equals(producerKind)
                    || !"ORDER_BOOK:PRIMARY".equals(producerInstance)
                    || revision != CareerOrderBookPublicActivityHistorySnapshot.REVISION
                    || coverage
                            != CareerOrderBookPublicActivityHistorySnapshot.Coverage.POST_INSTALL_PREFIX
                    || failureState
                            != CareerOrderBookPublicActivityHistorySnapshot.FailureState.COMPLETE) {
                throw new IllegalArgumentException(
                        "Career activity-history owner metadata is unsupported");
            }
            CareerOrderBookPublicActivityHistorySnapshot snapshot =
                    new CareerOrderBookPublicActivityHistorySnapshot(careerId, generation,
                            installDay, installPhase, installTicks, installPhaseEpoch,
                            installSimulationTick, baselineSourceSequence, day, phase,
                            tradingTicks, phaseEpoch, simulationTick, sourceHighWater,
                            ownerHighWater, pendingEventCount, activities);
            requireSupported(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career activity-history payload is malformed",
                    failure);
        }
    }

    public static CareerOrderBookPublicActivityHistorySnapshot roundTrip(
            CareerOrderBookPublicActivityHistorySnapshot snapshot) {
        return decode(encode(snapshot));
    }

    public static boolean hasSameEncoding(
            CareerOrderBookPublicActivityHistorySnapshot left,
            CareerOrderBookPublicActivityHistorySnapshot right) {
        byte[] expected = encode(left);
        try {
            Objects.requireNonNull(right, "snapshot");
            ComparingOutput comparison = new ComparingOutput(expected);
            try (DataOutputStream output = new DataOutputStream(comparison)) {
                writeSnapshot(right, output);
            } catch (IOException impossible) {
                throw new IllegalStateException(
                        "in-memory Career activity-history comparison failed", impossible);
            }
            return comparison.matches();
        } finally {
            Arrays.fill(expected, (byte) 0);
        }
    }

    private static void requireSupported(
            CareerOrderBookPublicActivityHistorySnapshot snapshot) {
        if (!"CAREER_PUBLIC_MARKET_ACTIVITY".equals(snapshot.producerKind())
                || !"ORDER_BOOK:PRIMARY".equals(snapshot.producerInstance())
                || snapshot.revision() != CareerOrderBookPublicActivityHistorySnapshot.REVISION
                || snapshot.coverage()
                        != CareerOrderBookPublicActivityHistorySnapshot.Coverage.POST_INSTALL_PREFIX
                || snapshot.failureState()
                        != CareerOrderBookPublicActivityHistorySnapshot.FailureState.COMPLETE
                || snapshot.pendingEventCount() != 0
                || snapshot.phase() != CareerTradingPhase.AFTER_MARKET
                || snapshot.tradingTicksCompleted() != 1_200
                || snapshot.day() < snapshot.installDay()
                || snapshot.phaseEpoch() < snapshot.installPhaseEpoch()
                || snapshot.simulationTick() < snapshot.installSimulationTick()
                || snapshot.activities().size() > MAX_ENCODED_BYTES / MIN_ACTIVITY_BYTES
                || estimateDecodedBytes(snapshot) > MAX_DECODED_BYTES) {
            throw new IllegalArgumentException("Career activity-history owner scope is unsupported");
        }
    }

    private static long estimateDecodedBytes(
            CareerOrderBookPublicActivityHistorySnapshot snapshot) {
        long estimate = 1_024L;
        estimate += textDecodeCost(snapshot.producerKind());
        estimate += textDecodeCost(snapshot.producerInstance());
        estimate += textDecodeCost(snapshot.coverage().name());
        estimate += textDecodeCost(snapshot.failureState().name());
        estimate += textDecodeCost(snapshot.installPhase().name());
        estimate += textDecodeCost(snapshot.phase().name());
        for (CareerOrderBookPublicActivityHistorySnapshot.ActivityRecord record
                : snapshot.activities()) {
            estimate += DECODED_BYTES_PER_ACTIVITY_RECORD;
            estimate += textDecodeCost(record.event().kind().name());
            estimate += textDecodeCost(record.event().side().name());
            estimate += textDecodeCost(record.lifecycleStamp().phase().name());
            if (estimate > MAX_DECODED_BYTES) return estimate;
        }
        return estimate;
    }

    private static long textDecodeCost(String value) {
        return 64L + 2L * value.getBytes(StandardCharsets.UTF_8).length;
    }

    private static void writeEvent(DataOutputStream output, PublicMarketActivityEvent event)
            throws IOException {
        output.writeLong(event.logicalTick());
        output.writeLong(event.sequence());
        writeEnum(output, event.kind());
        writeEnum(output, event.side());
        output.writeLong(Double.doubleToRawLongBits(event.price()));
        output.writeLong(event.quantity());
    }

    private static PublicMarketActivityEvent readEvent(DataInputStream input,
            DecodeBudget budget) throws IOException {
        return new PublicMarketActivityEvent(input.readLong(), input.readLong(),
                readEnum(input, PublicMarketActivityEvent.Kind.class, budget),
                readEnum(input, OrderSide.class, budget),
                Double.longBitsToDouble(input.readLong()), input.readLong());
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

    private static void writeEnum(DataOutputStream output, Enum<?> value) throws IOException {
        writeText(output, Objects.requireNonNull(value, "enum").name());
    }

    private static <T extends Enum<T>> T readEnum(DataInputStream input, Class<T> type,
            DecodeBudget budget) throws IOException {
        String value = readText(input, budget);
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException unknown) {
            throw new IllegalArgumentException(
                    "Career activity-history enum is unsupported", unknown);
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
            throw new IllegalArgumentException("Career activity-history text is malformed",
                    malformed);
        }
        if (bytes.length == 0 || bytes.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException("Career activity-history text length is invalid");
        }
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length <= 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career activity-history text length is invalid");
        }
        budget.consume(64L + 2L * length);
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career activity-history text is malformed",
                    malformed);
        }
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException(
                        "Career activity-history decoded content exceeds limit");
            }
            remaining -= bytes;
        }
    }

    private static final class BoundedOutput extends ByteArrayOutputStream {
        private BoundedOutput() { super(4_096); }

        @Override
        public synchronized void write(int value) {
            ensureCapacityFor(1);
            super.write(value);
        }

        @Override
        public synchronized void write(byte[] bytes, int offset, int length) {
            Objects.checkFromIndexSize(offset, length, bytes.length);
            ensureCapacityFor(length);
            super.write(bytes, offset, length);
        }

        private void ensureCapacityFor(int additionalBytes) {
            if (additionalBytes < 0 || (long) count + additionalBytes > MAX_ENCODED_BYTES) {
                throw new IllegalArgumentException(
                        "Career activity-history payload exceeds limit");
            }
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
                throw new IllegalArgumentException("Career activity-history payload exceeds limit");
            }
        }
    }
}
