package StockMainAction.model.core;

import StockMainAction.util.qch1.Qch1AllocationBudget;
import StockMainAction.util.qch1.Qch1StreamingContainer;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.AbstractList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.RandomAccess;

/**
 * Runtime-only append archive for length-delimited Career OrderBook query events.
 * Events use QCH1 sealed blocks and one bounded mutable tail; type indexes are primitive offsets.
 */
final class CareerOrderBookQueryHistoryEventStream implements AutoCloseable {
    enum Type {
        QUERY(1), CONSUMER(2), PASS(3);

        private final int code;
        Type(int code) { this.code = code; }
    }

    @FunctionalInterface
    interface Serializer {
        void write(DataOutputStream output) throws IOException;
    }

    @FunctionalInterface
    interface Decoder<T> {
        T read(DataInputStream input) throws IOException;
    }

    @FunctionalInterface
    interface LocatedDecoder<T> {
        T read(DataInputStream input, EventLocation location) throws IOException;
    }

    record EventLocation(long payloadStart, long payloadEnd, ArchivePosition current) {
        long position() { return current.position(); }
    }

    @FunctionalInterface
    interface ArchivePosition { long position(); }

    private static final int EVENT_HEADER_BYTES = 9;
    private static final int INITIAL_OFFSET_CAPACITY = 8;
    private static final int INITIAL_BLOCK_CAPACITY = 8;

    private final Qch1AllocationBudget budget;
    private final boolean frozen;
    private final OffsetIndex queries = new OffsetIndex();
    private final OffsetIndex consumers = new OffsetIndex();
    private final OffsetIndex passes = new OffsetIndex();

    private Qch1StreamingContainer.BlockLease[] blocks;
    private int blockCount;
    private Qch1AllocationBudget.Lease blocksLease;
    private long sealedRawBytes;
    private byte[] tail;
    private int tailLength;
    private Qch1AllocationBudget.Lease tailLease;
    private long rawBytes;
    private Qch1StreamingContainer readContainer;
    private Qch1StreamingContainer.Cursor readCursor;
    private int activeReadSessions;
    private boolean closed;

    CareerOrderBookQueryHistoryEventStream(Qch1AllocationBudget budget) {
        this(budget, false);
    }

    private CareerOrderBookQueryHistoryEventStream(Qch1AllocationBudget budget,
            boolean frozen) {
        this.budget = Objects.requireNonNull(budget, "budget");
        this.frozen = frozen;
        if (frozen) {
            tail = new byte[0];
            return;
        }
        tailLease = budget.reserve(Qch1StreamingContainer.MAX_RAW_BLOCK_BYTES);
        try {
            tail = new byte[Qch1StreamingContainer.MAX_RAW_BLOCK_BYTES];
        } catch (RuntimeException | Error failure) {
            tailLease.close();
            tailLease = null;
            throw failure;
        }
    }

    synchronized int size(Type type) {
        ensureOpen();
        return index(type).size;
    }

    /** Creates an immutable source cut with retained sealed blocks and private index arrays. */
    synchronized CareerOrderBookQueryHistoryEventStream freeze() {
        ensureOpen();
        if (activeReadSessions != 0) {
            throw new IllegalStateException("Career query event stream has an active reader");
        }
        CareerOrderBookQueryHistoryEventStream copy =
                new CareerOrderBookQueryHistoryEventStream(budget, true);
        int frozenBlockCount = Math.addExact(blockCount, tailLength == 0 ? 0 : 1);
        try {
            if (frozenBlockCount > 0) {
                copy.blocksLease = budget.reserve(arrayBytes(frozenBlockCount, Long.BYTES));
                copy.blocks = new Qch1StreamingContainer.BlockLease[frozenBlockCount];
                for (int index = 0; index < blockCount; index++) {
                    copy.blocks[index] = blocks[index].retain();
                }
                if (tailLength > 0) {
                    copy.blocks[blockCount] = Qch1StreamingContainer.sealBlock(
                            tail, 0, tailLength, budget);
                }
            }
            copy.blockCount = frozenBlockCount;
            copy.sealedRawBytes = rawBytes;
            copy.rawBytes = rawBytes;
            copy.queries.copyFrom(queries);
            copy.consumers.copyFrom(consumers);
            copy.passes.copyFrom(passes);
            return copy;
        } catch (RuntimeException | Error failure) {
            copy.close();
            throw failure;
        }
    }

