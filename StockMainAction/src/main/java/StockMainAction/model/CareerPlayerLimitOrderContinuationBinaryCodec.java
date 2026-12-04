package StockMainAction.model;

import StockMainAction.model.core.OrderSide;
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

/** Explicit bounded revision-2 binary schema for Career player LIMIT continuation. */
final class CareerPlayerLimitOrderContinuationBinaryCodec {
    private static final int MAGIC = 0x43504c32; // CPL2
    private static final int SCHEMA_REVISION = 2;
    private static final int MAX_TEXT_BYTES = 512;
    private static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 256L * 1024 * 1024;

    private CareerPlayerLimitOrderContinuationBinaryCodec() { }

    static byte[] encode(CareerPlayerLimitOrderContinuationOwnerSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        try {
            BoundedOutput buffer = new BoundedOutput();
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                writeSnapshot(snapshot, output);
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException(
                    "in-memory Career player LIMIT encode failed", impossible);
        }
    }

    private static void writeSnapshot(CareerPlayerLimitOrderContinuationOwnerSnapshot snapshot,
            DataOutputStream output) throws IOException {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupportedSnapshot(snapshot);
        CareerPlayerLimitOrderOwnerSnapshot owner = snapshot.revision1Owner();
        output.writeInt(MAGIC);
        output.writeInt(SCHEMA_REVISION);
        writeText(output, CareerPlayerLimitOrderOwnerSnapshot.PRODUCER_KIND);
        writeText(output, CareerPlayerLimitOrderOwnerSnapshot.PRODUCER_INSTANCE);
        output.writeInt(snapshot.revision());
        writeIdentity(output, owner.captureIdentity());
        output.writeLong(owner.coverageStartTick());
        output.writeLong(owner.lastIntentSequence());
        output.writeLong(owner.lastEventSequence());
        output.writeLong(snapshot.safeReleasedEventCount());
        output.writeLong(snapshot.safeReleasedIntentCount());
        writeText(output, owner.coverageStatus().name());
        output.writeInt(owner.events().size());
        for (CareerPlayerLimitOrderOwnerSnapshot.Event event : owner.events()) {
            writeEvent(output, event);
        }
        output.writeInt(snapshot.activeOrders().size());
        for (CareerPlayerLimitOrderContinuationOwnerSnapshot.ActiveOrder active
                : snapshot.activeOrders()) {
            writeText(output, active.orderId());
            output.writeLong(active.orderBookSequence());
            output.writeLong(active.intentSequence());
            writeText(output, active.side().name());
            writeDouble(output, active.submittedPrice());
            writeDouble(output, active.adjustedPrice());
            output.writeInt(active.originalQuantity());
        }
    }

    static CareerPlayerLimitOrderContinuationOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career player LIMIT payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException(
                        "Career player LIMIT schema is unsupported");
            }
            String producerKind = readText(input, budget);
            String producerInstance = readText(input, budget);
            int continuationRevision = input.readInt();
            CareerPlayerLimitOrderOwnerSnapshot.CaptureIdentity identity =
                    readIdentity(input, budget);
            long coverageStartTick = input.readLong();
            long lastIntentSequence = input.readLong();
            long lastEventSequence = input.readLong();
            long safeReleasedEventCount = input.readLong();
            long safeReleasedIntentCount = input.readLong();
            CareerPlayerLimitOrderOwnerSnapshot.CoverageStatus coverage = readEnum(
                    input, CareerPlayerLimitOrderOwnerSnapshot.CoverageStatus.class, budget);

            int eventCount = readCount(input, budget, 64, 256L);
            List<CareerPlayerLimitOrderOwnerSnapshot.Event> events =
                    new ArrayList<>(eventCount);
            List<CareerPlayerLimitOrderHistoryOwner.Event> restoredEvents =
                    new ArrayList<>(eventCount);
            for (int index = 0; index < eventCount; index++) {
                CareerPlayerLimitOrderOwnerSnapshot.Event event = readEvent(input, budget);
                events.add(event);
                restoredEvents.add(new CareerPlayerLimitOrderHistoryOwner.Event(
                        event.eventSequence(), event.intentSequence(),
                        CareerPlayerLimitOrderHistoryOwner.EventKind.valueOf(event.kind().name()),
                        event.orderId(), event.side(), event.submittedPrice(),
                        event.adjustedPrice(), event.originalQuantity(), event.fillQuantity(),
                        event.remainingQuantity(), event.dayNumber(), event.logicalTick(),
                        event.orderBookSequence(), event.cancellationSource() == null ? null
                                : CareerPlayerLimitOrderHistoryOwner.CancellationSource.valueOf(
                                        event.cancellationSource().name()),
                        event.rejectionCategory(), event.tradeProducerSequence()));
            }

            int activeCount = readCount(input, budget, 32, 192L);
            List<CareerPlayerLimitOrderContinuationOwnerSnapshot.ActiveOrder> activeOrders =
                    new ArrayList<>(activeCount);
            List<CareerPlayerLimitOrderHistoryOwner.ActiveOrderEntry> restoredActive =
                    new ArrayList<>(activeCount);
            for (int index = 0; index < activeCount; index++) {
                String orderId = readText(input, budget);
                long orderBookSequence = input.readLong();
                long intentSequence = input.readLong();
                OrderSide side = readEnum(input, OrderSide.class, budget);
                double submittedPrice = readDouble(input);
                double adjustedPrice = readDouble(input);
                int originalQuantity = input.readInt();
                CareerPlayerLimitOrderContinuationOwnerSnapshot.ActiveOrder active =
                        new CareerPlayerLimitOrderContinuationOwnerSnapshot.ActiveOrder(
                                orderId, orderBookSequence, intentSequence, side,
                                submittedPrice, adjustedPrice, originalQuantity);
                activeOrders.add(active);
                CareerPlayerLimitOrderHistoryOwner.OrderKey key =
                        new CareerPlayerLimitOrderHistoryOwner.OrderKey(
                                orderId, orderBookSequence);
                restoredActive.add(new CareerPlayerLimitOrderHistoryOwner.ActiveOrderEntry(
                        key, intentSequence, side, submittedPrice, adjustedPrice,
                        originalQuantity));
            }
            if (input.read() != -1) {
                throw new IllegalArgumentException(
                        "Career player LIMIT payload has trailing bytes");
            }
            if (!CareerPlayerLimitOrderOwnerSnapshot.PRODUCER_KIND.equals(producerKind)
                    || !CareerPlayerLimitOrderOwnerSnapshot.PRODUCER_INSTANCE
                            .equals(producerInstance)
                    || continuationRevision
                            != CareerPlayerLimitOrderContinuationOwnerSnapshot.REVISION
                    || coverage != CareerPlayerLimitOrderOwnerSnapshot.CoverageStatus.COMPLETE) {
                throw new IllegalArgumentException(
                        "Career player LIMIT owner metadata is unsupported");
            }
            CareerPlayerLimitOrderHistoryOwner.Snapshot ownerState =
                    new CareerPlayerLimitOrderHistoryOwner.Snapshot(identity.careerId(),
                            producerKind, producerInstance,
                            CareerPlayerLimitOrderHistoryOwner.REVISION, coverageStartTick,
                            lastIntentSequence, lastEventSequence,
                            CareerPlayerLimitOrderHistoryOwner.CoverageStatus.COMPLETE,
                            restoredEvents);
            CareerPlayerLimitOrderContinuationOwnerSnapshot snapshot =
                    new CareerPlayerLimitOrderContinuationOwnerSnapshot(identity,
                            new CareerPlayerLimitOrderHistoryOwner.ContinuationSnapshot(
                                    ownerState, restoredActive,
                                    safeReleasedEventCount, safeReleasedIntentCount));
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException(
                    "Career player LIMIT payload is malformed", failure);
        }
    }

    static CareerPlayerLimitOrderContinuationOwnerSnapshot roundTrip(
            CareerPlayerLimitOrderContinuationOwnerSnapshot snapshot) {
        byte[] encoded = encode(snapshot);
        try {
            CareerPlayerLimitOrderContinuationOwnerSnapshot decoded = decode(encoded);
            if (!hasSameEncoding(decoded, encoded)) {
                throw new IllegalArgumentException(
                        "Career player LIMIT round-trip encoding differs");
            }
            return decoded;
        } finally {
            Arrays.fill(encoded, (byte) 0);
        }
    }

    private static boolean hasSameEncoding(
            CareerPlayerLimitOrderContinuationOwnerSnapshot snapshot, byte[] expected) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(expected, "expected");
        if (expected.length == 0 || expected.length > MAX_ENCODED_BYTES) return false;
        ComparingOutput comparison = new ComparingOutput(expected);
        try (DataOutputStream output = new DataOutputStream(comparison)) {
            writeSnapshot(snapshot, output);
        } catch (IOException impossible) {
            throw new IllegalStateException(
                    "in-memory Career player LIMIT comparison failed", impossible);
        }
        return comparison.matches();
    }

    private static void requireSupportedSnapshot(
            CareerPlayerLimitOrderContinuationOwnerSnapshot snapshot) {
        CareerPlayerLimitOrderOwnerSnapshot owner = snapshot.revision1Owner();
        CareerPlayerLimitOrderOwnerSnapshot.CaptureIdentity identity = owner.captureIdentity();
        if (snapshot.revision() != CareerPlayerLimitOrderContinuationOwnerSnapshot.REVISION
                || owner.coverageStatus()
                        != CareerPlayerLimitOrderOwnerSnapshot.CoverageStatus.COMPLETE
                || owner.coverageStartTick() < 0 || owner.lastIntentSequence() < 0
                || owner.lastEventSequence() < 0
                || owner.events().size() > owner.lastEventSequence()
                || !snapshot.hasValidSafeReleaseAccounting()
                || identity.origin() != CareerPlayerLimitOrderOwnerSnapshot.Origin.TRUSTED_FACTORY
                || identity.phase() != CareerTradingPhase.AFTER_MARKET
                || identity.tradingTicksCompleted() != 1_200) {
            throw new IllegalArgumentException(
                    "Career player LIMIT snapshot scope is unsupported");
        }
    }

    private static void writeEvent(DataOutputStream output,
            CareerPlayerLimitOrderOwnerSnapshot.Event event) throws IOException {
        output.writeLong(event.eventSequence());
        output.writeLong(event.intentSequence());
        writeText(output, event.kind().name());
        writeNullableText(output, event.orderId());
        writeText(output, event.side().name());
        writeDouble(output, event.submittedPrice());
        writeDouble(output, event.adjustedPrice());
        output.writeInt(event.originalQuantity());
        output.writeInt(event.fillQuantity());
        output.writeInt(event.remainingQuantity());
        output.writeInt(event.dayNumber());
        output.writeLong(event.logicalTick());
        output.writeLong(event.orderBookSequence());
        writeNullableText(output, event.cancellationSource() == null ? null
                : event.cancellationSource().name());
        writeNullableText(output, event.rejectionCategory() == null ? null
                : event.rejectionCategory().name());
        output.writeLong(event.tradeProducerSequence());
    }

    private static CareerPlayerLimitOrderOwnerSnapshot.Event readEvent(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerPlayerLimitOrderOwnerSnapshot.Event(input.readLong(), input.readLong(),
                readEnum(input, CareerPlayerLimitOrderOwnerSnapshot.EventKind.class, budget),
                readNullableText(input, budget), readEnum(input, OrderSide.class, budget),
                readDouble(input), readDouble(input), input.readInt(), input.readInt(),
                input.readInt(), input.readInt(), input.readLong(), input.readLong(),
                readNullableEnum(input,
                        CareerPlayerLimitOrderOwnerSnapshot.CancellationSource.class, budget),
                readNullableEnum(input,
                        StockMarketModel.CareerPlayerLimitOrderRejectionCategory.class, budget),
                input.readLong());
    }

    private static void writeIdentity(DataOutputStream output,
            CareerPlayerLimitOrderOwnerSnapshot.CaptureIdentity identity) throws IOException {
        UUID id = identity.careerId().value();
        output.writeLong(id.getMostSignificantBits());
        output.writeLong(id.getLeastSignificantBits());
        output.writeLong(identity.generation());
        writeText(output, identity.origin().name());
        output.writeInt(identity.day());
        writeText(output, identity.phase().name());
        output.writeInt(identity.tradingTicksCompleted());
        output.writeLong(identity.phaseEpoch());
        output.writeInt(identity.simulationTick());
        writeText(output, identity.symbol());
    }

    private static CareerPlayerLimitOrderOwnerSnapshot.CaptureIdentity readIdentity(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerPlayerLimitOrderOwnerSnapshot.CaptureIdentity(
                new CareerId(new UUID(input.readLong(), input.readLong())), input.readLong(),
                readEnum(input, CareerPlayerLimitOrderOwnerSnapshot.Origin.class, budget),
                input.readInt(), readEnum(input, CareerTradingPhase.class, budget),
                input.readInt(), input.readLong(), input.readInt(), readText(input, budget));
    }

    private static void writeNullableText(DataOutputStream output, String value)
            throws IOException {
        output.writeBoolean(value != null);
        if (value != null) writeText(output, value);
    }

    private static String readNullableText(DataInputStream input, DecodeBudget budget)
            throws IOException {
        return readBoolean(input) ? readText(input, budget) : null;
    }

    private static <T extends Enum<T>> T readNullableEnum(
            DataInputStream input, Class<T> type, DecodeBudget budget) throws IOException {
        String value = readNullableText(input, budget);
        return value == null ? null : enumValue(type, value);
    }

    private static <T extends Enum<T>> T readEnum(
            DataInputStream input, Class<T> type, DecodeBudget budget) throws IOException {
        return enumValue(type, readText(input, budget));
    }

    private static <T extends Enum<T>> T enumValue(Class<T> type, String value) {
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException unknown) {
            throw new IllegalArgumentException(
                    "Career player LIMIT enum is unsupported", unknown);
        }
    }

    private static int readCount(DataInputStream input, DecodeBudget budget,
            int minimumEncodedBytes, long estimatedObjectBytes) throws IOException {
        int count = input.readInt();
        if (count < 0 || count > input.available() / minimumEncodedBytes) {
            throw new IllegalArgumentException(
                    "Career player LIMIT collection length is invalid");
        }
        budget.consume(16L + (long) count * estimatedObjectBytes);
        return count;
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
            throw new IllegalArgumentException(
                    "Career player LIMIT text is malformed", malformed);
        }
        if (bytes.length == 0 || bytes.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException(
                    "Career player LIMIT text length is invalid");
        }
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readText(DataInputStream input, DecodeBudget budget)
            throws IOException {
        int length = input.readInt();
        if (length <= 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException(
                    "Career player LIMIT text length is invalid");
        }
        budget.consume(64L + 2L * length);
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException(
                    "Career player LIMIT text is malformed", malformed);
        }
    }

    private static void writeDouble(DataOutputStream output, double value) throws IOException {
        output.writeLong(Double.doubleToRawLongBits(value));
    }

    private static double readDouble(DataInputStream input) throws IOException {
        return Double.longBitsToDouble(input.readLong());
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) {
            throw new IllegalArgumentException(
                    "Career player LIMIT boolean is malformed");
        }
        return value == 1;
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException(
                        "Career player LIMIT decoded content exceeds limit");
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
                        "Career player LIMIT payload exceeds limit");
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
                throw new IllegalArgumentException("Career player LIMIT payload exceeds limit");
            }
        }
    }
}
