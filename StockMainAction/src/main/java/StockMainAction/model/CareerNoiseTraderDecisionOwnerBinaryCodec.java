package StockMainAction.model;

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

/** Explicit bounded binary schema for the fixed eight-actor NoiseTrader decision owner. */
final class CareerNoiseTraderDecisionOwnerBinaryCodec {
    private static final int MAGIC = 0x434e4431; // CND1
    private static final int SCHEMA_REVISION = 1;
    private static final int ACTOR_COUNT = 8;
    private static final int MAX_ENCODED_BYTES = 64 * 1024;
    private static final long MAX_DECODED_BYTES = 1 * 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 512;

    private CareerNoiseTraderDecisionOwnerBinaryCodec() { }

    static byte[] encode(CareerNoiseTraderDecisionOwnerSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupportedSnapshot(snapshot);
        try {
            BoundedByteArrayOutputStream buffer = new BoundedByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                output.writeInt(MAGIC);
                output.writeInt(SCHEMA_REVISION);
                writeIdentity(output, snapshot.captureIdentity());
                writeSignalQuality(output, snapshot.modelState().noiseSignalQuality());
                writeAdaptiveConfig(output, snapshot.modelState().noiseAdaptiveConfig());
                writeTradingConfig(output, snapshot.modelState().noiseTradingConfig());
                output.writeInt(snapshot.actorSlots().size());
                for (CareerNoiseTraderDecisionOwnerSnapshot.ActorSlot slot
                        : snapshot.actorSlots()) {
                    writeText(output, slot.participantInstanceId());
                    writeEnum(output, slot.role());
                    output.writeInt(slot.ordinal());
                    writeText(output, slot.accountInstanceId());
                    writeDecisionState(output, slot.decisionState());
                }
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException(
                    "in-memory Career NoiseTrader encode failed", impossible);
        }
    }

    static CareerNoiseTraderDecisionOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career NoiseTrader payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career NoiseTrader schema is unsupported");
            }
            CareerNoiseTraderDecisionOwnerSnapshot.CaptureIdentity identity =
                    readIdentity(input, budget);
            CareerNoiseTraderDecisionOwnerSnapshot.ModelState modelState =
                    new CareerNoiseTraderDecisionOwnerSnapshot.ModelState(
                            readSignalQuality(input, budget),
                            readAdaptiveConfig(input), readTradingConfig(input));
            int actorCount = input.readInt();
            if (actorCount != ACTOR_COUNT) {
                throw new IllegalArgumentException("Career NoiseTrader actor count is invalid");
            }
            budget.consume(1_024L * actorCount);
            List<CareerNoiseTraderDecisionOwnerSnapshot.ActorSlot> actors =
                    new ArrayList<>(ACTOR_COUNT);
            for (int index = 0; index < ACTOR_COUNT; index++) {
                String participantId = readText(input, budget);
                CareerParticipantAccountOwnerSnapshot.ParticipantRole role = readEnum(input,
                        CareerParticipantAccountOwnerSnapshot.ParticipantRole.class, budget);
                int ordinal = input.readInt();
                String accountId = readText(input, budget);
                CareerNoiseTraderDecisionOwnerSnapshot.DecisionState state =
                        readDecisionState(input, budget);
                actors.add(new CareerNoiseTraderDecisionOwnerSnapshot.ActorSlot(
                        participantId, role, ordinal, accountId, state));
            }
            if (input.available() != 0) {
                throw new IllegalArgumentException("Career NoiseTrader payload has trailing bytes");
            }
            CareerNoiseTraderDecisionOwnerSnapshot snapshot =
                    new CareerNoiseTraderDecisionOwnerSnapshot(identity, modelState, actors);
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException(
                    "Career NoiseTrader payload is malformed", failure);
        }
    }

    static CareerNoiseTraderDecisionOwnerSnapshot roundTrip(
            CareerNoiseTraderDecisionOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerNoiseTraderDecisionOwnerSnapshot left,
            CareerNoiseTraderDecisionOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void requireSupportedSnapshot(
            CareerNoiseTraderDecisionOwnerSnapshot snapshot) {
        if (snapshot.ownerKind()
                        != CareerNoiseTraderDecisionOwnerSnapshot.OwnerKind
                                .CAREER_NOISE_TRADER_DECISION
                || !CareerNoiseTraderDecisionOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.revision() != CareerNoiseTraderDecisionOwnerSnapshot.REVISION
                || snapshot.capability()
                        != CareerNoiseTraderDecisionOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerNoiseTraderDecisionOwnerSnapshot.ProductionContinuity
                                .UNKNOWN_UNPROVEN
                || snapshot.stateCoverage()
                        != CareerNoiseTraderDecisionOwnerSnapshot.StateCoverage.INCOMPLETE
                || snapshot.actorSlots().size() != ACTOR_COUNT) {
            throw new IllegalArgumentException("Career NoiseTrader owner metadata is unsupported");
        }
    }

    private static void writeIdentity(DataOutputStream output,
            CareerNoiseTraderDecisionOwnerSnapshot.CaptureIdentity identity) throws IOException {
        CareerId careerId = Objects.requireNonNull(identity, "identity").careerId();
        UUID id = careerId.value();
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

    private static CareerNoiseTraderDecisionOwnerSnapshot.CaptureIdentity readIdentity(
            DataInputStream input, DecodeBudget budget) throws IOException {
        CareerId careerId = new CareerId(new UUID(input.readLong(), input.readLong()));
        long generation = input.readLong();
        CareerNoiseTraderDecisionOwnerSnapshot.Origin origin = readEnum(input,
                CareerNoiseTraderDecisionOwnerSnapshot.Origin.class, budget);
        int day = input.readInt();
        CareerTradingPhase phase = readEnum(input, CareerTradingPhase.class, budget);
        int ticks = input.readInt();
        long epoch = input.readLong();
        int simulationTick = input.readInt();
        String symbol = readText(input, budget);
        return new CareerNoiseTraderDecisionOwnerSnapshot.CaptureIdentity(careerId, generation,
                origin, day, phase, ticks, epoch, simulationTick, symbol);
    }

    private static void writeDecisionState(DataOutputStream output,
            CareerNoiseTraderDecisionOwnerSnapshot.DecisionState state) throws IOException {
        Objects.requireNonNull(state, "decisionState");
        writeText(output, state.traderId());
        output.writeInt(state.cooldownTicks());
        output.writeBoolean(state.adaptiveEnabled());
        writeSignalQuality(output, state.noiseQuality());
        writeAdaptiveConfig(output, state.adaptiveConfig());
        writeTradingConfig(output, state.tradingConfig());
    }

    private static CareerNoiseTraderDecisionOwnerSnapshot.DecisionState readDecisionState(
            DataInputStream input, DecodeBudget budget) throws IOException {
        String traderId = readText(input, budget);
        int cooldownTicks = input.readInt();
        boolean adaptiveEnabled = readBoolean(input);
        CareerNoiseTraderDecisionOwnerSnapshot.SignalQuality quality =
                readSignalQuality(input, budget);
        CareerNoiseTraderDecisionOwnerSnapshot.AdaptiveConfig adaptive =
                readAdaptiveConfig(input);
        CareerNoiseTraderDecisionOwnerSnapshot.TradingConfig trading =
                readTradingConfig(input);
        return new CareerNoiseTraderDecisionOwnerSnapshot.DecisionState(traderId,
                cooldownTicks, adaptiveEnabled, quality, adaptive, trading);
    }

    private static void writeSignalQuality(DataOutputStream output,
            CareerNoiseTraderDecisionOwnerSnapshot.SignalQuality value) throws IOException {
        output.writeBoolean(value != null);
        if (value == null) return;
        writeDouble(output, value.longHitRate01());
        writeDouble(output, value.shortHitRate01());
        output.writeInt(value.sampleN());
        output.writeLong(value.updatedAtMs());
        output.writeBoolean(value.enabled());
    }

    private static CareerNoiseTraderDecisionOwnerSnapshot.SignalQuality readSignalQuality(
            DataInputStream input, DecodeBudget budget) throws IOException {
        if (!readBoolean(input)) return null;
        budget.consume(64);
        return new CareerNoiseTraderDecisionOwnerSnapshot.SignalQuality(readDouble(input),
                readDouble(input), input.readInt(), input.readLong(), readBoolean(input));
    }

    private static void writeAdaptiveConfig(DataOutputStream output,
            CareerNoiseTraderDecisionOwnerSnapshot.AdaptiveConfig value) throws IOException {
        output.writeBoolean(value != null);
        if (value == null) return;
        output.writeBoolean(value.enabled());
        output.writeInt(value.sampleMin());
        writeDouble(output, value.followHi());
        writeDouble(output, value.followLo());
        writeDouble(output, value.biasWeight());
        output.writeInt(value.maxChaseTicks());
        writeDouble(output, value.marketProbMin());
        writeDouble(output, value.marketProbMax());
        writeDouble(output, value.cancelProbBase());
        writeDouble(output, value.cancelProbSlope());
        writeDouble(output, value.replaceThBase());
        writeDouble(output, value.replaceThSlope());
    }

    private static CareerNoiseTraderDecisionOwnerSnapshot.AdaptiveConfig readAdaptiveConfig(
            DataInputStream input) throws IOException {
        if (!readBoolean(input)) return null;
        return new CareerNoiseTraderDecisionOwnerSnapshot.AdaptiveConfig(readBoolean(input),
                input.readInt(), readDouble(input), readDouble(input), readDouble(input),
                input.readInt(), readDouble(input), readDouble(input), readDouble(input),
                readDouble(input), readDouble(input), readDouble(input));
    }

    private static void writeTradingConfig(DataOutputStream output,
            CareerNoiseTraderDecisionOwnerSnapshot.TradingConfig value) throws IOException {
        output.writeBoolean(value != null);
        if (value == null) return;
        output.writeBoolean(value.enabled());
        output.writeInt(value.cooldownMin());
        output.writeInt(value.cooldownMax());
        output.writeInt(value.volumeMin());
        output.writeInt(value.volumeMax());
        writeDouble(output, value.buyProbability());
        writeDouble(output, value.marketProbability());
        writeDouble(output, value.cancelProbability());
        writeDouble(output, value.cancelDeviation());
    }

    private static CareerNoiseTraderDecisionOwnerSnapshot.TradingConfig readTradingConfig(
            DataInputStream input) throws IOException {
        if (!readBoolean(input)) return null;
        return new CareerNoiseTraderDecisionOwnerSnapshot.TradingConfig(readBoolean(input),
                input.readInt(), input.readInt(), input.readInt(), input.readInt(),
                readDouble(input), readDouble(input), readDouble(input), readDouble(input));
    }

    private static void writeCareerId(DataOutputStream output, CareerId careerId)
            throws IOException {
        UUID id = Objects.requireNonNull(careerId, "careerId").value();
        output.writeLong(id.getMostSignificantBits());
        output.writeLong(id.getLeastSignificantBits());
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
            throw new IllegalArgumentException("Career NoiseTrader enum is unsupported", unknown);
        }
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        try {
            ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(java.nio.CharBuffer.wrap(Objects.requireNonNull(value, "text")));
            if (encoded.remaining() == 0 || encoded.remaining() > MAX_TEXT_BYTES) {
                throw new IllegalArgumentException("Career NoiseTrader text length is invalid");
            }
            byte[] bytes = new byte[encoded.remaining()];
            encoded.get(bytes);
            output.writeInt(bytes.length);
            output.write(bytes);
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career NoiseTrader text is malformed", malformed);
        }
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length <= 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career NoiseTrader text length is invalid");
        }
        budget.consume(64L + 2L * length);
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career NoiseTrader text is malformed", malformed);
        }
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) {
            throw new IllegalArgumentException("Career NoiseTrader boolean is malformed");
        }
        return value == 1;
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException(
                        "Career NoiseTrader decoded content exceeds limit");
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
                throw new IllegalArgumentException("Career NoiseTrader payload exceeds limit");
            }
        }
    }
}
