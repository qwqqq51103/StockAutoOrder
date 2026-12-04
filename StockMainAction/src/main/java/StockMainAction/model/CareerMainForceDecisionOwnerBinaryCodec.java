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
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

/** Explicit bounded binary schema for the fixed Career Main Force decision owner. */
final class CareerMainForceDecisionOwnerBinaryCodec {
    private static final int MAGIC = 0x434d4631; // CMF1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 256L * 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 512;

    private CareerMainForceDecisionOwnerBinaryCodec() { }

    static byte[] encode(CareerMainForceDecisionOwnerSnapshot snapshot) {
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
                CareerMainForceDecisionOwnerSnapshot.CaptureIdentity identity =
                        snapshot.captureIdentity();
                writeCareerId(output, identity.careerId());
                output.writeLong(identity.generation());
                writeEnum(output, identity.origin());
                output.writeInt(identity.day());
                writeEnum(output, identity.phase());
                output.writeInt(identity.tradingTicksCompleted());
                output.writeLong(identity.phaseEpoch());
                output.writeInt(identity.simulationTick());
                writeText(output, identity.symbol());

                CareerMainForceDecisionOwnerSnapshot.ParticipantIdentity participant =
                        snapshot.participantIdentity();
                writeText(output, participant.participantInstanceId());
                writeEnum(output, participant.role());
                output.writeInt(participant.ordinal());
                writeText(output, participant.accountInstanceId());
                writeDecisionState(output, snapshot.decisionState());
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory Career Main Force encode failed", impossible);
        }
    }

    static CareerMainForceDecisionOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career Main Force payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career Main Force schema is unsupported");
            }
            CareerMainForceDecisionOwnerSnapshot.OwnerKind ownerKind = readEnum(input,
                    CareerMainForceDecisionOwnerSnapshot.OwnerKind.class, budget);
            String instanceId = readText(input, budget);
            int revision = input.readInt();
            CareerMainForceDecisionOwnerSnapshot.Capability capability = readEnum(input,
                    CareerMainForceDecisionOwnerSnapshot.Capability.class, budget);
            CareerMainForceDecisionOwnerSnapshot.ProductionContinuity continuity = readEnum(input,
                    CareerMainForceDecisionOwnerSnapshot.ProductionContinuity.class, budget);
            CareerMainForceDecisionOwnerSnapshot.StateCoverage coverage = readEnum(input,
                    CareerMainForceDecisionOwnerSnapshot.StateCoverage.class, budget);
            CareerMainForceDecisionOwnerSnapshot.CaptureIdentity identity =
                    new CareerMainForceDecisionOwnerSnapshot.CaptureIdentity(
                            readCareerId(input), input.readLong(), readEnum(input,
                                    CareerMainForceDecisionOwnerSnapshot.Origin.class, budget),
                            input.readInt(), readEnum(input, CareerTradingPhase.class, budget),
                            input.readInt(), input.readLong(), input.readInt(),
                            readText(input, budget));
            CareerMainForceDecisionOwnerSnapshot.ParticipantIdentity participant =
                    new CareerMainForceDecisionOwnerSnapshot.ParticipantIdentity(
                            readText(input, budget), readEnum(input,
                                    CareerParticipantAccountOwnerSnapshot.ParticipantRole.class,
                                    budget), input.readInt(), readText(input, budget));
            CareerMainForceDecisionOwnerSnapshot.DecisionState decision =
                    readDecisionState(input, budget);
            if (input.available() != 0) {
                throw new IllegalArgumentException("Career Main Force payload has trailing bytes");
            }
            if (ownerKind != CareerMainForceDecisionOwnerSnapshot.OwnerKind
                            .CAREER_MAIN_FORCE_DECISION
                    || !CareerMainForceDecisionOwnerSnapshot.STABLE_INSTANCE_ID.equals(instanceId)
                    || revision != CareerMainForceDecisionOwnerSnapshot.REVISION
                    || capability != CareerMainForceDecisionOwnerSnapshot.Capability.PRESENT
                    || continuity != CareerMainForceDecisionOwnerSnapshot.ProductionContinuity
                            .UNKNOWN_UNPROVEN
                    || coverage != CareerMainForceDecisionOwnerSnapshot.StateCoverage.INCOMPLETE) {
                throw new IllegalArgumentException("Career Main Force owner identity is unsupported");
            }
            CareerMainForceDecisionOwnerSnapshot snapshot =
                    new CareerMainForceDecisionOwnerSnapshot(identity, participant, decision);
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career Main Force payload is malformed", failure);
        }
    }

    static CareerMainForceDecisionOwnerSnapshot roundTrip(
            CareerMainForceDecisionOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerMainForceDecisionOwnerSnapshot left,
            CareerMainForceDecisionOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void requireSupportedSnapshot(CareerMainForceDecisionOwnerSnapshot snapshot) {
        if (snapshot.ownerKind()
                        != CareerMainForceDecisionOwnerSnapshot.OwnerKind
                                .CAREER_MAIN_FORCE_DECISION
                || !CareerMainForceDecisionOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.revision() != CareerMainForceDecisionOwnerSnapshot.REVISION
                || snapshot.capability()
                        != CareerMainForceDecisionOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerMainForceDecisionOwnerSnapshot.ProductionContinuity
                                .UNKNOWN_UNPROVEN
                || snapshot.stateCoverage()
                        != CareerMainForceDecisionOwnerSnapshot.StateCoverage.INCOMPLETE
                || !CareerMainForceDecisionOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.participantIdentity().participantInstanceId())) {
            throw new IllegalArgumentException("Career Main Force owner metadata is unsupported");
        }
    }

    private static void writeDecisionState(DataOutputStream output,
            CareerMainForceDecisionOwnerSnapshot.DecisionState state) throws IOException {
        Objects.requireNonNull(state, "decisionState");
        writeText(output, state.phase());
        output.writeInt(state.phaseTicks());
        output.writeInt(state.cooldownTicks());
        output.writeBoolean(state.manualLock());
        writeText(output, state.manualPhase());
        writeDouble(output, state.targetPrice());
        writeDouble(output, state.averageCostPrice());
        writeDouble(output, state.peakTotalAssets());
        output.writeInt(state.orderManagementCounter());
        output.writeInt(state.nextMarketEventTick());
        CareerMainForceDecisionOwnerSnapshot.DecisionParameters parameters = state.parameters();
        CareerMainForceDecisionOwnerSnapshot.PhaseTiming timing = parameters.phaseTiming();
        output.writeInt(timing.accumulateMinTicks());
        output.writeInt(timing.accumulateMaxTicks());
        output.writeInt(timing.markupMinTicks());
        output.writeInt(timing.markupMaxTicks());
        output.writeInt(timing.distributeMinTicks());
        output.writeInt(timing.distributeMaxTicks());
        output.writeInt(timing.washMinTicks());
        output.writeInt(timing.washMaxTicks());
        CareerMainForceDecisionOwnerSnapshot.OrderManagement order =
                parameters.orderManagement();
        output.writeInt(order.replaceIntervalTicks());
        output.writeInt(order.intervalTicks());
        writeDouble(output, order.maxDeviationIdle());
        writeDouble(output, order.maxDeviationAccumulate());
        writeDouble(output, order.maxDeviationMarkup());
        writeDouble(output, order.maxDeviationDistribute());
        writeDouble(output, order.maxDeviationWash());
        output.writeLong(order.maxAgeIdleMillis());
        output.writeLong(order.maxAgeAccumulateMillis());
        output.writeLong(order.maxAgeMarkupMillis());
        output.writeLong(order.maxAgeDistributeMillis());
        output.writeLong(order.maxAgeWashMillis());
        writeDouble(output, order.markupCancelBuyBelowRatio());
        writeDouble(output, order.markupCancelSellAboveRatio());
        writeDouble(output, order.distributeCancelSellAboveRatio());
        writeDouble(output, order.washCancelBuyBelowRatio());
        writeDouble(output, order.washCancelSellAboveRatio());
        CareerMainForceDecisionOwnerSnapshot.RiskModel risk = parameters.riskModel();
        writeDouble(output, risk.exposureWeight());
        writeDouble(output, risk.unrealizedWeight());
        writeDouble(output, risk.drawdownWeight());
        writeDouble(output, risk.volatilityWeight());
        writeDouble(output, risk.trendWeight());
        writeDouble(output, risk.unrealizedLossFull());
        writeDouble(output, risk.drawdownFull());
        writeDouble(output, risk.volatilityFull());
        writeDouble(output, risk.trendDownFull());
        writeDouble(output, risk.profitReliefMax());
        writeDouble(output, risk.profitReliefSlope());
        CareerMainForceDecisionOwnerSnapshot.LimitPricing pricing = parameters.limitPricing();
        writeDouble(output, pricing.smaWeight());
        writeDouble(output, pricing.rsiWeight());
        writeDouble(output, pricing.volatilityWeight());
        writeDouble(output, pricing.maxOffsetRatio());
    }

    private static CareerMainForceDecisionOwnerSnapshot.DecisionState readDecisionState(
            DataInputStream input, DecodeBudget budget) throws IOException {
        String phase = readText(input, budget);
        int phaseTicks = input.readInt();
        int cooldownTicks = input.readInt();
        boolean manualLock = readBoolean(input);
        String manualPhase = readText(input, budget);
        double targetPrice = readDouble(input);
        double averageCostPrice = readDouble(input);
        double peakTotalAssets = readDouble(input);
        int orderManagementCounter = input.readInt();
        int nextMarketEventTick = input.readInt();
        CareerMainForceDecisionOwnerSnapshot.PhaseTiming timing =
                new CareerMainForceDecisionOwnerSnapshot.PhaseTiming(
                        input.readInt(), input.readInt(), input.readInt(), input.readInt(),
                        input.readInt(), input.readInt(), input.readInt(), input.readInt());
        CareerMainForceDecisionOwnerSnapshot.OrderManagement order =
                new CareerMainForceDecisionOwnerSnapshot.OrderManagement(
                        input.readInt(), input.readInt(), readDouble(input), readDouble(input),
                        readDouble(input), readDouble(input), readDouble(input),
                        input.readLong(), input.readLong(), input.readLong(), input.readLong(),
                        input.readLong(), readDouble(input), readDouble(input), readDouble(input),
                        readDouble(input), readDouble(input));
        CareerMainForceDecisionOwnerSnapshot.RiskModel risk =
                new CareerMainForceDecisionOwnerSnapshot.RiskModel(
                        readDouble(input), readDouble(input), readDouble(input), readDouble(input),
                        readDouble(input), readDouble(input), readDouble(input), readDouble(input),
                        readDouble(input), readDouble(input), readDouble(input));
        CareerMainForceDecisionOwnerSnapshot.LimitPricing pricing =
                new CareerMainForceDecisionOwnerSnapshot.LimitPricing(
                        readDouble(input), readDouble(input), readDouble(input), readDouble(input));
        CareerMainForceDecisionOwnerSnapshot.DecisionParameters parameters =
                new CareerMainForceDecisionOwnerSnapshot.DecisionParameters(
                        timing, order, risk, pricing);
        return new CareerMainForceDecisionOwnerSnapshot.DecisionState(
                phase, phaseTicks, cooldownTicks, manualLock, manualPhase, targetPrice,
                averageCostPrice, peakTotalAssets, orderManagementCounter,
                nextMarketEventTick, parameters);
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
            throw new IllegalArgumentException("Career Main Force enum is unsupported", unknown);
        }
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        try {
            ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(java.nio.CharBuffer.wrap(Objects.requireNonNull(value, "text")));
            if (encoded.remaining() == 0 || encoded.remaining() > MAX_TEXT_BYTES) {
                throw new IllegalArgumentException("Career Main Force text length is invalid");
            }
            byte[] bytes = new byte[encoded.remaining()];
            encoded.get(bytes);
            output.writeInt(bytes.length);
            output.write(bytes);
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career Main Force text is malformed", malformed);
        }
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length <= 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career Main Force text length is invalid");
        }
        budget.consume(64L + 2L * length);
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career Main Force text is malformed", malformed);
        }
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) {
            throw new IllegalArgumentException("Career Main Force boolean is malformed");
        }
        return value == 1;
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException("Career Main Force decoded content exceeds limit");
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
                throw new IllegalArgumentException("Career Main Force payload exceeds limit");
            }
        }
    }
}
