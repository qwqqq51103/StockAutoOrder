package StockMainAction.util.qch1;

import java.io.IOException;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** QCH1 v1 encoded ownership plus bounded raw cursors. */
public final class Qch1StreamingContainer implements AutoCloseable {
    public static final int MAX_RAW_BLOCK_BYTES = 65_536;
    public static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;

    private static final int MAGIC = 0x51434831;
    private static final int VERSION = 1;
    private static final int HEADER_BYTES = 20;
    private static final int DIRECTORY_ENTRY_BYTES = 16;
    private static final int BLOCK_HEADER_BYTES = 17;
    private static final int WRITE_SCRATCH_BYTES = MAX_RAW_BLOCK_BYTES;
    private static final int MAX_DEFLATE_SCRATCH_BYTES = MAX_RAW_BLOCK_BYTES + 1;
    private static final int RAW_MODE = 0;
    private static final int DEFLATE_MODE = 1;
    private static final int INITIAL_TABLE_CAPACITY = 16;

    private final Qch1AllocationBudget budget;
    private byte[] originalBytes;
    private final long rawTotal;
    private final int blockCount;
    private final long encodedLength;
    private final long bodyStart;

    // Writer-produced containers keep encoded blocks and primitive directory columns separately.
    private long[] rawStarts;
    private long[] bodyOffsets;
    private int[] rawLengths;
    private int[] checksums;
    private byte[] modes;
    private byte[][] payloads;
    private BlockLease[] sharedBlocks;
    private LeaseRegistry payloadLeases;
    private final Qch1AllocationBudget.Lease rawStartsLease;
    private final Qch1AllocationBudget.Lease bodyOffsetsLease;
    private final Qch1AllocationBudget.Lease rawLengthsLease;
    private final Qch1AllocationBudget.Lease checksumsLease;
    private final Qch1AllocationBudget.Lease modesLease;
    private final Qch1AllocationBudget.Lease payloadsLease;
    private final Qch1AllocationBudget.Lease originalBytesLease;
    private final Qch1AllocationBudget.Lease sharedBlocksLease;

    private int openCursors;
    private int openBlockLeases;
    private int activeWrites;
    private boolean closeWhenBlockLeasesReleased;
    private boolean closed;

    private Qch1StreamingContainer(Qch1AllocationBudget budget, byte[] originalBytes,
            long rawTotal, int blockCount, long encodedLength, long bodyStart,
            long[] rawStarts, long[] bodyOffsets, int[] rawLengths, int[] checksums,
            byte[] modes, byte[][] payloads, LeaseRegistry payloadLeases,
            Qch1AllocationBudget.Lease rawStartsLease,
            Qch1AllocationBudget.Lease bodyOffsetsLease,
            Qch1AllocationBudget.Lease rawLengthsLease,
            Qch1AllocationBudget.Lease checksumsLease,
            Qch1AllocationBudget.Lease modesLease,
            Qch1AllocationBudget.Lease payloadsLease,
            Qch1AllocationBudget.Lease originalBytesLease,
            BlockLease[] sharedBlocks,
            Qch1AllocationBudget.Lease sharedBlocksLease) {
        this.budget = budget;
        this.originalBytes = originalBytes;
        this.rawTotal = rawTotal;
        this.blockCount = blockCount;
        this.encodedLength = encodedLength;
        this.bodyStart = bodyStart;
        this.rawStarts = rawStarts;
        this.bodyOffsets = bodyOffsets;
        this.rawLengths = rawLengths;
        this.checksums = checksums;
        this.modes = modes;
        this.payloads = payloads;
        this.sharedBlocks = sharedBlocks;
        this.payloadLeases = payloadLeases;
        this.rawStartsLease = rawStartsLease;
        this.bodyOffsetsLease = bodyOffsetsLease;
        this.rawLengthsLease = rawLengthsLease;
        this.checksumsLease = checksumsLease;
        this.modesLease = modesLease;
        this.payloadsLease = payloadsLease;
        this.originalBytesLease = originalBytesLease;
        this.sharedBlocksLease = sharedBlocksLease;
    }

    /** Reads raw bytes to EOF and returns a fully staged container. The input stream is borrowed. */
    public static Qch1StreamingContainer encode(InputStream source,
            Qch1AllocationBudget budget, long remainingFrameBytes) throws IOException {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(budget, "budget");
        if (remainingFrameBytes < 0L) {
            throw new IllegalArgumentException("QCH1 frame budget is negative");
        }
        Writer writer = new Writer(budget, Math.min((long) MAX_ENCODED_BYTES,
                remainingFrameBytes));
        try {
            writer.readToEnd(source);
            return writer.finish();
        } catch (IOException | RuntimeException | Error failure) {
            writer.close();
            throw failure;
        }
    }

    /** Copies and structurally validates one bounded encoded container without decoding its raw stream. */
    public static Qch1StreamingContainer decode(byte[] encoded,
            Qch1AllocationBudget budget) {
        Objects.requireNonNull(encoded, "encoded");
        return decode(encoded, 0, encoded.length, budget);
    }

    /** Copies and validates a bounded slice without first allocating an intermediate slice. */
    public static Qch1StreamingContainer decode(byte[] encoded, int offset, int length,
            Qch1AllocationBudget budget) {
        Objects.requireNonNull(encoded, "encoded");
        Objects.requireNonNull(budget, "budget");
        if (offset < 0 || length < HEADER_BYTES || length > MAX_ENCODED_BYTES
                || offset > encoded.length - length) {
            throw new IllegalArgumentException("QCH1 encoded length is invalid");
        }
        Qch1AllocationBudget.Lease lease = reserve(budget, length);
        byte[] owned = null;
        try {
            owned = Arrays.copyOfRange(encoded, offset, Math.addExact(offset, length));
            ByteBuffer frame = ByteBuffer.wrap(owned).order(ByteOrder.BIG_ENDIAN);
            if (frame.getInt() != MAGIC || frame.getInt() != VERSION) {
                throw new IllegalArgumentException("QCH1 magic or version is unsupported");
            }
            long rawTotal = frame.getLong();
            int blockCount = frame.getInt();
            if (rawTotal < 0L || blockCount < 0
                    || ((rawTotal == 0L) != (blockCount == 0))) {
                throw new IllegalArgumentException("QCH1 raw length or block count is invalid");
            }
            long minimumLength = Math.addExact(HEADER_BYTES,
                    Math.multiplyExact((long) blockCount,
                            DIRECTORY_ENTRY_BYTES + BLOCK_HEADER_BYTES + 1L));
            if (owned.length < minimumLength) {
                throw new IllegalArgumentException("QCH1 container is truncated");
            }
            long bodyStart = Math.addExact(HEADER_BYTES,
                    Math.multiplyExact((long) blockCount, DIRECTORY_ENTRY_BYTES));
            validateStructure(owned, rawTotal, blockCount, bodyStart);
            Qch1StreamingContainer result = new Qch1StreamingContainer(budget, owned,
                    rawTotal, blockCount, owned.length, bodyStart,
                    null, null, null, null, null, null, null,
                    null, null, null, null, null, null, lease, null, null);
            owned = null;
            lease = null;
            return result;
        } catch (IllegalArgumentException invalid) {
            throw invalid;
        } catch (ArithmeticException | IndexOutOfBoundsException malformed) {
            throw new IllegalArgumentException("QCH1 container is malformed", malformed);
        } finally {
            if (owned != null) Arrays.fill(owned, (byte) 0);
            if (lease != null) lease.close();
        }
    }

