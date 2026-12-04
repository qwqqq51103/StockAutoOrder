package StockMainAction.model.core;

import StockMainAction.model.user.UserAccount;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** Controlled sequence/FIFO continuation fixtures; full world restore is out of scope. */
public class OrderSequenceContinuationTest {
    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-09-15T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void allocatorStartsAtOneAndRestoresThePersistedHighWaterMark() {
        OrderSequenceAllocator allocator = new OrderSequenceAllocator();

        assertEquals(0L, allocator.currentSequence());
        assertEquals(1L, allocator.nextSequence());
        assertEquals(2L, allocator.nextSequence());
        assertEquals(2L, allocator.captureState().lastAllocatedSequence());

        OrderSequenceState state = new OrderSequenceState(137L);
        OrderSequenceAllocator restored = new OrderSequenceAllocator();
        restored.restoreState(state);

        assertEquals(state, restored.captureState());
        assertEquals(138L, restored.nextSequence());
    }

    @Test
    public void pendingOrdersHaveNoSequenceUntilAcceptedAndAcceptedOrderIsBoundOnce() {
        try (OrderBook book = new OrderBook(null, FIXED_CLOCK)) {
            TestTrader seller = trader("seller", 0, 2);
            Order pending = Order.createLimitSellOrder(100, 1, seller);

            assertEquals(0L, pending.getSequence());
            assertFalse(pending.hasAssignedSequence());
            book.submitSellOrder(pending, 100);

            assertEquals(1L, pending.getSequence());
            assertTrue(pending.hasAssignedSequence());
            assertEquals(1L, book.currentOrderSequence());
            expect(IllegalStateException.class, () -> pending.assignSequence(2));
        }
    }

    @Test
    public void persistedStateIsAuthoritativeAndMustCoverRestoredWorkingOrders() {
        try (OrderBook book = new OrderBook(null, FIXED_CLOCK)) {
            TestTrader seller = trader("seller", 0, 10);
            Order restored = reconstructed(OrderSide.SELL, 100, 1, seller, 100L);

            book.restoreOrderSequenceState(new OrderSequenceState(137L), List.of(restored));
            assertEquals(137L, book.currentOrderSequence());
            assertEquals(138L, book.createLimitOrder(
                    OrderSide.SELL, 100, 1, seller).getSequence());
        }

        try (OrderBook book = new OrderBook(null, FIXED_CLOCK)) {
            TestTrader seller = trader("seller", 0, 10);
            Order ahead = reconstructed(OrderSide.SELL, 100, 1, seller, 100L);
            expect(IllegalArgumentException.class,
                    () -> book.restoreOrderSequenceState(new OrderSequenceState(90L),
                            List.of(ahead)));
        }
    }

    @Test
    public void duplicateRestoredActiveSequencesAreRejected() {
        try (OrderBook book = new OrderBook(null, FIXED_CLOCK)) {
            TestTrader first = trader("first", 0, 1);
            TestTrader second = trader("second", 0, 1);
            Order a = reconstructed(OrderSide.SELL, 100, 1, first, 50L);
            Order b = reconstructed(OrderSide.SELL, 100, 1, second, 50L);

            expect(IllegalArgumentException.class,
                    () -> book.restoreOrderSequenceState(new OrderSequenceState(90L), List.of(a, b)));
            assertEquals(0L, book.currentOrderSequence());
        }
    }

    @Test
    public void invalidRestoredWorkingOrdersAreRejected() {
        try (OrderBook book = new OrderBook(null, FIXED_CLOCK)) {
            TestTrader seller = trader("seller", 0, 1);
            Order terminal = reconstructed(OrderSide.SELL, 100, 1, seller, 50L);
            terminal.markCancelled();

            expect(IllegalArgumentException.class,
                    () -> book.restoreOrderSequenceState(new OrderSequenceState(50L),
                            List.of(terminal)));
            expect(IllegalArgumentException.class,
                    () -> new OrderSequenceState(-1L));
        }
    }

