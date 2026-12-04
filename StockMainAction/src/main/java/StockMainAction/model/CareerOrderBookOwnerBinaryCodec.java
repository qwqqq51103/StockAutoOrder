package StockMainAction.model;

import StockMainAction.model.core.MatchingMode;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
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

/** Explicit bounded binary schema for the active Career OrderBook owner. */
final class CareerOrderBookOwnerBinaryCodec {
    private static final int MAGIC = 0x434F4231; // COB1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 256L * 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 256;
    private static final int MIN_ORDER_BYTES = 60;
    private static final int MIN_PRICE_LEVEL_BYTES = 12 + MIN_ORDER_BYTES;
    private static final long ESTIMATED_ORDER_BYTES = 256;
    private static final long ESTIMATED_PRICE_LEVEL_BYTES = 64;

    private CareerOrderBookOwnerBinaryCodec() { }

    static byte[] encode(CareerOrderBookOwnerSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupportedSnapshot(snapshot);
        try {
            BoundedByteArrayOutputStream buffer = new BoundedByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                output.writeInt(MAGIC);
                output.writeInt(SCHEMA_REVISION);
                writeText(output, snapshot.producerKind());
                writeText(output, snapshot.producerInstance());
                output.writeInt(snapshot.revision());
                writeText(output, snapshot.capability().name());
                writeCareerId(output, snapshot.careerId());
                output.writeLong(snapshot.generation());
                output.writeInt(snapshot.day());
                writeText(output, snapshot.phase().name());
                output.writeInt(snapshot.tradingTicksCompleted());
                output.writeLong(snapshot.phaseEpoch());
                output.writeInt(snapshot.simulationTick());
                writeText(output, snapshot.matchingMode().name());
                writeDouble(output, snapshot.maxMarketSlippageRatio());
                output.writeLong(snapshot.lastAllocatedOrderSequence());
                writePriceLevels(output, snapshot.buyLevels());
                writePriceLevels(output, snapshot.sellLevels());
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory Career OrderBook encode failed", impossible);
        }
    }

