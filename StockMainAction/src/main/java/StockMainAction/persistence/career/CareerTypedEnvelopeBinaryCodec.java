package StockMainAction.persistence.career;

import StockMainAction.application.formal.CareerCollapseOutcome;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.game.CareerId;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Bounded binary frame for the fixed Career typed-envelope owner manifest. */
public final class CareerTypedEnvelopeBinaryCodec {
    private static final int MAGIC = 0x43415245;
    private static final int MAX_OWNER_KEY_BYTES = 256;
    private static final int MAX_SYMBOL_BYTES = 128;

    private CareerTypedEnvelopeBinaryCodec() { }

    public static byte[] encode(CareerTypedEnvelope envelope) {
        if (envelope == null) {
            throw new IllegalArgumentException("Career envelope is required");
        }
        BoundedByteArrayOutputStream buffer = new BoundedByteArrayOutputStream(
                CareerTypedEnvelope.MAX_ENCODED_BYTES);
        try (DataOutputStream output = new DataOutputStream(buffer)) {
            writeEnvelope(output, envelope);
            output.flush();
            return buffer.toByteArray();
        } catch (IOException failure) {
            throw new IllegalArgumentException("Career envelope encoding failed", failure);
        }
    }

    public static boolean hasSameEncoding(CareerTypedEnvelope envelope, byte[] expected) {
        if (envelope == null) {
            throw new IllegalArgumentException("Career envelope is required");
        }
        BoundedComparisonOutputStream comparison = new BoundedComparisonOutputStream(
                expected, CareerTypedEnvelope.MAX_ENCODED_BYTES);
        try (DataOutputStream output = new DataOutputStream(comparison)) {
            writeEnvelope(output, envelope);
            output.flush();
            return comparison.matches();
        } catch (IOException failure) {
            throw new IllegalStateException(
                    "In-memory Career envelope comparison failed", failure);
        }
    }

    private static void writeEnvelope(DataOutputStream output, CareerTypedEnvelope envelope)
            throws IOException {
        CareerTypedEnvelope.CaptureStamp stamp = envelope.captureStamp();
        output.writeInt(MAGIC);
        output.writeInt(CareerTypedEnvelope.REVISION);
        output.writeLong(stamp.careerId().getMostSignificantBits());
        output.writeLong(stamp.careerId().getLeastSignificantBits());
        output.writeLong(stamp.generation());
        output.writeInt(stamp.day());
        writeString(output, stamp.phase().name(), MAX_SYMBOL_BYTES);
        output.writeInt(stamp.tradingTicksCompleted());
        output.writeLong(stamp.phaseEpoch());
        output.writeLong(stamp.simulationTick());
        writeString(output, stamp.symbol(), MAX_SYMBOL_BYTES);
        CareerTypedEnvelope.BootstrapMetadata bootstrap = envelope.bootstrapMetadata();
        CareerTypedEnvelope.BootstrapStamp bootstrapStamp = bootstrap.bootstrapStamp();
        output.writeLong(bootstrap.randomSeedReference());
        output.writeLong(bootstrapStamp.careerId().getMostSignificantBits());
        output.writeLong(bootstrapStamp.careerId().getLeastSignificantBits());
        output.writeLong(bootstrapStamp.generation());
        output.writeInt(bootstrapStamp.day());
        writeString(output, bootstrapStamp.phase().name(), MAX_SYMBOL_BYTES);
        output.writeInt(bootstrapStamp.tradingTicksCompleted());
        output.writeLong(bootstrapStamp.phaseEpoch());
        output.writeLong(bootstrapStamp.simulationTick());
        writeString(output, bootstrapStamp.symbol(), MAX_SYMBOL_BYTES);
        output.writeByte(bootstrap.eventFactsSourceClosed() ? 1 : 0);
        writeTerminalSection(output, envelope.terminalSection());
        output.writeInt(envelope.owners().size());
        for (CareerTypedEnvelope.OwnerPayload owner : envelope.owners()) {
            writeString(output, owner.ownerKey(), MAX_OWNER_KEY_BYTES);
            output.writeInt(owner.codecRevision());
            byte[] ownerBytes = owner.payloadForCodec();
            output.writeInt(ownerBytes.length);
            output.write(ownerBytes);
        }
    }

    public static CareerTypedEnvelope decode(byte[] encoded) {
        if (encoded == null || encoded.length == 0
                || encoded.length > CareerTypedEnvelope.MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career envelope encoded size is invalid");
        }
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != CareerTypedEnvelope.REVISION) {
                throw new IllegalArgumentException("Career envelope revision is unsupported");
            }
            UUID careerId = new UUID(input.readLong(), input.readLong());
            long generation = input.readLong();
            int day = input.readInt();
            CareerTradingPhase phase = CareerTradingPhase.valueOf(
                    readString(input, MAX_SYMBOL_BYTES, encoded.length));
            int tradingTicksCompleted = input.readInt();
            long phaseEpoch = input.readLong();
            long simulationTick = input.readLong();
            String symbol = readString(input, MAX_SYMBOL_BYTES, encoded.length);
            CareerTypedEnvelope.CaptureStamp stamp = new CareerTypedEnvelope.CaptureStamp(
                    careerId, generation, day, phase, tradingTicksCompleted,
                    phaseEpoch, simulationTick, symbol);

