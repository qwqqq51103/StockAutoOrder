package StockMainAction.persistence.career;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Objects;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** Standalone QCH1 bounded block transport. It is not connected to a Career owner. */
public final class CareerQch1BoundedContainerCodec {
    private static final int MAGIC = 0x51434831;
    private static final int VERSION = 1;
    private static final int HEADER_BYTES = 20;
    private static final int DIRECTORY_ENTRY_BYTES = 16;
    private static final int BLOCK_HEADER_BYTES = 17;
    private static final int MAX_RAW_BLOCK_BYTES = 65_536;
    private static final int MAX_OUTPUT_SCRATCH_BYTES = MAX_RAW_BLOCK_BYTES + 1;
    private static final int RAW_MODE = 0;
    private static final int DEFLATE_MODE = 1;
    private static final int MAX_RAW_BYTES = CareerTypedEnvelope.MAX_ENCODED_BYTES;
    private static final int MAX_CONTAINER_BYTES = CareerTypedEnvelope.MAX_ENCODED_BYTES;

    private CareerQch1BoundedContainerCodec() { }

    /** Encodes one bounded byte array. Owner capture and live-source writers are out of scope. */
    public static byte[] encode(byte[] raw) {
        Objects.requireNonNull(raw, "raw");
        if (raw.length > MAX_RAW_BYTES) {
            throw new IllegalArgumentException("QCH1 raw input exceeds the size limit");
        }
        int blockCount = raw.length == 0
                ? 0 : Math.addExact((raw.length - 1) / MAX_RAW_BLOCK_BYTES, 1);
        int[] encodedLengths = new int[blockCount];
        int[] checksums = new int[blockCount];
        byte[] modes = new byte[blockCount];
        byte[] scratch = new byte[MAX_OUTPUT_SCRATCH_BYTES];
        CRC32 crc = new CRC32();
        Deflater deflater = newDeflater();
        long bodyBytes = 0L;
        try {
            for (int ordinal = 0; ordinal < blockCount; ordinal++) {
                int rawOffset = Math.multiplyExact(ordinal, MAX_RAW_BLOCK_BYTES);
                int rawLength = Math.min(MAX_RAW_BLOCK_BYTES, raw.length - rawOffset);
                crc.reset();
                crc.update(raw, rawOffset, rawLength);
                checksums[ordinal] = (int) crc.getValue();

                int compressedLength = deflateBlock(deflater, raw, rawOffset,
                        rawLength, scratch, Math.addExact(rawLength, 1));
                boolean compressed = deflater.finished() && compressedLength < rawLength;
                modes[ordinal] = (byte) (compressed ? DEFLATE_MODE : RAW_MODE);
                encodedLengths[ordinal] = compressed ? compressedLength : rawLength;
                bodyBytes = Math.addExact(bodyBytes,
                        Math.addExact(BLOCK_HEADER_BYTES, encodedLengths[ordinal]));
            }
        } finally {
            deflater.end();
            Arrays.fill(scratch, (byte) 0);
        }

        long directoryBytes = Math.multiplyExact((long) blockCount,
                DIRECTORY_ENTRY_BYTES);
        long containerBytes = Math.addExact(HEADER_BYTES,
                Math.addExact(directoryBytes, bodyBytes));
        if (containerBytes > MAX_CONTAINER_BYTES || containerBytes > Integer.MAX_VALUE) {
            Arrays.fill(encodedLengths, 0);
            Arrays.fill(checksums, 0);
            Arrays.fill(modes, (byte) 0);
            throw new IllegalArgumentException("QCH1 encoded container exceeds the size limit");
        }

        byte[] encoded = new byte[Math.toIntExact(containerBytes)];
        ByteBuffer output = ByteBuffer.wrap(encoded).order(ByteOrder.BIG_ENDIAN);
        output.putInt(MAGIC);
        output.putInt(VERSION);
        output.putLong(raw.length);
        output.putInt(blockCount);

        long bodyOffset = 0L;
        for (int ordinal = 0; ordinal < blockCount; ordinal++) {
            long rawStart = Math.multiplyExact((long) ordinal, MAX_RAW_BLOCK_BYTES);
            output.putLong(rawStart);
            output.putLong(bodyOffset);
            bodyOffset = Math.addExact(bodyOffset,
                    Math.addExact(BLOCK_HEADER_BYTES, encodedLengths[ordinal]));
        }

        int bodyStart = output.position();
        scratch = new byte[MAX_OUTPUT_SCRATCH_BYTES];
        deflater = newDeflater();
        try {
            for (int ordinal = 0; ordinal < blockCount; ordinal++) {
                int rawOffset = Math.multiplyExact(ordinal, MAX_RAW_BLOCK_BYTES);
                int rawLength = Math.min(MAX_RAW_BLOCK_BYTES, raw.length - rawOffset);
                int encodedLength = encodedLengths[ordinal];
                byte mode = modes[ordinal];
                output.putInt(ordinal);
                output.putInt(rawLength);
                output.putInt(encodedLength);
                output.put(mode);
                output.putInt(checksums[ordinal]);
                if (mode == RAW_MODE) {
                    output.put(raw, rawOffset, rawLength);
                } else {
                    int compressedLength = deflateBlock(deflater, raw, rawOffset,
                            rawLength, scratch, Math.addExact(rawLength, 1));
                    if (!deflater.finished() || compressedLength != encodedLength) {
                        throw new IllegalStateException(
                                "QCH1 compression changed between bounded passes");
                    }
                    output.put(scratch, 0, compressedLength);
                }
            }
            if (output.position() != encoded.length
                    || output.position() - bodyStart != bodyBytes) {
                throw new IllegalStateException("QCH1 encoded size accounting changed");
            }
            return encoded;
        } catch (RuntimeException | Error failure) {
            Arrays.fill(encoded, (byte) 0);
            throw failure;
        } finally {
            deflater.end();
            Arrays.fill(scratch, (byte) 0);
            Arrays.fill(encodedLengths, 0);
            Arrays.fill(checksums, 0);
            Arrays.fill(modes, (byte) 0);
        }
    }