    @Test
    public void restoredOrdersAndNewOrdersContinueEqualPriceFifo() {
        try (OrderBook book = new OrderBook(null, FIXED_CLOCK)) {
            TestTrader a = trader("A", 0, 1);
            TestTrader b = trader("B", 0, 1);
            TestTrader c = trader("C", 0, 1);
            TestTrader buyer = trader("buyer", 1_000, 0);
            List<String> sellers = new ArrayList<>();
            book.addTradeExecutedListener(event -> sellers.add(event.sellerType()));

            Order first = reconstructed(OrderSide.SELL, 100, 1, a, 100L);
            Order second = reconstructed(OrderSide.SELL, 100, 1, b, 101L);
            book.restoreOrderSequenceState(new OrderSequenceState(137L), List.of(first, second));
            book.submitSellOrder(first, 100);
            book.submitSellOrder(second, 100);
            Order third = book.createLimitOrder(OrderSide.SELL, 100, 1, c);
            book.submitSellOrder(third, 100);

            assertEquals(List.of(100L, 101L, 138L), book.getSellOrders().stream()
                    .map(Order::getSequence).toList());
            assertEquals(138L, book.currentOrderSequence());

            ExecutionResult result = book.marketBuy(buyer, 3);

            assertTrue(result.isFilled());
            assertEquals(List.of("A", "B", "C"), sellers);
        }
    }

    @Test
    public void partialFillKeepsSequenceAndPriority() {
        try (OrderBook book = new OrderBook(null, FIXED_CLOCK)) {
            TestTrader firstSeller = trader("first", 0, 3);
            TestTrader secondSeller = trader("second", 0, 1);
            TestTrader buyer = trader("buyer", 1_000, 0);
            Order first = reconstructed(OrderSide.SELL, 100, 3, firstSeller, 10L);
            book.restoreOrderSequenceState(new OrderSequenceState(10L), List.of(first));
            book.submitSellOrder(first, 100);

            assertTrue(book.marketBuy(buyer, 1).isFilled());
            Order retained = book.getSellOrders().get(0);
            assertEquals(10L, retained.getSequence());
            assertEquals(2, retained.getVolume());
            assertEquals(OrderStatus.PARTIALLY_FILLED, retained.getStatus());

            Order second = book.createLimitOrder(OrderSide.SELL, 100, 1, secondSeller);
            book.submitSellOrder(second, 100);
            assertEquals(List.of(10L, 11L), book.getSellOrders().stream()
                    .map(Order::getSequence).toList());
        }
    }

    @Test
    public void pricePriorityBeatsSequencePriority() {
        try (OrderBook book = new OrderBook(null, FIXED_CLOCK)) {
            TestTrader highPriceBuyer = trader("high", 1_000, 0);
            TestTrader lowPriceBuyer = trader("low", 1_000, 0);
            TestTrader seller = trader("seller", 0, 1);
            Order high = reconstructed(OrderSide.BUY, 101, 1, highPriceBuyer, 10L);
            Order low = reconstructed(OrderSide.BUY, 100, 1, lowPriceBuyer, 1L);
            book.restoreOrderSequenceState(new OrderSequenceState(10L), List.of(high, low));
            book.submitBuyOrder(high, 100);
            book.submitBuyOrder(low, 100);
            book.submitSellOrder(reconstructed(OrderSide.SELL, 99, 1, seller, 2L), 100);

            book.processOrders(new Stock("T", 100, 0));

            assertEquals(1, highPriceBuyer.getAccount().getStockInventory());
            assertEquals(0, lowPriceBuyer.getAccount().getStockInventory());
        }
    }

    @Test
    public void sequenceCaptureAndReadOnlyProjectionsDoNotAllocate() {
        try (OrderBook book = new OrderBook(null, FIXED_CLOCK)) {
            TestTrader seller = trader("seller", 0, 2);
            Order order = book.createLimitOrder(OrderSide.SELL, 100, 1, seller);
            OrderSequenceState before = book.captureOrderSequenceState();

            book.snapshot();
            book.getBuyOrders();
            book.getSellOrders();
            order.toString();
            OrderSequenceState after = book.captureOrderSequenceState();

            assertEquals(before, after);
            assertEquals(1L, order.getSequence());
        }
    }

