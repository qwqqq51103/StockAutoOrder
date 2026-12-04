package StockMainAction.model;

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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Explicit bounded revision-1 schema for the fixed fifteen Career retail actors. */
final class CareerRetailCoreOwnerBinaryCodec {
    private static final int MAGIC = 0x43524331; // CRC1
    private static final int ACTOR_STATE_MAGIC = 0x43524131; // CRA1
    private static final int SCHEMA_REVISION = 1;
    private static final int ACTOR_SLOTS = CareerRetailCoreOwnerSnapshot.ACTOR_SLOT_COUNT;
    private static final int MAX_TOTAL_BOT_ORDER_TICKS = 200_000;
    private static final int MAX_TEXT_BYTES = 512;
    private static final int MAX_ENCODED_BYTES = 16 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 32L * 1024 * 1024;

    private CareerRetailCoreOwnerBinaryCodec() { }

    static byte[] encode(CareerRetailCoreOwnerSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupportedSnapshot(snapshot);
        try {
            BoundedOutput buffer = new BoundedOutput();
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
                for (CareerRetailCoreOwnerSnapshot.ActorSlot slot : snapshot.actorSlots()) {
                    writeText(output, slot.participantInstanceId());
                    writeText(output, slot.accountInstanceId());
                    output.writeInt(slot.ordinal());
                    writeText(output, slot.traderId());
                    writeActorState(output, slot.state());
                }
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory Career retail encode failed", impossible);
        }
    }

