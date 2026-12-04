package StockMainAction.util.qch1;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import StockMainAction.persistence.career.CareerQch1BoundedContainerCodec;
import org.junit.Test;

public class Qch1StreamingContainerTest {
    private static final int HEADER_BYTES = 20;
    private static final int DIRECTORY_BYTES = 16;
    private static final int BLOCK_HEADER_BYTES = 17;

    @Test
    public void encodesAndReadsRawStreamLargerThan128MiBWithoutRawSizedAllocation()
            throws IOException {
        long rawTotal = (long) Qch1StreamingContainer.MAX_ENCODED_BYTES + 17L;
        TrackingBudget budget = new TrackingBudget(Long.MAX_VALUE);
        Qch1StreamingContainer container = Qch1StreamingContainer.encode(
                new RepeatingZeroInputStream(rawTotal), budget,
                Qch1StreamingContainer.MAX_ENCODED_BYTES);
        try (container) {
            assertEquals(rawTotal, container.rawTotal());
            assertTrue(container.encodedLength() < Qch1StreamingContainer.MAX_ENCODED_BYTES);
            assertTrue("raw stream is not retained as one raw-sized allocation",
                    budget.peak < rawTotal);

            try (Qch1StreamingContainer.Cursor cursor = container.openCursor()) {
                cursor.seek(rawTotal - 1L);
                byte[] last = new byte[1];
                assertEquals(1, cursor.read(last, 0, 1));
                assertEquals(0, last[0]);
                assertEquals(-1, cursor.read(last, 0, 1));
            }

            ByteArrayOutputStream encoded = new ByteArrayOutputStream();
            container.writeOriginalTo(encoded);
            assertEquals(container.encodedLength(), encoded.size());
            try (Qch1StreamingContainer decoded =
                    Qch1StreamingContainer.decode(encoded.toByteArray(), budget);
                 Qch1StreamingContainer.Cursor cursor = decoded.openCursor()) {
                assertEquals(rawTotal, decoded.rawTotal());
                cursor.seek(rawTotal - 2L);
                byte[] tail = new byte[2];
                assertEquals(2, cursor.read(tail, 0, tail.length));
                assertArrayEquals(new byte[] {0, 0}, tail);
            }
        }
        assertEquals(0L, budget.used);
    }

