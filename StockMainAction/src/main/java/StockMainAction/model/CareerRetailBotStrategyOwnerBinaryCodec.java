package StockMainAction.model;

import StockMainAction.model.bot.MarketRegime;
import StockMainAction.model.bot.StrategyArm;
import StockMainAction.model.bot.BotPersonality;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.CooldownCommitMode;
import StockMainAction.model.bot.RetailBotConfig;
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

/** Explicit bounded revision-1 schema for the fixed fifteen Career retail bot strategies. */
final class CareerRetailBotStrategyOwnerBinaryCodec {
    private static final int MAGIC = 0x43524231; // CRB1
    private static final int SCHEMA_REVISION = 1;
    private static final int STRATEGY_SLOTS = CareerRetailBotStrategyOwnerSnapshot.STRATEGY_SLOT_COUNT;
    private static final int MAX_PRICE_SAMPLES = 32;
    private static final int BANDIT_CELLS = MarketRegime.values().length * StrategyArm.values().length;
    private static final int MAX_TEXT_BYTES = 512;
    private static final int MAX_ENCODED_BYTES = 16 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 32L * 1024 * 1024;

    private CareerRetailBotStrategyOwnerBinaryCodec() { }

    static byte[] encode(CareerRetailBotStrategyOwnerSnapshot snapshot) {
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
                output.writeInt(snapshot.strategySlots().size());
                for (CareerRetailBotStrategyOwnerSnapshot.StrategySlot slot
                        : snapshot.strategySlots()) {
                    output.writeInt(slot.ordinal());
                    writeText(output, slot.participantInstanceId());
                    writeText(output, slot.strategyInstanceId());
                    writeStrategyState(output, slot.state());
                }
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException(
                    "in-memory Career retail bot encode failed", impossible);
        }
    }

    static CareerRetailBotStrategyOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career retail bot payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career retail bot schema is unsupported");
            }
            String ownerKind = readText(input, budget);
            String stableId = readText(input, budget);
            int revision = input.readInt();
            String capability = readText(input, budget);
            String continuity = readText(input, budget);
            String coverage = readText(input, budget);
            CareerRetailBotStrategyOwnerSnapshot.CaptureIdentity identity =
                    readIdentity(input, budget);
            int slotCount = input.readInt();
            if (slotCount != STRATEGY_SLOTS) {
                throw new IllegalArgumentException("Career retail bot slot count is invalid");
            }
            List<CareerRetailBotStrategyOwnerSnapshot.StrategySlot> slots =
                    new ArrayList<>(STRATEGY_SLOTS);
            for (int index = 0; index < STRATEGY_SLOTS; index++) {
                int ordinal = input.readInt();
                String participantId = readText(input, budget);
                String strategyId = readText(input, budget);
                CareerRetailBotStrategyOwnerSnapshot.StrategyState state =
                        readStrategyState(input, budget);
                slots.add(new CareerRetailBotStrategyOwnerSnapshot.StrategySlot(
                        ordinal, participantId, strategyId, state));
            }
            if (input.read() != -1) {
                throw new IllegalArgumentException(
                        "Career retail bot payload has trailing bytes");
            }
            CareerRetailBotStrategyOwnerSnapshot snapshot =
                    new CareerRetailBotStrategyOwnerSnapshot(identity, slots);
            if (!CareerRetailBotStrategyOwnerSnapshot.OwnerKind.CAREER_RETAIL_BOT_STRATEGY
                            .name().equals(ownerKind)
                    || !CareerRetailBotStrategyOwnerSnapshot.STABLE_INSTANCE_ID.equals(stableId)
                    || revision != CareerRetailBotStrategyOwnerSnapshot.REVISION
                    || !CareerRetailBotStrategyOwnerSnapshot.Capability.PRESENT.name()
                            .equals(capability)
                    || !CareerRetailBotStrategyOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN
                            .name().equals(continuity)
                    || !CareerRetailBotStrategyOwnerSnapshot.StateCoverage.INCOMPLETE.name()
                            .equals(coverage)) {
                throw new IllegalArgumentException(
                        "Career retail bot owner metadata is invalid");
            }
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException(
                    "Career retail bot payload is malformed", failure);
        }
    }

    static CareerRetailBotStrategyOwnerSnapshot roundTrip(
            CareerRetailBotStrategyOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerRetailBotStrategyOwnerSnapshot left,
            CareerRetailBotStrategyOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void writeStrategyState(DataOutputStream output,
            CareerRetailBotStrategyOwnerSnapshot.StrategyState state) throws IOException {
        writeText(output, state.personality());
        output.writeBoolean(state.learningEnabled());
        CareerRetailBotStrategyOwnerSnapshot.ConfigState config = state.config();
        writeText(output, config.logicMode());
        writeDouble(output, config.riskPerTrade());
        writeDouble(output, config.spreadLimitRatio());
        writeDouble(output, config.rsiBuy());
        writeDouble(output, config.rsiSell());
        writeDouble(output, config.trendEntry());
        writeDouble(output, config.macdHistogramEntry());
        output.writeInt(config.minTradeWaitTicks());
        output.writeInt(config.lossCooldownPerLoss());
        CareerRetailBotStrategyOwnerSnapshot.ActivityConfigState activity = config.activity();
        writeDouble(output, activity.signalScale());
        output.writeInt(activity.maxCooldownTicks());
        output.writeInt(activity.recoveryTicks());
        output.writeInt(activity.orderLifetimeTicks());
        writeDouble(output, activity.largeOrderProbability());
        writeDouble(output, activity.largeBuyMin());
        writeDouble(output, activity.largeBuyMax());

        CareerRetailBotStrategyOwnerSnapshot.SignalState signal = state.signal();
        output.writeInt(signal.prices().size());
        for (double price : signal.prices()) writeDouble(output, price);
        writeDouble(output, signal.previousImbalance());
        writeDouble(output, signal.previousClose());
        writeDouble(output, signal.fastEma());
        writeDouble(output, signal.slowEma());
        writeDouble(output, signal.averageTrueRange());

        output.writeInt(state.bandit().size());
        for (CareerRetailBotStrategyOwnerSnapshot.BanditCell cell : state.bandit()) {
            writeText(output, cell.regime());
            writeText(output, cell.arm());
            writeDouble(output, cell.value());
            output.writeInt(cell.count());
        }
        writeNullableText(output, state.previousArm());
        writeNullableText(output, state.previousRegime());
        writeText(output, state.previousAction());
        writeDouble(output, state.previousEquity());
        output.writeInt(state.previousStocks());
        writeDouble(output, state.peakEquity());
        output.writeInt(state.cooldownUntilTick());
        writeText(output, state.cooldownCommitMode());
        output.writeInt(state.lastSuggestedTradeCooldownTicks());
        output.writeInt(state.riskPauseStarted());
        output.writeInt(state.lastInventoryChangeTick());
        output.writeBoolean(state.inventoryObserved());
        writeDouble(output, state.referencePrice());
    }

    private static CareerRetailBotStrategyOwnerSnapshot.StrategyState readStrategyState(
            DataInputStream input, DecodeBudget budget) throws IOException {
        budget.consume(6_144L);
        String personality = readText(input, budget);
        boolean learningEnabled = readBoolean(input);
        String logicMode = readText(input, budget);
        double riskPerTrade = readDouble(input);
        double spreadLimitRatio = readDouble(input);
        double rsiBuy = readDouble(input);
        double rsiSell = readDouble(input);
        double trendEntry = readDouble(input);
        double macdHistogramEntry = readDouble(input);
        int minTradeWaitTicks = input.readInt();
        int lossCooldownPerLoss = input.readInt();
        CareerRetailBotStrategyOwnerSnapshot.ActivityConfigState activity =
                new CareerRetailBotStrategyOwnerSnapshot.ActivityConfigState(
                        readDouble(input), input.readInt(), input.readInt(), input.readInt(),
                        readDouble(input), readDouble(input), readDouble(input));
        CareerRetailBotStrategyOwnerSnapshot.ConfigState config =
                new CareerRetailBotStrategyOwnerSnapshot.ConfigState(logicMode, riskPerTrade,
                        spreadLimitRatio, rsiBuy, rsiSell, trendEntry, macdHistogramEntry,
                        minTradeWaitTicks, lossCooldownPerLoss, activity);

        int priceCount = input.readInt();
        if (priceCount < 0 || priceCount > MAX_PRICE_SAMPLES
                || priceCount > input.available() / 8) {
            throw new IllegalArgumentException("Career retail bot price sample count is invalid");
        }
        budget.consume((long) priceCount * 32L);
        List<Double> prices = new ArrayList<>(priceCount);
        for (int index = 0; index < priceCount; index++) prices.add(readDouble(input));
        CareerRetailBotStrategyOwnerSnapshot.SignalState signal =
                new CareerRetailBotStrategyOwnerSnapshot.SignalState(prices,
                        readDouble(input), readDouble(input), readDouble(input),
                        readDouble(input), readDouble(input));

        int banditCount = input.readInt();
        if (banditCount != BANDIT_CELLS || banditCount > input.available() / 12) {
            throw new IllegalArgumentException("Career retail bot bandit size is invalid");
        }
        List<CareerRetailBotStrategyOwnerSnapshot.BanditCell> bandit =
                new ArrayList<>(BANDIT_CELLS);
        for (int index = 0; index < BANDIT_CELLS; index++) {
            bandit.add(new CareerRetailBotStrategyOwnerSnapshot.BanditCell(
                    readText(input, budget), readText(input, budget),
                    readDouble(input), input.readInt()));
        }
        return new CareerRetailBotStrategyOwnerSnapshot.StrategyState(personality,
                learningEnabled, config, signal, bandit, readNullableText(input, budget),
                readNullableText(input, budget), readText(input, budget), readDouble(input),
                input.readInt(), readDouble(input), input.readInt(), readText(input, budget),
                input.readInt(), input.readInt(), input.readInt(), readBoolean(input),
                readDouble(input));
    }

    private static void requireSupportedSnapshot(CareerRetailBotStrategyOwnerSnapshot snapshot) {
        CareerRetailBotStrategyOwnerSnapshot.CaptureIdentity identity = snapshot.captureIdentity();
        if (snapshot.ownerKind() != CareerRetailBotStrategyOwnerSnapshot.OwnerKind
                        .CAREER_RETAIL_BOT_STRATEGY
                || !CareerRetailBotStrategyOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.revision() != CareerRetailBotStrategyOwnerSnapshot.REVISION
                || snapshot.capability()
                        != CareerRetailBotStrategyOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerRetailBotStrategyOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN
                || snapshot.stateCoverage()
                        != CareerRetailBotStrategyOwnerSnapshot.StateCoverage.INCOMPLETE
                || identity.origin() != CareerRetailBotStrategyOwnerSnapshot.Origin.TRUSTED_FACTORY
                || identity.phase() != CareerTradingPhase.AFTER_MARKET
                || identity.tradingTicksCompleted() != 1_200
                || snapshot.strategySlots().size() != STRATEGY_SLOTS) {
            throw new IllegalArgumentException("Career retail bot owner scope is unsupported");
        }
        for (CareerRetailBotStrategyOwnerSnapshot.StrategySlot slot
                : snapshot.strategySlots()) {
            CareerRetailBotStrategyOwnerSnapshot.StrategyState state = slot.state();
            if (state.learningEnabled() || state.bandit().size() != BANDIT_CELLS
                    || state.signal().prices().size() > MAX_PRICE_SAMPLES) {
                throw new IllegalArgumentException("Career retail bot strategy state is unsupported");
            }
            BotPersonality.valueOf(state.personality());
            RetailBotConfig.LogicMode.valueOf(state.config().logicMode());
            BotDecision.Action.valueOf(state.previousAction());
            CooldownCommitMode.valueOf(state.cooldownCommitMode());
            if (state.previousArm() != null) StrategyArm.valueOf(state.previousArm());
            if (state.previousRegime() != null) MarketRegime.valueOf(state.previousRegime());
        }
    }

    private static void writeIdentity(DataOutputStream output,
            CareerRetailBotStrategyOwnerSnapshot.CaptureIdentity identity) throws IOException {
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

    private static CareerRetailBotStrategyOwnerSnapshot.CaptureIdentity readIdentity(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerRetailBotStrategyOwnerSnapshot.CaptureIdentity(
                new CareerId(new UUID(input.readLong(), input.readLong())), input.readLong(),
                readEnum(input, CareerRetailBotStrategyOwnerSnapshot.Origin.class, budget),
                input.readInt(), readEnum(input, CareerTradingPhase.class, budget), input.readInt(),
                input.readLong(), input.readInt(), readText(input, budget));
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
            throw new IllegalArgumentException("Career retail bot text is malformed", malformed);
        }
        if (bytes.length == 0 || bytes.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException("Career retail bot text length is invalid");
        }
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length <= 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career retail bot text length is invalid");
        }
        budget.consume(64L + 2L * length);
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career retail bot text is malformed", malformed);
        }
    }

    private static <T extends Enum<T>> T readEnum(DataInputStream input, Class<T> type,
            DecodeBudget budget) throws IOException {
        String value = readText(input, budget);
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException unknown) {
            throw new IllegalArgumentException("Career retail bot enum is unsupported", unknown);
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
            throw new IllegalArgumentException("Career retail bot boolean is malformed");
        }
        return value == 1;
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException(
                        "Career retail bot decoded content exceeds limit");
            }
            remaining -= bytes;
        }
    }

    private static final class BoundedOutput extends ByteArrayOutputStream {
        private BoundedOutput() { super(4_096); }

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
                throw new IllegalArgumentException("Career retail bot payload exceeds limit");
            }
        }
    }
}