    static CareerOrderBookOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career OrderBook payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career OrderBook schema is unsupported");
            }
            String producerKind = readText(input, budget);
            String producerInstance = readText(input, budget);
            int revision = input.readInt();
            CareerOrderBookOwnerSnapshot.CapabilityState capability = readEnum(input,
                    CareerOrderBookOwnerSnapshot.CapabilityState.class, budget);
            CareerId careerId = readCareerId(input);
            long generation = input.readLong();
            int day = input.readInt();
            CareerTradingPhase phase = readEnum(input, CareerTradingPhase.class, budget);
            int ticks = input.readInt();
            long phaseEpoch = input.readLong();
            int simulationTick = input.readInt();
            MatchingMode matchingMode = readEnum(input, MatchingMode.class, budget);
            double maxMarketSlippageRatio = readDouble(input);
            long lastAllocatedOrderSequence = input.readLong();
            List<CareerOrderBookOwnerSnapshot.PriceLevel> buyLevels =
                    readPriceLevels(input, budget);
            List<CareerOrderBookOwnerSnapshot.PriceLevel> sellLevels =
                    readPriceLevels(input, budget);
            if (input.available() != 0) {
                throw new IllegalArgumentException("Career OrderBook payload has trailing bytes");
            }
            if (!CareerOrderBookOwnerSnapshot.PRODUCER_KIND.equals(producerKind)
                    || !CareerOrderBookOwnerSnapshot.PRODUCER_INSTANCE.equals(producerInstance)
                    || revision != CareerOrderBookOwnerSnapshot.REVISION
                    || capability != CareerOrderBookOwnerSnapshot.CapabilityState.PRESENT) {
                throw new IllegalArgumentException("Career OrderBook owner identity is unsupported");
            }
            return CareerOrderBookOwnerSnapshot.fromDecodedState(careerId, generation, day,
                    phase, ticks, phaseEpoch, simulationTick, matchingMode,
                    maxMarketSlippageRatio, lastAllocatedOrderSequence, buyLevels, sellLevels);
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career OrderBook payload is malformed", failure);
        }
    }

    static CareerOrderBookOwnerSnapshot roundTrip(CareerOrderBookOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerOrderBookOwnerSnapshot left,
            CareerOrderBookOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void requireSupportedSnapshot(CareerOrderBookOwnerSnapshot snapshot) {
        if (!CareerOrderBookOwnerSnapshot.PRODUCER_KIND.equals(snapshot.producerKind())
                || !CareerOrderBookOwnerSnapshot.PRODUCER_INSTANCE
                        .equals(snapshot.producerInstance())
                || snapshot.revision() != CareerOrderBookOwnerSnapshot.REVISION
                || snapshot.capability()
                        != CareerOrderBookOwnerSnapshot.CapabilityState.PRESENT) {
            throw new IllegalArgumentException("Career OrderBook owner identity is unsupported");
        }
    }

    private static void writePriceLevels(DataOutputStream output,
            List<CareerOrderBookOwnerSnapshot.PriceLevel> levels) throws IOException {
        output.writeInt(levels.size());
        for (CareerOrderBookOwnerSnapshot.PriceLevel level : levels) {
            writeDouble(output, level.price());
            output.writeInt(level.orders().size());
            for (CareerOrderBookOwnerSnapshot.WorkingOrder order : level.orders()) {
                writeText(output, order.orderId());
                writeText(output, order.participantInstanceId());
                writeText(output, order.side().name());
                writeText(output, order.orderType().name());
                writeDouble(output, order.price());
                output.writeInt(order.originalQuantity());
                output.writeInt(order.remainingQuantity());
                writeText(output, order.status().name());
                output.writeLong(order.sequence());
                output.writeLong(order.timestamp());
                output.writeLong(order.logicalPlacementTick());
                output.writeBoolean(order.simulation());
            }
        }
    }

    private static List<CareerOrderBookOwnerSnapshot.PriceLevel> readPriceLevels(
            DataInputStream input, DecodeBudget budget) throws IOException {
        int levelCount = input.readInt();
        if (levelCount < 0 || levelCount > input.available() / MIN_PRICE_LEVEL_BYTES) {
            throw new IllegalArgumentException("Career OrderBook price-level count is invalid");
        }
        List<CareerOrderBookOwnerSnapshot.PriceLevel> levels = new ArrayList<>();
        for (int levelIndex = 0; levelIndex < levelCount; levelIndex++) {
            budget.consume(ESTIMATED_PRICE_LEVEL_BYTES);
            double price = readDouble(input);
            int orderCount = input.readInt();
            if (orderCount <= 0 || orderCount > input.available() / MIN_ORDER_BYTES) {
                throw new IllegalArgumentException("Career OrderBook level order count is invalid");
            }
            budget.consume(Math.multiplyExact(ESTIMATED_ORDER_BYTES, (long) orderCount));
            List<CareerOrderBookOwnerSnapshot.WorkingOrder> orders = new ArrayList<>();
            for (int orderIndex = 0; orderIndex < orderCount; orderIndex++) {
                String orderId = readText(input, budget);
                String participantId = readText(input, budget);
                OrderSide side = readEnum(input, OrderSide.class, budget);
                OrderType orderType = readEnum(input, OrderType.class, budget);
                double orderPrice = readDouble(input);
                int originalQuantity = input.readInt();
                int remainingQuantity = input.readInt();
                OrderStatus status = readEnum(input, OrderStatus.class, budget);
                long sequence = input.readLong();
                long timestamp = input.readLong();
                long logicalPlacementTick = input.readLong();
                boolean simulation = readBoolean(input);
                orders.add(new CareerOrderBookOwnerSnapshot.WorkingOrder(orderId,
                        participantId, side, orderType, orderPrice, originalQuantity,
                        remainingQuantity, status, sequence, timestamp,
                        logicalPlacementTick, simulation));
            }
            levels.add(new CareerOrderBookOwnerSnapshot.PriceLevel(price, orders));
        }
        return List.copyOf(levels);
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

    private static void writeText(DataOutputStream output, String value) throws IOException {
        byte[] bytes = Objects.requireNonNull(value, "value").getBytes(StandardCharsets.UTF_8);
        if (bytes.length == 0 || bytes.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException("Career OrderBook text field length is invalid");
        }
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length <= 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career OrderBook text length is invalid");
        }
        budget.consume(64L + 2L * length);
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career OrderBook text is malformed", malformed);
        }
    }

    private static <T extends Enum<T>> T readEnum(DataInputStream input, Class<T> enumType,
            DecodeBudget budget) throws IOException {
        String value = readText(input, budget);
        try {
            return Enum.valueOf(enumType, value);
        } catch (IllegalArgumentException unknown) {
            throw new IllegalArgumentException("Career OrderBook enum is unsupported", unknown);
        }
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) throw new IllegalArgumentException("Career OrderBook boolean is malformed");
        return value == 1;
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException("Career OrderBook decoded content exceeds limit");
            }
            remaining -= bytes;
        }
    }

    private static final class BoundedByteArrayOutputStream extends ByteArrayOutputStream {
        private BoundedByteArrayOutputStream() {
            super(16 * 1024);
        }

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
                throw new IllegalArgumentException("Career OrderBook payload exceeds limit");
            }
        }
    }
}