    @Test
    public void decodesPartialBlocksCopiesInputAndReemitsExactBytes() throws IOException {
        byte[] raw = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10};
        byte[] encoded = rawBlocks(new byte[][] {
            {1, 2, 3}, {4, 5, 6, 7, 8}, {9, 10}
        });
        byte[] expectedEncoded = encoded.clone();
        TrackingBudget budget = new TrackingBudget(Long.MAX_VALUE);
        try (Qch1StreamingContainer container =
                Qch1StreamingContainer.decode(encoded, budget)) {
            Arrays.fill(encoded, (byte) 0);
            assertEquals(raw.length, container.rawTotal());
            assertEquals(3, container.blockCount());
            try (Qch1StreamingContainer.Cursor cursor = container.openCursor()) {
                byte[] actual = new byte[raw.length];
                assertEquals(raw.length, cursor.read(actual, 0, actual.length));
                assertArrayEquals(raw, actual);
                cursor.seek(4L);
                byte[] middle = new byte[3];
                assertEquals(3, cursor.read(middle, 0, middle.length));
                assertArrayEquals(new byte[] {5, 6, 7}, middle);
            }
            ByteArrayOutputStream reemitted = new ByteArrayOutputStream();
            container.writeOriginalTo(reemitted);
            assertArrayEquals(expectedEncoded, reemitted.toByteArray());
        }
        assertEquals(0L, budget.used);
    }

    @Test
    public void cursorLeasePreventsContainerCloseUntilCursorCloses() throws IOException {
        TrackingBudget budget = new TrackingBudget(Long.MAX_VALUE);
        Qch1StreamingContainer container = Qch1StreamingContainer.encode(
                new ByteArrayInputStream(new byte[] {3, 4, 5}), budget,
                Qch1StreamingContainer.MAX_ENCODED_BYTES);
        Qch1StreamingContainer.Cursor cursor = container.openCursor();
        try {
            container.close();
            fail("container close must reject an active cursor lease");
        } catch (IllegalStateException expected) {
            byte[] actual = new byte[3];
            assertEquals(3, cursor.read(actual, 0, actual.length));
            assertArrayEquals(new byte[] {3, 4, 5}, actual);
        }
        cursor.close();
        container.close();
        container.close();
        assertEquals(0L, budget.used);
        try {
            container.rawTotal();
            fail("closed container must reject operations");
        } catch (IllegalStateException expected) {
            // Expected after container close.
        }
    }

    @Test
    public void rejectsStructurallyValidDeflateWithTrailingByte() throws IOException {
        byte[] raw = new byte[4_096];
        Arrays.fill(raw, (byte) 'R');
        byte[] encoded = deflatedContainerWithTrailingByte(raw);
        TrackingBudget budget = new TrackingBudget(Long.MAX_VALUE);
        try (Qch1StreamingContainer container =
                Qch1StreamingContainer.decode(encoded, budget);
             Qch1StreamingContainer.Cursor cursor = container.openCursor()) {
            try {
                cursor.read(new byte[raw.length], 0, raw.length);
                fail("DEFLATE slice with trailing byte must be rejected");
            } catch (IllegalArgumentException expected) {
                assertTrue(expected.getMessage().contains("trailing"));
            }
        }
        assertEquals(0L, budget.used);
    }

    @Test
    public void crcFailureClosesCursorAndReleasesItsLease() throws IOException {
        byte[] encoded = rawBlocks(new byte[][] {{1, 2, 3, 4}});
        int blockChecksumOffset = HEADER_BYTES + DIRECTORY_BYTES + 13;
        encoded[blockChecksumOffset] ^= 0x40;
        TrackingBudget budget = new TrackingBudget(Long.MAX_VALUE);
        Qch1StreamingContainer container = Qch1StreamingContainer.decode(encoded, budget);
        Qch1StreamingContainer.Cursor cursor = container.openCursor();
        try {
            cursor.read(new byte[4], 0, 4);
            fail("CRC mismatch must fail closed");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("CRC"));
        }
        try {
            cursor.position();
            fail("cursor must become terminal after malformed block data");
        } catch (IllegalStateException expected) {
            // Expected after terminal failure cleanup.
        }
        container.close();
        assertEquals(0L, budget.used);
    }

    @Test
    public void frameLimitFailureReleasesAllStagingReservations() {
        TrackingBudget budget = new TrackingBudget(Long.MAX_VALUE);
        try {
            Qch1StreamingContainer.encode(new ByteArrayInputStream(new byte[64]),
                    budget, 32L);
            fail("container larger than frame remaining must be rejected");
        } catch (IllegalArgumentException expected) {
            assertEquals(0L, budget.used);
        } catch (IOException unexpected) {
            throw new AssertionError(unexpected);
        }
    }

    @Test
    public void emptyContainerRoundTripsWithoutRawAllocation() throws IOException {
        TrackingBudget budget = new TrackingBudget(Long.MAX_VALUE);
        try (Qch1StreamingContainer container = Qch1StreamingContainer.encode(
                    new ByteArrayInputStream(new byte[0]), budget,
                    Qch1StreamingContainer.MAX_ENCODED_BYTES)) {
            assertEquals(0L, container.rawTotal());
            assertEquals(0, container.blockCount());
            assertEquals(HEADER_BYTES, container.encodedLength());
            try (Qch1StreamingContainer.Cursor cursor = container.openCursor()) {
                assertEquals(-1, cursor.read(new byte[1], 0, 1));
            }
        }
        assertEquals(0L, budget.used);
    }

    @Test
    public void leavesBorrowedStreamsOpenAndUnflushed() throws IOException {
        TrackingBudget budget = new TrackingBudget(Long.MAX_VALUE);
        TrackingInputStream input = new TrackingInputStream(new byte[] {7, 8, 9});
        TrackingOutputStream output = new TrackingOutputStream();
        try (Qch1StreamingContainer container = Qch1StreamingContainer.encode(input,
                budget, Qch1StreamingContainer.MAX_ENCODED_BYTES)) {
            container.writeOriginalTo(output);
            assertTrue(output.size() > 0);
        }
        assertFalse(input.closed);
        assertFalse(output.closed);
        assertFalse(output.flushed);
        assertEquals(0L, budget.used);
    }

    @Test
    public void mutatingOutputCannotChangeContainerOwnedBytes() throws IOException {
        TrackingBudget budget = new TrackingBudget(Long.MAX_VALUE);
        byte[] raw = {9, 8, 7, 6, 5};
        try (Qch1StreamingContainer encoded = Qch1StreamingContainer.encode(
                new ByteArrayInputStream(raw), budget,
                Qch1StreamingContainer.MAX_ENCODED_BYTES)) {
            ByteArrayOutputStream expectedOutput = new ByteArrayOutputStream();
            encoded.writeOriginalTo(expectedOutput);
            byte[] expected = expectedOutput.toByteArray();

            MutatingOutputStream mutatingWriterSink = new MutatingOutputStream();
            encoded.writeOriginalTo(mutatingWriterSink);
            assertArrayEquals(expected, mutatingWriterSink.captured.toByteArray());

            ByteArrayOutputStream writerReemission = new ByteArrayOutputStream();
            encoded.writeOriginalTo(writerReemission);
            assertArrayEquals(expected, writerReemission.toByteArray());

            try (Qch1StreamingContainer decoded = Qch1StreamingContainer.decode(
                    expected, budget)) {
                MutatingOutputStream mutatingDecoderSink = new MutatingOutputStream();
                decoded.writeOriginalTo(mutatingDecoderSink);
                assertArrayEquals(expected, mutatingDecoderSink.captured.toByteArray());

                ByteArrayOutputStream decoderReemission = new ByteArrayOutputStream();
                decoded.writeOriginalTo(decoderReemission);
                assertArrayEquals(expected, decoderReemission.toByteArray());
            }
        }
        assertEquals(0L, budget.used);
    }

    @Test
    public void sealedBlockLeasesComposeAsOneInteroperableContainer() throws IOException {
        TrackingBudget budget = new TrackingBudget(Long.MAX_VALUE);
        byte[] firstRaw = {3, 1, 4, 1, 5, 9};
        byte[] secondRaw = new byte[12_000];
        Arrays.fill(secondRaw, (byte) 0x5a);
        byte[] firstWire = CareerQch1BoundedContainerCodec.encode(firstRaw);
        Qch1StreamingContainer decodedSource = Qch1StreamingContainer.decode(firstWire, budget);
        Qch1StreamingContainer.BlockLease first = decodedSource.leaseBlock(0);
        Qch1StreamingContainer.BlockLease second = Qch1StreamingContainer.sealBlock(
                secondRaw, 0, secondRaw.length, budget);
        byte[] firstCopied = new byte[firstRaw.length];
        byte[] secondCopied = new byte[secondRaw.length];
        first.copyRawTo(firstCopied, 0);
        second.copyRawTo(secondCopied, 0);
        assertArrayEquals(firstRaw, firstCopied);
        assertArrayEquals(secondRaw, secondCopied);
        long beforeCompose = budget.used;
        try (Qch1StreamingContainer composed = Qch1StreamingContainer.compose(
                java.util.List.of(first, second), budget,
                Qch1StreamingContainer.MAX_ENCODED_BYTES)) {
            assertEquals((long) firstRaw.length + secondRaw.length, composed.rawTotal());
            assertEquals(2, composed.blockCount());
            assertEquals(HEADER_BYTES + 33L * 2L + first.encodedLength()
                    + second.encodedLength(), composed.encodedLength());
            assertEquals(328L, budget.used - beforeCompose);

            ByteArrayOutputStream encodedOutput = new ByteArrayOutputStream();
            composed.writeOriginalTo(encodedOutput);
            try (CareerQch1BoundedContainerCodec.Decoded decoded =
                    CareerQch1BoundedContainerCodec.decode(encodedOutput.toByteArray())) {
                byte[] raw = decoded.copyRawBytes();
                byte[] expected = new byte[firstRaw.length + secondRaw.length];
                System.arraycopy(firstRaw, 0, expected, 0, firstRaw.length);
                System.arraycopy(secondRaw, 0, expected, firstRaw.length, secondRaw.length);
                assertArrayEquals(expected, raw);
                Arrays.fill(raw, (byte) 0);
            }
            try (Qch1StreamingContainer.Cursor cursor = composed.openCursor()) {
                byte[] prefix = new byte[firstRaw.length + 1];
                assertEquals(prefix.length, cursor.read(prefix, 0, prefix.length));
                assertArrayEquals(new byte[] {3, 1, 4, 1, 5, 9, 0x5a}, prefix);
            }
        }
        try {
            decodedSource.close();
            fail("source bytes must remain leased while the original block is held");
        } catch (IllegalStateException expected) {
            // The caller's block lease still owns the source container.
        }
        first.close();
        decodedSource.close();
        second.close();
        assertEquals(0L, budget.used);
    }

    @Test
    public void composeReservationFailureReleasesAlreadyRetainedBlocks() {
        TrackingBudget budget = new TrackingBudget(Long.MAX_VALUE);
        byte[] raw = {1, 2, 3};
        Qch1StreamingContainer.BlockLease first = Qch1StreamingContainer.sealBlock(
                raw, 0, raw.length, budget);
        Qch1StreamingContainer.BlockLease second = Qch1StreamingContainer.sealBlock(
                raw, 0, raw.length, budget);
        long beforeCompose = budget.used;
        budget.maximum = beforeCompose + 264L + 32L;
        try {
            Qch1StreamingContainer.compose(java.util.List.of(first, second), budget,
                    Qch1StreamingContainer.MAX_ENCODED_BYTES);
            fail("second retained block reservation should fail");
        } catch (IllegalStateException expected) {
            assertEquals(beforeCompose, budget.used);
        }
        first.close();
        second.close();
        assertEquals(0L, budget.used);
    }

    @Test
    public void borrowedStreamIoFailuresReleaseWriterAndOutputLeases() {
        TrackingBudget inputBudget = new TrackingBudget(Long.MAX_VALUE);
        InputStream failingInput = new InputStream() {
            private boolean firstRead = true;

            @Override
            public int read() throws IOException {
                throw new IOException("injected input failure");
            }

            @Override
            public int read(byte[] target, int offset, int length) throws IOException {
                if (firstRead) {
                    firstRead = false;
                    Arrays.fill(target, offset, offset + 3, (byte) 1);
                    return 3;
                }
                throw new IOException("injected input failure");
            }
        };
        try {
            Qch1StreamingContainer.encode(failingInput, inputBudget,
                    Qch1StreamingContainer.MAX_ENCODED_BYTES);
            fail("input I/O failure must abort writer");
        } catch (IOException expected) {
            assertEquals(0L, inputBudget.used);
        }

        TrackingBudget outputBudget = new TrackingBudget(Long.MAX_VALUE);
        Qch1StreamingContainer container;
        try {
            container = Qch1StreamingContainer.encode(new ByteArrayInputStream(new byte[] {4}),
                    outputBudget, Qch1StreamingContainer.MAX_ENCODED_BYTES);
        } catch (IOException impossible) {
            throw new AssertionError(impossible);
        }
        try {
            container.writeOriginalTo(new OutputStream() {
                @Override
                public void write(int value) throws IOException {
                    throw new IOException("injected output failure");
                }

                @Override
                public void write(byte[] source, int offset, int length) throws IOException {
                    throw new IOException("injected output failure");
                }
            });
            fail("output I/O failure must be propagated");
        } catch (IOException expected) {
            container.close();
            assertEquals(0L, outputBudget.used);
        }
    }

    @Test
    public void allocationReservationFailureReleasesWriterScratch() {
        TrackingBudget budget = new TrackingBudget(
                Qch1StreamingContainer.MAX_RAW_BLOCK_BYTES * 2L + 1L);
        try {
            Qch1StreamingContainer.encode(new ByteArrayInputStream(new byte[] {1}),
                    budget, Qch1StreamingContainer.MAX_ENCODED_BYTES);
            fail("table reservation should exceed the remaining test budget");
        } catch (IllegalStateException expected) {
            assertEquals(0L, budget.used);
        } catch (IOException unexpected) {
            throw new AssertionError(unexpected);
        }
    }

    private static byte[] rawBlocks(byte[][] blocks) {
        int rawTotal = 0;
        int bodyBytes = 0;
        for (byte[] block : blocks) {
            rawTotal = Math.addExact(rawTotal, block.length);
            bodyBytes = Math.addExact(bodyBytes, BLOCK_HEADER_BYTES + block.length);
        }
        int bodyStart = HEADER_BYTES + blocks.length * DIRECTORY_BYTES;
        ByteBuffer output = ByteBuffer.allocate(bodyStart + bodyBytes)
                .order(ByteOrder.BIG_ENDIAN);
        output.putInt(0x51434831).putInt(1).putLong(rawTotal).putInt(blocks.length);
        long rawOffset = 0L;
        long bodyOffset = 0L;
        for (byte[] block : blocks) {
            output.putLong(rawOffset).putLong(bodyOffset);
            rawOffset += block.length;
            bodyOffset += BLOCK_HEADER_BYTES + block.length;
        }
        for (int ordinal = 0; ordinal < blocks.length; ordinal++) {
            byte[] block = blocks[ordinal];
            CRC32 crc = new CRC32();
            crc.update(block);
            output.putInt(ordinal).putInt(block.length).putInt(block.length)
                    .put((byte) 0).putInt((int) crc.getValue()).put(block);
        }
        return output.array();
    }

    private static byte[] deflatedContainerWithTrailingByte(byte[] raw) {
        Deflater deflater = new Deflater(9, true);
        byte[] compressed = new byte[raw.length + 1];
        try {
            deflater.setStrategy(Deflater.DEFAULT_STRATEGY);
            deflater.setInput(raw);
            deflater.finish();
            int compressedLength = deflater.deflate(compressed);
            if (!deflater.finished() || compressedLength >= raw.length) {
                throw new AssertionError("fixture did not compress");
            }
            byte[] payload = Arrays.copyOf(compressed, compressedLength);
            CRC32 crc = new CRC32();
            crc.update(raw);
            int bodyStart = HEADER_BYTES + DIRECTORY_BYTES;
            int encodedLength = compressedLength + 1;
            ByteBuffer output = ByteBuffer.allocate(bodyStart
                    + BLOCK_HEADER_BYTES + encodedLength).order(ByteOrder.BIG_ENDIAN);
            output.putInt(0x51434831).putInt(1).putLong(raw.length).putInt(1);
            output.putLong(0L).putLong(0L);
            output.putInt(0).putInt(raw.length).putInt(encodedLength)
                    .put((byte) 1).putInt((int) crc.getValue());
            output.put(payload).put((byte) 0x5a);
            return output.array();
        } finally {
            deflater.end();
            Arrays.fill(compressed, (byte) 0);
        }
    }

    private static final class RepeatingZeroInputStream extends InputStream {
        private long remaining;

        private RepeatingZeroInputStream(long length) {
            remaining = length;
        }

        @Override
        public int read() {
            if (remaining == 0L) return -1;
            remaining--;
            return 0;
        }

        @Override
        public int read(byte[] target, int offset, int length) {
            if (remaining == 0L) return -1;
            int count = (int) Math.min((long) length, remaining);
            Arrays.fill(target, offset, offset + count, (byte) 0);
            remaining -= count;
            return count;
        }
    }

    private static final class TrackingInputStream extends ByteArrayInputStream {
        private boolean closed;

        private TrackingInputStream(byte[] input) {
            super(input);
        }

        @Override
        public void close() throws IOException {
            closed = true;
            super.close();
        }
    }

    private static final class TrackingOutputStream extends ByteArrayOutputStream {
        private boolean closed;
        private boolean flushed;

        @Override
        public void close() throws IOException {
            closed = true;
            super.close();
        }

        @Override
        public void flush() throws IOException {
            flushed = true;
            super.flush();
        }
    }

    private static final class MutatingOutputStream extends OutputStream {
        private final ByteArrayOutputStream captured = new ByteArrayOutputStream();

        @Override
        public void write(int value) {
            captured.write(value);
        }

        @Override
        public void write(byte[] source, int offset, int length) {
            captured.write(source, offset, length);
            Arrays.fill(source, offset, offset + length, (byte) 0);
        }
    }

    private static final class TrackingBudget implements Qch1AllocationBudget {
        private long maximum;
        private long used;
        private long peak;

        private TrackingBudget(long maximum) {
            this.maximum = maximum;
        }

        @Override
        public Lease reserve(long bytes) {
            if (bytes < 0L || used > maximum - bytes) {
                throw new IllegalStateException("test reservation limit exceeded");
            }
            used += bytes;
            peak = Math.max(peak, used);
            return new Lease() {
                private boolean closed;

                @Override
                public void close() {
                    if (closed) return;
                    closed = true;
                    used -= bytes;
                }
            };
        }
    }
}