    /** Builds a read-only indexed view over a privately owned QCH1 container. */
    static CareerOrderBookQueryHistoryEventStream fromQchContainer(
            Qch1StreamingContainer container, Qch1AllocationBudget budget,
            int expectedPasses, int expectedConsumers, int expectedQueries) {
        Objects.requireNonNull(container, "container");
        Objects.requireNonNull(budget, "budget");
        CareerOrderBookQueryHistoryEventStream result =
                new CareerOrderBookQueryHistoryEventStream(budget, true);
        result.readContainer = container;
        result.rawBytes = container.rawTotal();
        result.sealedRawBytes = result.rawBytes;
        Qch1AllocationBudget.Lease scratchLease = null;
        byte[] scratch = null;
        try {
            scratchLease = budget.reserve(8_192L);
            scratch = new byte[8_192];
            int queriesForNextConsumer = 0;
            long previousConsumerPass = 0L;
            int previousConsumerOrdinal = -1;
            try (Qch1StreamingContainer.Cursor cursor = container.openCursor()) {
                while (cursor.position() < result.rawBytes) {
                    long eventOffset = cursor.position();
                    readExactly(cursor, scratch, EVENT_HEADER_BYTES);
                    ByteBuffer header = ByteBuffer.wrap(scratch, 0, EVENT_HEADER_BYTES)
                            .order(ByteOrder.BIG_ENDIAN);
                    int typeCode = Byte.toUnsignedInt(header.get());
                    long payloadLength = header.getLong();
                    Type type = switch (typeCode) {
                        case 1 -> Type.QUERY;
                        case 2 -> Type.CONSUMER;
                        case 3 -> Type.PASS;
                        default -> throw new IllegalArgumentException(
                                "Career query event type is unsupported");
                    };
                    if (payloadLength < 0L
                            || payloadLength > result.rawBytes - cursor.position()) {
                        throw new IllegalArgumentException(
                                "Career query event length is invalid");
                    }
                    int prefixLength = switch (type) {
                        case QUERY, CONSUMER -> 20;
                        case PASS -> 32;
                    };
                    if (payloadLength < prefixLength) {
                        throw new IllegalArgumentException(
                                "Career query event record is truncated");
                    }
                    readExactly(cursor, scratch, prefixLength);
                    ByteBuffer prefix = ByteBuffer.wrap(scratch, 0, prefixLength)
                            .order(ByteOrder.BIG_ENDIAN);
                    if (type == Type.QUERY) {
                        long sequence = prefix.getLong();
                        long consumerSequence = prefix.getLong();
                        int ordinal = prefix.getInt();
                        if (sequence != result.queries.size
                                || consumerSequence != result.consumers.size
                                || ordinal != queriesForNextConsumer) {
                            throw new IllegalArgumentException(
                                    "Career query event order is invalid");
                        }
                        queriesForNextConsumer = Math.addExact(queriesForNextConsumer, 1);
                    } else if (type == Type.CONSUMER) {
                        long sequence = prefix.getLong();
                        long passStamp = prefix.getLong();
                        int ordinal = prefix.getInt();
                        if (sequence != result.consumers.size
                                || (passStamp == previousConsumerPass
                                        ? ordinal != previousConsumerOrdinal + 1
                                        : passStamp <= previousConsumerPass || ordinal != 0)) {
                            throw new IllegalArgumentException(
                                    "Career consumer event order is invalid");
                        }
                        previousConsumerPass = passStamp;
                        previousConsumerOrdinal = ordinal;
                        queriesForNextConsumer = 0;
                    } else {
                        long sequence = prefix.getLong();
                        prefix.getLong();
                        int firstConsumer = prefix.getInt();
                        int consumerCount = prefix.getInt();
                        prefix.getInt();
                        int kindCount = prefix.getInt();
                        if (sequence != result.passes.size || queriesForNextConsumer != 0
                                || firstConsumer < 0 || consumerCount <= 0
                                || consumerCount != kindCount
                                || (long) firstConsumer + consumerCount
                                        != result.consumers.size) {
                            throw new IllegalArgumentException(
                                    "Career pass event order is invalid");
                        }
                    }
                    result.index(type).addDecodedOffset(eventOffset);
                    long remaining = payloadLength - prefixLength;
                    while (remaining > 0L) {
                        int amount = (int) Math.min((long) scratch.length, remaining);
                        int copied = cursor.read(scratch, 0, amount);
                        if (copied <= 0) {
                            throw new IllegalArgumentException(
                                    "Career query event payload is truncated");
                        }
                        remaining -= copied;
                    }
                }
            }
            if (result.passes.size != expectedPasses
                    || result.consumers.size != expectedConsumers
                    || result.queries.size != expectedQueries) {
                throw new IllegalArgumentException(
                        "Career query event occurrence counts differ from header");
            }
            return result;
        } catch (RuntimeException | Error failure) {
            result.close();
            throw failure;
        } finally {
            if (scratch != null) Arrays.fill(scratch, (byte) 0);
            if (scratchLease != null) scratchLease.close();
        }
    }

