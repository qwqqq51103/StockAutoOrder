package StockMainAction.model;

import StockMainAction.model.agent.KevinCadencePolicy;
import StockMainAction.model.agent.KevinCadenceProfile;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.ExecutionStyle;
import StockMainAction.model.strategy.ExecutionUrgency;
import StockMainAction.model.strategy.TacticalAction;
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

/** Explicit bounded binary schema for Kevin's Career cadence/support owner. */
final class CareerKevinCadenceSupportOwnerBinaryCodec {
    private static final int MAGIC = 0x434b4331; // CKC1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_ENCODED_BYTES = 64 * 1024;
    private static final long MAX_DECODED_BYTES = 1 * 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 512;
    private static final int MAX_INTENTS = 256;
    // Retail cooldowns cap at 1,000 ticks and event activity is rounded to
    // four decimals, so the smallest positive multiplier can extend it to
    // 10,000,000 ticks. This keeps corrupt far-future deadlines from locking
    // Kevin out while preserving every runtime-representable deadline.
    private static final int MAX_COOLDOWN_DELTA_TICKS = 10_000_000;

    private CareerKevinCadenceSupportOwnerBinaryCodec() { }

    static byte[] encode(CareerKevinCadenceSupportOwnerSnapshot snapshot) {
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
                writeProfile(output, snapshot.modelCadenceProfile());
                writeCadencePolicy(output, snapshot.cadencePolicyState());
                writeSupport(output, snapshot.supportState());
                writeTactical(output, snapshot.tacticalState());
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException(
                    "in-memory Career Kevin cadence/support encode failed", impossible);
        }
    }

    static CareerKevinCadenceSupportOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career Kevin cadence payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career Kevin cadence schema is unsupported");
            }
            CareerKevinCadenceSupportOwnerSnapshot.OwnerKind ownerKind = readEnum(input,
                    CareerKevinCadenceSupportOwnerSnapshot.OwnerKind.class, budget);
            String instanceId = readText(input, budget);
            int revision = input.readInt();
            CareerKevinCadenceSupportOwnerSnapshot.Capability capability = readEnum(input,
                    CareerKevinCadenceSupportOwnerSnapshot.Capability.class, budget);
            CareerKevinCadenceSupportOwnerSnapshot.ProductionContinuity continuity = readEnum(
                    input, CareerKevinCadenceSupportOwnerSnapshot.ProductionContinuity.class,
                    budget);
            CareerKevinCadenceSupportOwnerSnapshot.StateCoverage coverage = readEnum(input,
                    CareerKevinCadenceSupportOwnerSnapshot.StateCoverage.class, budget);
            String actorId = readText(input, budget);
            String participantId = readText(input, budget);
            CareerKevinCadenceSupportOwnerSnapshot.CaptureIdentity identity =
                    readIdentity(input, budget);
            CareerKevinCadenceSupportOwnerSnapshot.ProfileState modelProfile =
                    readProfile(input);
            CareerKevinCadenceSupportOwnerSnapshot.CadencePolicyState cadence =
                    readCadencePolicy(input, budget);
            CareerKevinCadenceSupportOwnerSnapshot.SupportState support =
                    readSupport(input, budget);
            CareerKevinCadenceSupportOwnerSnapshot.TacticalState tactical =
                    readTactical(input, budget);
            if (input.available() != 0) {
                throw new IllegalArgumentException("Career Kevin cadence payload has trailing bytes");
            }
            if (ownerKind != CareerKevinCadenceSupportOwnerSnapshot.OwnerKind
                            .CAREER_KEVIN_CADENCE_SUPPORT
                    || !CareerKevinCadenceSupportOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                            instanceId)
                    || revision != CareerKevinCadenceSupportOwnerSnapshot.REVISION
                    || capability != CareerKevinCadenceSupportOwnerSnapshot.Capability.PRESENT
                    || continuity != CareerKevinCadenceSupportOwnerSnapshot.ProductionContinuity
                            .UNKNOWN_UNPROVEN
                    || coverage != CareerKevinCadenceSupportOwnerSnapshot.StateCoverage.INCOMPLETE
                    || !CareerKevinCadenceSupportOwnerSnapshot.ACTOR_ID.equals(actorId)
                    || !CareerKevinCadenceSupportOwnerSnapshot.PARTICIPANT_INSTANCE_ID
                            .equals(participantId)) {
                throw new IllegalArgumentException("Career Kevin cadence owner identity is unsupported");
            }
            CareerKevinCadenceSupportOwnerSnapshot snapshot =
                    new CareerKevinCadenceSupportOwnerSnapshot(identity, toProfile(modelProfile),
                            cadence, support, tactical);
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career Kevin cadence payload is malformed", failure);
        }
    }

    static CareerKevinCadenceSupportOwnerSnapshot roundTrip(
            CareerKevinCadenceSupportOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerKevinCadenceSupportOwnerSnapshot left,
            CareerKevinCadenceSupportOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void requireSupportedSnapshot(CareerKevinCadenceSupportOwnerSnapshot snapshot) {
        if (snapshot.ownerKind()
                        != CareerKevinCadenceSupportOwnerSnapshot.OwnerKind
                                .CAREER_KEVIN_CADENCE_SUPPORT
                || !CareerKevinCadenceSupportOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.revision() != CareerKevinCadenceSupportOwnerSnapshot.REVISION
                || snapshot.capability() != CareerKevinCadenceSupportOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerKevinCadenceSupportOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN
                || snapshot.stateCoverage()
                        != CareerKevinCadenceSupportOwnerSnapshot.StateCoverage.INCOMPLETE
                || !CareerKevinCadenceSupportOwnerSnapshot.ACTOR_ID.equals(snapshot.actorId())
                || !CareerKevinCadenceSupportOwnerSnapshot.PARTICIPANT_INSTANCE_ID.equals(
                        snapshot.participantInstanceId())) {
            throw new IllegalArgumentException("Career Kevin cadence owner metadata is unsupported");
        }
        CareerKevinCadenceSupportOwnerSnapshot.CaptureIdentity identity =
                snapshot.captureIdentity();
        if (identity.phase() != CareerTradingPhase.AFTER_MARKET
                || identity.tradingTicksCompleted() != 1_200) {
            throw new IllegalArgumentException("Career Kevin cadence capture phase is unsupported");
        }
        int latestDeadline = latestSupportedDeadline(identity.simulationTick());
        CareerKevinCadenceSupportOwnerSnapshot.ProfileState modelProfile =
                snapshot.modelCadenceProfile();
        CareerKevinCadenceSupportOwnerSnapshot.CadencePolicyState cadence =
                snapshot.cadencePolicyState();
        KevinCadenceProfile canonicalModel = toProfile(modelProfile);
        KevinCadenceProfile canonicalPolicy = toProfile(cadence.profile());
        if (!modelProfile.equals(CareerKevinCadenceSupportOwnerSnapshot.ProfileState
                        .copyOf(canonicalModel))
                || !cadence.profile().equals(CareerKevinCadenceSupportOwnerSnapshot.ProfileState
                        .copyOf(canonicalPolicy))
                || !canonicalModel.equals(canonicalPolicy)) {
            throw new IllegalArgumentException("Career Kevin cadence profiles are inconsistent");
        }
        if (cadence.recheckNotBeforeTick() < 0
                || cadence.recheckNotBeforeTick() > latestDeadline
                || cadence.tradeCooldownUntilTick() < 0
                || cadence.tradeCooldownUntilTick() > latestDeadline
                || cadence.rejectionBackoffUntilTick() < 0
                || cadence.rejectionBackoffUntilTick() > latestDeadline
                || (cadence.lastSourceEvaluationTick() != Integer.MIN_VALUE
                        && (cadence.lastSourceEvaluationTick() < 0
                                || cadence.lastSourceEvaluationTick() > identity.simulationTick()))
                || cadence.sourceEvaluations() < 0
                || cadence.sourceSkippedByCadence() < 0
                || cadence.sourceSkippedByTradeCooldown() < 0) {
            throw new IllegalArgumentException("Career Kevin cadence counters or deadlines are invalid");
        }
        validateEvaluation(cadence.lastEvaluation(), identity.simulationTick(), latestDeadline);

        CareerKevinCadenceSupportOwnerSnapshot.SupportState support = snapshot.supportState();
        if (support.lastCadenceProposalTick() < -1
                || support.lastCadenceProposalTick() > identity.simulationTick()
                || (support.lastCadenceProposal() == null
                        && support.lastCadenceGate() == null
                        && support.lastCadenceProposalTick() != -1)
                || (support.lastCadenceProposal() != null
                        && support.lastCadenceProposalTick() < 0)) {
            throw new IllegalArgumentException("Career Kevin support timestamp is invalid");
        }
        validateEvaluation(support.lastCadenceGate(), identity.simulationTick(), latestDeadline);
        validateProposal(support.lastCadenceProposal());

        CareerKevinCadenceSupportOwnerSnapshot.TacticalState tactical = snapshot.tacticalState();
        if (tactical.lastDecisionTick() < -1
                || tactical.lastDecisionTick() > identity.simulationTick()
                || (tactical.lastDecision() == null) != (tactical.lastDecisionTick() == -1)) {
            throw new IllegalArgumentException("Career Kevin tactical timestamp is invalid");
        }
        validateTacticalDecision(tactical.lastDecision());
    }

    private static int latestSupportedDeadline(int tick) {
        return (int) Math.min(Integer.MAX_VALUE, (long) tick + MAX_COOLDOWN_DELTA_TICKS);
    }

    private static void validateEvaluation(
            CareerKevinCadenceSupportOwnerSnapshot.EvaluationState value,
            int captureTick, int latestDeadline) {
        if (value == null) return;
        if (value.tick() < 0 || value.tick() > captureTick
                || value.recheckNotBeforeTick() < 0
                || value.recheckNotBeforeTick() > latestDeadline
                || value.tradeCooldownUntilTick() < 0
                || value.tradeCooldownUntilTick() > latestDeadline
                || value.rejectionBackoffUntilTick() < 0
                || value.rejectionBackoffUntilTick() > latestDeadline
                || value.goalId().isBlank()) {
            throw new IllegalArgumentException("Career Kevin cadence evaluation is invalid");
        }
        KevinCadencePolicy.Evaluation canonical = new KevinCadencePolicy.Evaluation(
                value.gate(), value.sourceAllowed(), value.riskOwned(), value.tick(),
                value.goalId(), value.recheckNotBeforeTick(), value.tradeCooldownUntilTick(),
                value.rejectionBackoffUntilTick(), value.fingerprintClass(),
                value.fingerprintHash(), value.reasonCode());
        CareerKevinCadenceSupportOwnerSnapshot.EvaluationState normalized =
                new CareerKevinCadenceSupportOwnerSnapshot.EvaluationState(canonical.gate(),
                        canonical.sourceAllowed(), canonical.riskOwned(), canonical.tick(),
                        canonical.goalId(), canonical.recheckNotBeforeTick(),
                        canonical.tradeCooldownUntilTick(), canonical.rejectionBackoffUntilTick(),
                        canonical.fingerprintClass(), canonical.fingerprintHash(),
                        canonical.reasonCode());
        if (!normalized.equals(value)) {
            throw new IllegalArgumentException("Career Kevin cadence evaluation is not canonical");
        }
    }

    private static void validateProposal(
            CareerKevinCadenceSupportOwnerSnapshot.ProposalState value) {
        if (value == null) return;
        List<StockMainAction.model.strategy.OrderIntent> intents = new ArrayList<>(value.intents().size());
        for (CareerKevinCadenceSupportOwnerSnapshot.OrderIntentState intent : value.intents()) {
            intents.add(new StockMainAction.model.strategy.OrderIntent(intent.side(), intent.type(),
                    intent.quantity(), intent.price(), intent.reason()));
        }
        ExecutionProposal canonical = new ExecutionProposal(intents, value.disposition(),
                value.reason(), value.sourceAction(), value.urgency(), value.style(), value.reasonCode());
        if (!canonical.intents().stream().map(intent ->
                        new CareerKevinCadenceSupportOwnerSnapshot.OrderIntentState(intent.side(),
                                intent.type(), intent.quantity(), intent.price(), intent.reason()))
                        .toList().equals(value.intents())
                || canonical.disposition() != value.disposition()
                || !canonical.reason().equals(value.reason())
                || canonical.sourceAction() != value.sourceAction()
                || canonical.urgency() != value.urgency()
                || canonical.style() != value.style()
                || !canonical.reasonCode().equals(value.reasonCode())) {
            throw new IllegalArgumentException("Career Kevin execution proposal is not canonical");
        }
    }

    private static void validateTacticalDecision(
            CareerKevinCadenceSupportOwnerSnapshot.TacticalDecisionState value) {
        if (value == null) return;
        BotDecision canonical = new BotDecision(value.action(), value.orderType(),
                value.quantityRatio(), value.priceOffsetTicks(), value.confidence(), value.reason(),
                value.riskDisposition());
        if (canonical.action() != value.action() || canonical.orderType() != value.orderType()
                || Double.compare(canonical.quantityRatio(), value.quantityRatio()) != 0
                || canonical.priceOffsetTicks() != value.priceOffsetTicks()
                || Double.compare(canonical.confidence(), value.confidence()) != 0
                || !canonical.reason().equals(value.reason())
                || canonical.riskDisposition() != value.riskDisposition()) {
            throw new IllegalArgumentException("Career Kevin tactical decision is not canonical");
        }
    }

    private static KevinCadenceProfile toProfile(
            CareerKevinCadenceSupportOwnerSnapshot.ProfileState profile) {
        return new KevinCadenceProfile(profile.enabled(),
                profile.tacticalRecheckIntervalTicks(), profile.tradeCooldownTicks(),
                profile.rejectionBackoffTicks());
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

    private static void writeProfile(DataOutputStream output,
            CareerKevinCadenceSupportOwnerSnapshot.ProfileState profile) throws IOException {
        output.writeBoolean(profile.enabled());
        output.writeInt(profile.tacticalRecheckIntervalTicks());
        output.writeInt(profile.tradeCooldownTicks());
        output.writeInt(profile.rejectionBackoffTicks());
    }

    private static CareerKevinCadenceSupportOwnerSnapshot.ProfileState readProfile(
            DataInputStream input) throws IOException {
        return new CareerKevinCadenceSupportOwnerSnapshot.ProfileState(readBoolean(input),
                input.readInt(), input.readInt(), input.readInt());
    }

    private static void writeCadencePolicy(DataOutputStream output,
            CareerKevinCadenceSupportOwnerSnapshot.CadencePolicyState state) throws IOException {
        writeProfile(output, state.profile());
        writeText(output, state.currentGoalId());
        output.writeInt(state.recheckNotBeforeTick());
        output.writeInt(state.tradeCooldownUntilTick());
        output.writeInt(state.rejectionBackoffUntilTick());
        writeText(output, state.lastFingerprintClass());
        writeText(output, state.lastFingerprintHash());
        writeText(output, state.lastCadenceReason());
        output.writeInt(state.lastSourceEvaluationTick());
        output.writeLong(state.sourceEvaluations());
        output.writeLong(state.sourceSkippedByCadence());
        output.writeLong(state.sourceSkippedByTradeCooldown());
        output.writeBoolean(state.lastEvaluation() != null);
        if (state.lastEvaluation() != null) writeEvaluation(output, state.lastEvaluation());
    }

    private static CareerKevinCadenceSupportOwnerSnapshot.CadencePolicyState readCadencePolicy(
            DataInputStream input, DecodeBudget budget) throws IOException {
        CareerKevinCadenceSupportOwnerSnapshot.ProfileState profile = readProfile(input);
        String goalId = readText(input, budget);
        int recheck = input.readInt();
        int cooldown = input.readInt();
        int rejection = input.readInt();
        String fingerprintClass = readText(input, budget);
        String fingerprintHash = readText(input, budget);
        String reason = readText(input, budget);
        int lastTick = input.readInt();
        long evaluations = input.readLong();
        long skippedCadence = input.readLong();
        long skippedCooldown = input.readLong();
        CareerKevinCadenceSupportOwnerSnapshot.EvaluationState evaluation =
                readBoolean(input) ? readEvaluation(input, budget) : null;
        return new CareerKevinCadenceSupportOwnerSnapshot.CadencePolicyState(profile, goalId,
                recheck, cooldown, rejection, fingerprintClass, fingerprintHash, reason,
                lastTick, evaluations, skippedCadence, skippedCooldown, evaluation);
    }

    private static void writeEvaluation(DataOutputStream output,
            CareerKevinCadenceSupportOwnerSnapshot.EvaluationState state) throws IOException {
        writeEnum(output, state.gate());
        output.writeBoolean(state.sourceAllowed());
        output.writeBoolean(state.riskOwned());
        output.writeInt(state.tick());
        writeText(output, state.goalId());
        output.writeInt(state.recheckNotBeforeTick());
        output.writeInt(state.tradeCooldownUntilTick());
        output.writeInt(state.rejectionBackoffUntilTick());
        writeText(output, state.fingerprintClass());
        writeText(output, state.fingerprintHash());
        writeText(output, state.reasonCode());
    }

    private static CareerKevinCadenceSupportOwnerSnapshot.EvaluationState readEvaluation(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerKevinCadenceSupportOwnerSnapshot.EvaluationState(
                readEnum(input, KevinCadencePolicy.Gate.class, budget), readBoolean(input),
                readBoolean(input), input.readInt(), readText(input, budget), input.readInt(),
                input.readInt(), input.readInt(), readText(input, budget),
                readText(input, budget), readText(input, budget));
    }

    private static void writeSupport(DataOutputStream output,
            CareerKevinCadenceSupportOwnerSnapshot.SupportState state) throws IOException {
        output.writeBoolean(state.aggressiveOpportunity());
        output.writeBoolean(state.lastCadenceProposal() != null);
        if (state.lastCadenceProposal() != null) writeProposal(output, state.lastCadenceProposal());
        output.writeBoolean(state.lastCadenceGate() != null);
        if (state.lastCadenceGate() != null) writeEvaluation(output, state.lastCadenceGate());
        output.writeInt(state.lastCadenceProposalTick());
    }

    private static CareerKevinCadenceSupportOwnerSnapshot.SupportState readSupport(
            DataInputStream input, DecodeBudget budget) throws IOException {
        boolean aggressive = readBoolean(input);
        CareerKevinCadenceSupportOwnerSnapshot.ProposalState proposal = readBoolean(input)
                ? readProposal(input, budget) : null;
        CareerKevinCadenceSupportOwnerSnapshot.EvaluationState evaluation = readBoolean(input)
                ? readEvaluation(input, budget) : null;
        return new CareerKevinCadenceSupportOwnerSnapshot.SupportState(aggressive, proposal,
                evaluation, input.readInt());
    }

    private static void writeProposal(DataOutputStream output,
            CareerKevinCadenceSupportOwnerSnapshot.ProposalState state) throws IOException {
        List<CareerKevinCadenceSupportOwnerSnapshot.OrderIntentState> intents = state.intents();
        if (intents.size() > MAX_INTENTS) {
            throw new IllegalArgumentException("Career Kevin intent count exceeds limit");
        }
        output.writeInt(intents.size());
        for (CareerKevinCadenceSupportOwnerSnapshot.OrderIntentState intent : intents) {
            writeEnum(output, intent.side());
            writeEnum(output, intent.type());
            output.writeInt(intent.quantity());
            writeDouble(output, intent.price());
            writeText(output, intent.reason());
        }
        writeEnum(output, state.disposition());
        writeText(output, state.reason());
        writeEnum(output, state.sourceAction());
        writeEnum(output, state.urgency());
        writeEnum(output, state.style());
        writeText(output, state.reasonCode());
    }

    private static CareerKevinCadenceSupportOwnerSnapshot.ProposalState readProposal(
            DataInputStream input, DecodeBudget budget) throws IOException {
        int count = input.readInt();
        if (count < 0 || count > MAX_INTENTS || count > input.available() / 20) {
            throw new IllegalArgumentException("Career Kevin intent count is invalid");
        }
        budget.consume(256L * count);
        List<CareerKevinCadenceSupportOwnerSnapshot.OrderIntentState> intents =
                new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            intents.add(new CareerKevinCadenceSupportOwnerSnapshot.OrderIntentState(
                    readEnum(input, OrderSide.class, budget), readEnum(input, OrderType.class,
                            budget), input.readInt(), readDouble(input), readText(input, budget)));
        }
        return new CareerKevinCadenceSupportOwnerSnapshot.ProposalState(intents,
                readEnum(input, ExecutionProposal.Disposition.class, budget),
                readText(input, budget), readEnum(input, TacticalAction.class, budget),
                readEnum(input, ExecutionUrgency.class, budget),
                readEnum(input, ExecutionStyle.class, budget), readText(input, budget));
    }

    private static void writeTactical(DataOutputStream output,
            CareerKevinCadenceSupportOwnerSnapshot.TacticalState state) throws IOException {
        output.writeBoolean(state.lastDecision() != null);
        if (state.lastDecision() != null) {
            CareerKevinCadenceSupportOwnerSnapshot.TacticalDecisionState decision =
                    state.lastDecision();
            writeEnum(output, decision.action());
            writeEnum(output, decision.orderType());
            writeDouble(output, decision.quantityRatio());
            output.writeInt(decision.priceOffsetTicks());
            writeDouble(output, decision.confidence());
            writeText(output, decision.reason());
            writeEnum(output, decision.riskDisposition());
        }
        output.writeInt(state.lastDecisionTick());
    }

    private static CareerKevinCadenceSupportOwnerSnapshot.TacticalState readTactical(
            DataInputStream input, DecodeBudget budget) throws IOException {
        CareerKevinCadenceSupportOwnerSnapshot.TacticalDecisionState decision = null;
        if (readBoolean(input)) {
            decision = new CareerKevinCadenceSupportOwnerSnapshot.TacticalDecisionState(
                    readEnum(input, BotDecision.Action.class, budget),
                    readEnum(input, OrderType.class, budget), readDouble(input), input.readInt(),
                    readDouble(input), readText(input, budget),
                    readEnum(input, BotDecision.RiskDisposition.class, budget));
        }
        return new CareerKevinCadenceSupportOwnerSnapshot.TacticalState(decision,
                input.readInt());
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
            throw new IllegalArgumentException("Career Kevin cadence enum is unsupported", unknown);
        }
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        try {
            ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(java.nio.CharBuffer.wrap(Objects.requireNonNull(value, "text")));
            if (encoded.remaining() > MAX_TEXT_BYTES) {
                throw new IllegalArgumentException("Career Kevin cadence text length is invalid");
            }
            byte[] bytes = new byte[encoded.remaining()];
            encoded.get(bytes);
            output.writeInt(bytes.length);
            output.write(bytes);
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career Kevin cadence text is malformed", malformed);
        }
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length < 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career Kevin cadence text length is invalid");
        }
        budget.consume(64L + 2L * length);
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career Kevin cadence text is malformed", malformed);
        }
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) {
            throw new IllegalArgumentException("Career Kevin cadence boolean is malformed");
        }
        return value == 1;
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException("Career Kevin cadence decoded content exceeds limit");
            }
            remaining -= bytes;
        }
    }

    private static final class BoundedByteArrayOutputStream extends ByteArrayOutputStream {
        private BoundedByteArrayOutputStream() { super(2 * 1024); }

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
                throw new IllegalArgumentException("Career Kevin cadence payload exceeds limit");
            }
        }
    }
}
