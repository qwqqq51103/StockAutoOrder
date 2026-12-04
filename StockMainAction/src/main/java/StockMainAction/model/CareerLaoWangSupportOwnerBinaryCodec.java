package StockMainAction.model;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.GoalTerminationReason;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.LaoWangRuntimeSupport;
import StockMainAction.model.agent.NamedAgentRuntime;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.core.ExecutionResult;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderSubmissionResult;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.ExecutionStyle;
import StockMainAction.model.strategy.ExecutionUrgency;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.StrategyExecutionResult;
import StockMainAction.model.strategy.TacticalAction;
import StockMainAction.model.strategy.TacticalAssessment;
import StockMainAction.model.strategy.TacticalBias;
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

/** Explicit bounded revision-1 schema for Lao Wang's private support continuation owner. */
final class CareerLaoWangSupportOwnerBinaryCodec {
    private static final int MAGIC = 0x434c5331; // CLS1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_TEXT_BYTES = 4_096;
    private static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 256L * 1024 * 1024;

    private CareerLaoWangSupportOwnerBinaryCodec() { }

    static byte[] encode(CareerLaoWangSupportOwnerSnapshot snapshot) {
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
                writeContinuation(output, snapshot.continuationState());
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException(
                    "in-memory Career Lao Wang support encode failed", impossible);
        }
    }

    static CareerLaoWangSupportOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException(
                    "Career Lao Wang support payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException(
                        "Career Lao Wang support schema is unsupported");
            }
            String ownerKind = readText(input, budget);
            String stableId = readText(input, budget);
            int revision = input.readInt();
            String capability = readText(input, budget);
            String continuity = readText(input, budget);
            String coverage = readText(input, budget);
            CareerLaoWangSupportOwnerSnapshot.CaptureIdentity identity =
                    readIdentity(input, budget);
            LaoWangRuntimeSupport.ContinuationState continuation =
                    readContinuation(input, budget);
            if (input.read() != -1) {
                throw new IllegalArgumentException(
                        "Career Lao Wang support payload has trailing bytes");
            }
            CareerLaoWangSupportOwnerSnapshot snapshot =
                    new CareerLaoWangSupportOwnerSnapshot(identity, continuation);
            if (!CareerLaoWangSupportOwnerSnapshot.OwnerKind.CAREER_LAO_WANG_SUPPORT
                            .name().equals(ownerKind)
                    || !CareerLaoWangSupportOwnerSnapshot.STABLE_INSTANCE_ID.equals(stableId)
                    || revision != CareerLaoWangSupportOwnerSnapshot.REVISION
                    || !CareerLaoWangSupportOwnerSnapshot.Capability.PRESENT
                            .name().equals(capability)
                    || !CareerLaoWangSupportOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN
                            .name().equals(continuity)
                    || !CareerLaoWangSupportOwnerSnapshot.StateCoverage.INCOMPLETE
                            .name().equals(coverage)) {
                throw new IllegalArgumentException(
                        "Career Lao Wang support owner metadata is invalid");
            }
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException(
                    "Career Lao Wang support payload is malformed", failure);
        }
    }

    static CareerLaoWangSupportOwnerSnapshot roundTrip(
            CareerLaoWangSupportOwnerSnapshot snapshot) {
        byte[] encoded = encode(snapshot);
        CareerLaoWangSupportOwnerSnapshot decoded = decode(encoded);
        if (!Arrays.equals(encoded, encode(decoded))) {
            throw new IllegalArgumentException(
                    "Career Lao Wang support round-trip encoding differs");
        }
        return decoded;
    }

    private static void requireSupportedSnapshot(CareerLaoWangSupportOwnerSnapshot snapshot) {
        CareerLaoWangSupportOwnerSnapshot.CaptureIdentity identity =
                snapshot.captureIdentity();
        LaoWangRuntimeSupport.ContinuationState state = snapshot.continuationState();
        if (snapshot.ownerKind()
                        != CareerLaoWangSupportOwnerSnapshot.OwnerKind.CAREER_LAO_WANG_SUPPORT
                || !CareerLaoWangSupportOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.revision() != CareerLaoWangSupportOwnerSnapshot.REVISION
                || snapshot.capability()
                        != CareerLaoWangSupportOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerLaoWangSupportOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN
                || snapshot.stateCoverage()
                        != CareerLaoWangSupportOwnerSnapshot.StateCoverage.INCOMPLETE
                || identity.origin() != CareerLaoWangSupportOwnerSnapshot.Origin.TRUSTED_FACTORY
                || identity.phase() != CareerTradingPhase.AFTER_MARKET
                || identity.tradingTicksCompleted() != 1_200
                || state.version() != LaoWangRuntimeSupport.ContinuationState.CURRENT_VERSION
                || !hasCoherentState(state)
                || !CareerLaoWangSupportOwnerSnapshot.ACTOR_ID.equals(
                        state.snapshot().actorAgentId())) {
            throw new IllegalArgumentException(
                    "Career Lao Wang support snapshot scope is unsupported");
        }
    }

    private static boolean hasCoherentState(
            LaoWangRuntimeSupport.ContinuationState state) {
        LaoWangRuntimeSupport.Snapshot snapshot = state.snapshot();
        boolean hasCountedDecision = snapshot.holdDecisions() > 0
                || snapshot.waitDecisions() > 0
                || snapshot.allowedDecisions() > 0
                || snapshot.riskOverrideDecisions() > 0;
        return snapshot.rejectedExecutions() <= snapshot.executionAttempts()
                && snapshot.acceptedExecutions()
                        == snapshot.executionAttempts() - snapshot.rejectedExecutions()
                && ((snapshot.sourceEvaluations() == 0)
                        == (state.lastSourceEvaluationTick() == -1))
                && ((snapshot.executionAttempts() == 0)
                        == (snapshot.lastExecution() == null))
                && (!hasCountedDecision || snapshot.lastDecision() != null);
    }

    private static void writeContinuation(DataOutputStream output,
            LaoWangRuntimeSupport.ContinuationState state) throws IOException {
        output.writeInt(state.version());
        output.writeInt(state.lastSourceEvaluationTick());
        LaoWangRuntimeSupport.Snapshot snapshot = state.snapshot();
        writeText(output, snapshot.actorAgentId());
        output.writeBoolean(snapshot.aggressiveOpportunity());
        output.writeLong(snapshot.sourceEvaluations());
        output.writeLong(snapshot.gateBlocks());
        output.writeLong(snapshot.executionAttempts());
        output.writeLong(snapshot.acceptedExecutions());
        output.writeLong(snapshot.rejectedExecutions());
        output.writeLong(snapshot.holdDecisions());
        output.writeLong(snapshot.waitDecisions());
        output.writeLong(snapshot.allowedDecisions());
        output.writeLong(snapshot.riskOverrideDecisions());
        writeNullableDecision(output, snapshot.lastDecision());
        writeNullableExecution(output, snapshot.lastExecution());
        writeNullableAccountObservation(output, snapshot.lastAccountObservation());
        writeNullableOpenOrderObservation(output, snapshot.lastOpenOrderObservation());
        writeNullableProgress(output, snapshot.lastGoalProgress());
    }

    private static LaoWangRuntimeSupport.ContinuationState readContinuation(
            DataInputStream input, DecodeBudget budget) throws IOException {
        int version = input.readInt();
        int lastSourceEvaluationTick = input.readInt();
        String actorId = readText(input, budget);
        boolean aggressiveOpportunity = readBoolean(input);
        long sourceEvaluations = input.readLong();
        long gateBlocks = input.readLong();
        long executionAttempts = input.readLong();
        long acceptedExecutions = input.readLong();
        long rejectedExecutions = input.readLong();
        long holdDecisions = input.readLong();
        long waitDecisions = input.readLong();
        long allowedDecisions = input.readLong();
        long riskOverrideDecisions = input.readLong();
        LaoWangRuntimeSupport.DecisionTrace decision = readNullableDecision(input, budget);
        LaoWangRuntimeSupport.ExecutionTrace execution = readNullableExecution(input, budget);
        LaoWangRuntimeSupport.AccountObservation account =
                readNullableAccountObservation(input, budget);
        LaoWangRuntimeSupport.OpenOrderObservation openOrders =
                readNullableOpenOrderObservation(input);
        GoalProgress progress = readNullableProgress(input);
        return new LaoWangRuntimeSupport.ContinuationState(version,
                new LaoWangRuntimeSupport.Snapshot(actorId, aggressiveOpportunity,
                        sourceEvaluations, gateBlocks, executionAttempts, acceptedExecutions,
                        rejectedExecutions, holdDecisions, waitDecisions, allowedDecisions,
                        riskOverrideDecisions, decision, execution, account, openOrders, progress),
                lastSourceEvaluationTick);
    }

    private static void writeNullableDecision(DataOutputStream output,
            LaoWangRuntimeSupport.DecisionTrace value) throws IOException {
        output.writeBoolean(value != null);
        if (value == null) return;
        output.writeInt(value.tick());
        writeNullableGoal(output, value.goal());
        writeNullableTactical(output, value.tacticalAssessment());
        writeNullableRisk(output, value.riskAssessment());
        writeProposal(output, value.proposal());
        output.writeBoolean(value.sourceEvaluated());
        output.writeBoolean(value.goalAwarePath());
    }

    private static LaoWangRuntimeSupport.DecisionTrace readNullableDecision(
            DataInputStream input, DecodeBudget budget) throws IOException {
        if (!readBoolean(input)) return null;
        return new LaoWangRuntimeSupport.DecisionTrace(input.readInt(),
                readNullableGoal(input, budget), readNullableTactical(input, budget),
                readNullableRisk(input, budget), readProposal(input, budget),
                readBoolean(input), readBoolean(input));
    }

    private static void writeNullableExecution(DataOutputStream output,
            LaoWangRuntimeSupport.ExecutionTrace value) throws IOException {
        output.writeBoolean(value != null);
        if (value == null) return;
        output.writeInt(value.tick());
        writeIntent(output, value.intent());
        writeStrategyExecution(output, value.result());
        writeNullableGoal(output, value.goal());
    }

    private static LaoWangRuntimeSupport.ExecutionTrace readNullableExecution(
            DataInputStream input, DecodeBudget budget) throws IOException {
        if (!readBoolean(input)) return null;
        return new LaoWangRuntimeSupport.ExecutionTrace(input.readInt(),
                readIntent(input, budget), readStrategyExecution(input, budget),
                readNullableGoal(input, budget));
    }

    private static void writeNullableAccountObservation(DataOutputStream output,
            LaoWangRuntimeSupport.AccountObservation value) throws IOException {
        output.writeBoolean(value != null);
        if (value == null) return;
        output.writeInt(value.tick());
        writeDouble(output, value.price());
        AccountSnapshot account = value.account();
        output.writeLong(account.availableCashCents());
        output.writeLong(account.frozenCashCents());
        output.writeInt(account.availableStocks());
        output.writeInt(account.frozenStocks());
    }

    private static LaoWangRuntimeSupport.AccountObservation readNullableAccountObservation(
            DataInputStream input, DecodeBudget budget) throws IOException {
        if (!readBoolean(input)) return null;
        return new LaoWangRuntimeSupport.AccountObservation(input.readInt(), readDouble(input),
                new AccountSnapshot(input.readLong(), input.readLong(),
                        input.readInt(), input.readInt()));
    }

    private static void writeNullableOpenOrderObservation(DataOutputStream output,
            LaoWangRuntimeSupport.OpenOrderObservation value) throws IOException {
        output.writeBoolean(value != null);
        if (value != null) {
            output.writeInt(value.tick());
            output.writeInt(value.orderCount());
        }
    }

    private static LaoWangRuntimeSupport.OpenOrderObservation readNullableOpenOrderObservation(
            DataInputStream input) throws IOException {
        return readBoolean(input) ? new LaoWangRuntimeSupport.OpenOrderObservation(
                input.readInt(), input.readInt()) : null;
    }

    private static void writeNullableGoal(DataOutputStream output, AgentGoal goal)
            throws IOException {
        output.writeBoolean(goal != null);
        if (goal == null) return;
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

    private static AgentGoal readNullableGoal(DataInputStream input, DecodeBudget budget)
            throws IOException {
        if (!readBoolean(input)) return null;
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
        return readBoolean(input) ? new GoalProgress(input.readLong(), input.readLong(),
                input.readLong(), input.readLong(), readBoolean(input)) : null;
    }

    private static void writeNullableTactical(DataOutputStream output,
            TacticalAssessment value) throws IOException {
        output.writeBoolean(value != null);
        if (value == null) return;
        writeText(output, value.bias().name());
        output.writeBoolean(value.actionable());
        writeDouble(output, value.confidence());
        writeText(output, value.sourceAction().name());
        writeText(output, value.sourceReason());
        writeText(output, value.orderType().name());
        writeDouble(output, value.quantityRatio());
        output.writeInt(value.priceOffsetTicks());
        output.writeInt(value.observedTick());
    }

    private static TacticalAssessment readNullableTactical(
            DataInputStream input, DecodeBudget budget) throws IOException {
        if (!readBoolean(input)) return null;
        return new TacticalAssessment(readEnum(input, TacticalBias.class, budget),
                readBoolean(input), readDouble(input),
                readEnum(input, TacticalAction.class, budget), readText(input, budget),
                readEnum(input, OrderType.class, budget), readDouble(input),
                input.readInt(), input.readInt());
    }

    private static void writeNullableRisk(DataOutputStream output, RiskAssessment value)
            throws IOException {
        output.writeBoolean(value != null);
        if (value == null) return;
        writeText(output, value.state().name());
        writeText(output, value.cause().name());
        output.writeBoolean(value.riskActive());
        output.writeBoolean(value.defensiveRequired());
        output.writeBoolean(value.recoverySafe());
        output.writeBoolean(value.resolved());
        output.writeBoolean(value.fallbackActive());
        output.writeInt(value.stableTicks());
        output.writeInt(value.pauseAgeTicks());
        writeDouble(output, value.stopDistance());
        writeText(output, value.reasonCode());
        writeNullableTactical(output, value.defensiveAssessment());
    }

    private static RiskAssessment readNullableRisk(DataInputStream input, DecodeBudget budget)
            throws IOException {
        if (!readBoolean(input)) return null;
        return new RiskAssessment(readEnum(input, RiskAssessment.State.class, budget),
                readEnum(input, RiskAssessment.Cause.class, budget), readBoolean(input),
                readBoolean(input), readBoolean(input), readBoolean(input), readBoolean(input),
                input.readInt(), input.readInt(), readDouble(input), readText(input, budget),
                readNullableTactical(input, budget));
    }

    private static void writeProposal(DataOutputStream output, ExecutionProposal value)
            throws IOException {
        output.writeInt(value.intents().size());
        for (OrderIntent intent : value.intents()) writeIntent(output, intent);
        writeText(output, value.disposition().name());
        writeText(output, value.reason());
        writeText(output, value.sourceAction().name());
        writeText(output, value.urgency().name());
        writeText(output, value.style().name());
        writeText(output, value.reasonCode());
    }

    private static ExecutionProposal readProposal(DataInputStream input, DecodeBudget budget)
            throws IOException {
        int count = input.readInt();
        if (count < 0 || count > input.available() / 24) {
            throw new IllegalArgumentException(
                    "Career Lao Wang proposal intent count is invalid");
        }
        budget.consume(32L + 128L * count);
        List<OrderIntent> intents = new ArrayList<>(count);
        for (int index = 0; index < count; index++) intents.add(readIntent(input, budget));
        return new ExecutionProposal(intents,
                readEnum(input, ExecutionProposal.Disposition.class, budget),
                readText(input, budget), readEnum(input, TacticalAction.class, budget),
                readEnum(input, ExecutionUrgency.class, budget),
                readEnum(input, ExecutionStyle.class, budget), readText(input, budget));
    }

    private static void writeIntent(DataOutputStream output, OrderIntent value)
            throws IOException {
        writeText(output, value.side().name());
        writeText(output, value.type().name());
        output.writeInt(value.quantity());
        writeDouble(output, value.price());
        writeText(output, value.reason());
    }

    private static OrderIntent readIntent(DataInputStream input, DecodeBudget budget)
            throws IOException {
        return new OrderIntent(readEnum(input, OrderSide.class, budget),
                readEnum(input, OrderType.class, budget), input.readInt(),
                readDouble(input), readText(input, budget));
    }

    private static void writeStrategyExecution(DataOutputStream output,
            StrategyExecutionResult value) throws IOException {
        output.writeBoolean(value.accepted());
        output.writeBoolean(value.submission() != null);
        if (value.submission() != null) {
            writeNullableText(output, value.submission().orderId());
            output.writeBoolean(value.submission().accepted());
            writeNullableText(output, value.submission().failureReason());
        }
        output.writeBoolean(value.execution() != null);
        if (value.execution() != null) {
            ExecutionResult execution = value.execution();
            output.writeInt(execution.requestedVolume());
            output.writeInt(execution.filledVolume());
            writeDouble(output, execution.averagePrice());
            writeDouble(output, execution.totalValue());
            writeNullableText(output, execution.failureReason());
        }
        writeNullableText(output, value.failureReason());
    }

    private static StrategyExecutionResult readStrategyExecution(
            DataInputStream input, DecodeBudget budget) throws IOException {
        boolean accepted = readBoolean(input);
        OrderSubmissionResult submission = null;
        if (readBoolean(input)) {
            submission = new OrderSubmissionResult(readNullableText(input, budget),
                    readBoolean(input), readNullableText(input, budget));
        }
        ExecutionResult execution = null;
        if (readBoolean(input)) {
            execution = new ExecutionResult(input.readInt(), input.readInt(), readDouble(input),
                    readDouble(input), readNullableText(input, budget));
        }
        return new StrategyExecutionResult(accepted, submission, execution,
                readNullableText(input, budget));
    }

    private static void writeIdentity(DataOutputStream output,
            CareerLaoWangSupportOwnerSnapshot.CaptureIdentity identity) throws IOException {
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

    private static CareerLaoWangSupportOwnerSnapshot.CaptureIdentity readIdentity(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerLaoWangSupportOwnerSnapshot.CaptureIdentity(
                new CareerId(new UUID(input.readLong(), input.readLong())), input.readLong(),
                readEnum(input, CareerLaoWangSupportOwnerSnapshot.Origin.class, budget),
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
                    "Career Lao Wang support enum is unsupported", unknown);
        }
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        Objects.requireNonNull(value, "text");
        if (value.length() > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException(
                    "Career Lao Wang support text length is invalid");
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
                    "Career Lao Wang support text is malformed", malformed);
        }
        if (bytes.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException(
                    "Career Lao Wang support text length is invalid");
        }
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readText(DataInputStream input, DecodeBudget budget)
            throws IOException {
        int length = input.readInt();
        if (length < 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException(
                    "Career Lao Wang support text length is invalid");
        }
        budget.consume(64L + 2L * length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(input.readNBytes(length))).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException(
                    "Career Lao Wang support text is malformed", malformed);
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
                    "Career Lao Wang support boolean is malformed");
        }
        return value == 1;
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException(
                        "Career Lao Wang support decoded content exceeds limit");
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
                        "Career Lao Wang support payload exceeds limit");
            }
        }
    }
}