    private static void readExactly(Qch1StreamingContainer.Cursor cursor,
            byte[] target, int length) {
        int copied = 0;
        while (copied < length) {
            int amount = cursor.read(target, copied, length - copied);
            if (amount <= 0) {
                throw new IllegalArgumentException("Career query event header is truncated");
            }
            copied += amount;
        }
    }

    synchronized long getRawOffset(Type type, int occurrenceIndex) {
        ensureOpen();
        return index(type).offset(occurrenceIndex);
    }

    synchronized long rawBytes() {
        ensureOpen();
        return rawBytes;
    }

    synchronized long estimatedLogicalBytes() {
        ensureOpen();
        long estimate = rawBytes;
        estimate = Math.addExact(estimate, indexBytes(queries));
        estimate = Math.addExact(estimate, indexBytes(consumers));
        return Math.addExact(estimate, indexBytes(passes));
    }

    synchronized CareerOrderBookSlot9LifecycleBudget lifecycleBudget() {
        ensureOpen();
        if (!(budget instanceof CareerOrderBookSlot9LifecycleBudget slot9Budget)) {
            throw new IllegalStateException(
                    "Career query event stream is not bound to a slot-9 lifecycle budget");
        }
        return slot9Budget;
    }

    static long estimateLogicalBytes(long rawBytes, int passCount,
            int consumerCount, int queryCount) {
        if (rawBytes < 0L || passCount < 0 || consumerCount < 0 || queryCount < 0) {
            return Long.MAX_VALUE;
        }
        try {
            long estimate = rawBytes;
            estimate = Math.addExact(estimate, decodedIndexBytes(passCount));
            estimate = Math.addExact(estimate, decodedIndexBytes(consumerCount));
            return Math.addExact(estimate, decodedIndexBytes(queryCount));
        } catch (ArithmeticException overflow) {
            return Long.MAX_VALUE;
        }
    }

    private static long decodedIndexBytes(int count) {
        if (count == 0) return 0L;
        int capacity = INITIAL_OFFSET_CAPACITY;
        while (capacity < count) capacity = Math.multiplyExact(capacity, 2);
        return arrayBytes(capacity, Long.BYTES);
    }

    boolean hasSameRawValues(CareerOrderBookQueryHistoryEventStream other) {
        Objects.requireNonNull(other, "other");
        long length = rawBytes();
        if (length != other.rawBytes()) return false;
        Qch1AllocationBudget.Lease leftLease = budget.reserve(8_192L);
        Qch1AllocationBudget.Lease rightLease = null;
        byte[] left = null;
        byte[] right = null;
        try {
            rightLease = other.budget.reserve(8_192L);
            left = new byte[8_192];
            right = new byte[8_192];
            try (DataInputStream a = openRawInput(0L, length);
                    DataInputStream b = other.openRawInput(0L, length)) {
                long remaining = length;
                while (remaining > 0L) {
                    int amount = (int) Math.min((long) left.length, remaining);
                    a.readFully(left, 0, amount);
                    b.readFully(right, 0, amount);
                    if (!Arrays.equals(left, 0, amount, right, 0, amount)) return false;
                    remaining -= amount;
                }
                return true;
            } catch (IOException failure) {
                throw new IllegalStateException("Career query event comparison failed", failure);
            }
        } finally {
            if (left != null) Arrays.fill(left, (byte) 0);
            if (right != null) Arrays.fill(right, (byte) 0);
            if (rightLease != null) rightLease.close();
            leftLease.close();
        }
    }

    private static long indexBytes(OffsetIndex index) {
        return index.offsets == null ? 0L : arrayBytes(index.offsets.length, Long.BYTES);
    }

    synchronized long qchContainerLength(long remainingFrameBytes) {
        ensureOpen();
        if (tailLength != 0) {
            throw new IllegalStateException("QCH1 query snapshot must be frozen before encoding");
        }
        if (readContainer != null) {
            long encodedLength = readContainer.encodedLength();
            if (encodedLength > remainingFrameBytes) {
                throw new IllegalArgumentException("QCH1 query container exceeds frame budget");
            }
            return encodedLength;
        }
        try (Qch1StreamingContainer container = Qch1StreamingContainer.compose(
                blocks == null ? List.of() : Arrays.asList(blocks).subList(0, blockCount),
                budget, remainingFrameBytes)) {
            return container.encodedLength();
        }
    }

    synchronized void writeQchContainer(OutputStream output, long remainingFrameBytes)
            throws IOException {
        ensureOpen();
        Objects.requireNonNull(output, "output");
        if (tailLength != 0) {
            throw new IllegalStateException("QCH1 query snapshot must be frozen before encoding");
        }
        if (readContainer != null) {
            if (readContainer.encodedLength() > remainingFrameBytes) {
                throw new IllegalArgumentException("QCH1 query container exceeds frame budget");
            }
            readContainer.writeOriginalTo(output);
            return;
        }
        try (Qch1StreamingContainer container = Qch1StreamingContainer.compose(
                blocks == null ? List.of() : Arrays.asList(blocks).subList(0, blockCount),
                budget, remainingFrameBytes)) {
            container.writeOriginalTo(output);
        }
    }

