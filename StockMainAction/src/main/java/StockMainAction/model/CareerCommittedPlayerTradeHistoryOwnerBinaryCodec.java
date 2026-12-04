package StockMainAction.model;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Explicit bounded binary schema for the trusted Career player-trade history owner. */
final class CareerCommittedPlayerTradeHistoryOwnerBinaryCodec {
    private static final int MAGIC = 0x43505431; // CPT1
    private static final int SCHEMA_REVISION = 2;
    private static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 256L * 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 512;
    private static final int MIN_ENTRY_BYTES = 48;
    private static final long ESTIMATED_ENTRY_BYTES = 128;

    private CareerCommittedPlayerTradeHistoryOwnerBinaryCodec() { }

    static byte[] encode(CareerCommittedPlayerTradeHistoryOwnerSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        try {
            BoundedByteArrayOutputStream buffer = new BoundedByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                writeSnapshot(snapshot, output);
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory Career player-trade encode failed", impossible);
        }
    }

    private static void writeSnapshot(CareerCommittedPlayerTradeHistoryOwnerSnapshot snapshot,
            DataOutputStream output) throws IOException {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupportedSnapshot(snapshot);
        output.writeInt(MAGIC);
        output.writeInt(SCHEMA_REVISION);
        writeText(output, snapshot.producerKind());
        writeText(output, snapshot.producerInstance());
        output.writeInt(snapshot.revision());
        writeText(output, snapshot.capability().name());
        writeText(output, snapshot.productionContinuity().name());
        writeText(output, snapshot.continuationCoverage().name());
        writeText(output, snapshot.ownerCoverage().name());
        writeCareerId(output, snapshot.captureIdentity().careerId());
        output.writeLong(snapshot.captureIdentity().generation());
        writeText(output, snapshot.captureIdentity().origin().name());
        output.writeInt(snapshot.captureIdentity().day());
        writeText(output, snapshot.captureIdentity().phase().name());
        output.writeInt(snapshot.captureIdentity().tradingTicksCompleted());
        output.writeLong(snapshot.captureIdentity().phaseEpoch());
        output.writeInt(snapshot.captureIdentity().simulationTick());
        writeText(output, snapshot.captureIdentity().symbol());
        output.writeLong(snapshot.coverageStartTick());
        output.writeLong(snapshot.lastSequence());
        output.writeInt(snapshot.entries().size());
        for (CareerCommittedPlayerTradeHistoryOwnerSnapshot.Entry entry : snapshot.entries()) {
            output.writeLong(entry.producerSequence());
            output.writeLong(entry.transactionJournalSequence());
            writeText(output, entry.transactionId());
            writeText(output, entry.symbol());
            output.writeBoolean(entry.playerBuyer());
            output.writeBoolean(entry.playerSeller());
            writeDouble(output, entry.price());
            output.writeInt(entry.quantity());
            output.writeLong(entry.timestampMillis());
            output.writeLong(entry.simulationTick());
        }
    }

    static CareerCommittedPlayerTradeHistoryOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career player-trade payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career player-trade schema is unsupported");
            }
            String producerKind = readText(input, budget);
            String producerInstance = readText(input, budget);
            int revision = input.readInt();
            CareerCommittedPlayerTradeHistoryOwnerSnapshot.Capability capability = readEnum(input,
                    CareerCommittedPlayerTradeHistoryOwnerSnapshot.Capability.class, budget);
            CareerCommittedPlayerTradeHistoryOwnerSnapshot.ProductionContinuity continuity =
                    readEnum(input,
                            CareerCommittedPlayerTradeHistoryOwnerSnapshot.ProductionContinuity.class,
                            budget);
            CareerCommittedPlayerTradeHistoryOwnerSnapshot.ContinuationCoverage continuation =
                    readEnum(input,
                            CareerCommittedPlayerTradeHistoryOwnerSnapshot.ContinuationCoverage.class,
                            budget);
            CareerCommittedPlayerTradeHistoryOwnerSnapshot.OwnerCoverage ownerCoverage =
                    readEnum(input,
                            CareerCommittedPlayerTradeHistoryOwnerSnapshot.OwnerCoverage.class,
                            budget);
            CareerId careerId = readCareerId(input);
            long generation = input.readLong();
            CareerCommittedPlayerTradeHistoryOwnerSnapshot.Origin origin = readEnum(input,
                    CareerCommittedPlayerTradeHistoryOwnerSnapshot.Origin.class, budget);
            int day = input.readInt();
            CareerTradingPhase phase = readEnum(input, CareerTradingPhase.class, budget);
            int ticks = input.readInt();
            long phaseEpoch = input.readLong();
            int simulationTick = input.readInt();
            String symbol = readText(input, budget);
            CareerCommittedPlayerTradeHistoryOwnerSnapshot.CaptureIdentity identity =
                    new CareerCommittedPlayerTradeHistoryOwnerSnapshot.CaptureIdentity(
                            careerId, generation, origin, day, phase, ticks,
                            phaseEpoch, simulationTick, symbol);
            long coverageStartTick = input.readLong();
            long lastSequence = input.readLong();
            int entryCount = input.readInt();
            if (coverageStartTick < 0 || lastSequence < 0
                    || lastSequence != entryCount || entryCount < 0
                    || entryCount > input.available() / MIN_ENTRY_BYTES) {
                throw new IllegalArgumentException("Career player-trade entry count is invalid");
            }
            budget.consume(Math.multiplyExact(ESTIMATED_ENTRY_BYTES, (long) entryCount));
            List<CareerCommittedPlayerTradeHistoryOwnerSnapshot.Entry> entries =
                    new ArrayList<>(Math.min(entryCount, 1_024));
            for (int index = 0; index < entryCount; index++) {
                long sequence = input.readLong();
                long transactionJournalSequence = input.readLong();
                String transactionId = readText(input, budget);
                String entrySymbol = readText(input, budget);
                boolean playerBuyer = readBoolean(input);
                boolean playerSeller = readBoolean(input);
                double price = readDouble(input);
                int quantity = input.readInt();
                long timestampMillis = input.readLong();
                long entryTick = input.readLong();
                entries.add(new CareerCommittedPlayerTradeHistoryOwnerSnapshot.Entry(
                        sequence, transactionJournalSequence, transactionId, entrySymbol,
                        playerBuyer, playerSeller,
                        price, quantity, timestampMillis, entryTick));
            }
            if (input.available() != 0) {
                throw new IllegalArgumentException(
                        "Career player-trade payload has trailing bytes");
            }
            if (!CareerCommittedPlayerTradeHistoryOwnerSnapshot.PRODUCER_KIND
                            .equals(producerKind)
                    || !CareerCommittedPlayerTradeHistoryOwnerSnapshot.PRODUCER_INSTANCE
                            .equals(producerInstance)
                    || revision != CareerCommittedPlayerTradeHistoryOwnerSnapshot.REVISION
                    || capability != CareerCommittedPlayerTradeHistoryOwnerSnapshot.Capability.PRESENT
                    || continuity != CareerCommittedPlayerTradeHistoryOwnerSnapshot
                            .ProductionContinuity.UNKNOWN_UNPROVEN
                    || continuation != CareerCommittedPlayerTradeHistoryOwnerSnapshot
                            .ContinuationCoverage.INCOMPLETE) {
                throw new IllegalArgumentException(
                        "Career player-trade owner identity is unsupported");
            }
            return CareerCommittedPlayerTradeHistoryOwnerSnapshot.fromDecodedState(identity,
                    producerKind, producerInstance, coverageStartTick, lastSequence,
                    ownerCoverage, entries);
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException(
                    "Career player-trade payload is malformed", failure);
        }
    }

    static CareerCommittedPlayerTradeHistoryOwnerSnapshot roundTrip(
            CareerCommittedPlayerTradeHistoryOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerCommittedPlayerTradeHistoryOwnerSnapshot left,
            CareerCommittedPlayerTradeHistoryOwnerSnapshot right) {
        byte[] expected = encode(left);
        try {
            Objects.requireNonNull(right, "right");
            ComparingOutput comparison = new ComparingOutput(expected);
            try (DataOutputStream output = new DataOutputStream(comparison)) {
                writeSnapshot(right, output);
            } catch (IOException impossible) {
                throw new IllegalStateException(
                        "in-memory Career player-trade comparison failed", impossible);
            }
            return comparison.matches();
        } finally {
            Arrays.fill(expected, (byte) 0);
        }
    }

    private static void requireSupportedSnapshot(
            CareerCommittedPlayerTradeHistoryOwnerSnapshot snapshot) {
        if (!CareerCommittedPlayerTradeHistoryOwnerSnapshot.PRODUCER_KIND
                        .equals(snapshot.producerKind())
                || !CareerCommittedPlayerTradeHistoryOwnerSnapshot.PRODUCER_INSTANCE
                        .equals(snapshot.producerInstance())
                || snapshot.revision() != CareerCommittedPlayerTradeHistoryOwnerSnapshot.REVISION
                || snapshot.capability()
                        != CareerCommittedPlayerTradeHistoryOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerCommittedPlayerTradeHistoryOwnerSnapshot
                                .ProductionContinuity.UNKNOWN_UNPROVEN
                || snapshot.continuationCoverage()
                        != CareerCommittedPlayerTradeHistoryOwnerSnapshot
                                .ContinuationCoverage.INCOMPLETE
                || snapshot.lastSequence() != snapshot.entries().size()) {
            throw new IllegalArgumentException(
                    "Career player-trade owner identity is unsupported");
        }
    }

    private static void writeCareerId(DataOutputStream output, CareerId careerId)
            throws IOException {
        UUID value = Objects.requireNonNull(careerId, "careerId").value();
        output.writeLong(value.getMostSignificantBits());
        output.writeLong(value.getLeastSignificantBits());
    }

    private static CareerId readCareerId(DataInputStream input) throws IOException {
        return new CareerId(new UUID(input.readLong(), input.readLong()));
    }

    private static void writeDouble(DataOutputStream output, double value) throws IOException {
        output.writeLong(Double.doubleToRawLongBits(value));
    }

    private static double readDouble(DataInputStream input) throws IOException {
        return Double.longBitsToDouble(input.readLong());
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        byte[] bytes = Objects.requireNonNull(value, "value").getBytes(StandardCharsets.UTF_8);
        if (bytes.length == 0 || bytes.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException("Career player-trade text length is invalid");
        }
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length <= 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career player-trade text length is invalid");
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
                    "Career player-trade text is malformed", malformed);
        }
    }

    private static <T extends Enum<T>> T readEnum(DataInputStream input, Class<T> enumType,
            DecodeBudget budget) throws IOException {
        String value = readText(input, budget);
        try {
            return Enum.valueOf(enumType, value);
        } catch (IllegalArgumentException unknown) {
            throw new IllegalArgumentException("Career player-trade enum is unsupported", unknown);
        }
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) throw new IllegalArgumentException("Career player-trade boolean is malformed");
        return value == 1;
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException(
                        "Career player-trade decoded content exceeds limit");
            }
            remaining -= bytes;
        }
    }

    private static final class BoundedByteArrayOutputStream extends ByteArrayOutputStream {
        private BoundedByteArrayOutputStream() {
            super(16 * 1024);
        }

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
                        "Career player-trade payload exceeds limit");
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
                throw new IllegalArgumentException("Career player-trade payload exceeds limit");
            }
        }
    }
}
