package StockMainAction.model;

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
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/** Explicit bounded revision-1 schema for the Career PLAYER:1 PersonalAI owner. */
final class CareerPersonalAIOwnerBinaryCodec {
    private static final int MAGIC = 0x43504131; // CPA1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_TEXT_BYTES = 512;
    private static final int MAX_ENCODED_BYTES = 16 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 32L * 1024 * 1024;

    private CareerPersonalAIOwnerBinaryCodec() { }

    static byte[] encode(CareerPersonalAIOwnerSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupportedSnapshot(snapshot);
        byte[] retailState = CareerRetailCoreOwnerBinaryCodec.encodeActorState(
                snapshot.personalState().retailInvestorBaseState(),
                snapshot.captureIdentity().simulationTick());
        try {
            BoundedOutput buffer = new BoundedOutput();
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                output.writeInt(MAGIC);
                output.writeInt(SCHEMA_REVISION);
                writeText(output, snapshot.ownerKind().name());
                writeText(output, snapshot.stableInstanceId());
                output.writeInt(snapshot.revision());
                writeText(output, snapshot.capability().name());
                writeText(output, snapshot.productionContinuity().name());
                writeText(output, snapshot.stateCoverage().name());
                writeIdentity(output, snapshot.captureIdentity());
                writeText(output, snapshot.participantInstanceId());
                writeText(output, snapshot.accountInstanceId());
                writeDouble(output, snapshot.personalState().personalAverageCost());
                writeNullableDouble(output, snapshot.personalState().personalTakeProfitPrice());
                output.writeInt(retailState.length);
                output.write(retailState);
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory Career PersonalAI encode failed", impossible);
        }
    }