    /** Decodes and privately retains both the exact input bytes and the logical raw bytes. */
    public static Decoded decode(byte[] container) {
        Objects.requireNonNull(container, "container");
        if (container.length < HEADER_BYTES || container.length > MAX_CONTAINER_BYTES) {
            throw new IllegalArgumentException("QCH1 container length is invalid");
        }
        byte[] ownedContainer = container.clone();
        byte[] raw = null;
        try {
            ByteBuffer input = ByteBuffer.wrap(ownedContainer).order(ByteOrder.BIG_ENDIAN);
            if (input.getInt() != MAGIC || input.getInt() != VERSION) {
                throw new IllegalArgumentException("QCH1 magic or version is unsupported");
            }
            long rawTotal = input.getLong();
            int blockCount = input.getInt();
            if (rawTotal < 0 || rawTotal > MAX_RAW_BYTES || blockCount < 0) {
                throw new IllegalArgumentException("QCH1 raw length or block count is invalid");
            }
            if ((rawTotal == 0L && blockCount != 0)
                    || (rawTotal > 0L && blockCount == 0)) {
                throw new IllegalArgumentException("QCH1 block count differs from raw length");
            }
            long minimumBytes = Math.addExact(HEADER_BYTES,
                    Math.multiplyExact((long) blockCount,
                            DIRECTORY_ENTRY_BYTES + BLOCK_HEADER_BYTES + 1L));
            if (ownedContainer.length < minimumBytes) {
                throw new IllegalArgumentException("QCH1 container is truncated");
            }
            long bodyStartLong = Math.addExact(HEADER_BYTES,
                    Math.multiplyExact((long) blockCount, DIRECTORY_ENTRY_BYTES));
            int bodyStart = Math.toIntExact(bodyStartLong);
            validateStructure(ownedContainer, rawTotal, blockCount, bodyStart);

            raw = new byte[Math.toIntExact(rawTotal)];
            decodeBlocks(ownedContainer, raw, rawTotal, blockCount, bodyStart);
            Decoded decoded = new Decoded(ownedContainer, raw);
            ownedContainer = null;
            raw = null;
            return decoded;
        } catch (IllegalArgumentException invalid) {
            throw invalid;
        } catch (ArithmeticException | java.nio.BufferUnderflowException
                | IndexOutOfBoundsException | DataFormatException malformed) {
            throw new IllegalArgumentException("QCH1 container is malformed", malformed);
        } finally {
            if (ownedContainer != null) Arrays.fill(ownedContainer, (byte) 0);
            if (raw != null) Arrays.fill(raw, (byte) 0);
        }
    }

