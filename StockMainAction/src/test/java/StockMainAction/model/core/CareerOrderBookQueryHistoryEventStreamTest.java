package StockMainAction.model.core;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import StockMainAction.model.game.CareerId;
import java.io.DataInputStream;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.Test;

public class CareerOrderBookQueryHistoryEventStreamTest {
    private record Event(int marker, byte[] payload) { }

    @Test
    public void typedOffsetsReadEventsAcrossQchBlocksAndMutableTail() {
        CareerOrderBookQueryHistoryEventStream stream =
                new CareerOrderBookQueryHistoryEventStream(
                        new CareerOrderBookSlot9LifecycleBudget(
                                new CareerId(UUID.randomUUID())));
        byte[] large = new byte[70_000];
        for (int index = 0; index < large.length; index++) {
            large[index] = (byte) (index * 31);
        }
        byte[] tail = {9, 8, 7, 6, 5};
        try {
            assertEquals(0L, stream.append(
                    CareerOrderBookQueryHistoryEventStream.Type.QUERY,
                    output -> {
                        output.writeInt(101);
                        output.write(large);
                    }));
            stream.append(CareerOrderBookQueryHistoryEventStream.Type.CONSUMER,
                    output -> {
                        output.writeInt(202);
                        output.write(tail);
                    });
            stream.append(CareerOrderBookQueryHistoryEventStream.Type.PASS,
                    output -> output.writeInt(303));
            long secondQueryOffset = stream.append(
                    CareerOrderBookQueryHistoryEventStream.Type.QUERY,
                    output -> {
                        output.writeInt(404);
                        output.write(tail);
                    });

            assertEquals(2, stream.size(CareerOrderBookQueryHistoryEventStream.Type.QUERY));
            assertEquals(1, stream.size(CareerOrderBookQueryHistoryEventStream.Type.CONSUMER));
            assertEquals(1, stream.size(CareerOrderBookQueryHistoryEventStream.Type.PASS));
            assertEquals(70_013L + 9L + 4L + tail.length + 9L + 4L,
                    secondQueryOffset);

            List<Event> queries = stream.view(
                    CareerOrderBookQueryHistoryEventStream.Type.QUERY,
                    input -> readQueryEvent(input, large.length, tail.length));
            List<Event> consumers = stream.view(
                    CareerOrderBookQueryHistoryEventStream.Type.CONSUMER,
                    input -> readEvent(input, tail.length));
            List<Event> passes = stream.view(
                    CareerOrderBookQueryHistoryEventStream.Type.PASS,
                    input -> new Event(input.readInt(), new byte[0]));

            assertEquals(101, queries.get(0).marker());
            assertArrayEquals(large, queries.get(0).payload());
            assertEquals(404, queries.get(1).marker());
            assertArrayEquals(tail, queries.get(1).payload());
            assertEquals(202, consumers.get(0).marker());
            assertArrayEquals(tail, consumers.get(0).payload());
            assertEquals(303, passes.get(0).marker());
        } finally {
            stream.close();
            Arrays.fill(large, (byte) 0);
        }
    }

    private static Event readEvent(DataInputStream input, int payloadLength)
            throws java.io.IOException {
        int marker = input.readInt();
        byte[] payload = input.readNBytes(payloadLength);
        if (payload.length != payloadLength) throw new java.io.EOFException();
        return new Event(marker, payload);
    }

    private static Event readQueryEvent(DataInputStream input, int largeLength, int shortLength)
            throws java.io.IOException {
        int marker = input.readInt();
        int payloadLength = marker == 101 ? largeLength : shortLength;
        byte[] payload = input.readNBytes(payloadLength);
        if (payload.length != payloadLength) throw new java.io.EOFException();
        return new Event(marker, payload);
    }
}
