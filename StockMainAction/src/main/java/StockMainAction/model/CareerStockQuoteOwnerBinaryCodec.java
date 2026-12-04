package StockMainAction.model;

import StockMainAction.model.core.StockSnapshot;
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

/** Explicit bounded binary schema for the current Career stock quote owner. */
final class CareerStockQuoteOwnerBinaryCodec {
    private static final int MAGIC = 0x43535131; // CSQ1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_ENCODED_BYTES = 1 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 256L * 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 512;

    private CareerStockQuoteOwnerBinaryCodec() { }

    static byte[] encode(CareerStockQuoteOwnerSnapshot snapshot) {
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
                writeEnum(output, snapshot.historyCoverage());
                CareerStockQuoteOwnerSnapshot.CaptureIdentity identity =
                        snapshot.captureIdentity();
                writeCareerId(output, identity.careerId());
                output.writeLong(identity.generation());
                output.writeInt(identity.day());
                writeEnum(output, identity.phase());
                output.writeInt(identity.tradingTicksCompleted());
                output.writeLong(identity.phaseEpoch());
                output.writeLong(identity.simulationTick());
                writeText(output, identity.symbol());
                StockSnapshot stock = snapshot.stockSnapshot();
                writeText(output, stock.name());
                writeDouble(output, stock.price());
                writeDouble(output, stock.previousPrice());
                output.writeInt(stock.volume());
                output.writeInt(snapshot.lastTradeVolume());
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory Career stock-quote encode failed", impossible);
        }
    }

    static CareerStockQuoteOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career stock-quote payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career stock-quote schema is unsupported");
            }
            CareerStockQuoteOwnerSnapshot.OwnerKind ownerKind = readEnum(input,
                    CareerStockQuoteOwnerSnapshot.OwnerKind.class, budget);
            String instanceId = readText(input, budget);
            int revision = input.readInt();
            CareerStockQuoteOwnerSnapshot.Capability capability = readEnum(input,
                    CareerStockQuoteOwnerSnapshot.Capability.class, budget);
            CareerStockQuoteOwnerSnapshot.ProductionContinuity continuity = readEnum(input,
                    CareerStockQuoteOwnerSnapshot.ProductionContinuity.class, budget);
            CareerStockQuoteOwnerSnapshot.HistoryCoverage history = readEnum(input,
                    CareerStockQuoteOwnerSnapshot.HistoryCoverage.class, budget);
            CareerStockQuoteOwnerSnapshot.CaptureIdentity identity =
                    new CareerStockQuoteOwnerSnapshot.CaptureIdentity(readCareerId(input),
                            input.readLong(), input.readInt(), readEnum(input,
                                    CareerTradingPhase.class, budget), input.readInt(),
                            input.readLong(), input.readLong(), readText(input, budget));
            StockSnapshot stock = new StockSnapshot(readText(input, budget), readDouble(input),
                    readDouble(input), input.readInt());
            int lastTradeVolume = input.readInt();
            if (input.available() != 0) {
                throw new IllegalArgumentException("Career stock-quote payload has trailing bytes");
            }
            if (ownerKind != CareerStockQuoteOwnerSnapshot.OwnerKind.CAREER_STOCK_QUOTE
                    || !CareerStockQuoteOwnerSnapshot.STABLE_INSTANCE_ID.equals(instanceId)
                    || revision != CareerStockQuoteOwnerSnapshot.REVISION
                    || capability != CareerStockQuoteOwnerSnapshot.Capability.PRESENT
                    || continuity != CareerStockQuoteOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN
                    || history != CareerStockQuoteOwnerSnapshot.HistoryCoverage.INCOMPLETE) {
                throw new IllegalArgumentException("Career stock-quote owner is unsupported");
            }
            CareerStockQuoteOwnerSnapshot snapshot =
                    new CareerStockQuoteOwnerSnapshot(identity, stock, lastTradeVolume);
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career stock-quote payload is malformed", failure);
        }
    }

    static CareerStockQuoteOwnerSnapshot roundTrip(CareerStockQuoteOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerStockQuoteOwnerSnapshot left,
            CareerStockQuoteOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void requireSupportedSnapshot(CareerStockQuoteOwnerSnapshot snapshot) {
        if (snapshot.ownerKind() != CareerStockQuoteOwnerSnapshot.OwnerKind.CAREER_STOCK_QUOTE
                || !CareerStockQuoteOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.revision() != CareerStockQuoteOwnerSnapshot.REVISION
                || snapshot.capability() != CareerStockQuoteOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerStockQuoteOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN
                || snapshot.historyCoverage()
                        != CareerStockQuoteOwnerSnapshot.HistoryCoverage.INCOMPLETE) {
            throw new IllegalArgumentException("Career stock-quote owner metadata is unsupported");
        }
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
            throw new IllegalArgumentException("Career stock-quote enum is unsupported", unknown);
        }
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        try {
            ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(java.nio.CharBuffer.wrap(Objects.requireNonNull(value, "text")));
            if (encoded.remaining() == 0 || encoded.remaining() > MAX_TEXT_BYTES) {
                throw new IllegalArgumentException("Career stock-quote text length is invalid");
            }
            byte[] bytes = new byte[encoded.remaining()];
            encoded.get(bytes);
            output.writeInt(bytes.length);
            output.write(bytes);
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career stock-quote text is malformed", malformed);
        }
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length <= 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career stock-quote text length is invalid");
        }
        budget.consume(64L + 2L * length);
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career stock-quote text is malformed", malformed);
        }
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException("Career stock-quote decoded content exceeds limit");
            }
            remaining -= bytes;
        }
    }

    private static final class BoundedByteArrayOutputStream extends ByteArrayOutputStream {
        private BoundedByteArrayOutputStream() { super(512); }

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
                throw new IllegalArgumentException("Career stock-quote payload exceeds limit");
            }
        }
    }
}
