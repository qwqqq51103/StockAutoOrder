package StockMainAction.persistence.career;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Random;
import java.util.zip.CRC32;
import org.junit.Test;

public class CareerQch1BoundedContainerCodecTest {
    private static final int BLOCK_BYTES = 65_536;
    private static final int HEADER_BYTES = 20;
    private static final int DIRECTORY_BYTES = 16;

    @Test
    public void roundTripsMixedBlocksAndReemitsPrivateOriginalBytes() throws IOException {
        byte[] raw = new byte[BLOCK_BYTES * 2 + 257];
        Arrays.fill(raw, 0, BLOCK_BYTES, (byte) 'A');
        byte[] randomBlock = new byte[BLOCK_BYTES];
        new Random(9_361L).nextBytes(randomBlock);
        System.arraycopy(randomBlock, 0, raw, BLOCK_BYTES, randomBlock.length);
        Arrays.fill(raw, BLOCK_BYTES * 2, raw.length, (byte) 'Z');

        byte[] callerContainer = CareerQch1BoundedContainerCodec.encode(raw);
        byte[] expectedContainer = callerContainer.clone();
        ByteBuffer frame = ByteBuffer.wrap(callerContainer).order(ByteOrder.BIG_ENDIAN);
        assertEquals(0x51434831, frame.getInt());
        assertEquals(1, frame.getInt());
        assertEquals(raw.length, frame.getLong());
        assertEquals(3, frame.getInt());
        int bodyStart = HEADER_BYTES + 3 * DIRECTORY_BYTES;
        assertEquals(1, modeAt(frame, bodyStart, 0));
        assertEquals(0, modeAt(frame, bodyStart, 1));
        assertEquals(1, modeAt(frame, bodyStart, 2));

        CareerQch1BoundedContainerCodec.Decoded decoded =
                CareerQch1BoundedContainerCodec.decode(callerContainer);
        Arrays.fill(callerContainer, (byte) 0);
        try (decoded) {
            assertEquals(raw.length, decoded.rawLength());
            assertArrayEquals(raw, decoded.copyRawBytes());
            ByteArrayOutputStream reemitted = new ByteArrayOutputStream();
            decoded.writeOriginalTo(reemitted);
            assertArrayEquals(expectedContainer, reemitted.toByteArray());
        }
        try {
            decoded.rawLength();
            fail("closed decoded value must reject access");
        } catch (IllegalStateException expected) {
            // Expected after close clears both privately owned arrays.
        }
    }

    @Test
    public void roundTripsEmptyContainer() throws IOException {
        byte[] encoded = CareerQch1BoundedContainerCodec.encode(new byte[0]);
        assertEquals(HEADER_BYTES, encoded.length);
        try (CareerQch1BoundedContainerCodec.Decoded decoded =
                CareerQch1BoundedContainerCodec.decode(encoded)) {
            assertEquals(0, decoded.rawLength());
            assertArrayEquals(new byte[0], decoded.copyRawBytes());
            ByteArrayOutputStream reemitted = new ByteArrayOutputStream();
            decoded.writeOriginalTo(reemitted);
            assertArrayEquals(encoded, reemitted.toByteArray());
        }
    }

    @Test
    public void decodesMultipleConsecutivePartialRawBlocks() {
        byte[][] blocks = {
            {1, 2, 3},
            {4, 5, 6, 7, 8},
            {9, 10}
        };
        byte[] expectedRaw = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10};
        byte[] container = rawContainer(blocks);

