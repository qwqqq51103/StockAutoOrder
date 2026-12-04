package StockMainAction.model.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingDaySnapshot;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.List;
import java.util.UUID;
import org.junit.Test;

public class CareerOrderBookQueryHistoryStructuredSharingTest {
    @Test
    public void compactCodecPreservesOccurrencesOrderMultiplicityAndRawBits() {
        long predicateBits = 0x7ff8000000000001L;
        long distinctPredicateBits = 0x7ff8000000000002L;
        long toleranceBits = 0x8000000000000000L;
        CareerOrderBookQueryHistorySnapshot.OrderInput order =
                new CareerOrderBookQueryHistorySnapshot.OrderInput("order-1", 1,
                        "PLAYER", "Player", OrderSide.BUY, OrderType.LIMIT,
                        OrderStatus.OPEN, 10.15, 20, 8, 1234, 5, true);
        CareerPublicActivityLifecycleStamp stamp = new CareerPublicActivityLifecycleStamp(
                1, CareerTradingPhase.AFTER_MARKET, 1_200, 7, 1_200);
        List<CareerOrderBookQueryHistorySnapshot.QueryRecord> queries = new java.util.ArrayList<>(List.of(
                query(0, 0, 0, 0, predicateBits, toleranceBits, List.of(order)),
                query(1, 0, 1, 1, predicateBits, toleranceBits, List.of(order)),
                query(2, 0, 2, 2, predicateBits, toleranceBits, List.of(order, order)),
                new CareerOrderBookQueryHistorySnapshot.QueryRecord(3, 0, 3, 3,
                        CareerOrderBookQueryHistorySnapshot.QueryKind.AVAILABLE_BUY_VOLUME,
                        OrderSide.BUY, 0, -1.0, 0.0, "", "volume", List.of(), 0),
                query(4, 0, 4, 3, distinctPredicateBits, toleranceBits, List.of(order))));
        for (int index = 0; index < 5; index++) {
            var original = queries.get(index);
            queries.add(new CareerOrderBookQueryHistorySnapshot.QueryRecord(5 + index,
                    1, index, original.quoteDepthSourceSequence(), original.kind(),
                    original.side(), original.countLimit(), original.predicatePrice(),
                    original.tolerance(), original.traderType(), original.callsite(),
                    original.returnedOrders(), original.intResult()));
        }
        CareerOrderBookQueryHistorySnapshot snapshot =
                new CareerOrderBookQueryHistorySnapshot(new CareerId(UUID.randomUUID()), 1,
                        new CareerTradingDaySnapshot(1, CareerTradingPhase.AFTER_MARKET,
                                1_200, 7, false, ""), 1_200, 3,
                        List.of(new CareerOrderBookQueryHistorySnapshot.PassRecord(
                                        0, 1, 0, 2,
                                        List.of("TEST_CONSUMER", "TEST_CONSUMER")),
                                new CareerOrderBookQueryHistorySnapshot.PassRecord(
                                        1, 2, 2, 2,
                                        List.of("TEST_CONSUMER", "TEST_CONSUMER"))),
                        List.of(new CareerOrderBookQueryHistorySnapshot.ConsumerRecord(
                                        0, 1, 0, stamp, "TEST_CONSUMER", "TEST_SOURCE",
                                        5, 0, 4, 5),
                                new CareerOrderBookQueryHistorySnapshot.ConsumerRecord(
                                        1, 1, 1, stamp, "TEST_CONSUMER", "TEST_SOURCE",
                                        5, 5, 9, 5),
                                new CareerOrderBookQueryHistorySnapshot.ConsumerRecord(
                                        2, 2, 0, stamp, "TEST_CONSUMER", "TEST_SOURCE",
                                        5, -1, -1, 0),
                                new CareerOrderBookQueryHistorySnapshot.ConsumerRecord(
                                        3, 2, 1, stamp, "TEST_CONSUMER", "TEST_SOURCE",
                                        5, -1, -1, 0)), queries);

        assertEquals(2, snapshot.passOccurrences().size());
        assertEquals(1, snapshot.passManifests().size());
        assertEquals(0, snapshot.passes().get(0).manifestIndex());
        assertEquals(0, snapshot.passes().get(1).manifestIndex());
        assertSame(snapshot.passes().get(0).expectedConsumerKinds(),
                snapshot.passes().get(1).expectedConsumerKinds());
        assertEquals(1, snapshot.orderRows().size());
        assertEquals(3, snapshot.resultVectors().size());
        assertEquals(4, snapshot.queryPayloads().size());
        assertEquals(2, snapshot.consumerPayloads().size());
        assertEquals(4, snapshot.consumerOccurrences().size());
        assertEquals(10, snapshot.queryOccurrences().size());

        byte[] encoded = CareerOrderBookQueryHistoryBinaryCodec.encode(snapshot);
        assertEquals(encoded.length, CareerOrderBookQueryHistoryBinaryCodec.encodedSize(snapshot));
        CareerOrderBookQueryHistorySnapshot decoded =
                CareerOrderBookQueryHistoryBinaryCodec.decode(encoded);

        byte[] framed = new byte[encoded.length + 2];
        System.arraycopy(encoded, 0, framed, 1, encoded.length);
        CareerOrderBookQueryHistorySnapshot sliced =
                CareerOrderBookQueryHistoryBinaryCodec.decodeWithinBudget(
                        framed, 1, encoded.length, 256L * 1024 * 1024, false);
        assertTrue("bounded query slice must decode without reading adjacent bytes",
                snapshot.hasSameCompactValues(sliced));
        boolean truncatedSliceRejected = false;
        try {
            CareerOrderBookQueryHistoryBinaryCodec.decodeWithinBudget(
                    framed, 1, encoded.length - 1, 256L * 1024 * 1024, false);
        } catch (IllegalArgumentException expected) {
            truncatedSliceRejected = true;
        }
        assertTrue("truncated query slice must fail closed", truncatedSliceRejected);

        assertEquals(10, decoded.queries().size());
        assertSame(decoded.queries().get(0).returnedOrders(),
                decoded.queries().get(1).returnedOrders());
        assertSame(decoded.queries().get(0).returnedOrders(),
                decoded.queries().get(5).returnedOrders());
        assertEquals(2, decoded.queries().get(2).returnedOrders().size());
        assertSame(decoded.queries().get(2).returnedOrders().get(0),
                decoded.queries().get(2).returnedOrders().get(1));
        assertTrue(decoded.queries().get(3).returnedOrders().isEmpty());
        assertEquals(predicateBits, Double.doubleToRawLongBits(
                decoded.queries().get(0).predicatePrice()));
        assertEquals(toleranceBits, Double.doubleToRawLongBits(
                decoded.queries().get(0).tolerance()));
        assertEquals(distinctPredicateBits, Double.doubleToRawLongBits(
                decoded.queries().get(4).predicatePrice()));
        assertTrue(snapshot.hasSameCompactValues(decoded));
        assertTrue(CareerOrderBookQueryHistoryBinaryCodec.hasSameEncoding(snapshot, decoded));
        assertEquals(1, decoded.passManifests().size());
        assertEquals(snapshot.passManifests(), decoded.passManifests());
        assertSame(decoded.passes().get(0).expectedConsumerKinds(),
                decoded.passes().get(1).expectedConsumerKinds());

        List<List<Integer>> invalidVectors = new java.util.ArrayList<>();
        for (CareerOrderBookQueryHistorySnapshot.ResultVector vector
                : snapshot.resultVectors()) {
            invalidVectors.add(vector.orderIndexes());
        }
        invalidVectors.set(0, List.of(99));
        boolean invalidIndexRejected = false;
        try {
            CareerOrderBookQueryHistorySnapshot.fromCompact(snapshot.careerId(),
                    snapshot.generation(), new CareerTradingDaySnapshot(snapshot.day(),
                            snapshot.phase(), snapshot.tradingTicksCompleted(),
                            snapshot.phaseEpoch(), false, ""), snapshot.simulationTick(),
                    snapshot.quoteDepthSourceHighWater(), snapshot.passOccurrences(),
                    snapshot.passManifests(),
                    snapshot.consumerOccurrences(), snapshot.consumerPayloads(),
                    snapshot.queryOccurrences(),
                    snapshot.queryPayloads(), snapshot.orderRows(), invalidVectors);
        } catch (IllegalArgumentException expected) {
            invalidIndexRejected = true;
        }
        assertTrue("out-of-range result references must fail closed", invalidIndexRejected);

        byte[] obsoleteSchema = encoded.clone();
        obsoleteSchema[7] = 1;
        boolean rejected = false;
        try {
            CareerOrderBookQueryHistoryBinaryCodec.decode(obsoleteSchema);
        } catch (IllegalArgumentException expected) {
            rejected = true;
        }
        assertTrue("old query-history schema should fail closed", rejected);

        boolean overBudgetRejected = false;
        try {
            CareerOrderBookQueryHistoryBinaryCodec.decodeWithinBudget(encoded, 2_048L);
        } catch (IllegalArgumentException expected) {
            overBudgetRejected = true;
        }
        assertTrue("decoded payload over the supplied budget must fail closed",
                overBudgetRejected);
    }

    private static CareerOrderBookQueryHistorySnapshot.QueryRecord query(
            long sequence, long consumerSequence, int ordinal, long quoteSource,
            long predicateBits, long toleranceBits,
            List<CareerOrderBookQueryHistorySnapshot.OrderInput> returned) {
        return new CareerOrderBookQueryHistorySnapshot.QueryRecord(sequence,
                consumerSequence, ordinal, quoteSource,
                CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_BUY_ORDERS,
                OrderSide.BUY, 5, Double.longBitsToDouble(predicateBits),
                Double.longBitsToDouble(toleranceBits), "", "top-bids", returned, 8);
    }
}
