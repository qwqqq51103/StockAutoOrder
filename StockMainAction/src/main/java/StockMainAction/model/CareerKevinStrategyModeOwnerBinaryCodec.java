package StockMainAction.model;

import StockMainAction.model.agent.KevinGoalStrategyMode;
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
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/** Explicit bounded binary schema for Kevin's single Career strategy-mode owner. */
final class CareerKevinStrategyModeOwnerBinaryCodec {
    private static final int MAGIC = 0x434b5331; // CKS1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_ENCODED_BYTES = 4 * 1024;
    private static final long MAX_DECODED_BYTES = 16 * 1024;
    private static final int MAX_TEXT_BYTES = 512;

    private CareerKevinStrategyModeOwnerBinaryCodec() { }

    static byte[] encode(CareerKevinStrategyModeOwnerSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupportedSnapshot(snapshot);
        try {
            BoundedByteArrayOutputStream buffer = new BoundedByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                output.writeInt(MAGIC);
                output.writeInt(SCHEMA_REVISION);
                writeEnum(output, snapshot.ownerKind());
                writeText(output, snapshot.stableInstanceId());
                output.writeInt(snapshot.revision());
                writeEnum(output, snapshot.capability());
                writeEnum(output, snapshot.productionContinuity());
                writeEnum(output, snapshot.stateCoverage());
                writeText(output, snapshot.actorId());
                writeText(output, snapshot.participantInstanceId());
                writeIdentity(output, snapshot.captureIdentity());
                writeEnum(output, snapshot.modelStrategyMode());
                output.writeBoolean(snapshot.modelMigrationEnabled());
                writeEnum(output, snapshot.coordinatorStrategyMode());
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException(
                    "in-memory Career Kevin strategy-mode encode failed", impossible);
        }
    }

    static CareerKevinStrategyModeOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career Kevin strategy-mode payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career Kevin strategy-mode schema is unsupported");
            }
            CareerKevinStrategyModeOwnerSnapshot.OwnerKind ownerKind = readEnum(input,
                    CareerKevinStrategyModeOwnerSnapshot.OwnerKind.class, budget);
            String instanceId = readText(input, budget);
            int revision = input.readInt();
            CareerKevinStrategyModeOwnerSnapshot.Capability capability = readEnum(input,
                    CareerKevinStrategyModeOwnerSnapshot.Capability.class, budget);
            CareerKevinStrategyModeOwnerSnapshot.ProductionContinuity continuity = readEnum(input,
                    CareerKevinStrategyModeOwnerSnapshot.ProductionContinuity.class, budget);
            CareerKevinStrategyModeOwnerSnapshot.StateCoverage coverage = readEnum(input,
                    CareerKevinStrategyModeOwnerSnapshot.StateCoverage.class, budget);
            String actorId = readText(input, budget);
            String participantId = readText(input, budget);
            CareerKevinCadenceSupportOwnerSnapshot.CaptureIdentity identity =
                    readIdentity(input, budget);
            KevinGoalStrategyMode modelMode = readEnum(input, KevinGoalStrategyMode.class, budget);
            boolean migrationEnabled = readBoolean(input);
            KevinGoalStrategyMode coordinatorMode =
                    readEnum(input, KevinGoalStrategyMode.class, budget);
            if (input.available() != 0) {
                throw new IllegalArgumentException(
                        "Career Kevin strategy-mode payload has trailing bytes");
            }
            if (ownerKind != CareerKevinStrategyModeOwnerSnapshot.OwnerKind
                            .CAREER_KEVIN_STRATEGY_MODE
                    || !CareerKevinStrategyModeOwnerSnapshot.STABLE_INSTANCE_ID.equals(instanceId)
                    || revision != CareerKevinStrategyModeOwnerSnapshot.REVISION
                    || capability != CareerKevinStrategyModeOwnerSnapshot.Capability.PRESENT
                    || continuity != CareerKevinStrategyModeOwnerSnapshot.ProductionContinuity
                            .UNKNOWN_UNPROVEN
                    || coverage != CareerKevinStrategyModeOwnerSnapshot.StateCoverage.INCOMPLETE
                    || !CareerKevinStrategyModeOwnerSnapshot.ACTOR_ID.equals(actorId)
                    || !CareerKevinStrategyModeOwnerSnapshot.PARTICIPANT_INSTANCE_ID
                            .equals(participantId)) {
                throw new IllegalArgumentException(
                        "Career Kevin strategy-mode owner identity is unsupported");
            }
            CareerKevinStrategyModeOwnerSnapshot snapshot =
                    new CareerKevinStrategyModeOwnerSnapshot(identity, modelMode,
                            migrationEnabled, coordinatorMode);
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException(
                    "Career Kevin strategy-mode payload is malformed", failure);
        }
    }

    static CareerKevinStrategyModeOwnerSnapshot roundTrip(
            CareerKevinStrategyModeOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerKevinStrategyModeOwnerSnapshot left,
            CareerKevinStrategyModeOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void requireSupportedSnapshot(CareerKevinStrategyModeOwnerSnapshot snapshot) {
        if (snapshot.ownerKind()
                        != CareerKevinStrategyModeOwnerSnapshot.OwnerKind.CAREER_KEVIN_STRATEGY_MODE
                || !CareerKevinStrategyModeOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.revision() != CareerKevinStrategyModeOwnerSnapshot.REVISION
                || snapshot.capability() != CareerKevinStrategyModeOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerKevinStrategyModeOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN
                || snapshot.stateCoverage()
                        != CareerKevinStrategyModeOwnerSnapshot.StateCoverage.INCOMPLETE
                || !CareerKevinStrategyModeOwnerSnapshot.ACTOR_ID.equals(snapshot.actorId())
                || !CareerKevinStrategyModeOwnerSnapshot.PARTICIPANT_INSTANCE_ID.equals(
                        snapshot.participantInstanceId())) {
            throw new IllegalArgumentException(
                    "Career Kevin strategy-mode owner metadata is unsupported");
        }
    }

    private static void writeIdentity(DataOutputStream output,
            CareerKevinCadenceSupportOwnerSnapshot.CaptureIdentity identity) throws IOException {
        UUID id = Objects.requireNonNull(identity, "identity").careerId().value();
        output.writeLong(id.getMostSignificantBits());
        output.writeLong(id.getLeastSignificantBits());
        output.writeLong(identity.generation());
        writeEnum(output, identity.origin());
        output.writeInt(identity.day());
        writeEnum(output, identity.phase());
        output.writeInt(identity.tradingTicksCompleted());
        output.writeLong(identity.phaseEpoch());
        output.writeInt(identity.simulationTick());
        writeText(output, identity.symbol());
    }

    private static CareerKevinCadenceSupportOwnerSnapshot.CaptureIdentity readIdentity(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerKevinCadenceSupportOwnerSnapshot.CaptureIdentity(
                new CareerId(new UUID(input.readLong(), input.readLong())), input.readLong(),
                readEnum(input, CareerKevinCadenceSupportOwnerSnapshot.Origin.class, budget),
                input.readInt(), readEnum(input, CareerTradingPhase.class, budget),
                input.readInt(), input.readLong(), input.readInt(), readText(input, budget));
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
                    "Career Kevin strategy-mode enum is unsupported", unknown);
        }
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        try {
            ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(java.nio.CharBuffer.wrap(Objects.requireNonNull(value, "text")));
            if (encoded.remaining() == 0 || encoded.remaining() > MAX_TEXT_BYTES) {
                throw new IllegalArgumentException(
                        "Career Kevin strategy-mode text length is invalid");
            }
            byte[] bytes = new byte[encoded.remaining()];
            encoded.get(bytes);
            output.writeInt(bytes.length);
            output.write(bytes);
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException(
                    "Career Kevin strategy-mode text is malformed", malformed);
        }
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length <= 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career Kevin strategy-mode text length is invalid");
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
                    "Career Kevin strategy-mode text is malformed", malformed);
        }
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) {
            throw new IllegalArgumentException("Career Kevin strategy-mode boolean is malformed");
        }
        return value == 1;
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException(
                        "Career Kevin strategy-mode decoded content exceeds limit");
            }
            remaining -= bytes;
        }
    }

    private static final class BoundedByteArrayOutputStream extends ByteArrayOutputStream {
        private BoundedByteArrayOutputStream() { super(512); }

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
                        "Career Kevin strategy-mode payload exceeds limit");
            }
        }
    }
}