            long randomSeedReference = input.readLong();
            UUID bootstrapCareerId = new UUID(input.readLong(), input.readLong());
            long bootstrapGeneration = input.readLong();
            int bootstrapDay = input.readInt();
            CareerTradingPhase bootstrapPhase = CareerTradingPhase.valueOf(
                    readString(input, MAX_SYMBOL_BYTES, encoded.length));
            int bootstrapTradingTicksCompleted = input.readInt();
            long bootstrapPhaseEpoch = input.readLong();
            long bootstrapSimulationTick = input.readLong();
            String bootstrapSymbol = readString(input, MAX_SYMBOL_BYTES, encoded.length);
            int eventFactsRoute = input.readUnsignedByte();
            if (eventFactsRoute != 0 && eventFactsRoute != 1) {
                throw new IllegalArgumentException(
                        "Career EventFacts route state is invalid");
            }
            CareerTypedEnvelope.TerminalSection terminalSection = readTerminalSection(input,
                    encoded.length);
            CareerTypedEnvelope.BootstrapMetadata bootstrapMetadata =
                    new CareerTypedEnvelope.BootstrapMetadata(randomSeedReference,
                            new CareerTypedEnvelope.BootstrapStamp(bootstrapCareerId,
                                    bootstrapGeneration, bootstrapDay, bootstrapPhase,
                                    bootstrapTradingTicksCompleted, bootstrapPhaseEpoch,
                                    bootstrapSimulationTick, bootstrapSymbol),
                            eventFactsRoute == 1);
            if (!bootstrapCareerId.equals(careerId) || bootstrapGeneration != generation
                    || !bootstrapSymbol.equals(symbol)) {
                throw new IllegalArgumentException(
                        "Career envelope bootstrap metadata differs from capture stamp");
            }