    /** Seals one caller-owned raw block and returns a lease to its immutable encoded bytes. */
    public static BlockLease sealBlock(byte[] raw, int offset, int length,
            Qch1AllocationBudget budget) {
        Objects.requireNonNull(raw, "raw");
        Objects.requireNonNull(budget, "budget");
        Objects.checkFromIndexSize(offset, length, raw.length);
        if (length <= 0 || length > MAX_RAW_BLOCK_BYTES) {
            throw new IllegalArgumentException("QCH1 sealed block length is invalid");
        }
        Qch1StreamingContainer container;
        try {
            container = encode(new ByteArrayInputStream(raw, offset, length), budget,
                    MAX_ENCODED_BYTES);
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory QCH1 block sealing failed", impossible);
        }
        container.closeWhenBlockLeasesReleased = true;
        try {
            return container.leaseBlock(0);
        } catch (RuntimeException | Error failure) {
            container.close();
            throw failure;
        }
    }

    /** Combines immutable block leases into one framed QCH1 v1 container without recompressing. */
    public static Qch1StreamingContainer compose(List<BlockLease> blocks,
            Qch1AllocationBudget budget, long remainingFrameBytes) {
        Objects.requireNonNull(blocks, "blocks");
        Objects.requireNonNull(budget, "budget");
        if (remainingFrameBytes < 0L) {
            throw new IllegalArgumentException("QCH1 frame budget is negative");
        }
        int count = blocks.size();
        long rawTotal = 0L;
        long bodyLength = 0L;
        for (int index = 0; index < count; index++) {
            BlockLease block = Objects.requireNonNull(blocks.get(index), "block");
            block.ensureOpen();
            if (block.owner.budget != budget) {
                throw new IllegalArgumentException(
                        "QCH1 block leases use a different allocation budget");
            }
            int rawLength = block.rawLength();
            int encodedLength = block.encodedLength();
            int mode = block.mode();
            if (rawLength <= 0 || rawLength > MAX_RAW_BLOCK_BYTES || encodedLength <= 0
                    || (mode == RAW_MODE && encodedLength != rawLength)
                    || (mode == DEFLATE_MODE && encodedLength >= rawLength)
                    || (mode != RAW_MODE && mode != DEFLATE_MODE)) {
                throw new IllegalArgumentException("QCH1 source block is invalid");
            }
            rawTotal = Math.addExact(rawTotal, rawLength);
            bodyLength = Math.addExact(bodyLength,
                    Math.addExact(BLOCK_HEADER_BYTES, encodedLength));
        }
        long bodyStart = Math.addExact(HEADER_BYTES,
                Math.multiplyExact((long) count, DIRECTORY_ENTRY_BYTES));
        long encodedLength = Math.addExact(bodyStart, bodyLength);
        if (encodedLength > MAX_ENCODED_BYTES || encodedLength > remainingFrameBytes) {
            throw new IllegalArgumentException("QCH1 encoded container exceeds the size limit");
        }

        Qch1AllocationBudget.Lease rawStartsLease = null;
        Qch1AllocationBudget.Lease bodyOffsetsLease = null;
        Qch1AllocationBudget.Lease rawLengthsLease = null;
        Qch1AllocationBudget.Lease checksumsLease = null;
        Qch1AllocationBudget.Lease modesLease = null;
        Qch1AllocationBudget.Lease sharedBlocksLease = null;
        long[] rawStarts = null;
        long[] bodyOffsets = null;
        int[] rawLengths = null;
        int[] checksums = null;
        byte[] modes = null;
        BlockLease[] retainedBlocks = null;
        try {
            rawStartsLease = reserve(budget, primitiveArrayBytes(count, Long.BYTES));
            rawStarts = new long[count];
            bodyOffsetsLease = reserve(budget, primitiveArrayBytes(count, Long.BYTES));
            bodyOffsets = new long[count];
            rawLengthsLease = reserve(budget, primitiveArrayBytes(count, Integer.BYTES));
            rawLengths = new int[count];
            checksumsLease = reserve(budget, primitiveArrayBytes(count, Integer.BYTES));
            checksums = new int[count];
            modesLease = reserve(budget, primitiveArrayBytes(count, Byte.BYTES));
            modes = new byte[count];
            sharedBlocksLease = reserve(budget, primitiveArrayBytes(count, Long.BYTES));
            retainedBlocks = new BlockLease[count];

            long nextRawStart = 0L;
            long nextBodyOffset = 0L;
            for (int index = 0; index < count; index++) {
                BlockLease retained = blocks.get(index).retain();
                retainedBlocks[index] = retained;
                rawStarts[index] = nextRawStart;
                bodyOffsets[index] = nextBodyOffset;
                rawLengths[index] = retained.rawLength();
                checksums[index] = retained.checksum();
                modes[index] = (byte) retained.mode();
                nextRawStart = Math.addExact(nextRawStart, rawLengths[index]);
                nextBodyOffset = Math.addExact(nextBodyOffset,
                        Math.addExact(BLOCK_HEADER_BYTES, retained.encodedLength()));
            }
            if (blocks.size() != count || nextRawStart != rawTotal
                    || nextBodyOffset != bodyLength) {
                throw new IllegalArgumentException("QCH1 block lease set changed during compose");
            }
            Qch1StreamingContainer result = new Qch1StreamingContainer(budget, null,
                    rawTotal, count, encodedLength, 0L,
                    rawStarts, bodyOffsets, rawLengths, checksums, modes, null, null,
                    rawStartsLease, bodyOffsetsLease, rawLengthsLease, checksumsLease,
                    modesLease, null, null, retainedBlocks, sharedBlocksLease);
            rawStarts = null;
            bodyOffsets = null;
            rawLengths = null;
            checksums = null;
            modes = null;
            retainedBlocks = null;
            rawStartsLease = null;
            bodyOffsetsLease = null;
            rawLengthsLease = null;
            checksumsLease = null;
            modesLease = null;
            sharedBlocksLease = null;
            return result;
        } catch (RuntimeException | Error failure) {
            if (retainedBlocks != null) {
                for (int index = retainedBlocks.length - 1; index >= 0; index--) {
                    closeBlockLease(retainedBlocks[index]);
                }
            }
            if (rawStarts != null) Arrays.fill(rawStarts, 0L);
            if (bodyOffsets != null) Arrays.fill(bodyOffsets, 0L);
            if (rawLengths != null) Arrays.fill(rawLengths, 0);
            if (checksums != null) Arrays.fill(checksums, 0);
            if (modes != null) Arrays.fill(modes, (byte) 0);
            closeLease(rawStartsLease);
            closeLease(bodyOffsetsLease);
            closeLease(rawLengthsLease);
            closeLease(checksumsLease);
            closeLease(modesLease);
            closeLease(sharedBlocksLease);
            throw failure;
        }
    }