    private static void validateStructure(byte[] container, long rawTotal,
            int blockCount, int bodyStart) {
        ByteBuffer input = ByteBuffer.wrap(container).order(ByteOrder.BIG_ENDIAN);
        long expectedRawStart = 0L;
        long expectedBodyOffset = 0L;
        for (int ordinal = 0; ordinal < blockCount; ordinal++) {
            int directoryOffset = Math.toIntExact(Math.addExact(HEADER_BYTES,
                    Math.multiplyExact((long) ordinal, DIRECTORY_ENTRY_BYTES)));
            long rawStart = input.getLong(directoryOffset);
            long bodyOffset = input.getLong(directoryOffset + Long.BYTES);
            if (rawStart != expectedRawStart || bodyOffset != expectedBodyOffset) {
                throw new IllegalArgumentException("QCH1 directory has a gap or overlap");
            }
            int blockOffset = Math.toIntExact(Math.addExact(bodyStart, bodyOffset));
            if (blockOffset < bodyStart
                    || blockOffset > container.length - BLOCK_HEADER_BYTES) {
                throw new IllegalArgumentException("QCH1 block header is truncated");
            }
            input.position(blockOffset);
            int storedOrdinal = input.getInt();
            int rawLength = input.getInt();
            int encodedLength = input.getInt();
            int mode = Byte.toUnsignedInt(input.get());
            input.getInt(); // CRC is checked after block decode.

            long rawRemaining = Math.subtractExact(rawTotal, expectedRawStart);
            if (storedOrdinal != ordinal || rawLength <= 0
                    || rawLength > MAX_RAW_BLOCK_BYTES || rawLength > rawRemaining
                    || encodedLength <= 0 || (mode != RAW_MODE && mode != DEFLATE_MODE)) {
                throw new IllegalArgumentException("QCH1 block header is invalid");
            }
            if (mode == RAW_MODE && encodedLength != rawLength) {
                throw new IllegalArgumentException("QCH1 RAW block length is invalid");
            }
            if (mode == DEFLATE_MODE && encodedLength >= rawLength) {
                throw new IllegalArgumentException("QCH1 DEFLATE block length is invalid");
            }
            if (encodedLength > input.remaining()) {
                throw new IllegalArgumentException("QCH1 block payload is truncated");
            }
            expectedRawStart = Math.addExact(expectedRawStart, rawLength);
            expectedBodyOffset = Math.addExact(expectedBodyOffset,
                    Math.addExact(BLOCK_HEADER_BYTES, encodedLength));
        }
        if (expectedRawStart != rawTotal
                || Math.addExact((long) bodyStart, expectedBodyOffset) != container.length) {
            throw new IllegalArgumentException("QCH1 container has trailing or missing data");
        }
    }

