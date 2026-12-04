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

/** Explicit bounded binary schema for the fixed five-actor Market Maker owner. */
final class CareerMarketMakerDecisionOwnerBinaryCodec {
    private static final int MAGIC = 0x434d4d31; // CMM1
    private static final int SCHEMA_REVISION = 1;
    private static final int ACTOR_COUNT = 5;
    private static final int MAX_ENCODED_BYTES = 1 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 256L * 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 512;

    private CareerMarketMakerDecisionOwnerBinaryCodec() { }

    static byte[] encode(CareerMarketMakerDecisionOwnerSnapshot snapshot) {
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
                for (CareerMarketMakerDecisionOwnerSnapshot.ActorSlot slot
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
                    "in-memory Career Market Maker encode failed", impossible);
        }
    }

    static CareerMarketMakerDecisionOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career Market Maker payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career Market Maker schema is unsupported");
            }
            CareerMarketMakerDecisionOwnerSnapshot.OwnerKind ownerKind = readEnum(input,
                    CareerMarketMakerDecisionOwnerSnapshot.OwnerKind.class, budget);
            String instanceId = readText(input, budget);
            int revision = input.readInt();
            CareerMarketMakerDecisionOwnerSnapshot.Capability capability = readEnum(input,
                    CareerMarketMakerDecisionOwnerSnapshot.Capability.class, budget);
            CareerMarketMakerDecisionOwnerSnapshot.ProductionContinuity continuity = readEnum(
                    input, CareerMarketMakerDecisionOwnerSnapshot.ProductionContinuity.class,
                    budget);
            CareerMarketMakerDecisionOwnerSnapshot.StateCoverage coverage = readEnum(input,
                    CareerMarketMakerDecisionOwnerSnapshot.StateCoverage.class, budget);
            CareerMarketMakerDecisionOwnerSnapshot.CaptureIdentity identity =
                    readIdentity(input, budget);
            int actorCount = input.readInt();
            if (actorCount != ACTOR_COUNT) {
                throw new IllegalArgumentException("Career Market Maker actor count is invalid");
            }
            budget.consume(1_024L * actorCount);
            List<CareerMarketMakerDecisionOwnerSnapshot.ActorSlot> actors =
                    new ArrayList<>(ACTOR_COUNT);
            for (int index = 0; index < ACTOR_COUNT; index++) {
                String participantId = readText(input, budget);
                CareerParticipantAccountOwnerSnapshot.ParticipantRole role = readEnum(input,
                        CareerParticipantAccountOwnerSnapshot.ParticipantRole.class, budget);
                int ordinal = input.readInt();
                String accountId = readText(input, budget);
                CareerMarketMakerDecisionOwnerSnapshot.DecisionState state =
                        readDecisionState(input);
                actors.add(new CareerMarketMakerDecisionOwnerSnapshot.ActorSlot(
                        participantId, role, ordinal, accountId, state));
            }
            if (input.available() != 0) {
                throw new IllegalArgumentException("Career Market Maker payload has trailing bytes");
            }
            if (ownerKind != CareerMarketMakerDecisionOwnerSnapshot.OwnerKind
                            .CAREER_MARKET_MAKER_DECISION
                    || !CareerMarketMakerDecisionOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                            instanceId)
                    || revision != CareerMarketMakerDecisionOwnerSnapshot.REVISION
                    || capability != CareerMarketMakerDecisionOwnerSnapshot.Capability.PRESENT
                    || continuity != CareerMarketMakerDecisionOwnerSnapshot.ProductionContinuity
                            .UNKNOWN_UNPROVEN
                    || coverage != CareerMarketMakerDecisionOwnerSnapshot.StateCoverage.INCOMPLETE) {
                throw new IllegalArgumentException(
                        "Career Market Maker owner identity is unsupported");
            }
            CareerMarketMakerDecisionOwnerSnapshot snapshot =
                    new CareerMarketMakerDecisionOwnerSnapshot(identity, actors);
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career Market Maker payload is malformed", failure);
        }
    }

    static CareerMarketMakerDecisionOwnerSnapshot roundTrip(
            CareerMarketMakerDecisionOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerMarketMakerDecisionOwnerSnapshot left,
            CareerMarketMakerDecisionOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void requireSupportedSnapshot(
            CareerMarketMakerDecisionOwnerSnapshot snapshot) {
        if (snapshot.ownerKind()
                        != CareerMarketMakerDecisionOwnerSnapshot.OwnerKind
                                .CAREER_MARKET_MAKER_DECISION
                || !CareerMarketMakerDecisionOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.revision() != CareerMarketMakerDecisionOwnerSnapshot.REVISION
                || snapshot.capability()
                        != CareerMarketMakerDecisionOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerMarketMakerDecisionOwnerSnapshot.ProductionContinuity
                                .UNKNOWN_UNPROVEN
                || snapshot.stateCoverage()
                        != CareerMarketMakerDecisionOwnerSnapshot.StateCoverage.INCOMPLETE
                || snapshot.actorSlots().size() != ACTOR_COUNT) {
            throw new IllegalArgumentException(
                    "Career Market Maker owner metadata is unsupported");
        }
    }

    private static void writeIdentity(DataOutputStream output,
            CareerMarketMakerDecisionOwnerSnapshot.CaptureIdentity identity) throws IOException {
        writeCareerId(output, identity.careerId());
        output.writeLong(identity.generation());
        writeEnum(output, identity.origin());
        output.writeInt(identity.day());
        writeEnum(output, identity.phase());
        output.writeInt(identity.tradingTicksCompleted());
        output.writeLong(identity.phaseEpoch());
        output.writeInt(identity.simulationTick());
        writeText(output, identity.symbol());
    }

    private static CareerMarketMakerDecisionOwnerSnapshot.CaptureIdentity readIdentity(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerMarketMakerDecisionOwnerSnapshot.CaptureIdentity(readCareerId(input),
                input.readLong(), readEnum(input,
                        CareerMarketMakerDecisionOwnerSnapshot.Origin.class, budget),
                input.readInt(), readEnum(input, CareerTradingPhase.class, budget),
                input.readInt(), input.readLong(), input.readInt(), readText(input, budget));
    }

    private static void writeDecisionState(DataOutputStream output,
            CareerMarketMakerDecisionOwnerSnapshot.DecisionState state) throws IOException {
        Objects.requireNonNull(state, "decisionState");
        output.writeInt(state.timeStep());
        writeDouble(output, state.marketTrend());
        writeDouble(output, state.longTermMeanPrice());
        output.writeBoolean(state.hasPlacedOrder());
        output.writeLong(state.lastOrderTimeMillis());
        CareerMarketMakerDecisionOwnerSnapshot.DecisionParameters parameters = state.parameters();
        writeDouble(output, parameters.buyPriceOffsetRatio());
        writeDouble(output, parameters.sellPriceOffsetRatio());
        writeDouble(output, parameters.smaWeight());
        writeDouble(output, parameters.imbalanceWeight());
        writeDouble(output, parameters.momentumWeight());
        writeDouble(output, parameters.volumeWeight());
        writeDouble(output, parameters.bullishThreshold());
        writeDouble(output, parameters.bearishThreshold());
        output.writeLong(parameters.orderCooldownMillis());
    }

    private static CareerMarketMakerDecisionOwnerSnapshot.DecisionState readDecisionState(
            DataInputStream input) throws IOException {
        int timeStep = input.readInt();
        double marketTrend = readDouble(input);
        double longTermMeanPrice = readDouble(input);
        boolean hasPlacedOrder = readBoolean(input);
        long lastOrderTime = input.readLong();
        CareerMarketMakerDecisionOwnerSnapshot.DecisionParameters parameters =
                new CareerMarketMakerDecisionOwnerSnapshot.DecisionParameters(
                        readDouble(input), readDouble(input), readDouble(input), readDouble(input),
                        readDouble(input), readDouble(input), readDouble(input), readDouble(input),
                        input.readLong());
        return new CareerMarketMakerDecisionOwnerSnapshot.DecisionState(timeStep, marketTrend,
                longTermMeanPrice, hasPlacedOrder, lastOrderTime, parameters);
    }

    private static void writeCareerId(DataOutputStream output, CareerId careerId)
            throws IOException {
        UUID value = Objects.requireNonNull(careerId, "careerId").value();
        output.writeLong(value.getMostSignificantBits());
        output.writeLong(value.getLeastSignificantBits());
    }

    private static CareerId readCareerId(DataInputStream input) throws IOException {
        return new CareerId(new UUID(input.readLong(), input.readLong()));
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
                    "Career Market Maker enum is unsupported", unknown);
        }
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        try {
            ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(java.nio.CharBuffer.wrap(Objects.requireNonNull(value, "text")));
            if (encoded.remaining() == 0 || encoded.remaining() > MAX_TEXT_BYTES) {
                throw new IllegalArgumentException("Career Market Maker text length is invalid");
            }
            byte[] bytes = new byte[encoded.remaining()];
            encoded.get(bytes);
            output.writeInt(bytes.length);
            output.write(bytes);
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career Market Maker text is malformed", malformed);
        }
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length <= 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career Market Maker text length is invalid");
        }
        budget.consume(64L + 2L * length);
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career Market Maker text is malformed", malformed);
        }
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) {
            throw new IllegalArgumentException("Career Market Maker boolean is malformed");
        }
        return value == 1;
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException(
                        "Career Market Maker decoded content exceeds limit");
            }
            remaining -= bytes;
        }
    }

    private static final class BoundedByteArrayOutputStream extends ByteArrayOutputStream {
        private BoundedByteArrayOutputStream() { super(4 * 1024); }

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
                throw new IllegalArgumentException("Career Market Maker payload exceeds limit");
            }
        }
    }
}