    synchronized void ensureCapacity(Type type, int minimumCapacity) {
        ensureOpen();
        ensureWritable();
        index(type).ensureCapacity(minimumCapacity);
    }

    /** Writes the payload twice: first to count it, then into staged QCH1 blocks. */
    synchronized long append(Type type, Serializer serializer) {
        ensureOpen();
        ensureWritable();
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(serializer, "serializer");
        OffsetIndex index = index(type);
        index.ensureCapacity(Math.addExact(index.size, 1));

        CountingOutputStream counter = new CountingOutputStream();
        try {
            serializer.write(new DataOutputStream(counter));
        } catch (IOException failure) {
            throw new IllegalStateException("Career query event count pass failed", failure);
        }
        long payloadLength = counter.count;
        if (payloadLength < 0L) {
            throw new IllegalStateException("Career query event payload length overflowed");
        }
        long recordLength = Math.addExact(EVENT_HEADER_BYTES, payloadLength);
        long nextRawBytes = Math.addExact(rawBytes, recordLength);
        long fullBlockBytes = Math.addExact((long) tailLength, recordLength);
        long newBlockCountLong = fullBlockBytes / Qch1StreamingContainer.MAX_RAW_BLOCK_BYTES;
        int newBlockCount = Math.toIntExact(newBlockCountLong);
        ensureBlockCapacity(Math.addExact(blockCount, newBlockCount));

        long eventOffset = rawBytes;
        StagedAppend staged = new StagedAppend(newBlockCount);
        try {
            DataOutputStream output = new DataOutputStream(staged.output);
            output.writeByte(type.code);
            output.writeLong(payloadLength);
            serializer.write(output);
            output.flush();
            if (staged.bytesWritten != recordLength
                    || staged.sealedBlockCount != newBlockCount) {
                throw new IllegalStateException(
                        "Career query event count and write passes differ");
            }

            if (newBlockCount > 0) invalidateReader();
            for (int i = 0; i < staged.sealedBlockCount; i++) {
                blocks[blockCount + i] = staged.sealedBlocks[i];
                staged.sealedBlocks[i] = null;
            }
            blockCount = Math.addExact(blockCount, newBlockCount);
            sealedRawBytes = Math.addExact(sealedRawBytes,
                    Math.multiplyExact((long) newBlockCount,
                            Qch1StreamingContainer.MAX_RAW_BLOCK_BYTES));
            byte[] oldTail = tail;
            Qch1AllocationBudget.Lease oldTailLease = tailLease;
            tail = staged.tail;
            tailLease = staged.tailLease;
            tailLength = staged.tailLength;
            staged.tail = null;
            staged.tailLease = null;
            Arrays.fill(oldTail, (byte) 0);
            oldTailLease.close();
            rawBytes = nextRawBytes;
            index.offsets[index.size] = eventOffset;
            index.size = Math.addExact(index.size, 1);
            staged.close();
            return eventOffset;
        } catch (IOException failure) {
            staged.close();
            throw new IllegalStateException("Career query event write pass failed", failure);
        } catch (RuntimeException | Error failure) {
            staged.close();
            throw failure;
        }
    }

    synchronized <T> T get(Type type, int index, Decoder<T> decoder) {
        Objects.requireNonNull(decoder, "decoder");
        return getLocated(type, index, (input, location) -> decoder.read(input));
    }

    synchronized <T> T getLocated(Type type, int index, LocatedDecoder<T> decoder) {
        ensureOpen();
        Objects.requireNonNull(decoder, "decoder");
        boolean ownReadSession = activeReadSessions == 0;
        if (ownReadSession) activeReadSessions = 1;
        try {
            return readEvent(type, index, decoder);
        } finally {
            if (ownReadSession) {
                activeReadSessions = 0;
                closeReadCursor();
            }
        }
    }

    synchronized ReadSession openReadSession() {
        ensureOpen();
        ReadSession session = new ReadSession();
        activeReadSessions = Math.addExact(activeReadSessions, 1);
        return session;
    }