    private static long primitiveArrayBytes(int count, int width) {
        long payload = Math.multiplyExact((long) count, width);
        return Math.addExact(Math.addExact(32L, payload), 7L) & ~7L;
    }

    private static void closeBlockLease(BlockLease lease) {
        if (lease != null) lease.close();
    }

    /** Retains one immutable block without exposing its backing encoded array. */
    public synchronized BlockLease leaseBlock(int ordinal) {
        ensureOpen();
        if (ordinal < 0 || ordinal >= blockCount) {
            throw new IllegalArgumentException("QCH1 block ordinal is out of range");
        }
        Qch1AllocationBudget.Lease lease = reserve(budget, 32L);
        try {
            int nextCount = Math.addExact(openBlockLeases, 1);
            BlockLease result = new BlockLease(this, ordinal, lease);
            openBlockLeases = nextCount;
            return result;
        } catch (RuntimeException | Error failure) {
            lease.close();
            throw failure;
        }
    }

    private synchronized void releaseBlockLease() {
        if (openBlockLeases <= 0) {
            throw new IllegalStateException("QCH1 block lease underflow");
        }
        openBlockLeases--;
        if (closeWhenBlockLeasesReleased && openBlockLeases == 0 && !closed) close();
    }

    public synchronized long rawTotal() {
        ensureOpen();
        return rawTotal;
    }

    public synchronized int blockCount() {
        ensureOpen();
        return blockCount;
    }

    public synchronized long encodedLength() {
        ensureOpen();
        return encodedLength;
    }

    /** Writes the exact encoded byte sequence without closing or flushing the borrowed stream. */
    public void writeOriginalTo(OutputStream output) throws IOException {
        Objects.requireNonNull(output, "output");
        synchronized (this) {
            ensureOpen();
            activeWrites = Math.addExact(activeWrites, 1);
        }
        byte[] scratch = null;
        Qch1AllocationBudget.Lease scratchLease = null;
        try {
            scratchLease = reserve(budget, WRITE_SCRATCH_BYTES);
            scratch = new byte[WRITE_SCRATCH_BYTES];
            if (originalBytes != null) {
                writeDetached(output, originalBytes, scratch);
                return;
            }
            ByteBuffer header = ByteBuffer.wrap(scratch).order(ByteOrder.BIG_ENDIAN);
            header.putInt(MAGIC).putInt(VERSION).putLong(rawTotal).putInt(blockCount);
            output.write(scratch, 0, HEADER_BYTES);

            for (int ordinal = 0; ordinal < blockCount; ordinal++) {
                ByteBuffer directory = ByteBuffer.wrap(scratch).order(ByteOrder.BIG_ENDIAN);
                directory.putLong(rawStarts[ordinal]).putLong(bodyOffsets[ordinal]);
                output.write(scratch, 0, DIRECTORY_ENTRY_BYTES);
            }
            for (int ordinal = 0; ordinal < blockCount; ordinal++) {
                ByteBuffer blockHeader = ByteBuffer.wrap(scratch).order(ByteOrder.BIG_ENDIAN);
                blockHeader.putInt(ordinal).putInt(rawLengths[ordinal])
                        .putInt(encodedLength(ordinal))
                        .put(modes[ordinal]).putInt(checksums[ordinal]);
                output.write(scratch, 0, BLOCK_HEADER_BYTES);
                writeBlockPayload(output, ordinal, scratch);
            }
        } finally {
            if (scratch != null) Arrays.fill(scratch, (byte) 0);
            if (scratchLease != null) scratchLease.close();
            synchronized (this) {
                activeWrites--;
            }
        }
    }

    private static void writeDetached(OutputStream output, byte[] source, byte[] scratch)
            throws IOException {
        writeDetached(output, source, 0, source.length, scratch);
    }

    private static void writeDetached(OutputStream output, byte[] source,
            int sourceOffset, int sourceLength, byte[] scratch) throws IOException {
        int offset = 0;
        while (offset < sourceLength) {
            int length = Math.min(scratch.length, sourceLength - offset);
            System.arraycopy(source, sourceOffset + offset, scratch, 0, length);
            output.write(scratch, 0, length);
            offset = Math.addExact(offset, length);
        }
    }

    private void writeBlockPayload(OutputStream output, int ordinal, byte[] scratch)
            throws IOException {
        if (originalBytes != null) {
            writeDetached(output, originalBytes, payloadOffset(ordinal),
                    encodedLength(ordinal), scratch);
        } else if (sharedBlocks != null) {
            sharedBlocks[ordinal].writePayload(output, scratch);
        } else {
            writeDetached(output, payloads[ordinal], scratch);
        }
    }

    /** Opens a cursor with one bounded raw block scratch. */
    public synchronized Cursor openCursor() {
        ensureOpen();
        Qch1AllocationBudget.Lease scratchLease = reserve(budget,
                MAX_RAW_BLOCK_BYTES);
        byte[] scratch = null;
        Inflater inflater = null;
        try {
            scratch = new byte[MAX_RAW_BLOCK_BYTES];
            inflater = new Inflater(true);
            Cursor result = new Cursor(this, scratch, scratchLease, inflater);
            openCursors = Math.addExact(openCursors, 1);
            return result;
        } catch (RuntimeException | Error failure) {
            if (scratch != null) Arrays.fill(scratch, (byte) 0);
            if (inflater != null) inflater.end();
            scratchLease.close();
            throw failure;
        }
    }