    static CareerPersonalAIOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career PersonalAI payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career PersonalAI schema is unsupported");
            }
            String ownerKind = readText(input, budget);
            String stableId = readText(input, budget);
            int revision = input.readInt();
            String capability = readText(input, budget);
            String continuity = readText(input, budget);
            String coverage = readText(input, budget);
            CareerPersonalAIOwnerSnapshot.CaptureIdentity identity = readIdentity(input, budget);
            String participantId = readText(input, budget);
            String accountId = readText(input, budget);
            double averageCost = readDouble(input);
            Double takeProfit = readNullableDouble(input);
            int retailLength = input.readInt();
            if (retailLength <= 0 || retailLength > input.available()
                    || retailLength > MAX_ENCODED_BYTES) {
                throw new IllegalArgumentException("Career PersonalAI base payload length is invalid");
            }
            budget.consume(retailLength);
            CareerRetailCoreOwnerSnapshot.ActorState retailState =
                    CareerRetailCoreOwnerBinaryCodec.decodeActorState(
                            input.readNBytes(retailLength), identity.simulationTick());
            if (input.read() != -1) {
                throw new IllegalArgumentException("Career PersonalAI payload has trailing bytes");
            }
            CareerPersonalAIOwnerSnapshot snapshot = new CareerPersonalAIOwnerSnapshot(identity,
                    new CareerPersonalAIOwnerSnapshot.PersonalState(
                            averageCost, takeProfit, retailState));
            if (!CareerPersonalAIOwnerSnapshot.OwnerKind.CAREER_PERSONAL_AI.name()
                            .equals(ownerKind)
                    || !CareerPersonalAIOwnerSnapshot.STABLE_INSTANCE_ID.equals(stableId)
                    || revision != CareerPersonalAIOwnerSnapshot.REVISION
                    || !CareerPersonalAIOwnerSnapshot.Capability.PRESENT.name()
                            .equals(capability)
                    || !CareerPersonalAIOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN
                            .name().equals(continuity)
                    || !CareerPersonalAIOwnerSnapshot.StateCoverage.INCOMPLETE.name()
                            .equals(coverage)
                    || !"PLAYER:1".equals(participantId)
                    || !"ACCOUNT:PLAYER:1".equals(accountId)) {
                throw new IllegalArgumentException("Career PersonalAI owner metadata is invalid");
            }
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career PersonalAI payload is malformed", failure);
        }
    }

    static CareerPersonalAIOwnerSnapshot roundTrip(CareerPersonalAIOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerPersonalAIOwnerSnapshot left,
            CareerPersonalAIOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void requireSupportedSnapshot(CareerPersonalAIOwnerSnapshot snapshot) {
        CareerPersonalAIOwnerSnapshot.CaptureIdentity identity = snapshot.captureIdentity();
        CareerPersonalAIOwnerSnapshot.PersonalState state = snapshot.personalState();
        if (snapshot.ownerKind() != CareerPersonalAIOwnerSnapshot.OwnerKind.CAREER_PERSONAL_AI
                || !CareerPersonalAIOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.revision() != CareerPersonalAIOwnerSnapshot.REVISION
                || snapshot.capability() != CareerPersonalAIOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerPersonalAIOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN
                || snapshot.stateCoverage()
                        != CareerPersonalAIOwnerSnapshot.StateCoverage.INCOMPLETE
                || !"PLAYER:1".equals(snapshot.participantInstanceId())
                || !"ACCOUNT:PLAYER:1".equals(snapshot.accountInstanceId())
                || identity.origin() != CareerPersonalAIOwnerSnapshot.Origin.TRUSTED_FACTORY
                || identity.phase() != CareerTradingPhase.AFTER_MARKET
                || identity.tradingTicksCompleted() != 1_200
                || !Double.isFinite(state.personalAverageCost())
                || state.personalAverageCost() < 0.0
                || (state.personalTakeProfitPrice() != null
                        && (!Double.isFinite(state.personalTakeProfitPrice())
                                || state.personalTakeProfitPrice() <= 0.0))) {
            throw new IllegalArgumentException("Career PersonalAI owner scope is unsupported");
        }
    }

    private static void writeIdentity(DataOutputStream output,
            CareerPersonalAIOwnerSnapshot.CaptureIdentity identity) throws IOException {
        UUID id = Objects.requireNonNull(identity, "identity").careerId().value();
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

    private static CareerPersonalAIOwnerSnapshot.CaptureIdentity readIdentity(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerPersonalAIOwnerSnapshot.CaptureIdentity(
                new CareerId(new UUID(input.readLong(), input.readLong())), input.readLong(),
                readEnum(input, CareerPersonalAIOwnerSnapshot.Origin.class, budget),
                input.readInt(), readEnum(input, CareerTradingPhase.class, budget), input.readInt(),
                input.readLong(), input.readInt(), readText(input, budget));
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
            throw new IllegalArgumentException("Career PersonalAI text is malformed", malformed);
        }
        if (bytes.length == 0 || bytes.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException("Career PersonalAI text length is invalid");
        }
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length <= 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career PersonalAI text length is invalid");
        }
        budget.consume(64L + 2L * length);
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career PersonalAI text is malformed", malformed);
        }
    }

    private static <T extends Enum<T>> T readEnum(DataInputStream input, Class<T> type,
            DecodeBudget budget) throws IOException {
        String value = readText(input, budget);
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException unknown) {
            throw new IllegalArgumentException("Career PersonalAI enum is unsupported", unknown);
        }
    }

    private static void writeDouble(DataOutputStream output, double value) throws IOException {
        output.writeLong(Double.doubleToRawLongBits(value));
    }

    private static double readDouble(DataInputStream input) throws IOException {
        return Double.longBitsToDouble(input.readLong());
    }

    private static void writeNullableDouble(DataOutputStream output, Double value)
            throws IOException {
        output.writeBoolean(value != null);
        if (value != null) writeDouble(output, value);
    }

    private static Double readNullableDouble(DataInputStream input) throws IOException {
        return readBoolean(input) ? readDouble(input) : null;
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) throw new IllegalArgumentException("Career PersonalAI boolean is malformed");
        return value == 1;
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException(
                        "Career PersonalAI decoded content exceeds limit");
            }
            remaining -= bytes;
        }
    }

    private static final class BoundedOutput extends ByteArrayOutputStream {
        private BoundedOutput() { super(2_048); }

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
                throw new IllegalArgumentException("Career PersonalAI payload exceeds limit");
            }
        }
    }
}
