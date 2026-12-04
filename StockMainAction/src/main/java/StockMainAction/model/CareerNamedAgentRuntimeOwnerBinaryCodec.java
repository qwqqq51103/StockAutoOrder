package StockMainAction.model;

import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.agent.GoalTerminationReason;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.NamedAgentRuntime;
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

/** Explicit bounded revision-1 schema for the four fixed Career named-agent Goal runtimes. */
final class CareerNamedAgentRuntimeOwnerBinaryCodec {
    private static final int MAGIC = 0x434e5231; // CNR1
    private static final int SCHEMA_REVISION = 1;
    private static final int ACTOR_SLOTS = 4;
    private static final int MAX_GOAL_HISTORY = 512;
    private static final int MAX_TEXT_BYTES = 512;
    private static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 256L * 1024 * 1024;

    private CareerNamedAgentRuntimeOwnerBinaryCodec() { }

    static byte[] encode(CareerNamedAgentRuntimeOwnerSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupportedSnapshot(snapshot);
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
                output.writeInt(snapshot.actorSlots().size());
                for (int index = 0; index < snapshot.actorSlots().size(); index++) {
                    CareerNamedAgentRuntimeOwnerSnapshot.ActorSlot slot =
                            snapshot.actorSlots().get(index);
                    output.writeInt(index);
                    writeText(output, slot.actorId());
                    writeText(output, slot.participantInstanceId());
                    writeContinuation(output, slot.continuationState());
                }
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException(
                    "in-memory Career named-agent encode failed", impossible);
        }
    }

    static CareerNamedAgentRuntimeOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException(
                    "Career named-agent payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException(
                        "Career named-agent schema is unsupported");
            }
            String ownerKind = readText(input, budget);
            String stableId = readText(input, budget);
            int revision = input.readInt();
            String capability = readText(input, budget);
            String continuity = readText(input, budget);
            String coverage = readText(input, budget);
            CareerNamedAgentRuntimeOwnerSnapshot.CaptureIdentity identity =
                    readIdentity(input, budget);
            int slotCount = input.readInt();
            if (slotCount != ACTOR_SLOTS) {
                throw new IllegalArgumentException(
                        "Career named-agent slot count is invalid");
            }
            budget.consume(64L * slotCount);
            List<CareerNamedAgentRuntimeOwnerSnapshot.ActorSlot> slots =
                    new ArrayList<>(ACTOR_SLOTS);
            for (int expectedIndex = 0; expectedIndex < ACTOR_SLOTS; expectedIndex++) {
                if (input.readInt() != expectedIndex) {
                    throw new IllegalArgumentException(
                            "Career named-agent slot order is invalid");
                }
                String actorId = readText(input, budget);
                String participantId = readText(input, budget);
                slots.add(new CareerNamedAgentRuntimeOwnerSnapshot.ActorSlot(
                        actorId, participantId, readContinuation(input, budget)));
            }
            if (input.read() != -1) {
                throw new IllegalArgumentException(
                        "Career named-agent payload has trailing bytes");
            }
            CareerNamedAgentRuntimeOwnerSnapshot snapshot =
                    new CareerNamedAgentRuntimeOwnerSnapshot(identity, slots);
            if (!CareerNamedAgentRuntimeOwnerSnapshot.OwnerKind.CAREER_NAMED_AGENT_RUNTIME
                            .name().equals(ownerKind)
                    || !CareerNamedAgentRuntimeOwnerSnapshot.STABLE_INSTANCE_ID.equals(stableId)
                    || revision != CareerNamedAgentRuntimeOwnerSnapshot.REVISION
                    || !CareerNamedAgentRuntimeOwnerSnapshot.Capability.PRESENT
                            .name().equals(capability)
                    || !CareerNamedAgentRuntimeOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN
                            .name().equals(continuity)
                    || !CareerNamedAgentRuntimeOwnerSnapshot.StateCoverage.INCOMPLETE
                            .name().equals(coverage)) {
                throw new IllegalArgumentException(
                        "Career named-agent owner metadata is invalid");
            }
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException(
                    "Career named-agent payload is malformed", failure);
        }
    }

    static CareerNamedAgentRuntimeOwnerSnapshot roundTrip(
            CareerNamedAgentRuntimeOwnerSnapshot snapshot) {
        byte[] encoded = encode(snapshot);
        CareerNamedAgentRuntimeOwnerSnapshot decoded = decode(encoded);
        if (!Arrays.equals(encoded, encode(decoded))) {
            throw new IllegalArgumentException(
                    "Career named-agent round-trip encoding differs");
        }
        return decoded;
    }

    private static void requireSupportedSnapshot(
            CareerNamedAgentRuntimeOwnerSnapshot snapshot) {
        CareerNamedAgentRuntimeOwnerSnapshot.CaptureIdentity identity =
                snapshot.captureIdentity();
        if (snapshot.ownerKind()
                        != CareerNamedAgentRuntimeOwnerSnapshot.OwnerKind.CAREER_NAMED_AGENT_RUNTIME
                || !CareerNamedAgentRuntimeOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.revision() != CareerNamedAgentRuntimeOwnerSnapshot.REVISION
                || snapshot.capability()
                        != CareerNamedAgentRuntimeOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerNamedAgentRuntimeOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN
                || snapshot.stateCoverage()
                        != CareerNamedAgentRuntimeOwnerSnapshot.StateCoverage.INCOMPLETE
                || identity.origin()
                        != CareerNamedAgentRuntimeOwnerSnapshot.Origin.TRUSTED_FACTORY
                || identity.phase() != CareerTradingPhase.AFTER_MARKET
                || identity.tradingTicksCompleted() != 1_200
                || snapshot.actorSlots().size() != ACTOR_SLOTS) {
            throw new IllegalArgumentException(
                    "Career named-agent snapshot scope is unsupported");
        }
        for (CareerNamedAgentRuntimeOwnerSnapshot.ActorSlot slot : snapshot.actorSlots()) {
            if (slot.continuationState().goalHistory().size() > MAX_GOAL_HISTORY) {
                throw new IllegalArgumentException(
                        "Career named-agent history exceeds its domain bound");
            }
        }
    }

    private static void writeContinuation(DataOutputStream output,
            NamedAgentRuntime.ContinuationState state) throws IOException {
        output.writeInt(state.version());
        writeText(output, state.actorId());
        writeText(output, state.symbol());
        writeNullableGoal(output, state.currentGoal());
        writeNullableProgress(output, state.progress());
        output.writeInt(state.goalHistory().size());
        for (AgentGoal goal : state.goalHistory()) writeGoal(output, goal);
        output.writeInt(state.nextGoalSequence());
        output.writeInt(state.lastTerminalTick());
        output.writeLong(state.decisionCycleCount());
        output.writeBoolean(state.goalAwarePath());
    }

    private static NamedAgentRuntime.ContinuationState readContinuation(
            DataInputStream input, DecodeBudget budget) throws IOException {
        int version = input.readInt();
        String actorId = readText(input, budget);
        String symbol = readText(input, budget);
        AgentGoal currentGoal = readNullableGoal(input, budget);
        GoalProgress progress = readNullableProgress(input);
        int historyCount = input.readInt();
        if (historyCount < 0 || historyCount > MAX_GOAL_HISTORY
                || historyCount > input.available() / 24) {
            throw new IllegalArgumentException(
                    "Career named-agent history length is invalid");
        }
        budget.consume(32L + (long) historyCount * 192L);
        List<AgentGoal> history = new ArrayList<>(historyCount);
        for (int index = 0; index < historyCount; index++) {
            history.add(readGoal(input, budget));
        }
        return new NamedAgentRuntime.ContinuationState(version, actorId, symbol,
                currentGoal, progress, history, input.readInt(), input.readInt(),
                input.readLong(), readBoolean(input));
    }

    private static void writeNullableGoal(DataOutputStream output, AgentGoal goal)
            throws IOException {
        output.writeBoolean(goal != null);
        if (goal != null) writeGoal(output, goal);
    }

    private static AgentGoal readNullableGoal(DataInputStream input, DecodeBudget budget)
            throws IOException {
        return readBoolean(input) ? readGoal(input, budget) : null;
    }

    private static void writeGoal(DataOutputStream output, AgentGoal goal) throws IOException {
        writeText(output, goal.goalId());
        writeText(output, goal.ownerAgentId());
        writeText(output, goal.symbol());
        writeText(output, goal.goalType().name());
        output.writeInt(goal.baselineSettledShares());
        output.writeInt(goal.targetDeltaShares());
        writeText(output, goal.state().name());
        output.writeInt(goal.createdTick());
        output.writeInt(goal.activatedTick());
        output.writeInt(goal.updatedTick());
        writeText(output, goal.reasonCategory());
        writeNullableText(output, goal.terminationReason() == null
                ? null : goal.terminationReason().name());
    }

    private static AgentGoal readGoal(DataInputStream input, DecodeBudget budget)
            throws IOException {
        return new AgentGoal(readText(input, budget), readText(input, budget),
                readText(input, budget), readEnum(input, GoalType.class, budget),
                input.readInt(), input.readInt(), readEnum(input, GoalState.class, budget),
                input.readInt(), input.readInt(), input.readInt(), readText(input, budget),
                readNullableEnum(input, GoalTerminationReason.class, budget));
    }

    private static void writeNullableProgress(DataOutputStream output, GoalProgress progress)
            throws IOException {
        output.writeBoolean(progress != null);
        if (progress == null) return;
        output.writeLong(progress.currentSettledShares());
        output.writeLong(progress.progressShares());
        output.writeLong(progress.remainingShares());
        output.writeLong(progress.targetDeltaShares());
        output.writeBoolean(progress.completed());
    }

    private static GoalProgress readNullableProgress(DataInputStream input) throws IOException {
        if (!readBoolean(input)) return null;
        return new GoalProgress(input.readLong(), input.readLong(), input.readLong(),
                input.readLong(), readBoolean(input));
    }

    private static void writeIdentity(DataOutputStream output,
            CareerNamedAgentRuntimeOwnerSnapshot.CaptureIdentity identity) throws IOException {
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

    private static CareerNamedAgentRuntimeOwnerSnapshot.CaptureIdentity readIdentity(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerNamedAgentRuntimeOwnerSnapshot.CaptureIdentity(
                new CareerId(new UUID(input.readLong(), input.readLong())), input.readLong(),
                readEnum(input, CareerNamedAgentRuntimeOwnerSnapshot.Origin.class, budget),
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
                    "Career named-agent enum is unsupported", unknown);
        }
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        Objects.requireNonNull(value, "text");
        if (value.length() > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException(
                    "Career named-agent text length is invalid");
        }
        byte[] bytes;
        try {
            ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(CharBuffer.wrap(value));
            bytes = new byte[encoded.remaining()];
            encoded.get(bytes);
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException(
                    "Career named-agent text is malformed", malformed);
        }
        if (bytes.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException(
                    "Career named-agent text length is invalid");
        }
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readText(DataInputStream input, DecodeBudget budget)
            throws IOException {
        int length = input.readInt();
        if (length < 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException(
                    "Career named-agent text length is invalid");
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
                    "Career named-agent text is malformed", malformed);
        }
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) {
            throw new IllegalArgumentException(
                    "Career named-agent boolean is malformed");
        }
        return value == 1;
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException(
                        "Career named-agent decoded content exceeds limit");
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
                throw new IllegalArgumentException(
                        "Career named-agent payload exceeds limit");
            }
        }
    }
}