    @Override
    public synchronized void close() {
        if (closed) return;
        if (openCursors != 0 || openBlockLeases != 0 || activeWrites != 0) {
            throw new IllegalStateException("QCH1 container still has active leases");
        }
        closed = true;
        if (originalBytes != null) {
            Arrays.fill(originalBytes, (byte) 0);
            originalBytes = null;
            originalBytesLease.close();
        } else {
            clearWriterTables();
            if (payloadLeases != null) payloadLeases.closeAll();
            payloadLeases = null;
            if (sharedBlocks != null) {
                for (int index = 0; index < sharedBlocks.length; index++) {
                    BlockLease lease = sharedBlocks[index];
                    sharedBlocks[index] = null;
                    if (lease != null) lease.close();
                }
                sharedBlocks = null;
                closeLease(sharedBlocksLease);
            }
            closeLease(rawStartsLease);
            closeLease(bodyOffsetsLease);
            closeLease(rawLengthsLease);
            closeLease(checksumsLease);
            closeLease(modesLease);
            closeLease(payloadsLease);
        }
    }

    private void clearWriterTables() {
        if (payloads != null) {
            for (int index = 0; index < payloads.length; index++) {
                byte[] payload = payloads[index];
                if (payload != null) Arrays.fill(payload, (byte) 0);
                payloads[index] = null;
            }
        }
        if (rawStarts != null) Arrays.fill(rawStarts, 0L);
        if (bodyOffsets != null) Arrays.fill(bodyOffsets, 0L);
        if (rawLengths != null) Arrays.fill(rawLengths, 0);
        if (checksums != null) Arrays.fill(checksums, 0);
        if (modes != null) Arrays.fill(modes, (byte) 0);
        rawStarts = null;
        bodyOffsets = null;
        rawLengths = null;
        checksums = null;
        modes = null;
        payloads = null;
    }

    private synchronized void releaseCursor() {
        if (openCursors <= 0) throw new IllegalStateException("QCH1 cursor lease underflow");
        openCursors--;
    }

    private synchronized void ensureOpen() {
        if (closed) throw new IllegalStateException("QCH1 container is closed");
    }

    private long rawStart(int ordinal) {
        if (originalBytes == null) return rawStarts[ordinal];
        int directoryOffset = Math.toIntExact(Math.addExact(HEADER_BYTES,
                Math.multiplyExact((long) ordinal, DIRECTORY_ENTRY_BYTES)));
        return readLongBigEndian(originalBytes, directoryOffset);
    }

    private long bodyOffset(int ordinal) {
        if (originalBytes == null) return bodyOffsets[ordinal];
        int directoryOffset = Math.toIntExact(HEADER_BYTES
                + (long) ordinal * DIRECTORY_ENTRY_BYTES);
        return readLongBigEndian(originalBytes, directoryOffset + Long.BYTES);
    }

    private int rawLength(int ordinal) {
        if (originalBytes == null) {
            return sharedBlocks != null ? sharedBlocks[ordinal].rawLength()
                    : rawLengths[ordinal];
        }
        int headerOffset = blockOffset(ordinal);
        return readIntBigEndian(originalBytes, headerOffset + Integer.BYTES);
    }

    private int encodedLength(int ordinal) {
        if (originalBytes == null) {
            return sharedBlocks != null ? sharedBlocks[ordinal].encodedLength()
                    : payloads[ordinal].length;
        }
        int headerOffset = blockOffset(ordinal);
        return readIntBigEndian(originalBytes, headerOffset + Integer.BYTES * 2);
    }

    private int mode(int ordinal) {
        if (originalBytes == null) {
            return sharedBlocks != null ? sharedBlocks[ordinal].mode()
                    : Byte.toUnsignedInt(modes[ordinal]);
        }
        return Byte.toUnsignedInt(originalBytes[blockOffset(ordinal) + 12]);
    }

    private int checksum(int ordinal) {
        if (originalBytes == null) {
            return sharedBlocks != null ? sharedBlocks[ordinal].checksum()
                    : checksums[ordinal];
        }
        int checksumOffset = blockOffset(ordinal) + 13;
        return readIntBigEndian(originalBytes, checksumOffset);
    }

    private int blockOffset(int ordinal) {
        return Math.toIntExact(Math.addExact(bodyStart, bodyOffset(ordinal)));
    }

    private int payloadOffset(int ordinal) {
        return Math.addExact(blockOffset(ordinal), BLOCK_HEADER_BYTES);
    }

    private static long readLongBigEndian(byte[] bytes, int offset) {
        return ((long) (bytes[offset] & 0xff) << 56)
                | ((long) (bytes[offset + 1] & 0xff) << 48)
                | ((long) (bytes[offset + 2] & 0xff) << 40)
                | ((long) (bytes[offset + 3] & 0xff) << 32)
                | ((long) (bytes[offset + 4] & 0xff) << 24)
                | ((long) (bytes[offset + 5] & 0xff) << 16)
                | ((long) (bytes[offset + 6] & 0xff) << 8)
                | (bytes[offset + 7] & 0xffL);
    }

    private static int readIntBigEndian(byte[] bytes, int offset) {
        return ((bytes[offset] & 0xff) << 24)
                | ((bytes[offset + 1] & 0xff) << 16)
                | ((bytes[offset + 2] & 0xff) << 8)
                | (bytes[offset + 3] & 0xff);
    }

    private void setInflaterInput(Inflater inflater, int ordinal) {
        int length = encodedLength(ordinal);
        if (originalBytes != null) {
            inflater.setInput(originalBytes, payloadOffset(ordinal), length);
        } else if (sharedBlocks != null) {
            sharedBlocks[ordinal].setInflaterInput(inflater);
        } else {
            inflater.setInput(payloads[ordinal], 0, length);
        }
    }

    private void copyRawPayload(int ordinal, byte[] target, int rawLength) {
        if (originalBytes != null) {
            System.arraycopy(originalBytes, payloadOffset(ordinal), target, 0, rawLength);
        } else if (sharedBlocks != null) {
            sharedBlocks[ordinal].copyRawPayload(target, rawLength);
        } else {
            System.arraycopy(payloads[ordinal], 0, target, 0, rawLength);
        }
    }