    private <T> T readEvent(Type type, int index, LocatedDecoder<T> decoder) {
        OffsetIndex offsets = index(type);
        if (index < 0 || index >= offsets.size) {
            throw new IndexOutOfBoundsException(index);
        }
        long offset = offsets.offsets[index];
        if (rawBytes - offset < EVENT_HEADER_BYTES) {
            throw new IllegalStateException("Career query event header is truncated");
        }
        long payloadLength;
        try (DataInputStream header = new DataInputStream(
                new ArchiveInput(offset, EVENT_HEADER_BYTES))) {
            if (header.readUnsignedByte() != type.code) {
                throw new IllegalStateException("Career query event type index is corrupt");
            }
            payloadLength = header.readLong();
            if (header.read() != -1 || payloadLength < 0L
                    || Math.addExact(Math.addExact(offset, EVENT_HEADER_BYTES), payloadLength)
                            > rawBytes) {
                throw new IllegalStateException("Career query event length is invalid");
            }
        } catch (IOException failure) {
            throw new IllegalStateException("Career query event header cannot be read", failure);
        }
        long payloadStart = Math.addExact(offset, EVENT_HEADER_BYTES);
        ArchiveInput payloadSource = new ArchiveInput(payloadStart, payloadLength);
        try (DataInputStream payload = new DataInputStream(payloadSource)) {
            T result = decoder.read(payload, new EventLocation(payloadStart,
                    Math.addExact(payloadStart, payloadLength), payloadSource::position));
            if (payload.read() != -1) {
                throw new IllegalStateException("Career query event has trailing payload bytes");
            }
            return result;
        } catch (IOException failure) {
            throw new IllegalStateException("Career query event payload cannot be read", failure);
        }
    }

    DataInputStream openRawInput(long position, long length) {
        ReadSession session;
        synchronized (this) {
            ensureOpen();
            if (position < 0L || length < 0L || position > rawBytes - length) {
                throw new IllegalArgumentException("Career query archive range is invalid");
            }
            session = openReadSession();
        }
        try {
            ArchiveInput input = new ArchiveInput(position, length);
            InputStream managed = new InputStream() {
                private boolean closed;

                @Override public int read() throws IOException { return input.read(); }

                @Override public int read(byte[] target, int offset, int amount)
                        throws IOException {
                    return input.read(target, offset, amount);
                }

                @Override public int available() { return input.available(); }

                @Override public void close() {
                    if (closed) return;
                    closed = true;
                    session.close();
                }
            };
            return new DataInputStream(managed);
        } catch (RuntimeException | Error failure) {
            try {
                session.close();
            } catch (RuntimeException | Error releaseFailure) {
                failure.addSuppressed(releaseFailure);
            }
            throw failure;
        }
    }

    synchronized boolean sameRawRange(long leftPosition, long rightPosition, long length) {
        try (RawRangeComparator comparison = openRawRangeComparator()) {
            return comparison.same(leftPosition, rightPosition, length);
        }
    }

    synchronized RawRangeComparator openRawRangeComparator() {
        ensureOpen();
        Qch1AllocationBudget.Lease scratchLease = budget.reserve(8_192L);
        byte[] left = null;
        byte[] right = null;
        ReadSession session = null;
        try {
            left = new byte[4_096];
            right = new byte[4_096];
            session = openReadSession();
            return new RawRangeComparator(session, left, right, scratchLease);
        } catch (RuntimeException | Error failure) {
            if (session != null) session.close();
            if (left != null) Arrays.fill(left, (byte) 0);
            if (right != null) Arrays.fill(right, (byte) 0);
            scratchLease.close();
            throw failure;
        }
    }

    final class RawRangeComparator implements AutoCloseable {
        private final ReadSession session;
        private final byte[] left;
        private final byte[] right;
        private Qch1AllocationBudget.Lease scratchLease;
        private boolean comparatorClosed;

        private RawRangeComparator(ReadSession session, byte[] left, byte[] right,
                Qch1AllocationBudget.Lease scratchLease) {
            this.session = session;
            this.left = left;
            this.right = right;
            this.scratchLease = scratchLease;
        }

        synchronized boolean same(long leftPosition, long rightPosition, long length) {
            synchronized (CareerOrderBookQueryHistoryEventStream.this) {
                ensureOpen();
                if (comparatorClosed) {
                    throw new IllegalStateException(
                            "Career query raw comparator is closed");
                }
                if (length < 0L || leftPosition < 0L || rightPosition < 0L
                        || leftPosition > rawBytes - length
                        || rightPosition > rawBytes - length) {
                    throw new IllegalArgumentException(
                            "Career query raw comparison range is invalid");
                }
                if (leftPosition == rightPosition || length == 0L) return true;
                try {
                    long compared = 0L;
                    while (compared < length) {
                        int requested = (int) Math.min((long) left.length, length - compared);
                        int leftCount = copyAt(leftPosition + compared, left, 0, requested);
                        int rightCount = copyAt(rightPosition + compared, right, 0, requested);
                        if (leftCount <= 0 || rightCount <= 0) {
                            throw new IllegalStateException(
                                    "Career query raw comparison range ended unexpectedly");
                        }
                        int count = Math.min(leftCount, rightCount);
                        for (int index = 0; index < count; index++) {
                            if (left[index] != right[index]) return false;
                        }
                        compared = Math.addExact(compared, count);
                    }
                    return true;
                } catch (IOException failure) {
                    throw new IllegalStateException(
                            "Career query raw comparison could not read its range", failure);
                }
            }
        }

