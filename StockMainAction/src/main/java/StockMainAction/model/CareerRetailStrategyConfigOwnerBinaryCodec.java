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

/** Explicit bounded binary schema for the Career model-level retail configuration. */
final class CareerRetailStrategyConfigOwnerBinaryCodec {
    private static final int MAGIC = 0x43524331; // CRC1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_ENCODED_BYTES = 8 * 1024;
    private static final long MAX_DECODED_BYTES = 32 * 1024;
    private static final int MAX_TEXT_BYTES = 512;

    private CareerRetailStrategyConfigOwnerBinaryCodec() { }

    static byte[] encode(CareerRetailStrategyConfigOwnerSnapshot snapshot) {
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
                writeConfig(output, snapshot.configState());
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException(
                    "in-memory Career retail config encode failed", impossible);
        }
    }

    static CareerRetailStrategyConfigOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career retail config payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career retail config schema is unsupported");
            }
            CareerRetailStrategyConfigOwnerSnapshot.OwnerKind ownerKind = readEnum(input,
                    CareerRetailStrategyConfigOwnerSnapshot.OwnerKind.class, budget);
            String instanceId = readText(input, budget);
            int revision = input.readInt();
            CareerRetailStrategyConfigOwnerSnapshot.Capability capability = readEnum(input,
                    CareerRetailStrategyConfigOwnerSnapshot.Capability.class, budget);
            CareerRetailStrategyConfigOwnerSnapshot.ProductionContinuity continuity = readEnum(
                    input, CareerRetailStrategyConfigOwnerSnapshot.ProductionContinuity.class,
                    budget);
            CareerRetailStrategyConfigOwnerSnapshot.StateCoverage coverage = readEnum(input,
                    CareerRetailStrategyConfigOwnerSnapshot.StateCoverage.class, budget);
            CareerRetailStrategyConfigOwnerSnapshot.CaptureIdentity identity =
                    readIdentity(input, budget);
            CareerRetailStrategyConfigOwnerSnapshot.ConfigState config =
                    readConfig(input, budget);
            if (input.available() != 0) {
                throw new IllegalArgumentException("Career retail config payload has trailing bytes");
            }
            if (ownerKind != CareerRetailStrategyConfigOwnerSnapshot.OwnerKind.CAREER_RETAIL_CONFIG
                    || !CareerRetailStrategyConfigOwnerSnapshot.STABLE_INSTANCE_ID.equals(instanceId)
                    || revision != CareerRetailStrategyConfigOwnerSnapshot.REVISION
                    || capability != CareerRetailStrategyConfigOwnerSnapshot.Capability.PRESENT
                    || continuity
                            != CareerRetailStrategyConfigOwnerSnapshot.ProductionContinuity
                                    .UNKNOWN_UNPROVEN
                    || coverage != CareerRetailStrategyConfigOwnerSnapshot.StateCoverage.INCOMPLETE) {
                throw new IllegalArgumentException("Career retail config owner identity is unsupported");
            }
            CareerRetailStrategyConfigOwnerSnapshot snapshot =
                    new CareerRetailStrategyConfigOwnerSnapshot(identity, config);
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career retail config payload is malformed", failure);
        }
    }

    static CareerRetailStrategyConfigOwnerSnapshot roundTrip(
            CareerRetailStrategyConfigOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerRetailStrategyConfigOwnerSnapshot left,
            CareerRetailStrategyConfigOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void requireSupportedSnapshot(
            CareerRetailStrategyConfigOwnerSnapshot snapshot) {
        CareerRetailStrategyConfigOwnerSnapshot.CaptureIdentity identity =
                snapshot.captureIdentity();
        if (snapshot.ownerKind() != CareerRetailStrategyConfigOwnerSnapshot.OwnerKind.CAREER_RETAIL_CONFIG
                || !CareerRetailStrategyConfigOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.revision() != CareerRetailStrategyConfigOwnerSnapshot.REVISION
                || snapshot.capability() != CareerRetailStrategyConfigOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerRetailStrategyConfigOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN
                || snapshot.stateCoverage()
                        != CareerRetailStrategyConfigOwnerSnapshot.StateCoverage.INCOMPLETE
                || identity.origin() != CareerRetailStrategyConfigOwnerSnapshot.Origin.TRUSTED_FACTORY
                || identity.phase() != CareerTradingPhase.AFTER_MARKET
                || identity.tradingTicksCompleted() != 1_200) {
            throw new IllegalArgumentException("Career retail config owner metadata is unsupported");
        }
    }

    private static void writeConfig(DataOutputStream output,
            CareerRetailStrategyConfigOwnerSnapshot.ConfigState state) throws IOException {
        writeText(output, state.modelName());
        writeDouble(output, state.riskPerTrade());
        writeDouble(output, state.opportunityEventsPerMinute());
        writeDouble(output, state.randomTradeProb());
        writeDouble(output, state.spreadLimitRatio());
        writeDouble(output, state.rsiBuy());
        writeDouble(output, state.rsiSell());
        writeDouble(output, state.trendEntry());
        writeDouble(output, state.macdHistEntry());
        output.writeInt(state.minTradeWaitTicks());
        output.writeInt(state.lossCooldownPerLoss());
        CareerRetailStrategyConfigOwnerSnapshot.ActivityState activity = state.activity();
        writeDouble(output, activity.signalScale());
        output.writeInt(activity.maxCooldownTicks());
        output.writeInt(activity.recoveryTicks());
        output.writeInt(activity.orderLifetimeTicks());
        writeDouble(output, activity.largeOrderProbability());
        writeDouble(output, activity.largeBuyMin());
        writeDouble(output, activity.largeBuyMax());
    }

    private static CareerRetailStrategyConfigOwnerSnapshot.ConfigState readConfig(
            DataInputStream input, DecodeBudget budget) throws IOException {
        String modelName = readText(input, budget);
        double risk = readDouble(input);
        double opportunities = readDouble(input);
        double randomTradeProb = readDouble(input);
        double spread = readDouble(input);
        double rsiBuy = readDouble(input);
        double rsiSell = readDouble(input);
        double trend = readDouble(input);
        double macd = readDouble(input);
        int minWait = input.readInt();
        int lossCooldown = input.readInt();
        CareerRetailStrategyConfigOwnerSnapshot.ActivityState activity =
                new CareerRetailStrategyConfigOwnerSnapshot.ActivityState(
                        readDouble(input), input.readInt(), input.readInt(), input.readInt(),
                        readDouble(input), readDouble(input), readDouble(input));
        return new CareerRetailStrategyConfigOwnerSnapshot.ConfigState(modelName, risk,
                opportunities, randomTradeProb, spread, rsiBuy, rsiSell, trend, macd, minWait,
                lossCooldown, activity);
    }

    private static void writeIdentity(DataOutputStream output,
            CareerRetailStrategyConfigOwnerSnapshot.CaptureIdentity identity) throws IOException {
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

    private static CareerRetailStrategyConfigOwnerSnapshot.CaptureIdentity readIdentity(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerRetailStrategyConfigOwnerSnapshot.CaptureIdentity(
                new CareerId(new UUID(input.readLong(), input.readLong())), input.readLong(),
                readEnum(input, CareerRetailStrategyConfigOwnerSnapshot.Origin.class, budget),
                input.readInt(), readEnum(input, CareerTradingPhase.class, budget),
                input.readInt(), input.readLong(), input.readInt(), readText(input, budget));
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
            throw new IllegalArgumentException("Career retail config enum is unsupported", unknown);
        }
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        try {
            ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(java.nio.CharBuffer.wrap(Objects.requireNonNull(value, "text")));
            if (encoded.remaining() == 0 || encoded.remaining() > MAX_TEXT_BYTES) {
                throw new IllegalArgumentException("Career retail config text length is invalid");
            }
            byte[] bytes = new byte[encoded.remaining()];
            encoded.get(bytes);
            output.writeInt(bytes.length);
            output.write(bytes);
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career retail config text is malformed", malformed);
        }
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length <= 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career retail config text length is invalid");
        }
        budget.consume(64L + 2L * length);
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career retail config text is malformed", malformed);
        }
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException("Career retail config decoded content exceeds limit");
            }
            remaining -= bytes;
        }
    }

    private static final class BoundedByteArrayOutputStream extends ByteArrayOutputStream {
        private BoundedByteArrayOutputStream() { super(1_024); }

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
                throw new IllegalArgumentException("Career retail config payload exceeds limit");
            }
        }
    }
}