    static CareerRetailCoreOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career retail payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career retail schema is unsupported");
            }
            CareerRetailCoreOwnerSnapshot.OwnerKind ownerKind = readEnum(input,
                    CareerRetailCoreOwnerSnapshot.OwnerKind.class, budget);
            String stableId = readText(input, budget);
            int revision = input.readInt();
            CareerRetailCoreOwnerSnapshot.Capability capability = readEnum(input,
                    CareerRetailCoreOwnerSnapshot.Capability.class, budget);
            CareerRetailCoreOwnerSnapshot.ProductionContinuity continuity = readEnum(input,
                    CareerRetailCoreOwnerSnapshot.ProductionContinuity.class, budget);
            CareerRetailCoreOwnerSnapshot.StateCoverage coverage = readEnum(input,
                    CareerRetailCoreOwnerSnapshot.StateCoverage.class, budget);
            CareerRetailCoreOwnerSnapshot.CaptureIdentity identity = readIdentity(input, budget);
            int slotCount = input.readInt();
            if (slotCount != ACTOR_SLOTS) {
                throw new IllegalArgumentException("Career retail actor slot count is invalid");
            }
            List<CareerRetailCoreOwnerSnapshot.ActorSlot> slots =
                    new ArrayList<>(ACTOR_SLOTS);
            int totalBotOrderTicks = 0;
            for (int index = 0; index < ACTOR_SLOTS; index++) {
                String participantId = readText(input, budget);
                String accountId = readText(input, budget);
                int ordinal = input.readInt();
                String traderId = readText(input, budget);
                DecodedActorState decoded = readActorState(input, budget,
                        MAX_TOTAL_BOT_ORDER_TICKS - totalBotOrderTicks);
                totalBotOrderTicks += decoded.botOrderTicksCount();
                slots.add(new CareerRetailCoreOwnerSnapshot.ActorSlot(participantId,
                        accountId, ordinal, traderId, decoded.state()));
            }
            if (input.read() != -1) {
                throw new IllegalArgumentException("Career retail payload has trailing bytes");
            }
            CareerRetailCoreOwnerSnapshot snapshot =
                    new CareerRetailCoreOwnerSnapshot(identity, slots);
            if (ownerKind != CareerRetailCoreOwnerSnapshot.OwnerKind.CAREER_RETAIL_CORE
                    || !CareerRetailCoreOwnerSnapshot.STABLE_INSTANCE_ID.equals(stableId)
                    || revision != CareerRetailCoreOwnerSnapshot.REVISION
                    || capability != CareerRetailCoreOwnerSnapshot.Capability.PRESENT
                    || continuity != CareerRetailCoreOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN
                    || coverage != CareerRetailCoreOwnerSnapshot.StateCoverage.INCOMPLETE) {
                throw new IllegalArgumentException("Career retail owner metadata is invalid");
            }
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career retail payload is malformed", failure);
        }
    }

    static CareerRetailCoreOwnerSnapshot roundTrip(CareerRetailCoreOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerRetailCoreOwnerSnapshot left,
            CareerRetailCoreOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    static byte[] encodeActorState(CareerRetailCoreOwnerSnapshot.ActorState state,
            int simulationTick) {
        Objects.requireNonNull(state, "state");
        requireSupportedActorState(state, simulationTick);
        try {
            BoundedOutput buffer = new BoundedOutput();
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                output.writeInt(ACTOR_STATE_MAGIC);
                output.writeInt(SCHEMA_REVISION);
                writeActorState(output, state);
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory Career retail actor encode failed",
                    impossible);
        }
    }

    static CareerRetailCoreOwnerSnapshot.ActorState decodeActorState(byte[] encoded,
            int simulationTick) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career retail actor payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != ACTOR_STATE_MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career retail actor schema is unsupported");
            }
            DecodedActorState decoded = readActorState(
                    input, budget, MAX_TOTAL_BOT_ORDER_TICKS);
            if (input.read() != -1) {
                throw new IllegalArgumentException("Career retail actor payload has trailing bytes");
            }
            requireSupportedActorState(decoded.state(), simulationTick);
            return decoded.state();
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career retail actor payload is malformed", failure);
        }
    }

    private static void writeActorState(DataOutputStream output,
            CareerRetailCoreOwnerSnapshot.ActorState state) throws IOException {
        output.writeBoolean(state.careerProfileRandomTransferred());
        writeDouble(output, state.buyThreshold());
        writeDouble(output, state.sellThreshold());
        output.writeBoolean(state.ignoreThreshold());
        writeText(output, state.strategyProfileName());
        writeDouble(output, state.riskFactor());
        writeDouble(output, state.marketOrderBias());
        writeDouble(output, state.fokBias());
        writeNullableDouble(output, state.stopLossPrice());
        writeNullableDouble(output, state.takeProfitPrice());
        writeDouble(output, state.averageCostPrice());
        writeDouble(output, state.realizedPnl());
        output.writeInt(state.consecutiveLosses());
        output.writeInt(state.lastTradeStep());
        output.writeInt(state.cooldownSteps());
        writeDouble(output, state.peakPriceSinceEntry());
        output.writeInt(state.orderCancelCounter());
        List<String> orderIds = new ArrayList<>(state.botOrderTicks().keySet());
        orderIds.sort(String::compareTo);
        output.writeInt(orderIds.size());
        for (String orderId : orderIds) {
            writeText(output, orderId);
            Integer tick = state.botOrderTicks().get(orderId);
            if (tick == null) {
                throw new IllegalArgumentException("Career retail order tick is null");
            }
            output.writeInt(tick);
        }
        writeDouble(output, state.riskPerTrade());
        output.writeBoolean(state.retailConfigCachePresent());
        output.writeInt(state.cachedLossCooldownPerLoss());
        output.writeInt(state.cachedMinTradeWaitTicks());
        writeDouble(output, state.smaWeight());
        writeDouble(output, state.rsiWeight());
        writeDouble(output, state.volatilityWeight());
        writeDouble(output, state.maxOffsetRatio());
    }

    private static DecodedActorState readActorState(DataInputStream input, DecodeBudget budget,
            int remainingOrderTicks) throws IOException {
        boolean randomTransferred = readBoolean(input);
        double buyThreshold = readDouble(input);
        double sellThreshold = readDouble(input);
        boolean ignoreThreshold = readBoolean(input);
        String profileName = readText(input, budget);
        double riskFactor = readDouble(input);
        double marketOrderBias = readDouble(input);
        double fokBias = readDouble(input);
        Double stopLoss = readNullableDouble(input);
        Double takeProfit = readNullableDouble(input);
        double averageCost = readDouble(input);
        double realizedPnl = readDouble(input);
        int consecutiveLosses = input.readInt();
        int lastTradeStep = input.readInt();
        int cooldownSteps = input.readInt();
        double peakPrice = readDouble(input);
        int orderCancelCounter = input.readInt();
        int mapCount = input.readInt();
        if (mapCount < 0 || mapCount > remainingOrderTicks || mapCount > input.available() / 9) {
            throw new IllegalArgumentException("Career retail order tick count is invalid");
        }
        budget.consume((long) mapCount * 48L);
        Map<String, Integer> botOrderTicks = new HashMap<>(capacityFor(mapCount));
        for (int index = 0; index < mapCount; index++) {
            String orderId = readText(input, budget);
            int tick = input.readInt();
            if (botOrderTicks.putIfAbsent(orderId, tick) != null) {
                throw new IllegalArgumentException("Career retail order tick key is duplicated");
            }
        }
        double riskPerTrade = readDouble(input);
        boolean cachePresent = readBoolean(input);
        int cachedLossCooldown = input.readInt();
        int cachedMinTradeWait = input.readInt();
        double smaWeight = readDouble(input);
        double rsiWeight = readDouble(input);
        double volatilityWeight = readDouble(input);
        double maxOffsetRatio = readDouble(input);
        return new DecodedActorState(new CareerRetailCoreOwnerSnapshot.ActorState(
                randomTransferred, buyThreshold, sellThreshold, ignoreThreshold, profileName,
                riskFactor, marketOrderBias, fokBias, stopLoss, takeProfit, averageCost,
                realizedPnl, consecutiveLosses, lastTradeStep, cooldownSteps, peakPrice,
                orderCancelCounter, botOrderTicks, riskPerTrade, cachePresent,
                cachedLossCooldown, cachedMinTradeWait, smaWeight, rsiWeight,
                volatilityWeight, maxOffsetRatio), mapCount);
    }

    private static int capacityFor(int count) {
        if (count < 3) return 4;
        return (int) Math.min(Integer.MAX_VALUE - 8L, (long) count * 4L / 3L + 1L);
    }

    private static void requireSupportedSnapshot(CareerRetailCoreOwnerSnapshot snapshot) {
        CareerRetailCoreOwnerSnapshot.CaptureIdentity identity = snapshot.captureIdentity();
        if (snapshot.ownerKind() != CareerRetailCoreOwnerSnapshot.OwnerKind.CAREER_RETAIL_CORE
                || !CareerRetailCoreOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.revision() != CareerRetailCoreOwnerSnapshot.REVISION
                || snapshot.capability() != CareerRetailCoreOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerRetailCoreOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN
                || snapshot.stateCoverage()
                        != CareerRetailCoreOwnerSnapshot.StateCoverage.INCOMPLETE
                || identity.origin() != CareerRetailCoreOwnerSnapshot.Origin.TRUSTED_FACTORY
                || identity.phase() != CareerTradingPhase.AFTER_MARKET
                || identity.tradingTicksCompleted() != 1_200
                || snapshot.actorSlots().size() != ACTOR_SLOTS) {
            throw new IllegalArgumentException("Career retail owner scope is unsupported");
        }
        int totalOrderTicks = 0;
        for (CareerRetailCoreOwnerSnapshot.ActorSlot slot : snapshot.actorSlots()) {
            CareerRetailCoreOwnerSnapshot.ActorState state = slot.state();
            totalOrderTicks = Math.addExact(totalOrderTicks, state.botOrderTicks().size());
            if (totalOrderTicks > MAX_TOTAL_BOT_ORDER_TICKS) {
                throw new IllegalArgumentException(
                        "Career retail order tick count exceeds the limit");
            }
            requireSupportedActorState(state, identity.simulationTick());
        }
    }

    private static void requireSupportedActorState(
            CareerRetailCoreOwnerSnapshot.ActorState state, int simulationTick) {
        if (simulationTick < 0 || state.botOrderTicks().size() > MAX_TOTAL_BOT_ORDER_TICKS) {
            throw new IllegalArgumentException("Career retail actor state exceeds its bounds");
        }
        for (Map.Entry<String, Integer> entry : state.botOrderTicks().entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()
                    || entry.getValue() == null || entry.getValue() < 0
                    || entry.getValue() > simulationTick) {
                throw new IllegalArgumentException("Career retail order tick is invalid");
            }
        }
    }

    private static void writeIdentity(DataOutputStream output,
            CareerRetailCoreOwnerSnapshot.CaptureIdentity identity) throws IOException {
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

    private static CareerRetailCoreOwnerSnapshot.CaptureIdentity readIdentity(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerRetailCoreOwnerSnapshot.CaptureIdentity(
                new CareerId(new UUID(input.readLong(), input.readLong())), input.readLong(),
                readEnum(input, CareerRetailCoreOwnerSnapshot.Origin.class, budget),
                input.readInt(), readEnum(input, CareerTradingPhase.class, budget), input.readInt(),
                input.readLong(), input.readInt(), readText(input, budget));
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
            throw new IllegalArgumentException("Career retail enum is unsupported", unknown);
        }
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
            throw new IllegalArgumentException("Career retail text is malformed", malformed);
        }
        if (bytes.length == 0 || bytes.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException("Career retail text length is invalid");
        }
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length <= 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career retail text length is invalid");
        }
        budget.consume(64L + 2L * length);
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career retail text is malformed", malformed);
        }
    }

    private static void writeDouble(DataOutputStream output, double value) throws IOException {
        output.writeLong(Double.doubleToRawLongBits(value));
    }

    private static double readDouble(DataInputStream input) throws IOException {
        return Double.longBitsToDouble(input.readLong());
    }

    private static void writeNullableDouble(DataOutputStream output, Double value)
            throws IOException {
        output.writeBoolean(value != null);
        if (value != null) writeDouble(output, value);
    }

    private static Double readNullableDouble(DataInputStream input) throws IOException {
        return readBoolean(input) ? readDouble(input) : null;
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) throw new IllegalArgumentException("Career retail boolean is malformed");
        return value == 1;
    }

    private record DecodedActorState(CareerRetailCoreOwnerSnapshot.ActorState state,
            int botOrderTicksCount) { }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException("Career retail decoded content exceeds limit");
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
                throw new IllegalArgumentException("Career retail payload exceeds limit");
            }
        }
    }
}
