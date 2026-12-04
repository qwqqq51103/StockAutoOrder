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

public class CareerOrderBookQueryHistoryOwnerEventStreamTest {
    @Test
    public void ownerCapturesQueryConsumerPassAndCanonicalReferenceVectors() {
        CareerOrderBookQueryHistoryOwner owner = new CareerOrderBookQueryHistoryOwner(
                new CareerId(UUID.randomUUID()), 1L, 0);
        CareerPublicActivityLifecycleStamp stamp = new CareerPublicActivityLifecycleStamp(
                1, CareerTradingPhase.AFTER_MARKET, 1_200, 7L, 1_200);
        CareerOrderBookQueryHistorySnapshot.OrderInput order =
                new CareerOrderBookQueryHistorySnapshot.OrderInput("query-order", 1L,
                        "PLAYER", "玩家", OrderSide.BUY, OrderType.LIMIT,
                        OrderStatus.OPEN, 10.25d, 20, 8, 1_234L, 5L, true);

        owner.beginPass(1L, List.of("MAIN_FORCE:1"));
        CareerOrderBookQueryHistoryOwner.PreparedConsumer consumer = owner.begin(
                1L, stamp, "MAIN_FORCE:1", 2);
        owner.append(consumer, 3L,
                CareerOrderBookQueryHistorySnapshot.QueryKind.BUY_ORDERS,
                OrderSide.BUY, 0, Double.longBitsToDouble(0x7ff8000000000001L),
                Double.longBitsToDouble(0x8000000000000000L), "", "first",
                List.of(order), 0);
        owner.append(consumer, 3L,
                CareerOrderBookQueryHistorySnapshot.QueryKind.SELL_ORDERS,
                OrderSide.SELL, 0, Double.longBitsToDouble(0x7ff8000000000001L),
                Double.longBitsToDouble(0x8000000000000000L), "", "second",
                List.of(order), 0);
        owner.complete(consumer, "MAIN_FORCE:TEST");
        owner.completePass(1L);

        CareerOrderBookQueryHistorySnapshot snapshot = owner.snapshot(
                new CareerTradingDaySnapshot(1, CareerTradingPhase.AFTER_MARKET,
                        1_200, 7L, false, ""), 1_200, 3L);
        assertEquals(1, snapshot.passes().size());
        assertEquals(0, snapshot.passes().get(0).manifestIndex());
        assertEquals(List.of("MAIN_FORCE:1"), snapshot.passes().get(0).expectedConsumerKinds());
        assertEquals(1, snapshot.consumers().size());
        assertEquals(2, snapshot.queries().size());
        assertSame(snapshot.queries().get(0).returnedOrders(),
                snapshot.queries().get(1).returnedOrders());
        assertSame(snapshot.queries().get(0).returnedOrders().get(0),
                snapshot.queries().get(1).returnedOrders().get(0));
        assertEquals(0x7ff8000000000001L, Double.doubleToRawLongBits(
                snapshot.queries().get(1).predicatePrice()));
        assertEquals(0x8000000000000000L, Double.doubleToRawLongBits(
                snapshot.queries().get(1).tolerance()));
        assertTrue(snapshot.queryOccurrences().get(1).sequence() == 1L);
    }
}