    private static void decodeBlocks(byte[] container, byte[] raw, long rawTotal,
            int blockCount, int bodyStart) throws DataFormatException {
        ByteBuffer input = ByteBuffer.wrap(container).order(ByteOrder.BIG_ENDIAN);
        CRC32 crc = new CRC32();
        Inflater inflater = new Inflater(true);
        long rawStart = 0L;
        long bodyOffset = 0L;
        try {
            for (int ordinal = 0; ordinal < blockCount; ordinal++) {
                int blockOffset = Math.toIntExact(Math.addExact(bodyStart, bodyOffset));
                input.position(blockOffset);
                int storedOrdinal = input.getInt();
                int rawLength = input.getInt();
                int encodedLength = input.getInt();
                int mode = Byte.toUnsignedInt(input.get());
                int expectedCrc = input.getInt();
                int payloadOffset = input.position();
                int rawOffset = Math.toIntExact(rawStart);

                if (storedOrdinal != ordinal) {
                    throw new IllegalArgumentException("QCH1 block ordinal changed");
                }
                if (mode == RAW_MODE) {
                    System.arraycopy(container, payloadOffset, raw, rawOffset, rawLength);
                } else {
                    inflater.reset();
                    inflater.setInput(container, payloadOffset, encodedLength);
                    int produced = 0;
                    while (!inflater.finished() && produced < rawLength) {
                        int count = inflater.inflate(raw, rawOffset + produced,
                                rawLength - produced);
                        if (count > 0) {
                            produced = Math.addExact(produced, count);
                        } else if (inflater.needsDictionary()) {
                            throw new IllegalArgumentException(
                                    "QCH1 DEFLATE dictionary is unsupported");
                        } else if (inflater.needsInput()) {
                            break;
                        } else {
                            throw new IllegalArgumentException(
                                    "QCH1 DEFLATE stream made no progress");
                        }
                    }
                    if (!inflater.finished() || produced != rawLength
                            || inflater.getRemaining() != 0) {
                        throw new IllegalArgumentException(
                                "QCH1 DEFLATE length or trailing data is invalid");
                    }
                }

                crc.reset();
                crc.update(raw, rawOffset, rawLength);
                if ((int) crc.getValue() != expectedCrc) {
                    throw new IllegalArgumentException("QCH1 CRC-32 mismatch");
                }
                rawStart = Math.addExact(rawStart, rawLength);
                bodyOffset = Math.addExact(bodyOffset,
                        Math.addExact(BLOCK_HEADER_BYTES, encodedLength));
            }
            if (rawStart != rawTotal) {
                throw new IllegalArgumentException("QCH1 decoded raw length is invalid");
            }
        } finally {
            inflater.end();
        }
    }

    private static Deflater newDeflater() {
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION, true);
        deflater.setStrategy(Deflater.DEFAULT_STRATEGY);
        return deflater;
    }

    private static int deflateBlock(Deflater deflater, byte[] raw, int offset,
            int length, byte[] output, int outputLimit) {
        if (outputLimit <= 0 || outputLimit > output.length) {
            throw new IllegalArgumentException("QCH1 compression output bound is invalid");
        }
        deflater.reset();
        deflater.setLevel(Deflater.BEST_COMPRESSION);
        deflater.setStrategy(Deflater.DEFAULT_STRATEGY);
        deflater.setInput(raw, offset, length);
        deflater.finish();
        int written = 0;
        while (!deflater.finished() && written < outputLimit) {
            int count = deflater.deflate(output, written, outputLimit - written);
            if (count == 0) break;
            written = Math.addExact(written, count);
        }
        return written;
    }

    /** Owns an immutable input-container copy and the decoded raw bytes until closed. */
    public static final class Decoded implements AutoCloseable {
        private final byte[] originalContainer;
        private final byte[] rawBytes;
        private boolean closed;

        private Decoded(byte[] originalContainer, byte[] rawBytes) {
            this.originalContainer = originalContainer;
            this.rawBytes = rawBytes;
        }

        public synchronized int rawLength() {
            ensureOpen();
            return rawBytes.length;
        }

        public synchronized byte[] copyRawBytes() {
            ensureOpen();
            return rawBytes.clone();
        }

        public synchronized void writeOriginalTo(OutputStream output) throws IOException {
            ensureOpen();
            Objects.requireNonNull(output, "output").write(originalContainer);
        }

        @Override
        public synchronized void close() {
            if (!closed) {
                Arrays.fill(originalContainer, (byte) 0);
                Arrays.fill(rawBytes, (byte) 0);
                closed = true;
            }
        }

        private void ensureOpen() {
            if (closed) throw new IllegalStateException("QCH1 decoded value is closed");
        }
    }
}