        @Override
        public synchronized void close() {
            if (comparatorClosed) return;
            comparatorClosed = true;
            Arrays.fill(left, (byte) 0);
            Arrays.fill(right, (byte) 0);
            session.close();
            if (scratchLease != null) {
                scratchLease.close();
                scratchLease = null;
            }
        }
    }

    <T> List<T> view(Type type, Decoder<T> decoder) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(decoder, "decoder");
        return new EventView<>(type, decoder);
    }

    <T> List<T> locatedView(Type type, LocatedDecoder<T> decoder) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(decoder, "decoder");
        return new LocatedEventView<>(type, decoder);
    }

    @Override
    public synchronized void close() {
        if (closed) return;
        if (activeReadSessions != 0) {
            throw new IllegalStateException("Career query event reader is still active");
        }
        invalidateReader();
        closed = true;
        if (blocks != null) {
            for (int index = 0; index < blockCount; index++) {
                Qch1StreamingContainer.BlockLease block = blocks[index];
                blocks[index] = null;
                if (block != null) block.close();
            }
            Arrays.fill(blocks, null);
            blocks = null;
            blocksLease.close();
            blocksLease = null;
        }
        if (tail != null) {
            Arrays.fill(tail, (byte) 0);
            tail = null;
        }
        if (tailLease != null) {
            tailLease.close();
            tailLease = null;
        }
        queries.close();
        consumers.close();
        passes.close();
        rawBytes = 0L;
        sealedRawBytes = 0L;
        tailLength = 0;
        blockCount = 0;
    }

    private void ensureBlockCapacity(int minimumCapacity) {
        if (minimumCapacity == 0 || blocks != null && minimumCapacity <= blocks.length) return;
        int next = blocks == null ? INITIAL_BLOCK_CAPACITY : blocks.length;
        while (next < minimumCapacity) next = Math.multiplyExact(next, 2);
        Qch1AllocationBudget.Lease newLease = budget.reserve(arrayBytes(next,
                Long.BYTES));
        Qch1StreamingContainer.BlockLease[] expanded = null;
        try {
            expanded = new Qch1StreamingContainer.BlockLease[next];
            if (blocks != null) System.arraycopy(blocks, 0, expanded, 0, blockCount);
        } catch (RuntimeException | Error failure) {
            newLease.close();
            throw failure;
        }
        Qch1StreamingContainer.BlockLease[] old = blocks;
        Qch1AllocationBudget.Lease oldLease = blocksLease;
        blocks = expanded;
        blocksLease = newLease;
        if (old != null) {
            Arrays.fill(old, null);
            oldLease.close();
        }
    }

    private OffsetIndex index(Type type) {
        return switch (Objects.requireNonNull(type, "type")) {
            case QUERY -> queries;
            case CONSUMER -> consumers;
            case PASS -> passes;
        };
    }

    private void invalidateReader() {
        closeReadCursor();
        if (readContainer != null) {
            readContainer.close();
            readContainer = null;
        }
    }

    private void closeReadCursor() {
        if (readCursor != null) {
            readCursor.close();
            readCursor = null;
        }
    }

    private synchronized int copyAt(long position, byte[] target, int offset, int length)
            throws IOException {
        ensureOpen();
        Objects.checkFromIndexSize(offset, length, target.length);
        if (position < 0L || position >= rawBytes || length == 0) return -1;
        if (position >= sealedRawBytes) {
            int tailOffset = Math.toIntExact(position - sealedRawBytes);
            int amount = Math.min(length, tailLength - tailOffset);
            if (amount <= 0) throw new IOException("Career query event tail is truncated");
            System.arraycopy(tail, tailOffset, target, offset, amount);
            return amount;
        }
        ensureReader();
        long cursorPosition = readCursor.position();
        if (cursorPosition != position) readCursor.seek(position);
        int amount = Math.min(length, Math.toIntExact(sealedRawBytes - position));
        int copied = readCursor.read(target, offset, amount);
        if (copied <= 0) throw new IOException("Career query event block is truncated");
        return copied;
    }

    private void ensureReader() {
        if (readCursor != null) return;
        if (readContainer == null) {
            if (blockCount <= 0) {
                throw new IllegalStateException("Career query event blocks are empty");
            }
            readContainer = Qch1StreamingContainer.compose(
                    Arrays.asList(blocks).subList(0, blockCount), budget,
                    Qch1StreamingContainer.MAX_ENCODED_BYTES);
        }
        try {
            readCursor = readContainer.openCursor();
        } catch (RuntimeException | Error failure) {
            readContainer.close();
            readContainer = null;
            throw failure;
        }
    }

    private void ensureOpen() {
        if (closed) throw new IllegalStateException("Career query event stream is closed");
    }

    private void ensureWritable() {
        if (frozen) throw new IllegalStateException("Career query event snapshot is immutable");
    }

    private static long arrayBytes(int capacity, int elementBytes) {
        long payload = Math.multiplyExact((long) capacity, elementBytes);
        return Math.addExact(Math.addExact(payload, 32L), 7L) & ~7L;
    }

    private final class StagedAppend implements AutoCloseable {
        private Qch1StreamingContainer.BlockLease[] sealedBlocks;
        private Qch1AllocationBudget.Lease sealedBlocksLease;
        private int sealedBlockCount;
        private byte[] tail;
        private Qch1AllocationBudget.Lease tailLease;
        private int tailLength;
        private long bytesWritten;
        private boolean closed;
        private final OutputStream output = new OutputStream() {
            @Override public void write(int value) {
                ensureAppendOpen();
                tail[tailLength++] = (byte) value;
                bytesWritten = Math.addExact(bytesWritten, 1L);
                sealFullTailIfNeeded();
            }

            @Override public void write(byte[] source, int offset, int length) {
                Objects.requireNonNull(source, "source");
                Objects.checkFromIndexSize(offset, length, source.length);
                ensureAppendOpen();
                int remaining = length;
                int sourceOffset = offset;
                while (remaining > 0) {
                    int amount = Math.min(remaining, tail.length - tailLength);
                    System.arraycopy(source, sourceOffset, tail, tailLength, amount);
                    tailLength += amount;
                    sourceOffset += amount;
                    remaining -= amount;
                    bytesWritten = Math.addExact(bytesWritten, amount);
                    sealFullTailIfNeeded();
                }
            }
        };

        private StagedAppend(int expectedNewBlocks) {
            try {
                if (expectedNewBlocks > 0) {
                    sealedBlocksLease = budget.reserve(arrayBytes(expectedNewBlocks, Long.BYTES));
                    sealedBlocks = new Qch1StreamingContainer.BlockLease[expectedNewBlocks];
                }
                tailLease = budget.reserve(Qch1StreamingContainer.MAX_RAW_BLOCK_BYTES);
                tail = new byte[Qch1StreamingContainer.MAX_RAW_BLOCK_BYTES];
                System.arraycopy(CareerOrderBookQueryHistoryEventStream.this.tail,
                        0, tail, 0, CareerOrderBookQueryHistoryEventStream.this.tailLength);
                tailLength = CareerOrderBookQueryHistoryEventStream.this.tailLength;
            } catch (RuntimeException | Error failure) {
                if (tail != null) {
                    Arrays.fill(tail, (byte) 0);
                    tail = null;
                }
                if (tailLease != null) {
                    tailLease.close();
                    tailLease = null;
                }
                if (sealedBlocks != null) {
                    Arrays.fill(sealedBlocks, null);
                    sealedBlocks = null;
                }
                if (sealedBlocksLease != null) {
                    sealedBlocksLease.close();
                    sealedBlocksLease = null;
                }
                throw failure;
            }
        }

        private void sealFullTailIfNeeded() {
            if (tailLength != tail.length) return;
            if (sealedBlocks == null || sealedBlockCount >= sealedBlocks.length) {
                throw new IllegalStateException("Career query event staged block count changed");
            }
            sealedBlocks[sealedBlockCount++] = Qch1StreamingContainer.sealBlock(
                    tail, 0, tailLength, budget);
            Arrays.fill(tail, (byte) 0);
            tailLength = 0;
        }

        private void ensureAppendOpen() {
            if (closed || tail == null) throw new IllegalStateException("Career event append is closed");
        }

        @Override public void close() {
            if (closed) return;
            closed = true;
            if (sealedBlocks != null) {
                for (int index = sealedBlockCount - 1; index >= 0; index--) {
                    Qch1StreamingContainer.BlockLease block = sealedBlocks[index];
                    sealedBlocks[index] = null;
                    if (block != null) block.close();
                }
                Arrays.fill(sealedBlocks, null);
                sealedBlocks = null;
            }
            if (sealedBlocksLease != null) {
                sealedBlocksLease.close();
                sealedBlocksLease = null;
            }
            if (tail != null) {
                Arrays.fill(tail, (byte) 0);
                tail = null;
            }
            if (tailLease != null) {
                tailLease.close();
                tailLease = null;
            }
        }
    }

    private final class OffsetIndex implements AutoCloseable {
        private long[] offsets;
        private int size;
        private Qch1AllocationBudget.Lease lease;

        private void copyFrom(OffsetIndex source) {
            if (offsets != null || size != 0 || lease != null) {
                throw new IllegalStateException("Career query event index is already initialized");
            }
            if (source.size == 0) return;
            lease = budget.reserve(arrayBytes(source.size, Long.BYTES));
            try {
                offsets = new long[source.size];
                System.arraycopy(source.offsets, 0, offsets, 0, source.size);
                size = source.size;
            } catch (RuntimeException | Error failure) {
                if (offsets != null) {
                    Arrays.fill(offsets, 0L);
                    offsets = null;
                }
                lease.close();
                lease = null;
                throw failure;
            }
        }

        private long offset(int index) {
            if (index < 0 || index >= size) throw new IndexOutOfBoundsException(index);
            return offsets[index];
        }

        private void addDecodedOffset(long offset) {
            ensureCapacity(Math.addExact(size, 1));
            offsets[size] = offset;
            size = Math.addExact(size, 1);
        }

        private void ensureCapacity(int minimumCapacity) {
            if (minimumCapacity < 0) throw new IllegalArgumentException("event count is negative");
            if (offsets != null && minimumCapacity <= offsets.length) return;
            int next = offsets == null ? INITIAL_OFFSET_CAPACITY : offsets.length;
            while (next < minimumCapacity) next = Math.multiplyExact(next, 2);
            Qch1AllocationBudget.Lease nextLease = budget.reserve(arrayBytes(next, Long.BYTES));
            long[] expanded = null;
            try {
                expanded = new long[next];
                if (offsets != null) System.arraycopy(offsets, 0, expanded, 0, size);
            } catch (RuntimeException | Error failure) {
                nextLease.close();
                throw failure;
            }
            long[] old = offsets;
            Qch1AllocationBudget.Lease oldLease = lease;
            offsets = expanded;
            lease = nextLease;
            if (old != null) {
                Arrays.fill(old, 0L);
                oldLease.close();
            }
        }

        @Override public void close() {
            if (offsets != null) {
                Arrays.fill(offsets, 0L);
                offsets = null;
                lease.close();
                lease = null;
            }
            size = 0;
        }
    }

    private final class EventView<T> extends AbstractList<T> implements RandomAccess {
        private final Type type;
        private final Decoder<T> decoder;

        private EventView(Type type, Decoder<T> decoder) {
            this.type = type;
            this.decoder = decoder;
        }

        @Override public T get(int index) {
            return CareerOrderBookQueryHistoryEventStream.this.get(type, index, decoder);
        }

        @Override public int size() {
            return CareerOrderBookQueryHistoryEventStream.this.size(type);
        }
    }

    private final class LocatedEventView<T> extends AbstractList<T> implements RandomAccess {
        private final Type type;
        private final LocatedDecoder<T> decoder;

        private LocatedEventView(Type type, LocatedDecoder<T> decoder) {
            this.type = type;
            this.decoder = decoder;
        }

        @Override public T get(int index) {
            return CareerOrderBookQueryHistoryEventStream.this.getLocated(type, index, decoder);
        }

        @Override public int size() {
            return CareerOrderBookQueryHistoryEventStream.this.size(type);
        }
    }

    final class ReadSession implements AutoCloseable {
        private boolean released;

        private ReadSession() { }

        @Override public void close() {
            synchronized (CareerOrderBookQueryHistoryEventStream.this) {
                if (released) return;
                released = true;
                if (activeReadSessions <= 0) {
                    throw new IllegalStateException("Career query event read session underflow");
                }
                activeReadSessions--;
                if (activeReadSessions == 0) closeReadCursor();
            }
        }
    }

    private final class ArchiveInput extends InputStream {
        private final byte[] singleByte = new byte[1];
        private long position;
        private long remaining;

        private ArchiveInput(long position, long remaining) {
            this.position = position;
            this.remaining = remaining;
        }

        private long position() { return position; }

        @Override public int read() throws IOException {
            int count = read(singleByte, 0, 1);
            return count < 0 ? -1 : singleByte[0] & 0xff;
        }

        @Override public int read(byte[] target, int offset, int length) throws IOException {
            Objects.requireNonNull(target, "target");
            Objects.checkFromIndexSize(offset, length, target.length);
            if (length == 0) return 0;
            if (remaining == 0L) return -1;
            int requested = (int) Math.min((long) length, remaining);
            int copied = copyAt(position, target, offset, requested);
            if (copied <= 0) throw new IOException("Career query event ended unexpectedly");
            position = Math.addExact(position, copied);
            remaining -= copied;
            return copied;
        }

        @Override public int available() {
            return (int) Math.min((long) Integer.MAX_VALUE, remaining);
        }

        @Override public void close() { }
    }

    private static final class CountingOutputStream extends OutputStream {
        private long count;
        @Override public void write(int value) { count = Math.addExact(count, 1L); }
        @Override public void write(byte[] source, int offset, int length) {
            Objects.requireNonNull(source, "source");
            Objects.checkFromIndexSize(offset, length, source.length);
            count = Math.addExact(count, length);
        }
    }

}