    private static void validateStructure(byte[] encoded, long rawTotal,
            int blockCount, long bodyStart) {
        ByteBuffer frame = ByteBuffer.wrap(encoded).order(ByteOrder.BIG_ENDIAN);
        long expectedRawStart = 0L;
        long expectedBodyOffset = 0L;
        for (int ordinal = 0; ordinal < blockCount; ordinal++) {
            int directoryOffset = Math.toIntExact(HEADER_BYTES
                    + Math.multiplyExact((long) ordinal, DIRECTORY_ENTRY_BYTES));
            long rawStart = frame.getLong(directoryOffset);
            long bodyOffset = frame.getLong(directoryOffset + Long.BYTES);
            if (rawStart != expectedRawStart || bodyOffset != expectedBodyOffset) {
                throw new IllegalArgumentException("QCH1 directory has a gap or overlap");
            }
            long blockOffsetLong = Math.addExact(bodyStart, bodyOffset);
            if (blockOffsetLong < bodyStart
                    || blockOffsetLong > encoded.length - (long) BLOCK_HEADER_BYTES) {
                throw new IllegalArgumentException("QCH1 block header is truncated");
            }
            int blockOffset = Math.toIntExact(blockOffsetLong);
            frame.position(blockOffset);
            int storedOrdinal = frame.getInt();
            int rawLength = frame.getInt();
            int encodedLength = frame.getInt();
            int mode = Byte.toUnsignedInt(frame.get());
            frame.getInt();
            long rawRemaining = Math.subtractExact(rawTotal, expectedRawStart);
            if (storedOrdinal != ordinal || rawLength <= 0
                    || rawLength > MAX_RAW_BLOCK_BYTES || rawLength > rawRemaining
                    || encodedLength <= 0 || (mode != RAW_MODE && mode != DEFLATE_MODE)) {
                throw new IllegalArgumentException("QCH1 block header is invalid");
            }
            if ((mode == RAW_MODE && encodedLength != rawLength)
                    || (mode == DEFLATE_MODE && encodedLength >= rawLength)) {
                throw new IllegalArgumentException("QCH1 encoded block length is invalid");
            }
            if (encodedLength > frame.remaining()) {
                throw new IllegalArgumentException("QCH1 block payload is truncated");
            }
            expectedRawStart = Math.addExact(expectedRawStart, rawLength);
            expectedBodyOffset = Math.addExact(expectedBodyOffset,
                    Math.addExact(BLOCK_HEADER_BYTES, encodedLength));
        }
        if (expectedRawStart != rawTotal
                || Math.addExact(bodyStart, expectedBodyOffset) != encoded.length) {
            throw new IllegalArgumentException("QCH1 container has trailing or missing data");
        }
    }

    private static Qch1AllocationBudget.Lease reserve(Qch1AllocationBudget budget,
            long bytes) {
        if (bytes < 0L) throw new IllegalArgumentException("QCH1 allocation size overflowed");
        return Objects.requireNonNull(budget.reserve(bytes), "allocation lease");
    }

    private static void closeLease(Qch1AllocationBudget.Lease lease) {
        if (lease != null) lease.close();
    }

    private static final class Writer implements AutoCloseable {
        private final Qch1AllocationBudget budget;
        private final long encodedLimit;
        private byte[] rawScratch;
        private byte[] compressedScratch;
        private Qch1AllocationBudget.Lease rawScratchLease;
        private Qch1AllocationBudget.Lease compressedScratchLease;
        private Deflater deflater;
        private long[] rawStarts;
        private long[] bodyOffsets;
        private int[] rawLengths;
        private int[] checksums;
        private byte[] modes;
        private byte[][] payloads;
        private Qch1AllocationBudget.Lease rawStartsLease;
        private Qch1AllocationBudget.Lease bodyOffsetsLease;
        private Qch1AllocationBudget.Lease rawLengthsLease;
        private Qch1AllocationBudget.Lease checksumsLease;
        private Qch1AllocationBudget.Lease modesLease;
        private Qch1AllocationBudget.Lease payloadsLease;
        private LeaseRegistry payloadLeases;
        private int capacity;
        private int blockCount;
        private long rawTotal;
        private long bodyBytes;
        private boolean closed;

        private Writer(Qch1AllocationBudget budget, long encodedLimit) {
            this.budget = budget;
            this.encodedLimit = encodedLimit;
            try {
                rawScratchLease = reserve(budget, MAX_RAW_BLOCK_BYTES);
                rawScratch = new byte[MAX_RAW_BLOCK_BYTES];
                compressedScratchLease = reserve(budget, MAX_DEFLATE_SCRATCH_BYTES);
                compressedScratch = new byte[MAX_DEFLATE_SCRATCH_BYTES];
                deflater = new Deflater(9, true);
                deflater.setStrategy(Deflater.DEFAULT_STRATEGY);
            } catch (RuntimeException | Error failure) {
                closeScratchAndDeflater();
                throw failure;
            }
        }

        private void readToEnd(InputStream source) throws IOException {
            ensureOpen();
            while (true) {
                int rawLength = readBlock(source);
                if (rawLength == 0) return;
                appendBlock(rawLength);
            }
        }

        private int readBlock(InputStream source) throws IOException {
            int count = 0;
            while (count < rawScratch.length) {
                int read = source.read(rawScratch, count, rawScratch.length - count);
                if (read < 0) break;
                if (read > rawScratch.length - count) {
                    throw new IOException("InputStream returned an invalid byte count");
                }
                if (read == 0) {
                    int one = source.read();
                    if (one < 0) break;
                    rawScratch[count++] = (byte) one;
                } else {
                    count = Math.addExact(count, read);
                }
            }
            return count;
        }

        private void appendBlock(int rawLength) {
            long nextRawTotal = Math.addExact(rawTotal, rawLength);
            int nextBlockCount = Math.addExact(blockCount, 1);
            long rawStart = rawTotal;

            CRC32 crc = new CRC32();
            crc.update(rawScratch, 0, rawLength);
            int checksum = (int) crc.getValue();

            deflater.reset();
            deflater.setInput(rawScratch, 0, rawLength);
            deflater.finish();
            int compressedLength = 0;
            boolean compressedFinished = false;
            while (!deflater.finished() && compressedLength < rawLength + 1) {
                int amount = deflater.deflate(compressedScratch, compressedLength,
                        rawLength + 1 - compressedLength);
                if (amount == 0) break;
                compressedLength = Math.addExact(compressedLength, amount);
            }
            compressedFinished = deflater.finished();
            boolean useDeflate = compressedFinished && compressedLength < rawLength;
            int payloadLength = useDeflate ? compressedLength : rawLength;
            byte mode = (byte) (useDeflate ? DEFLATE_MODE : RAW_MODE);

            long nextBodyBytes = Math.addExact(bodyBytes,
                    Math.addExact(BLOCK_HEADER_BYTES, payloadLength));
            long nextEncodedLength = Math.addExact(HEADER_BYTES,
                    Math.addExact(Math.multiplyExact((long) nextBlockCount,
                            DIRECTORY_ENTRY_BYTES), nextBodyBytes));
            if (nextEncodedLength > encodedLimit
                    || nextEncodedLength > MAX_ENCODED_BYTES) {
                throw new IllegalArgumentException("QCH1 encoded container exceeds the size limit");
            }

            ensureTableCapacity(nextBlockCount);
            if (payloadLeases == null) payloadLeases = new LeaseRegistry(budget);
            Qch1AllocationBudget.Lease payloadLease = reserve(budget, payloadLength);
            byte[] payload = null;
            try {
                payload = new byte[payloadLength];
                System.arraycopy(useDeflate ? compressedScratch : rawScratch,
                        0, payload, 0, payloadLength);
                payloadLeases.add(payloadLease);
                payloadLease = null;
            } catch (RuntimeException | Error failure) {
                if (payload != null) Arrays.fill(payload, (byte) 0);
                if (payloadLease != null) payloadLease.close();
                throw failure;
            }

            rawStarts[blockCount] = rawStart;
            bodyOffsets[blockCount] = bodyBytes;
            rawLengths[blockCount] = rawLength;
            checksums[blockCount] = checksum;
            modes[blockCount] = mode;
            payloads[blockCount] = payload;
            blockCount = nextBlockCount;
            rawTotal = nextRawTotal;
            bodyBytes = nextBodyBytes;
            Arrays.fill(rawScratch, 0, rawLength, (byte) 0);
            Arrays.fill(compressedScratch, (byte) 0);
        }

