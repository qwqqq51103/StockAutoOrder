package StockMainAction.model;

import StockMainAction.model.core.OrderType;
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

/** Explicit bounded binary schema for Black Shark and Yongsheng tactical caches. */
final class CareerNamedInstitutionalTacticalOwnerBinaryCodec {
    private static final int MAGIC = 0x434e5431; // CNT1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_ENCODED_BYTES = 64 * 1024;
    private static final long MAX_DECODED_BYTES = 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 512;

    private CareerNamedInstitutionalTacticalOwnerBinaryCodec() { }

    static byte[] encode(CareerNamedInstitutionalTacticalOwnerSnapshot snapshot) {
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
                writeIdentity(output, snapshot.captureIdentity());
                output.writeInt(snapshot.actorSlots().size());
                for (CareerNamedInstitutionalTacticalOwnerSnapshot.ActorSlot slot
                        : snapshot.actorSlots()) {
                    writeText(output, slot.actorId());
                    writeText(output, slot.participantInstanceId());
                    output.writeInt(slot.state().lastDecisionTick());
                    CareerNamedInstitutionalTacticalOwnerSnapshot.DecisionState decision =
                            slot.state().lastDecision();
                    output.writeBoolean(decision != null);
                    if (decision != null) writeDecision(output, decision);
                }
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException(
                    "in-memory Career named Institutional tactical encode failed", impossible);
        }
    }

    static CareerNamedInstitutionalTacticalOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException(
                    "Career named Institutional tactical payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException(
                        "Career named Institutional tactical schema is unsupported");
            }
            CareerNamedInstitutionalTacticalOwnerSnapshot.OwnerKind ownerKind = readEnum(input,
                    CareerNamedInstitutionalTacticalOwnerSnapshot.OwnerKind.class, budget);
            String instanceId = readText(input, budget);
            int revision = input.readInt();
            CareerNamedInstitutionalTacticalOwnerSnapshot.Capability capability = readEnum(input,
                    CareerNamedInstitutionalTacticalOwnerSnapshot.Capability.class, budget);
            CareerNamedInstitutionalTacticalOwnerSnapshot.ProductionContinuity continuity =
                    readEnum(input,
                            CareerNamedInstitutionalTacticalOwnerSnapshot.ProductionContinuity.class,
                            budget);
            CareerNamedInstitutionalTacticalOwnerSnapshot.StateCoverage coverage = readEnum(input,
                    CareerNamedInstitutionalTacticalOwnerSnapshot.StateCoverage.class, budget);
            CareerNamedInstitutionalTacticalOwnerSnapshot.CaptureIdentity identity =
                    readIdentity(input, budget);
            if (input.readInt() != 2) {
                throw new IllegalArgumentException(
                        "Career named Institutional tactical actor count is invalid");
            }
            budget.consume(256L);
            List<CareerNamedInstitutionalTacticalOwnerSnapshot.ActorSlot> slots =
                    new ArrayList<>(2);
            for (int index = 0; index < 2; index++) {
                String actorId = readText(input, budget);
                String participantId = readText(input, budget);
                int decisionTick = input.readInt();
                CareerNamedInstitutionalTacticalOwnerSnapshot.DecisionState decision =
                        readBoolean(input)
                                ? readDecision(input, budget) : null;
                slots.add(new CareerNamedInstitutionalTacticalOwnerSnapshot.ActorSlot(actorId,
                        participantId,
                        new CareerNamedInstitutionalTacticalOwnerSnapshot.TacticalCacheState(
                                decision, decisionTick)));
            }
            if (input.available() != 0) {
                throw new IllegalArgumentException(
                        "Career named Institutional tactical payload has trailing bytes");
            }
            if (ownerKind
                            != CareerNamedInstitutionalTacticalOwnerSnapshot.OwnerKind
                                    .CAREER_NAMED_INSTITUTIONAL_TACTICAL
                    || !CareerNamedInstitutionalTacticalOwnerSnapshot.STABLE_INSTANCE_ID
                            .equals(instanceId)
                    || revision != CareerNamedInstitutionalTacticalOwnerSnapshot.REVISION
                    || capability != CareerNamedInstitutionalTacticalOwnerSnapshot.Capability.PRESENT
                    || continuity
                            != CareerNamedInstitutionalTacticalOwnerSnapshot.ProductionContinuity
                                    .UNKNOWN_UNPROVEN
                    || coverage
                            != CareerNamedInstitutionalTacticalOwnerSnapshot.StateCoverage.INCOMPLETE) {
                throw new IllegalArgumentException(
                        "Career named Institutional tactical owner identity is unsupported");
            }
            CareerNamedInstitutionalTacticalOwnerSnapshot snapshot =
                    new CareerNamedInstitutionalTacticalOwnerSnapshot(identity, slots);
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException(
                    "Career named Institutional tactical payload is malformed", failure);
        }
    }

    static CareerNamedInstitutionalTacticalOwnerSnapshot roundTrip(
            CareerNamedInstitutionalTacticalOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerNamedInstitutionalTacticalOwnerSnapshot left,
            CareerNamedInstitutionalTacticalOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void requireSupportedSnapshot(
            CareerNamedInstitutionalTacticalOwnerSnapshot snapshot) {
        CareerNamedInstitutionalTacticalOwnerSnapshot.CaptureIdentity identity =
                snapshot.captureIdentity();
        if (snapshot.ownerKind()
                        != CareerNamedInstitutionalTacticalOwnerSnapshot.OwnerKind
                                .CAREER_NAMED_INSTITUTIONAL_TACTICAL
                || !CareerNamedInstitutionalTacticalOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.revision() != CareerNamedInstitutionalTacticalOwnerSnapshot.REVISION
                || snapshot.capability()
                        != CareerNamedInstitutionalTacticalOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerNamedInstitutionalTacticalOwnerSnapshot.ProductionContinuity
                                .UNKNOWN_UNPROVEN
                || snapshot.stateCoverage()
                        != CareerNamedInstitutionalTacticalOwnerSnapshot.StateCoverage.INCOMPLETE
                || identity.origin()
                        != CareerNamedInstitutionalTacticalOwnerSnapshot.Origin.TRUSTED_FACTORY
                || identity.phase() != CareerTradingPhase.AFTER_MARKET
                || identity.tradingTicksCompleted() != 1_200
                || snapshot.actorSlots().size() != 2) {
            throw new IllegalArgumentException(
                    "Career named Institutional tactical owner metadata is unsupported");
        }
        for (CareerNamedInstitutionalTacticalOwnerSnapshot.ActorSlot slot
                : snapshot.actorSlots()) {
            validateCache(slot.state(), identity.simulationTick());
        }
    }

    private static void validateCache(
            CareerNamedInstitutionalTacticalOwnerSnapshot.TacticalCacheState cache,
            int simulationTick) {
        if (simulationTick < 0 || cache.lastDecisionTick() < -1
                || cache.lastDecisionTick() > simulationTick
                || (cache.lastDecision() == null) != (cache.lastDecisionTick() == -1)) {
            throw new IllegalArgumentException(
                    "Career named Institutional tactical cache tick is invalid");
        }
        CareerNamedInstitutionalTacticalOwnerSnapshot.DecisionState state = cache.lastDecision();
        if (state == null) return;
        InstitutionalDecision canonical = new InstitutionalDecision(
                state.scoredDirection(), state.action(), state.actionable(), state.score(),
                state.actionChance(), state.confidence(), state.cashRatio(), state.eventActivity(),
                state.eventVolumeMultiplier(), state.eventAggression(), state.quantity(),
                state.quantityRatio(), state.orderType(), state.price(), state.priceOffsetTicks(),
                state.reason(), state.status(), state.cooldownTicks(), state.cooldownCommit(),
                state.eventSuppressed(), state.randomDrawCount());
        if (!CareerNamedInstitutionalTacticalOwnerSnapshot.DecisionState.copyOf(canonical)
                .equals(state)) {
            throw new IllegalArgumentException(
                    "Career named Institutional tactical decision is not canonical");
        }
    }

    private static void writeIdentity(DataOutputStream output,
            CareerNamedInstitutionalTacticalOwnerSnapshot.CaptureIdentity identity)
            throws IOException {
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

    private static CareerNamedInstitutionalTacticalOwnerSnapshot.CaptureIdentity readIdentity(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerNamedInstitutionalTacticalOwnerSnapshot.CaptureIdentity(
                new CareerId(new UUID(input.readLong(), input.readLong())), input.readLong(),
                readEnum(input, CareerNamedInstitutionalTacticalOwnerSnapshot.Origin.class, budget),
                input.readInt(), readEnum(input, CareerTradingPhase.class, budget),
                input.readInt(), input.readLong(), input.readInt(), readText(input, budget));
    }

    private static void writeDecision(DataOutputStream output,
            CareerNamedInstitutionalTacticalOwnerSnapshot.DecisionState value)
            throws IOException {
        writeEnum(output, value.scoredDirection());
        writeEnum(output, value.action());
        output.writeBoolean(value.actionable());
        writeDouble(output, value.score());
        writeDouble(output, value.actionChance());
        writeDouble(output, value.confidence());
        writeDouble(output, value.cashRatio());
        writeDouble(output, value.eventActivity());
        writeDouble(output, value.eventVolumeMultiplier());
        writeDouble(output, value.eventAggression());
        output.writeInt(value.quantity());
        writeDouble(output, value.quantityRatio());
        writeEnum(output, value.orderType());
        writeDouble(output, value.price());
        output.writeInt(value.priceOffsetTicks());
        writeText(output, value.reason());
        writeText(output, value.status());
        output.writeInt(value.cooldownTicks());
        output.writeBoolean(value.cooldownCommit());
        output.writeBoolean(value.eventSuppressed());
        output.writeInt(value.randomDrawCount());
    }

    private static CareerNamedInstitutionalTacticalOwnerSnapshot.DecisionState readDecision(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerNamedInstitutionalTacticalOwnerSnapshot.DecisionState(
                readEnum(input, InstitutionalDecision.Action.class, budget),
                readEnum(input, InstitutionalDecision.Action.class, budget), readBoolean(input),
                readDouble(input), readDouble(input), readDouble(input), readDouble(input),
                readDouble(input), readDouble(input), readDouble(input), input.readInt(),
                readDouble(input), readEnum(input, OrderType.class, budget), readDouble(input),
                input.readInt(), readText(input, budget), readText(input, budget),
                input.readInt(), readBoolean(input), readBoolean(input), input.readInt());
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
            throw new IllegalArgumentException(
                    "Career named Institutional tactical enum is unsupported", unknown);
        }
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        try {
            ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(java.nio.CharBuffer.wrap(Objects.requireNonNull(value, "text")));
            if (encoded.remaining() > MAX_TEXT_BYTES) {
                throw new IllegalArgumentException(
                        "Career named Institutional tactical text length is invalid");
            }
            byte[] bytes = new byte[encoded.remaining()];
            encoded.get(bytes);
            output.writeInt(bytes.length);
            output.write(bytes);
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException(
                    "Career named Institutional tactical text is malformed", malformed);
        }
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length < 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException(
                    "Career named Institutional tactical text length is invalid");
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
                    "Career named Institutional tactical text is malformed", malformed);
        }
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) {
            throw new IllegalArgumentException(
                    "Career named Institutional tactical boolean is malformed");
        }
        return value == 1;
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException(
                        "Career named Institutional tactical decoded content exceeds limit");
            }
            remaining -= bytes;
        }
    }

    private static final class BoundedByteArrayOutputStream extends ByteArrayOutputStream {
        private BoundedByteArrayOutputStream() { super(2_048); }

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
                        "Career named Institutional tactical payload exceeds limit");
            }
        }
    }
}