        try (CareerQch1BoundedContainerCodec.Decoded decoded =
                CareerQch1BoundedContainerCodec.decode(container)) {
            assertEquals(expectedRaw.length, decoded.rawLength());
            assertArrayEquals(expectedRaw, decoded.copyRawBytes());
        }
    }

    @Test
    public void writesIeeeCrc32KnownVector() {
        byte[] raw = "123456789".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        byte[] encoded = CareerQch1BoundedContainerCodec.encode(raw);
        int bodyStart = HEADER_BYTES + DIRECTORY_BYTES;
        int checksum = ByteBuffer.wrap(encoded).order(ByteOrder.BIG_ENDIAN)
                .getInt(bodyStart + 13);
        assertEquals(0xcbf43926, checksum);
    }

    @Test
    public void rejectsStructurallyValidDeflateBlockWithTrailingByte() {
        byte[] raw = new byte[4_096];
        Arrays.fill(raw, (byte) 'Q');
        byte[] encoded = CareerQch1BoundedContainerCodec.encode(raw);
        int bodyStart = HEADER_BYTES + DIRECTORY_BYTES;
        ByteBuffer frame = ByteBuffer.wrap(encoded).order(ByteOrder.BIG_ENDIAN);
        assertEquals(1, modeAt(frame, bodyStart, 0));

        int encodedLength = frame.getInt(bodyStart + 8);
        byte[] withTrailingByte = Arrays.copyOf(encoded, encoded.length + 1);
        ByteBuffer.wrap(withTrailingByte).order(ByteOrder.BIG_ENDIAN)
                .putInt(bodyStart + 8, encodedLength + 1);
        withTrailingByte[withTrailingByte.length - 1] = 0x5a;

        assertRejected(withTrailingByte);
    }

    @Test
    public void rejectsMalformedHeadersDirectoryBlocksAndTrailingBytes() {
        byte[] encoded = CareerQch1BoundedContainerCodec.encode(
                new byte[BLOCK_BYTES + 19]);
        int bodyStart = HEADER_BYTES + 2 * DIRECTORY_BYTES;

        byte[] badVersion = encoded.clone();
        ByteBuffer.wrap(badVersion).order(ByteOrder.BIG_ENDIAN).putInt(4, 2);
        assertRejected(badVersion);

        byte[] badDirectory = encoded.clone();
        ByteBuffer.wrap(badDirectory).order(ByteOrder.BIG_ENDIAN).putLong(
                HEADER_BYTES + Long.BYTES, 1L);
        assertRejected(badDirectory);

        byte[] badCrc = encoded.clone();
        badCrc[bodyStart + 13] ^= 1;
        assertRejected(badCrc);

        byte[] badMode = encoded.clone();
        badMode[bodyStart + 12] = 2;
        assertRejected(badMode);

        assertRejected(Arrays.copyOf(encoded, encoded.length - 1));
        assertRejected(Arrays.copyOf(encoded, encoded.length + 1));
    }

    private static int modeAt(ByteBuffer frame, int bodyStart, int ordinal) {
        int directoryOffset = HEADER_BYTES + ordinal * DIRECTORY_BYTES;
        long bodyOffset = frame.getLong(directoryOffset + Long.BYTES);
        int blockOffset = Math.toIntExact(bodyStart + bodyOffset);
        return Byte.toUnsignedInt(frame.get(blockOffset + 12));
    }

    private static byte[] rawContainer(byte[][] blocks) {
        int rawLength = 0;
        int bodyLength = 0;
        for (byte[] block : blocks) {
            rawLength = Math.addExact(rawLength, block.length);
            bodyLength = Math.addExact(bodyLength, 17 + block.length);
        }
        int bodyStart = Math.addExact(HEADER_BYTES,
                Math.multiplyExact(blocks.length, DIRECTORY_BYTES));
        ByteBuffer output = ByteBuffer.allocate(Math.addExact(bodyStart, bodyLength))
                .order(ByteOrder.BIG_ENDIAN);
        output.putInt(0x51434831).putInt(1).putLong(rawLength).putInt(blocks.length);

        long rawStart = 0L;
        long bodyOffset = 0L;
        for (byte[] block : blocks) {
            output.putLong(rawStart).putLong(bodyOffset);
            rawStart = Math.addExact(rawStart, block.length);
            bodyOffset = Math.addExact(bodyOffset, 17L + block.length);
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

    private static void assertRejected(byte[] malformed) {
        try (CareerQch1BoundedContainerCodec.Decoded ignored =
                CareerQch1BoundedContainerCodec.decode(malformed)) {
            fail("malformed QCH1 container must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage() != null);
        }
    }
}