        private void ensureTableCapacity(int needed) {
            if (needed <= capacity) return;
            int newCapacity = capacity == 0 ? INITIAL_TABLE_CAPACITY
                    : Math.toIntExact(Math.multiplyExact((long) capacity, 2L));
            while (newCapacity < needed) {
                newCapacity = Math.toIntExact(Math.multiplyExact((long) newCapacity, 2L));
            }

            Qch1AllocationBudget.Lease newRawStartsLease = null;
            Qch1AllocationBudget.Lease newBodyOffsetsLease = null;
            Qch1AllocationBudget.Lease newRawLengthsLease = null;
            Qch1AllocationBudget.Lease newChecksumsLease = null;
            Qch1AllocationBudget.Lease newModesLease = null;
            Qch1AllocationBudget.Lease newPayloadsLease = null;
            long[] newRawStarts = null;
            long[] newBodyOffsets = null;
            int[] newRawLengths = null;
            int[] newChecksums = null;
            byte[] newModes = null;
            byte[][] newPayloads = null;
            try {
                newRawStartsLease = reserve(budget,
                        Math.multiplyExact((long) newCapacity, Long.BYTES));
                newBodyOffsetsLease = reserve(budget,
                        Math.multiplyExact((long) newCapacity, Long.BYTES));
                newRawLengthsLease = reserve(budget,
                        Math.multiplyExact((long) newCapacity, Integer.BYTES));
                newChecksumsLease = reserve(budget,
                        Math.multiplyExact((long) newCapacity, Integer.BYTES));
                newModesLease = reserve(budget, newCapacity);
                newPayloadsLease = reserve(budget,
                        Math.multiplyExact((long) newCapacity, Long.BYTES));
                newRawStarts = new long[newCapacity];
                newBodyOffsets = new long[newCapacity];
                newRawLengths = new int[newCapacity];
                newChecksums = new int[newCapacity];
                newModes = new byte[newCapacity];
                newPayloads = new byte[newCapacity][];
                if (capacity > 0) {
                    System.arraycopy(rawStarts, 0, newRawStarts, 0, blockCount);
                    System.arraycopy(bodyOffsets, 0, newBodyOffsets, 0, blockCount);
                    System.arraycopy(rawLengths, 0, newRawLengths, 0, blockCount);
                    System.arraycopy(checksums, 0, newChecksums, 0, blockCount);
                    System.arraycopy(modes, 0, newModes, 0, blockCount);
                    System.arraycopy(payloads, 0, newPayloads, 0, blockCount);
                }
            } catch (RuntimeException | Error failure) {
                clear(newRawStarts, newBodyOffsets, newRawLengths, newChecksums,
                        newModes, newPayloads);
                closeLease(newRawStartsLease);
                closeLease(newBodyOffsetsLease);
                closeLease(newRawLengthsLease);
                closeLease(newChecksumsLease);
                closeLease(newModesLease);
                closeLease(newPayloadsLease);
                throw failure;
            }

            long[] oldRawStarts = rawStarts;
            long[] oldBodyOffsets = bodyOffsets;
            int[] oldRawLengths = rawLengths;
            int[] oldChecksums = checksums;
            byte[] oldModes = modes;
            byte[][] oldPayloads = payloads;
            Qch1AllocationBudget.Lease oldRawStartsLease = rawStartsLease;
            Qch1AllocationBudget.Lease oldBodyOffsetsLease = bodyOffsetsLease;
            Qch1AllocationBudget.Lease oldRawLengthsLease = rawLengthsLease;
            Qch1AllocationBudget.Lease oldChecksumsLease = checksumsLease;
            Qch1AllocationBudget.Lease oldModesLease = modesLease;
            Qch1AllocationBudget.Lease oldPayloadsLease = payloadsLease;

            rawStarts = newRawStarts;
            bodyOffsets = newBodyOffsets;
            rawLengths = newRawLengths;
            checksums = newChecksums;
            modes = newModes;
            payloads = newPayloads;
            rawStartsLease = newRawStartsLease;
            bodyOffsetsLease = newBodyOffsetsLease;
            rawLengthsLease = newRawLengthsLease;
            checksumsLease = newChecksumsLease;
            modesLease = newModesLease;
            payloadsLease = newPayloadsLease;
            capacity = newCapacity;

            clear(oldRawStarts, oldBodyOffsets, oldRawLengths, oldChecksums,
                    oldModes, oldPayloads);
            closeLease(oldRawStartsLease);
            closeLease(oldBodyOffsetsLease);
            closeLease(oldRawLengthsLease);
            closeLease(oldChecksumsLease);
            closeLease(oldModesLease);
            closeLease(oldPayloadsLease);
        }

        private Qch1StreamingContainer finish() {
            ensureOpen();
            long encodedLength = Math.addExact(HEADER_BYTES,
                    Math.addExact(Math.multiplyExact((long) blockCount,
                            DIRECTORY_ENTRY_BYTES), bodyBytes));
            if (encodedLength > encodedLimit || encodedLength > MAX_ENCODED_BYTES) {
                throw new IllegalArgumentException("QCH1 encoded container exceeds the size limit");
            }
            closeScratchAndDeflater();
            Qch1StreamingContainer result = new Qch1StreamingContainer(budget,
                    null, rawTotal, blockCount, encodedLength, 0L,
                    rawStarts, bodyOffsets, rawLengths, checksums, modes, payloads,
                    payloadLeases, rawStartsLease, bodyOffsetsLease, rawLengthsLease,
                    checksumsLease, modesLease, payloadsLease, null, null, null);
            closed = true;
            rawStarts = null;
            bodyOffsets = null;
            rawLengths = null;
            checksums = null;
            modes = null;
            payloads = null;
            payloadLeases = null;
            rawStartsLease = null;
            bodyOffsetsLease = null;
            rawLengthsLease = null;
            checksumsLease = null;
            modesLease = null;
            payloadsLease = null;
            return result;
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            closeScratchAndDeflater();
            if (payloads != null) {
                for (int index = 0; index < blockCount; index++) {
                    if (payloads[index] != null) Arrays.fill(payloads[index], (byte) 0);
                }
            }
            clear(rawStarts, bodyOffsets, rawLengths, checksums, modes, payloads);
            if (payloadLeases != null) payloadLeases.closeAll();
            closeLease(rawStartsLease);
            closeLease(bodyOffsetsLease);
            closeLease(rawLengthsLease);
            closeLease(checksumsLease);
            closeLease(modesLease);
            closeLease(payloadsLease);
            rawStarts = null;
            bodyOffsets = null;
            rawLengths = null;
            checksums = null;
            modes = null;
            payloads = null;
            payloadLeases = null;
        }

