package StockMainAction.model;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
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
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/** Explicit bounded binary schema for the revision-1 disabled Event/News owner. */
final class CareerEventNewsPolicyOwnerBinaryCodec {
    private static final int MAGIC = 0x43454E31; // CEN1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_ENCODED_BYTES = 4 * 1024;
    private static final int MAX_TEXT_BYTES = 128;

    private CareerEventNewsPolicyOwnerBinaryCodec() { }

    static byte[] encode(CareerEventNewsPolicyOwnerSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupportedSnapshot(snapshot);
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream(256);
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                output.writeInt(MAGIC);
                output.writeInt(SCHEMA_REVISION);
                UUID id = snapshot.careerId().value();
                output.writeLong(id.getMostSignificantBits());
                output.writeLong(id.getLeastSignificantBits());
                output.writeLong(snapshot.generation());
                output.writeInt(snapshot.day());
                writeText(output, snapshot.phase().name());
                output.writeInt(snapshot.logicalTick());
                writeText(output, snapshot.producerKind());
                writeText(output, snapshot.producerInstance());
                output.writeInt(snapshot.revision());
                writeText(output, snapshot.policyKey());
                output.writeInt(snapshot.policyRevision());
                writeText(output, snapshot.eventCapability().name());
                writeText(output, snapshot.newsCapability().name());
            }
            byte[] encoded = buffer.toByteArray();
            if (encoded.length > MAX_ENCODED_BYTES) {
                throw new IllegalArgumentException("Career Event/News payload exceeds limit");
            }
            return encoded;
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory Career Event/News encode failed",
                    impossible);
        }
    }

    static CareerEventNewsPolicyOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career Event/News payload length is invalid");
        }
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career Event/News schema is unsupported");
            }
            CareerId careerId = new CareerId(new UUID(input.readLong(), input.readLong()));
            long generation = input.readLong();
            int day = input.readInt();
            CareerTradingPhase phase = readEnum(input, CareerTradingPhase.class);
            int logicalTick = input.readInt();
            String producerKind = readText(input);
            String producerInstance = readText(input);
            int ownerRevision = input.readInt();
            String policyKey = readText(input);
            int policyRevision = input.readInt();
            CareerEventNewsPolicyOwnerSnapshot.CapabilityState eventCapability =
                    readEnum(input, CareerEventNewsPolicyOwnerSnapshot.CapabilityState.class);
            CareerEventNewsPolicyOwnerSnapshot.CapabilityState newsCapability =
                    readEnum(input, CareerEventNewsPolicyOwnerSnapshot.CapabilityState.class);
            if (input.available() != 0) {
                throw new IllegalArgumentException("Career Event/News payload has trailing bytes");
            }

            GameSessionRuntime.CareerEventNewsPolicyCapturePermit.CaptureIdentity identity =
                    new GameSessionRuntime.CareerEventNewsPolicyCapturePermit.CaptureIdentity(
                            careerId, generation, day, phase, logicalTick);
            CareerEventNewsPolicyOwnerSnapshot snapshot =
                    new CareerEventNewsPolicyOwnerSnapshot(identity);
            if (!snapshot.producerKind().equals(producerKind)
                    || !snapshot.producerInstance().equals(producerInstance)
                    || snapshot.revision() != ownerRevision
                    || !snapshot.policyKey().equals(policyKey)
                    || snapshot.policyRevision() != policyRevision
                    || snapshot.eventCapability() != eventCapability
                    || snapshot.newsCapability() != newsCapability) {
                throw new IllegalArgumentException(
                        "Career Event/News owner identity or disabled policy differs");
            }
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career Event/News payload is malformed", failure);
        }
    }

    static CareerEventNewsPolicyOwnerSnapshot roundTrip(
            CareerEventNewsPolicyOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerEventNewsPolicyOwnerSnapshot left,
            CareerEventNewsPolicyOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void requireSupportedSnapshot(CareerEventNewsPolicyOwnerSnapshot snapshot) {
        if (snapshot.revision() != CareerEventNewsPolicyOwnerSnapshot.REVISION
                || !CareerEventNewsPolicyOwnerSnapshot.PRODUCER_KIND
                        .equals(snapshot.producerKind())
                || !CareerEventNewsPolicyOwnerSnapshot.PRODUCER_INSTANCE
                        .equals(snapshot.producerInstance())
                || !CareerEventNewsPolicyOwnerSnapshot.POLICY_KEY_V1
                        .equals(snapshot.policyKey())
                || snapshot.policyRevision()
                        != CareerEventNewsPolicyOwnerSnapshot.POLICY_REVISION_V1
                || snapshot.eventCapability()
                        != CareerEventNewsPolicyOwnerSnapshot.CapabilityState.DISABLED
                || snapshot.newsCapability()
                        != CareerEventNewsPolicyOwnerSnapshot.CapabilityState.DISABLED) {
            throw new IllegalArgumentException(
                    "Career Event/News owner identity or disabled policy differs");
        }
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        byte[] bytes = Objects.requireNonNull(value, "value").getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException("Career Event/News text field exceeds limit");
        }
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readText(DataInputStream input) throws IOException {
        int length = input.readInt();
        if (length < 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career Event/News text length is invalid");
        }
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career Event/News text is malformed", malformed);
        }
    }

    private static <T extends Enum<T>> T readEnum(DataInputStream input, Class<T> enumType)
            throws IOException {
        String value = readText(input);
        try {
            return Enum.valueOf(enumType, value);
        } catch (IllegalArgumentException unknown) {
            throw new IllegalArgumentException("Career Event/News enum is unsupported", unknown);
        }
    }
}
