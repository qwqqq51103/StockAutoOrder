package StockMainAction.model.agent;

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

/** Explicit bounded binary schema for Kevin's Career risk-recovery policy owner. */
public final class CareerKevinRiskRecoveryOwnerBinaryCodec {
    private static final int MAGIC = 0x434b5231; // CKR1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_ENCODED_BYTES = 8 * 1024;
    private static final long MAX_DECODED_BYTES = 16 * 1024;
    private static final int MAX_TEXT_BYTES = 512;

    private CareerKevinRiskRecoveryOwnerBinaryCodec() { }

    public static CareerKevinRiskRecoveryOwnerSnapshot roundTrip(
            CareerKevinRiskRecoveryOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    public static boolean hasSameEncoding(CareerKevinRiskRecoveryOwnerSnapshot left,
            CareerKevinRiskRecoveryOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    static byte[] encode(CareerKevinRiskRecoveryOwnerSnapshot snapshot) {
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
                writeIdentity(output, snapshot.identity());
                writePolicyState(output, snapshot.policyState());
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException(
                    "in-memory Career Kevin risk encode failed", impossible);
        }
    }

    static CareerKevinRiskRecoveryOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career Kevin risk payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career Kevin risk schema is unsupported");
            }
            CareerKevinRiskRecoveryOwnerSnapshot.OwnerKind ownerKind = readEnum(input,
                    CareerKevinRiskRecoveryOwnerSnapshot.OwnerKind.class, budget);
            String instanceId = readText(input, budget);
            int revision = input.readInt();
            CareerKevinRiskRecoveryOwnerSnapshot.Capability capability = readEnum(input,
                    CareerKevinRiskRecoveryOwnerSnapshot.Capability.class, budget);
            CareerKevinRiskRecoveryOwnerSnapshot.ProductionContinuity continuity = readEnum(input,
                    CareerKevinRiskRecoveryOwnerSnapshot.ProductionContinuity.class, budget);
            CareerKevinRiskRecoveryOwnerSnapshot.StateCoverage coverage = readEnum(input,
                    CareerKevinRiskRecoveryOwnerSnapshot.StateCoverage.class, budget);
            String actorId = readText(input, budget);
            String participantId = readText(input, budget);
            CareerKevinRiskRecoveryOwnerSnapshot.CaptureIdentity identity =
                    readIdentity(input, budget);
            CareerKevinRiskRecoveryOwnerSnapshot.PolicyState state =
                    readPolicyState(input, budget);
            if (input.available() != 0) {
                throw new IllegalArgumentException("Career Kevin risk payload has trailing bytes");
            }
            if (ownerKind != CareerKevinRiskRecoveryOwnerSnapshot.OwnerKind
                            .CAREER_KEVIN_RISK_RECOVERY
                    || !CareerKevinRiskRecoveryOwnerSnapshot.STABLE_INSTANCE_ID.equals(instanceId)
                    || revision != CareerKevinRiskRecoveryOwnerSnapshot.REVISION
                    || capability != CareerKevinRiskRecoveryOwnerSnapshot.Capability.PRESENT
                    || continuity != CareerKevinRiskRecoveryOwnerSnapshot.ProductionContinuity
                            .UNKNOWN_UNPROVEN
                    || coverage != CareerKevinRiskRecoveryOwnerSnapshot.StateCoverage.INCOMPLETE
                    || !CareerKevinRiskRecoveryOwnerSnapshot.ACTOR_ID.equals(actorId)
                    || !CareerKevinRiskRecoveryOwnerSnapshot.PARTICIPANT_INSTANCE_ID
                            .equals(participantId)) {
                throw new IllegalArgumentException("Career Kevin risk owner identity is unsupported");
            }
            CareerKevinRiskRecoveryOwnerSnapshot snapshot =
                    new CareerKevinRiskRecoveryOwnerSnapshot(identity, state);
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career Kevin risk payload is malformed", failure);
        }
    }

    private static void requireSupportedSnapshot(CareerKevinRiskRecoveryOwnerSnapshot snapshot) {
        if (snapshot.ownerKind()
                        != CareerKevinRiskRecoveryOwnerSnapshot.OwnerKind.CAREER_KEVIN_RISK_RECOVERY
                || !CareerKevinRiskRecoveryOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.revision() != CareerKevinRiskRecoveryOwnerSnapshot.REVISION
                || snapshot.capability() != CareerKevinRiskRecoveryOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerKevinRiskRecoveryOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN
                || snapshot.stateCoverage()
                        != CareerKevinRiskRecoveryOwnerSnapshot.StateCoverage.INCOMPLETE
                || !CareerKevinRiskRecoveryOwnerSnapshot.ACTOR_ID.equals(snapshot.actorId())
                || !CareerKevinRiskRecoveryOwnerSnapshot.PARTICIPANT_INSTANCE_ID.equals(
                        snapshot.participantInstanceId())) {
            throw new IllegalArgumentException("Career Kevin risk owner metadata is unsupported");
        }
        validatePolicyState(snapshot.policyState());
    }

    private static void validatePolicyState(
            CareerKevinRiskRecoveryOwnerSnapshot.PolicyState state) {
        if (state.stableTicks() < 0
                || state.lastEvaluationTick() < 0
                        && state.lastEvaluationTick() != Integer.MIN_VALUE) {
            throw new IllegalArgumentException("Career Kevin risk policy counters are invalid");
        }
        CareerKevinRiskRecoveryOwnerSnapshot.EvaluationState evaluation = state.lastEvaluation();
        if (evaluation == null) {
            if (state.stableTicks() != 0
                    || state.lastEvaluationTick() != Integer.MIN_VALUE) {
                throw new IllegalArgumentException(
                        "Career Kevin risk policy evaluation state is inconsistent");
            }
        } else if (state.lastEvaluationTick() < 0
                || state.trackedGoalId().isBlank()
                || evaluation.stableTicks() != state.stableTicks()) {
            throw new IllegalArgumentException(
                    "Career Kevin risk policy evaluation state is inconsistent");
        }
        if (evaluation != null && (evaluation.stableTicks() < 0 || evaluation.pauseAgeTicks() < 0
                || !Double.isFinite(evaluation.stopDistance()) || evaluation.stopDistance() < 0
                || evaluation.reasonCode().isBlank())) {
            throw new IllegalArgumentException("Career Kevin risk evaluation is invalid");
        }
    }

    private static void writeIdentity(DataOutputStream output,
            CareerKevinRiskRecoveryOwnerSnapshot.CaptureIdentity identity) throws IOException {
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

    private static CareerKevinRiskRecoveryOwnerSnapshot.CaptureIdentity readIdentity(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerKevinRiskRecoveryOwnerSnapshot.CaptureIdentity(
                new CareerId(new UUID(input.readLong(), input.readLong())), input.readLong(),
                readEnum(input, CareerKevinRiskRecoveryOwnerSnapshot.Origin.class, budget),
                input.readInt(), readEnum(input, CareerTradingPhase.class, budget),
                input.readInt(), input.readLong(), input.readInt(), readText(input, budget));
    }

    private static void writePolicyState(DataOutputStream output,
            CareerKevinRiskRecoveryOwnerSnapshot.PolicyState state) throws IOException {
        writeText(output, state.trackedGoalId());
        output.writeInt(state.stableTicks());
        output.writeInt(state.lastEvaluationTick());
        output.writeInt(state.requiredStableTicks());
        output.writeInt(state.maxPauseTicks());
        output.writeBoolean(state.lastEvaluation() != null);
        if (state.lastEvaluation() != null) writeEvaluation(output, state.lastEvaluation());
    }

    private static CareerKevinRiskRecoveryOwnerSnapshot.PolicyState readPolicyState(
            DataInputStream input, DecodeBudget budget) throws IOException {
        String goalId = readText(input, budget);
        int stableTicks = input.readInt();
        int lastEvaluationTick = input.readInt();
        int requiredStableTicks = input.readInt();
        int maxPauseTicks = input.readInt();
        CareerKevinRiskRecoveryOwnerSnapshot.EvaluationState evaluation = readBoolean(input)
                ? readEvaluation(input, budget) : null;
        CareerKevinRiskRecoveryOwnerSnapshot.PolicyState state =
                new CareerKevinRiskRecoveryOwnerSnapshot.PolicyState(goalId, stableTicks,
                        lastEvaluationTick, requiredStableTicks, maxPauseTicks, evaluation);
        validatePolicyState(state);
        return state;
    }

    private static void writeEvaluation(DataOutputStream output,
            CareerKevinRiskRecoveryOwnerSnapshot.EvaluationState value) throws IOException {
        writeEnum(output, value.state());
        writeEnum(output, value.cause());
        output.writeBoolean(value.riskActive());
        output.writeBoolean(value.defensiveRequired());
        output.writeBoolean(value.recoverySafe());
        output.writeBoolean(value.resolved());
        output.writeBoolean(value.fallbackActive());
        output.writeInt(value.stableTicks());
        output.writeInt(value.pauseAgeTicks());
        writeDouble(output, value.stopDistance());
        writeText(output, value.reasonCode());
    }

    private static CareerKevinRiskRecoveryOwnerSnapshot.EvaluationState readEvaluation(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerKevinRiskRecoveryOwnerSnapshot.EvaluationState(
                readEnum(input, RiskRecoveryPolicy.State.class, budget),
                readEnum(input, RiskRecoveryPolicy.Cause.class, budget), readBoolean(input),
                readBoolean(input), readBoolean(input), readBoolean(input), readBoolean(input),
                input.readInt(), input.readInt(), readDouble(input), readText(input, budget));
    }

    private static void writeDouble(DataOutputStream output, double value) throws IOException {
        output.writeLong(Double.doubleToRawLongBits(value));
    }

    private static double readDouble(DataInputStream input) throws IOException {
        return Double.longBitsToDouble(input.readLong());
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
            throw new IllegalArgumentException("Career Kevin risk enum is unsupported", unknown);
        }
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        try {
            ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(java.nio.CharBuffer.wrap(Objects.requireNonNull(value, "text")));
            if (encoded.remaining() > MAX_TEXT_BYTES) {
                throw new IllegalArgumentException("Career Kevin risk text length is invalid");
            }
            byte[] bytes = new byte[encoded.remaining()];
            encoded.get(bytes);
            output.writeInt(bytes.length);
            output.write(bytes);
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career Kevin risk text is malformed", malformed);
        }
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length < 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career Kevin risk text length is invalid");
        }
        budget.consume(64L + 2L * length);
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career Kevin risk text is malformed", malformed);
        }
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) {
            throw new IllegalArgumentException("Career Kevin risk boolean is malformed");
        }
        return value == 1;
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException("Career Kevin risk decoded content exceeds limit");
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
                throw new IllegalArgumentException("Career Kevin risk payload exceeds limit");
            }
        }
    }
}