        private void closeScratchAndDeflater() {
            if (deflater != null) {
                deflater.end();
                deflater = null;
            }
            if (rawScratch != null) {
                Arrays.fill(rawScratch, (byte) 0);
                rawScratch = null;
            }
            closeLease(rawScratchLease);
            rawScratchLease = null;
            if (compressedScratch != null) {
                Arrays.fill(compressedScratch, (byte) 0);
                compressedScratch = null;
            }
            closeLease(compressedScratchLease);
            compressedScratchLease = null;
        }

        private void ensureOpen() {
            if (closed) throw new IllegalStateException("QCH1 writer is closed");
        }

        private static void clear(long[] rawStarts, long[] bodyOffsets,
                int[] rawLengths, int[] checksums, byte[] modes, byte[][] payloads) {
            if (rawStarts != null) Arrays.fill(rawStarts, 0L);
            if (bodyOffsets != null) Arrays.fill(bodyOffsets, 0L);
            if (rawLengths != null) Arrays.fill(rawLengths, 0);
            if (checksums != null) Arrays.fill(checksums, 0);
            if (modes != null) Arrays.fill(modes, (byte) 0);
            if (payloads != null) Arrays.fill(payloads, null);
        }
    }

    private static final class LeaseRegistry {
        private final Qch1AllocationBudget budget;
        private Qch1AllocationBudget.Lease arrayLease;
        private Qch1AllocationBudget.Lease[] leases;
        private int size;
        private boolean closed;

        private LeaseRegistry(Qch1AllocationBudget budget) {
            this.budget = budget;
            arrayLease = reserve(budget, 8L * Long.BYTES);
            try {
                leases = new Qch1AllocationBudget.Lease[8];
            } catch (RuntimeException | Error failure) {
                arrayLease.close();
                arrayLease = null;
                throw failure;
            }
        }

        private void add(Qch1AllocationBudget.Lease lease) {
            if (closed) throw new IllegalStateException("QCH1 lease registry is closed");
            if (size == leases.length) grow();
            leases[size++] = lease;
        }

        private void grow() {
            int newCapacity = Math.toIntExact(Math.multiplyExact((long) leases.length, 2L));
            Qch1AllocationBudget.Lease newArrayLease = reserve(budget,
                    Math.multiplyExact((long) newCapacity, Long.BYTES));
            Qch1AllocationBudget.Lease[] expanded = null;
            try {
                expanded = new Qch1AllocationBudget.Lease[newCapacity];
                System.arraycopy(leases, 0, expanded, 0, size);
            } catch (RuntimeException | Error failure) {
                if (expanded != null) Arrays.fill(expanded, null);
                newArrayLease.close();
                throw failure;
            }
            Qch1AllocationBudget.Lease[] old = leases;
            Qch1AllocationBudget.Lease oldArrayLease = arrayLease;
            leases = expanded;
            arrayLease = newArrayLease;
            Arrays.fill(old, null);
            oldArrayLease.close();
        }

        private void closeAll() {
            if (closed) return;
            closed = true;
            for (int index = size - 1; index >= 0; index--) {
                Qch1AllocationBudget.Lease lease = leases[index];
                leases[index] = null;
                lease.close();
            }
            size = 0;
            Arrays.fill(leases, null);
            leases = null;
            arrayLease.close();
            arrayLease = null;
        }
    }

    public static final class BlockLease implements AutoCloseable {
        private final Qch1StreamingContainer owner;
        private final int ordinal;
        private final Qch1AllocationBudget.Lease lease;
        private boolean closed;

        private BlockLease(Qch1StreamingContainer owner, int ordinal,
                Qch1AllocationBudget.Lease lease) {
            this.owner = owner;
            this.ordinal = ordinal;
            this.lease = lease;
        }

        public synchronized int rawLength() {
            ensureOpen();
            return owner.rawLength(ordinal);
        }

        public synchronized int encodedLength() {
            ensureOpen();
            return owner.encodedLength(ordinal);
        }

        public synchronized int mode() {
            ensureOpen();
            return owner.mode(ordinal);
        }

        public synchronized int checksum() {
            ensureOpen();
            return owner.checksum(ordinal);
        }

        public synchronized BlockLease retain() {
            ensureOpen();
            return owner.leaseBlock(ordinal);
        }

        /** Copies this verified raw block into caller-owned storage. */
        public synchronized void copyRawTo(byte[] target, int targetOffset) {
            Objects.requireNonNull(target, "target");
            ensureOpen();
            int rawLength = owner.rawLength(ordinal);
            Objects.checkFromIndexSize(targetOffset, rawLength, target.length);
            try (Cursor cursor = owner.openCursor()) {
                cursor.seek(owner.rawStart(ordinal));
                int copied = 0;
                while (copied < rawLength) {
                    int amount = cursor.read(target, targetOffset + copied, rawLength - copied);
                    if (amount <= 0) {
                        throw new IllegalStateException("QCH1 block copy ended before raw length");
                    }
                    copied = Math.addExact(copied, amount);
                }
            }
        }

        private synchronized void writePayload(OutputStream output, byte[] scratch)
                throws IOException {
            ensureOpen();
            owner.writeBlockPayload(output, ordinal, scratch);
        }

        private synchronized void setInflaterInput(Inflater inflater) {
            ensureOpen();
            owner.setInflaterInput(inflater, ordinal);
        }

        private synchronized void copyRawPayload(byte[] target, int rawLength) {
            ensureOpen();
            owner.copyRawPayload(ordinal, target, rawLength);
        }

        @Override
        public void close() {
            synchronized (this) {
                if (closed) return;
                closed = true;
            }
            lease.close();
            owner.releaseBlockLease();
        }

        private void ensureOpen() {
            if (closed) throw new IllegalStateException("QCH1 block lease is closed");
            owner.ensureOpen();
        }
    }

