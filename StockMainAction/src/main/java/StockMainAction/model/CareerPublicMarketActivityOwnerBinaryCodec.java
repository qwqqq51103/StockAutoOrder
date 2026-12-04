package StockMainAction.model;

import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.PublicMarketActivityEvent;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.persistence.session.GameSessionRuntime;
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

/** Explicit bounded revision-1 schema for the Career public-activity journal owner. */
public final class CareerPublicMarketActivityOwnerBinaryCodec {
    private static final int MAGIC = 0x43504131; // CPA1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_EVENTS = 256;
    private static final int MAX_TEXT_BYTES = 128;
    private static final int MAX_ENCODED_BYTES = 64 * 1024;
    private static final long MAX_DECODED_BYTES = 128 * 1024;

    private CareerPublicMarketActivityOwnerBinaryCodec() { }

    public static byte[] encode(CareerPublicMarketActivityOwnerSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupportedSnapshot(snapshot);
        try {
            BoundedOutput buffer = new BoundedOutput();
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                output.writeInt(MAGIC);
                output.writeInt(SCHEMA_REVISION);
                writeText(output, snapshot.producerKind());
                writeText(output, snapshot.producerInstance());
                output.writeInt(snapshot.revision());
                writeEnum(output, snapshot.capability());
                UUID id = snapshot.careerId().value();
                output.writeLong(id.getMostSignificantBits());
                output.writeLong(id.getLeastSignificantBits());
                output.writeLong(snapshot.generation());
                output.writeInt(snapshot.day());
                writeEnum(output, snapshot.phase());
                output.writeInt(snapshot.tradingTicksCompleted());
                output.writeLong(snapshot.phaseEpoch());
                output.writeInt(snapshot.simulationTick());
                output.writeInt(snapshot.events().size());
                for (PublicMarketActivityEvent event : snapshot.events()) {
                    output.writeLong(event.logicalTick());
                    output.writeLong(event.sequence());
                    writeEnum(output, event.kind());
                    writeEnum(output, event.side());
                    output.writeLong(Double.doubleToRawLongBits(event.price()));
                    output.writeLong(event.quantity());
                }
                output.writeLong(snapshot.latestSequence());
                output.writeLong(snapshot.droppedEventCount());
                output.writeLong(snapshot.lastDroppedTick());
                output.writeLong(snapshot.lastRecordedTick());
                output.writeLong(snapshot.earliestCompleteTick());
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory Career activity encode failed", impossible);
        }
    }

    public static CareerPublicMarketActivityOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career activity payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career activity schema is unsupported");
            }
            String producerKind = readText(input, budget);
            String producerInstance = readText(input, budget);
            int revision = input.readInt();
            CareerPublicMarketActivityOwnerSnapshot.CapabilityState capability = readEnum(
                    input, CareerPublicMarketActivityOwnerSnapshot.CapabilityState.class, budget);
            CareerId careerId = new CareerId(new UUID(input.readLong(), input.readLong()));
            long generation = input.readLong();
            int day = input.readInt();
            CareerTradingPhase phase = readEnum(input, CareerTradingPhase.class, budget);
            int ticks = input.readInt();
            long phaseEpoch = input.readLong();
            int simulationTick = input.readInt();
            int eventCount = input.readInt();
            if (eventCount < 0 || eventCount > MAX_EVENTS || eventCount > input.available() / 32) {
                throw new IllegalArgumentException("Career activity event count is invalid");
            }
            budget.consume((long) eventCount * 64L);
            List<PublicMarketActivityEvent> events = new ArrayList<>(eventCount);
            for (int index = 0; index < eventCount; index++) {
                events.add(new PublicMarketActivityEvent(input.readLong(), input.readLong(),
                        readEnum(input, PublicMarketActivityEvent.Kind.class, budget),
                        readEnum(input, OrderSide.class, budget),
                        Double.longBitsToDouble(input.readLong()), input.readLong()));
            }
            long latestSequence = input.readLong();
            long droppedEventCount = input.readLong();
            long lastDroppedTick = input.readLong();
            long lastRecordedTick = input.readLong();
            long earliestCompleteTick = input.readLong();
            if (input.read() != -1) {
                throw new IllegalArgumentException("Career activity payload has trailing bytes");
            }
            CareerPublicMarketActivityOwnerSnapshot snapshot =
                    CareerPublicMarketActivityOwnerSnapshot.decodedFrom(
                            new GameSessionRuntime.CareerPublicMarketActivityCapturePermit
                                    .CaptureIdentity(careerId, generation, day, phase, ticks,
                                            phaseEpoch, simulationTick),
                            events, latestSequence, droppedEventCount, lastDroppedTick,
                            lastRecordedTick, earliestCompleteTick);
            if (!"CAREER_PUBLIC_MARKET_ACTIVITY".equals(producerKind)
                    || !"ORDER_BOOK:PRIMARY".equals(producerInstance)
                    || revision != 1
                    || capability
                            != CareerPublicMarketActivityOwnerSnapshot.CapabilityState.PRESENT) {
                throw new IllegalArgumentException("Career activity owner metadata is invalid");
            }
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career activity payload is malformed", failure);
        }
    }

    public static CareerPublicMarketActivityOwnerSnapshot roundTrip(
            CareerPublicMarketActivityOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    public static boolean hasSameEncoding(CareerPublicMarketActivityOwnerSnapshot left,
            CareerPublicMarketActivityOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void requireSupportedSnapshot(CareerPublicMarketActivityOwnerSnapshot snapshot) {
        if (!"CAREER_PUBLIC_MARKET_ACTIVITY".equals(snapshot.producerKind())
                || !"ORDER_BOOK:PRIMARY".equals(snapshot.producerInstance())
                || snapshot.revision() != 1
                || snapshot.capability()
                        != CareerPublicMarketActivityOwnerSnapshot.CapabilityState.PRESENT
                || snapshot.phase() != CareerTradingPhase.AFTER_MARKET
                || snapshot.tradingTicksCompleted() != 1_200
                || snapshot.events().size() > MAX_EVENTS) {
            throw new IllegalArgumentException("Career activity owner scope is unsupported");
        }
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
            throw new IllegalArgumentException("Career activity enum is unsupported", unknown);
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
            throw new IllegalArgumentException("Career activity text is malformed", malformed);
        }
        if (bytes.length == 0 || bytes.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException("Career activity text length is invalid");
        }
        output.writeInt(bytes.length);
        output.write(bytes);
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length <= 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career activity text length is invalid");
        }
        budget.consume(64L + 2L * length);
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career activity text is malformed", malformed);
        }
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException("Career activity decoded content exceeds limit");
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
                throw new IllegalArgumentException("Career activity payload exceeds limit");
            }
        }
    }
}
