package StockMainAction.persistence.session;

import StockMainAction.model.game.CareerCloseSummary;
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

/** Explicit bounded schema for the Career daily close-summary history owner. */
final class CareerDailyCloseSummaryHistoryBinaryCodec {
    private static final int MAGIC = 0x43445331; // CDS1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_ENCODED_BYTES = 32 * 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 128;
    private static final int MIN_ENTRY_BYTES = 100;

    private CareerDailyCloseSummaryHistoryBinaryCodec() { }

    static byte[] encode(CareerDailyCloseSummaryHistoryOwner.Snapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupportedSnapshot(snapshot);
        try {
            BoundedByteArrayOutputStream buffer = new BoundedByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                output.writeInt(MAGIC);
                output.writeInt(SCHEMA_REVISION);
                writeText(output, snapshot.ownerKind());
                writeText(output, snapshot.ownerInstanceId());
                output.writeInt(snapshot.revision());
                writeText(output, snapshot.producerKind());
                writeText(output, snapshot.producerInstanceId());
                writeCareerId(output, snapshot.careerId());
                writeStamp(output, snapshot.coverageStart());
                writeText(output, snapshot.coverage().name());
                output.writeLong(snapshot.lastAssignedSequence());
                output.writeLong(snapshot.confirmedHighWater());
                output.writeInt(snapshot.entries().size());
                for (CareerDailyCloseSummaryHistoryOwner.Entry entry : snapshot.entries()) {
                    output.writeLong(entry.producerSequence());
                    writeStamp(output, entry.before());
                    writeStamp(output, entry.after());
                    output.writeInt(entry.summary().day());
                    output.writeDouble(entry.summary().referencePrice());
                    output.writeBoolean(entry.summary().hadTrade());
                }
            }
            byte[] encoded = buffer.toByteArray();
            if (encoded.length > MAX_ENCODED_BYTES) {
                throw new IllegalArgumentException(
                        "Career daily close-summary payload exceeds limit");
            }
            return encoded;
        } catch (IOException impossible) {
            throw new IllegalStateException(
                    "in-memory Career daily close-summary encode failed", impossible);
        }
    }

    static CareerDailyCloseSummaryHistoryOwner.Snapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException(
                    "Career daily close-summary payload length is invalid");
        }
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException(
                        "Career daily close-summary schema is unsupported");
            }
            String ownerKind = readText(input);
            String ownerInstanceId = readText(input);
            int revision = input.readInt();
            String producerKind = readText(input);
            String producerInstanceId = readText(input);
            CareerId careerId = readCareerId(input);
            CareerDailyCloseSummaryHistoryOwner.Stamp coverageStart = readStamp(input);
            CareerDailyCloseSummaryHistoryOwner.Coverage coverage = readEnum(input,
                    CareerDailyCloseSummaryHistoryOwner.Coverage.class);
            long lastAssignedSequence = input.readLong();
            long confirmedHighWater = input.readLong();
            int entryCount = input.readInt();
            if (entryCount < 0 || entryCount > input.available() / MIN_ENTRY_BYTES) {
                throw new IllegalArgumentException(
                        "Career daily close-summary entry count is invalid");
            }
            List<CareerDailyCloseSummaryHistoryOwner.Entry> entries =
                    new ArrayList<>(entryCount);
            for (int index = 0; index < entryCount; index++) {
                long sequence = input.readLong();
                CareerDailyCloseSummaryHistoryOwner.Stamp before = readStamp(input);
                CareerDailyCloseSummaryHistoryOwner.Stamp after = readStamp(input);
                CareerCloseSummary summary = new CareerCloseSummary(input.readInt(),
                        input.readDouble(), readBoolean(input));
                entries.add(new CareerDailyCloseSummaryHistoryOwner.Entry(
                        sequence, before, after, summary));
            }
            if (input.available() != 0) {
                throw new IllegalArgumentException(
                        "Career daily close-summary payload has trailing bytes");
            }
            CareerDailyCloseSummaryHistoryOwner.Snapshot snapshot =
                    new CareerDailyCloseSummaryHistoryOwner.Snapshot(ownerKind,
                            ownerInstanceId, revision, producerKind, producerInstanceId,
                            careerId, coverageStart, coverage, lastAssignedSequence,
                            confirmedHighWater, entries);
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException(
                    "Career daily close-summary payload is malformed", failure);
        }
    }

    static CareerDailyCloseSummaryHistoryOwner.Snapshot roundTrip(
            CareerDailyCloseSummaryHistoryOwner.Snapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerDailyCloseSummaryHistoryOwner.Snapshot left,
            CareerDailyCloseSummaryHistoryOwner.Snapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void requireSupportedSnapshot(
            CareerDailyCloseSummaryHistoryOwner.Snapshot snapshot) {
        if (!CareerDailyCloseSummaryHistoryOwner.OWNER_KIND.equals(snapshot.ownerKind())
                || !CareerDailyCloseSummaryHistoryOwner.STABLE_INSTANCE_ID
                        .equals(snapshot.ownerInstanceId())
                || snapshot.revision() != CareerDailyCloseSummaryHistoryOwner.REVISION
                || !CareerDailyCloseSummaryHistoryOwner.PRODUCER_KIND
                        .equals(snapshot.producerKind())
                || !CareerDailyCloseSummaryHistoryOwner.STABLE_INSTANCE_ID
                        .equals(snapshot.producerInstanceId())) {
            throw new IllegalArgumentException(
                    "Career daily close-summary owner identity or revision is unsupported");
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

    private static void writeStamp(DataOutputStream output,
            CareerDailyCloseSummaryHistoryOwner.Stamp stamp) throws IOException {
        Objects.requireNonNull(stamp, "stamp");
        writeCareerId(output, stamp.careerId());
        output.writeLong(stamp.generation());
        output.writeInt(stamp.day());
        writeText(output, stamp.phase().name());
        output.writeInt(stamp.tradingTicksCompleted());
        output.writeLong(stamp.phaseEpoch());
        output.writeInt(stamp.simulationTick());
    }

    private static CareerDailyCloseSummaryHistoryOwner.Stamp readStamp(
            DataInputStream input) throws IOException {
        return new CareerDailyCloseSummaryHistoryOwner.Stamp(readCareerId(input),
                input.readLong(), input.readInt(), readEnum(input, CareerTradingPhase.class),
                input.readInt(), input.readLong(), input.readInt());
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        byte[] bytes = Objects.requireNonNull(value, "value").getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException(
                    "Career daily close-summary text field exceeds limit");
        }
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readText(DataInputStream input) throws IOException {
        int length = input.readInt();
        if (length < 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException(
                    "Career daily close-summary text length is invalid");
        }
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException(
                    "Career daily close-summary text is malformed", malformed);
        }
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) {
            throw new IllegalArgumentException(
                    "Career daily close-summary boolean is malformed");
        }
        return value == 1;
    }

    private static <T extends Enum<T>> T readEnum(DataInputStream input, Class<T> enumType)
            throws IOException {
        String value = readText(input);
        try {
            return Enum.valueOf(enumType, value);
        } catch (IllegalArgumentException unknown) {
            throw new IllegalArgumentException(
                    "Career daily close-summary enum is unsupported", unknown);
        }
    }

    private static final class BoundedByteArrayOutputStream extends ByteArrayOutputStream {
        private BoundedByteArrayOutputStream() {
            super(1024);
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
                        "Career daily close-summary payload exceeds limit");
            }
        }
    }
}