            int ownerCount = input.readInt();
            if (ownerCount != CareerTypedEnvelope.REQUIRED_OWNER_KEYS.size()) {
                throw new IllegalArgumentException("Career envelope owner count is invalid");
            }
            List<CareerTypedEnvelope.OwnerPayload> owners = new ArrayList<>(ownerCount);
            long decodedPayloadBudget = 0L;
            for (int i = 0; i < ownerCount; i++) {
                String ownerKey = readString(input, MAX_OWNER_KEY_BYTES, encoded.length);
                int codecRevision = input.readInt();
                if (!CareerTypedEnvelope.REQUIRED_OWNER_KEYS.get(i).equals(ownerKey)
                        || codecRevision != CareerTypedEnvelope.expectedCodecRevision(i)) {
                    throw new IllegalArgumentException(
                            "Career envelope owner identity or revision is unsupported");
                }
                int payloadLength = input.readInt();
                if (payloadLength <= 0 || payloadLength > CareerTypedEnvelope.MAX_ENCODED_BYTES
                        || payloadLength > input.available()) {
                    throw new IllegalArgumentException(
                            "Career envelope owner payload length is invalid");
                }
                decodedPayloadBudget = Math.addExact(decodedPayloadBudget,
                        Math.addExact(payloadLength, ownerKey.length() * 2L + 32L));
                if (decodedPayloadBudget > CareerTypedEnvelope.MAX_DECODED_BYTES) {
                    throw new IllegalArgumentException(
                            "Career envelope decoded payload budget is exceeded");
                }
                byte[] ownerBytes = input.readNBytes(payloadLength);
                Object decodedOwner = CareerTypedOwnerCodecRegistry.decodeAndValidate(
                        i, codecRevision, ownerBytes);
                owners.add(CareerTypedEnvelope.OwnerPayload.takeOwnership(
                        ownerKey, codecRevision, ownerBytes, decodedOwner));
            }
            if (input.read() != -1) {
                throw new IllegalArgumentException("Career envelope has trailing data");
            }
            return new CareerTypedEnvelope(stamp, bootstrapMetadata, terminalSection, owners);
        } catch (IOException | ArithmeticException failure) {
            throw new IllegalArgumentException("Career envelope decoding failed", failure);
        }
    }

    private static void writeTerminalSection(DataOutputStream output,
            CareerTypedEnvelope.TerminalSection section) throws IOException {
        output.writeInt(CareerTypedEnvelope.TERMINAL_SECTION_REVISION);
        output.writeByte(section.state()
                == CareerTypedEnvelope.TerminalSection.State.OPEN ? 1 : 2);
        if (section.state() == CareerTypedEnvelope.TerminalSection.State.COLLAPSED) {
            var outcome = section.collapseOutcome();
            output.writeLong(outcome.careerId().value().getMostSignificantBits());
            output.writeLong(outcome.careerId().value().getLeastSignificantBits());
            output.writeLong(outcome.generation());
            output.writeInt(outcome.day());
            output.writeInt(outcome.simulationTick());
            output.writeLong(Double.doubleToRawLongBits(outcome.portfolioValue()));
            writeString(output, outcome.status().name(), MAX_SYMBOL_BYTES);
        }
    }

    private static CareerTypedEnvelope.TerminalSection readTerminalSection(
            DataInputStream input, int totalBytes) throws IOException {
        if (input.readInt() != CareerTypedEnvelope.TERMINAL_SECTION_REVISION) {
            throw new IllegalArgumentException(
                    "Career terminal section revision is unsupported");
        }
        int state = input.readUnsignedByte();
        if (state == 1) return CareerTypedEnvelope.TerminalSection.open();
        if (state != 2) {
            throw new IllegalArgumentException("Career terminal state is unsupported");
        }
        var outcomeCareerId = new CareerId(new UUID(input.readLong(), input.readLong()));
        long outcomeGeneration = input.readLong();
        int outcomeDay = input.readInt();
        int outcomeSimulationTick = input.readInt();
        double outcomePortfolioValue = Double.longBitsToDouble(input.readLong());
        CareerCollapseOutcome.Status outcomeStatus = CareerCollapseOutcome.Status.valueOf(
                readString(input, MAX_SYMBOL_BYTES, totalBytes));
        CareerCollapseOutcome outcome = new CareerCollapseOutcome(outcomeCareerId,
                outcomeGeneration, outcomeDay, outcomeSimulationTick,
                outcomePortfolioValue, outcomeStatus);
        return CareerTypedEnvelope.TerminalSection.collapsed(outcome);
    }

    private static void writeString(DataOutputStream output, String value, int maxBytes)
            throws IOException {
        byte[] encoded;
        try {
            ByteBuffer bytes = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(CharBuffer.wrap(value));
            encoded = new byte[bytes.remaining()];
            bytes.get(encoded);
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career envelope string is not valid UTF-8", malformed);
        }
        if (encoded.length > maxBytes) {
            throw new IllegalArgumentException("Career envelope string exceeds its bound");
        }
        output.writeInt(encoded.length);
        output.write(encoded);
    }

    private static String readString(DataInputStream input, int maxBytes, int totalBytes)
            throws IOException {
        int length = input.readInt();
        if (length < 0 || length > maxBytes || length > input.available()
                || length > totalBytes) {
            throw new IllegalArgumentException("Career envelope string length is invalid");
        }
        ByteBuffer bytes = ByteBuffer.wrap(input.readNBytes(length));
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(bytes).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career envelope contains malformed UTF-8", malformed);
        }
    }

    private static final class BoundedByteArrayOutputStream extends ByteArrayOutputStream {
        private final int maximumBytes;

        private BoundedByteArrayOutputStream(int maximumBytes) {
            super(8192);
            this.maximumBytes = maximumBytes;
        }

        @Override
        public synchronized void write(int value) {
            ensureCapacityFor(1);
            super.write(value);
        }

        @Override
        public synchronized void write(byte[] bytes, int offset, int length) {
            if (bytes == null) {
                throw new NullPointerException("bytes");
            }
            if (offset < 0 || length < 0 || length > bytes.length - offset) {
                throw new IndexOutOfBoundsException();
            }
            ensureCapacityFor(length);
            super.write(bytes, offset, length);
        }

        private void ensureCapacityFor(int additional) {
            if (additional < 0 || count > maximumBytes - additional) {
                throw new IllegalArgumentException("Career envelope exceeds encoded-size budget");
            }
        }
    }

    private static final class BoundedComparisonOutputStream extends OutputStream {
        private final byte[] expected;
        private final int maximumBytes;
        private int count;
        private boolean equal = true;

        private BoundedComparisonOutputStream(byte[] expected, int maximumBytes) {
            this.expected = expected == null ? new byte[0] : expected;
            this.maximumBytes = maximumBytes;
        }

        @Override
        public void write(int value) {
            ensureCapacityFor(1);
            if (equal && (count >= expected.length || (byte) value != expected[count])) {
                equal = false;
            }
            count++;
        }

        @Override
        public void write(byte[] bytes, int offset, int length) {
            if (bytes == null) {
                throw new NullPointerException("bytes");
            }
            if (offset < 0 || length < 0 || length > bytes.length - offset) {
                throw new IndexOutOfBoundsException();
            }
            ensureCapacityFor(length);
            if (equal) {
                if (length > expected.length - count
                        || Arrays.mismatch(expected, count, count + length,
                                bytes, offset, offset + length) >= 0) {
                    equal = false;
                }
            }
            count += length;
        }

        private boolean matches() {
            return equal && count == expected.length;
        }

        private void ensureCapacityFor(int additional) {
            if (additional < 0 || count > maximumBytes - additional) {
                throw new IllegalArgumentException(
                        "Career envelope exceeds encoded-size budget");
            }
        }
    }
}
