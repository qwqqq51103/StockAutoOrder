package StockMainAction.model;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.random.RngSnapshot;
import StockMainAction.model.random.RngStreamState;
import StockMainAction.persistence.session.GameSessionRuntime;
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

/** Explicit bounded binary schema for the fixed 69-stream Career RNG owner. */
final class CareerRngOwnerBinaryCodec {
    private static final int MAGIC = 0x43524E31; // CRN1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_ENCODED_BYTES = 64 * 1024;
    private static final int MAX_TEXT_BYTES = 128;

    private CareerRngOwnerBinaryCodec() { }

    static byte[] encode(CareerRngOwnerSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupportedSnapshot(snapshot);
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream(8192);
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                output.writeInt(MAGIC);
                output.writeInt(SCHEMA_REVISION);
                UUID id = snapshot.careerId().value();
                output.writeLong(id.getMostSignificantBits());
                output.writeLong(id.getLeastSignificantBits());
                writeText(output, snapshot.producerKind());
                writeText(output, snapshot.producerInstance());
                output.writeInt(snapshot.revision());
                output.writeLong(snapshot.generation());
                output.writeInt(snapshot.day());
                writeText(output, snapshot.phase().name());
                output.writeInt(snapshot.logicalTick());

                RngSnapshot rngSnapshot = snapshot.rngSnapshot();
                output.writeInt(rngSnapshot.formatVersion());
                output.writeInt(rngSnapshot.streams().size());
                for (RngStreamState stream : rngSnapshot.streams()) {
                    writeText(output, stream.streamId());
                    writeText(output, stream.algorithmId());
                    output.writeInt(stream.algorithmVersion());
                    output.writeLong(stream.state());
                    output.writeBoolean(stream.gaussianCached());
                    output.writeDouble(stream.gaussianNext());
                    output.writeLong(stream.drawCount());
                }
            }
            byte[] encoded = buffer.toByteArray();
            if (encoded.length > MAX_ENCODED_BYTES) {
                throw new IllegalArgumentException("Career RNG payload exceeds limit");
            }
            return encoded;
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory Career RNG encode failed", impossible);
        }
    }

    static CareerRngOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career RNG payload length is invalid");
        }
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career RNG schema is unsupported");
            }
            CareerId careerId = new CareerId(new UUID(input.readLong(), input.readLong()));
            String producerKind = readText(input);
            String producerInstance = readText(input);
            int ownerRevision = input.readInt();
            long generation = input.readLong();
            int day = input.readInt();
            CareerTradingPhase phase = readEnum(input, CareerTradingPhase.class);
            int logicalTick = input.readInt();
            int formatVersion = input.readInt();
            int streamCount = input.readInt();
            if (streamCount != CareerRngOwnerSnapshot.CAREER_STREAM_COUNT_V1
                    || streamCount > input.available() / 32) {
                throw new IllegalArgumentException("Career RNG stream count is invalid");
            }
            List<RngStreamState> streams = new ArrayList<>(streamCount);
            for (int index = 0; index < streamCount; index++) {
                String streamId = readText(input);
                String algorithmId = readText(input);
                int algorithmVersion = input.readInt();
                long state = input.readLong();
                boolean gaussianCached = readBoolean(input);
                double gaussianNext = input.readDouble();
                long drawCount = input.readLong();
                if (!gaussianCached
                        && Double.doubleToRawLongBits(gaussianNext) != 0L) {
                    throw new IllegalArgumentException(
                            "Career RNG uncached Gaussian state is not canonical");
                }
                streams.add(new RngStreamState(streamId, algorithmId, algorithmVersion,
                        state, gaussianCached, gaussianNext, drawCount));
            }
            if (input.available() != 0) {
                throw new IllegalArgumentException("Career RNG payload has trailing bytes");
            }
            GameSessionRuntime.CareerRngCapturePermit.CaptureIdentity identity =
                    new GameSessionRuntime.CareerRngCapturePermit.CaptureIdentity(
                            careerId, generation, day, phase, logicalTick);
            CareerRngOwnerSnapshot snapshot = new CareerRngOwnerSnapshot(identity,
                    new RngSnapshot(formatVersion, streams));
            if (!CareerRngOwnerSnapshot.PRODUCER_KIND.equals(producerKind)
                    || !CareerRngOwnerSnapshot.PRODUCER_INSTANCE.equals(producerInstance)
                    || snapshot.revision() != ownerRevision) {
                throw new IllegalArgumentException("Career RNG owner identity is unsupported");
            }
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career RNG payload is malformed", failure);
        }
    }

    static CareerRngOwnerSnapshot roundTrip(CareerRngOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerRngOwnerSnapshot left,
            CareerRngOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void requireSupportedSnapshot(CareerRngOwnerSnapshot snapshot) {
        if (!CareerRngOwnerSnapshot.PRODUCER_KIND.equals(snapshot.producerKind())
                || !CareerRngOwnerSnapshot.PRODUCER_INSTANCE.equals(snapshot.producerInstance())
                || snapshot.revision() != CareerRngOwnerSnapshot.REVISION) {
            throw new IllegalArgumentException("Career RNG owner identity is unsupported");
        }
        CareerRngOwnerSnapshot.validateCareerV1(snapshot.rngSnapshot());
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        byte[] bytes = Objects.requireNonNull(value, "value").getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException("Career RNG text field exceeds limit");
        }
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readText(DataInputStream input) throws IOException {
        int length = input.readInt();
        if (length < 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career RNG text length is invalid");
        }
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career RNG text is malformed", malformed);
        }
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) {
            throw new IllegalArgumentException("Career RNG boolean is malformed");
        }
        return value == 1;
    }

    private static <T extends Enum<T>> T readEnum(DataInputStream input, Class<T> enumType)
            throws IOException {
        String value = readText(input);
        try {
            return Enum.valueOf(enumType, value);
        } catch (IllegalArgumentException unknown) {
            throw new IllegalArgumentException("Career RNG enum is unsupported", unknown);
        }
    }
}