    @Test
    public void maxValueFailsClosedWithoutWrapping() {
        OrderSequenceAllocator allocator = new OrderSequenceAllocator();
        allocator.restoreState(new OrderSequenceState(Long.MAX_VALUE));

        expect(IllegalStateException.class, allocator::nextSequence);
        assertEquals(Long.MAX_VALUE, allocator.currentSequence());
    }

    @Test
    public void separateWorldsAndCloseNewWorldDoNotShareSequenceState() {
        OrderBook first = new OrderBook(null, FIXED_CLOCK);
        OrderBook second = new OrderBook(null, FIXED_CLOCK);
        try {
            TestTrader firstTrader = trader("first", 0, 1);
            TestTrader secondTrader = trader("second", 0, 1);
            assertEquals(1L, first.createLimitOrder(
                    OrderSide.SELL, 100, 1, firstTrader).getSequence());
            assertEquals(1L, second.createLimitOrder(
                    OrderSide.SELL, 100, 1, secondTrader).getSequence());
        } finally {
            first.close();
            second.close();
        }

        try (OrderBook newWorld = new OrderBook(null, FIXED_CLOCK)) {
            TestTrader trader = trader("new", 0, 1);
            assertEquals(1L, newWorld.createLimitOrder(
                    OrderSide.SELL, 100, 1, trader).getSequence());
        }
    }

    @Test
    public void activeSequenceMapRejectsDuplicateSubmission() {
        try (OrderBook book = new OrderBook(null, FIXED_CLOCK)) {
            TestTrader first = trader("first", 0, 1);
            TestTrader second = trader("second", 0, 1);
            Order a = reconstructed(OrderSide.SELL, 100, 1, first, 50L);
            Order b = reconstructed(OrderSide.SELL, 100, 1, second, 50L);
            book.restoreOrderSequenceState(new OrderSequenceState(50L), List.of(a));
            book.submitSellOrder(a, 100);

            OrderSubmissionResult result = book.submitSellOrderResult(b, 100);

            assertFalse(result.accepted());
            assertEquals(OrderStatus.REJECTED, b.getStatus());
        }
    }

    @Test
    public void assignedTerminalOrderCannotReuseItsAcceptanceSequence() {
        try (OrderBook book = new OrderBook(null, FIXED_CLOCK)) {
            TestTrader seller = trader("seller", 0, 1);
            Order order = book.createLimitOrder(OrderSide.SELL, 100, 1, seller);
            book.submitSellOrder(order, 100);
            assertTrue(book.cancelOrder(order.getId()));

            OrderSubmissionResult result = book.submitSellOrderResult(order, 100);

            assertFalse(result.accepted());
            assertEquals(OrderStatus.REJECTED, order.getStatus());
            assertEquals(1L, book.currentOrderSequence());
        }
    }

    private static Order reconstructed(OrderSide side, double price, int volume,
            Trader trader, long sequence) {
        return Order.reconstructed(side, price, volume, trader, false,
                OrderType.LIMIT, FIXED_CLOCK, sequence);
    }

    private static TestTrader trader(String type, double cash, int stocks) {
        return new TestTrader(type, cash, stocks);
    }

    private static <T extends Throwable> T expect(Class<T> type, Runnable action) {
        try {
            action.run();
        } catch (Throwable ex) {
            if (type.isInstance(ex)) return type.cast(ex);
            throw new AssertionError("expected " + type.getName() + " but got "
                    + ex.getClass().getName(), ex);
        }
        fail("expected " + type.getName());
        return null;
    }

    private static final class TestTrader implements Trader {
        private final String type;
        private final UserAccount account;

        private TestTrader(String type, double cash, int stocks) {
            this.type = type;
            this.account = new UserAccount(cash, stocks);
        }

        @Override public UserAccount getAccount() { return account; }
        @Override public String getTraderType() { return type; }
        @Override public void updateAfterTransaction(String side, int volume, double price) { }
        @Override public void updateAverageCostPrice(String side, int volume, double price) { }
    }
}