    public static final class Cursor implements AutoCloseable {
        private final Qch1StreamingContainer container;
        private final byte[] rawScratch;
        private final Qch1AllocationBudget.Lease scratchLease;
        private final Inflater inflater;
        private final CRC32 crc = new CRC32();
        private long position;
        private int loadedOrdinal = -1;
        private int loadedLength;
        private int currentOrdinal = -1;
        private long currentBlockStart;
        private long currentBlockEnd;
        private boolean closed;

        private Cursor(Qch1StreamingContainer container, byte[] rawScratch,
                Qch1AllocationBudget.Lease scratchLease, Inflater inflater) {
            this.container = container;
            this.rawScratch = rawScratch;
            this.scratchLease = scratchLease;
            this.inflater = inflater;
        }

        public long position() {
            ensureOpen();
            return position;
        }

        public void seek(long rawOffset) {
            ensureOpen();
            long total = container.rawTotal;
            if (rawOffset < 0L || rawOffset > total) {
                throw new IllegalArgumentException("QCH1 cursor offset is out of range");
            }
            position = rawOffset;
            loadedOrdinal = -1;
            loadedLength = 0;
            if (rawOffset == total) {
                currentOrdinal = container.blockCount;
                currentBlockStart = total;
                currentBlockEnd = total;
            } else {
                selectCurrentBlock(findBlock(rawOffset));
            }
            Arrays.fill(rawScratch, (byte) 0);
        }

        public int read(byte[] target, int offset, int length) {
            Objects.requireNonNull(target, "target");
            ensureOpen();
            Objects.checkFromIndexSize(offset, length, target.length);
            if (length == 0) return 0;
            if (position >= container.rawTotal) return -1;
            try {
                int copied = 0;
                while (copied < length && position < container.rawTotal) {
                    if (currentOrdinal < 0) selectCurrentBlock(findBlock(position));
                    int ordinal = currentOrdinal;
                    loadBlock(ordinal);
                    long withinLong = position - currentBlockStart;
                    int within = Math.toIntExact(withinLong);
                    int amount = Math.min(length - copied, loadedLength - within);
                    if (amount <= 0) {
                        throw new IllegalStateException("QCH1 cursor made no progress");
                    }
                    System.arraycopy(rawScratch, within, target, offset + copied, amount);
                    position = Math.addExact(position, amount);
                    copied += amount;
                    if (position == currentBlockEnd && position < container.rawTotal) {
                        selectCurrentBlock(Math.addExact(currentOrdinal, 1));
                    }
                }
                return copied;
            } catch (RuntimeException | Error failure) {
                close();
                throw failure;
            }
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            Arrays.fill(rawScratch, (byte) 0);
            loadedOrdinal = -1;
            loadedLength = 0;
            currentOrdinal = -1;
            currentBlockStart = 0L;
            currentBlockEnd = 0L;
            inflater.end();
            scratchLease.close();
            container.releaseCursor();
        }

        private int findBlock(long rawOffset) {
            int low = 0;
            int high = container.blockCount;
            while (low < high) {
                int middle = (low + high) >>> 1;
                if (container.rawStart(middle) <= rawOffset) low = middle + 1;
                else high = middle;
            }
            int result = low - 1;
            if (result < 0 || rawOffset >= container.rawStart(result)
                    + container.rawLength(result)) {
                throw new IllegalStateException("QCH1 directory does not contain cursor offset");
            }
            return result;
        }

        private void selectCurrentBlock(int ordinal) {
            if (ordinal < 0 || ordinal >= container.blockCount) {
                throw new IllegalStateException("QCH1 cursor block is out of range");
            }
            currentOrdinal = ordinal;
            currentBlockStart = container.rawStart(ordinal);
            currentBlockEnd = Math.addExact(currentBlockStart,
                    container.rawLength(ordinal));
        }

        private void loadBlock(int ordinal) {
            if (loadedOrdinal == ordinal) return;
            Arrays.fill(rawScratch, (byte) 0);
            loadedOrdinal = -1;
            loadedLength = 0;
            int rawLength = container.rawLength(ordinal);
            int encodedLength = container.encodedLength(ordinal);
            int mode = container.mode(ordinal);
            if (mode == RAW_MODE) {
                if (encodedLength != rawLength) {
                    throw new IllegalArgumentException("QCH1 RAW block length is invalid");
                }
                container.copyRawPayload(ordinal, rawScratch, rawLength);
            } else if (mode == DEFLATE_MODE) {
                if (encodedLength <= 0 || encodedLength >= rawLength) {
                    throw new IllegalArgumentException("QCH1 DEFLATE block length is invalid");
                }
                inflateBlock(ordinal, rawLength);
            } else {
                throw new IllegalArgumentException("QCH1 block mode is unsupported");
            }
            crc.reset();
            crc.update(rawScratch, 0, rawLength);
            if ((int) crc.getValue() != container.checksum(ordinal)) {
                Arrays.fill(rawScratch, (byte) 0);
                throw new IllegalArgumentException("QCH1 CRC-32 mismatch");
            }
            loadedOrdinal = ordinal;
            loadedLength = rawLength;
        }

        private void inflateBlock(int ordinal, int rawLength) {
            inflater.reset();
            container.setInflaterInput(inflater, ordinal);
            int written = 0;
            try {
                while (!inflater.finished() && written < rawLength) {
                    int amount = inflater.inflate(rawScratch, written, rawLength - written);
                    if (amount > 0) {
                        written = Math.addExact(written, amount);
                    } else if (inflater.needsDictionary()) {
                        throw new IllegalArgumentException("QCH1 DEFLATE dictionary is unsupported");
                    } else if (inflater.needsInput()) {
                        throw new IllegalArgumentException("QCH1 DEFLATE stream is truncated");
                    } else if (!inflater.finished()) {
                        throw new IllegalArgumentException("QCH1 DEFLATE stream made no progress");
                    }
                }
                if (written == rawLength && !inflater.finished()) {
                    int extra = inflater.inflate(rawScratch, rawLength - 1, 1);
                    if (extra > 0) {
                        throw new IllegalArgumentException("QCH1 DEFLATE output exceeds raw length");
                    }
                }
                if (!inflater.finished() || written != rawLength
                        || inflater.getBytesWritten() != rawLength
                        || inflater.getRemaining() != 0) {
                    throw new IllegalArgumentException(
                            "QCH1 DEFLATE length or trailing data is invalid");
                }
            } catch (DataFormatException malformed) {
                throw new IllegalArgumentException("QCH1 DEFLATE block is malformed", malformed);
            }
        }

        private void ensureOpen() {
            if (closed) throw new IllegalStateException("QCH1 cursor is closed");
            container.ensureOpen();
        }
    }

}
