package StockMainAction.model.core;

import StockMainAction.model.user.UserAccount;
import java.util.List;
import StockMainAction.model.StockMarketModel;
import java.time.Clock;
import org.junit.Test;

import static org.junit.Assert.*;

public class PublicMarketActivityJournalTest {
    @Test
    public void committedOrderFillAndCancelAreCapturedInEngineOrder() {
        try (OrderBook book = new OrderBook(null)) {
            TestTrader buyer = new TestTrader("buyer", 1_000, 0);
            TestTrader seller = new TestTrader("seller", 0, 1);
            Order restingSell = Order.createLimitSellOrder(10, 1, seller);
            Order partiallyFilledBuy = Order.createLimitBuyOrder(10, 2, buyer);

            book.submitSellOrder(restingSell, 10);
            book.submitBuyOrder(partiallyFilledBuy, 10);
            book.processOrders(new Stock("TEST", 10, 0));
            assertTrue(book.cancelOrder(partiallyFilledBuy.getId()));
            assertFalse(book.cancelOrder(partiallyFilledBuy.getId()));

            PublicMarketActivityFrame frame = book.publicMarketActivityFrame();
            assertEquals(4, frame.events().size());
            assertEquals(List.of(
                    PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED,
                    PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED,
                    PublicMarketActivityEvent.Kind.TRADE_SETTLED,
                    PublicMarketActivityEvent.Kind.LIMIT_ORDER_CANCELLED),
                    frame.events().stream().map(PublicMarketActivityEvent::kind).toList());
            assertEquals(List.of(1L, 2L, 3L, 4L),
                    frame.events().stream().map(PublicMarketActivityEvent::sequence).toList());
            assertEquals(OrderSide.BUY, frame.events().get(2).side());
            assertEquals(1, frame.events().get(2).quantity());
            assertEquals(1, frame.events().get(3).quantity());
            assertEquals(0, frame.droppedEventCount());
            assertTrue(frame.isCompleteFromTick(0));
        }
    }

    @Test
    public void rejectedOrdersAndFailedFokDoNotProducePublicEvents() {
        try (OrderBook book = new OrderBook(null)) {
            TestTrader underfunded = new TestTrader("underfunded", 0, 0);
            TestTrader buyer = new TestTrader("buyer", 1_000, 0);
            TestTrader seller = new TestTrader("seller", 0, 1);

            assertFalse(book.submitBuyOrderResult(
                    Order.createLimitBuyOrder(10, 1, underfunded), 10).accepted());
            book.submitSellOrder(Order.createLimitSellOrder(10, 1, seller), 10);
            assertFalse(book.submitFokBuyOrder(10, 2, buyer));
            assertFalse(book.cancelOrder("missing-order"));

            PublicMarketActivityFrame frame = book.publicMarketActivityFrame();
            assertEquals(1, frame.events().size());
            assertEquals(PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED,
                    frame.events().get(0).kind());
        }
    }

    @Test
    public void successfulFokAndPartialMarketExecutionRecordOnlyCommittedFills() {
        try (OrderBook book = new OrderBook(null)) {
            TestTrader buyer = new TestTrader("buyer", 1_000, 0);
            TestTrader seller = new TestTrader("seller", 0, 2);
            assertFalse(book.marketBuy(buyer, 1).isFilled());
            book.submitSellOrder(Order.createLimitSellOrder(10, 2, seller), 10);

            assertTrue(book.submitFokBuyOrder(10, 1, buyer));
            ExecutionResult marketResult = book.marketBuy(buyer, 2);

            assertTrue(marketResult.isPartiallyFilled());
            PublicMarketActivityFrame frame = book.publicMarketActivityFrame();
            assertEquals(3, frame.events().size());
            assertEquals(PublicMarketActivityEvent.Kind.TRADE_SETTLED,
                    frame.events().get(1).kind());
            assertEquals(PublicMarketActivityEvent.Kind.TRADE_SETTLED,
                    frame.events().get(2).kind());
            assertEquals(3, frame.latestSequence());
        }
    }

    @Test
    public void sellInitiatedFillIsRecordedAsSellSide() {
        try (OrderBook book = new OrderBook(null)) {
            TestTrader buyer = new TestTrader("buyer", 100, 0);
            TestTrader seller = new TestTrader("seller", 0, 1);
            book.submitBuyOrder(Order.createLimitBuyOrder(10, 1, buyer), 10);

            ExecutionResult result = book.marketSell(seller, 1);

            assertTrue(result.isFilled());
            PublicMarketActivityFrame frame = book.publicMarketActivityFrame();
            assertEquals(2, frame.events().size());
            assertEquals(OrderSide.SELL, frame.events().get(1).side());
        }
    }

    @Test
    public void boundedJournalReportsDroppedHistoryWithoutCallingItInactive() {
        PublicMarketActivityJournal journal = new PublicMarketActivityJournal();
        for (int tick = 0; tick <= PublicMarketActivityJournal.MAX_EVENTS; tick++) {
            journal.commitPrepared(journal.prepare(
                    PublicMarketActivityEvent.Kind.TRADE_SETTLED,
                    OrderSide.BUY, 10, 1), tick);
        }

        PublicMarketActivityFrame frame = journal.snapshot();
        assertEquals(PublicMarketActivityJournal.MAX_EVENTS, frame.events().size());
        assertEquals(1, frame.droppedEventCount());
        assertEquals(0, frame.lastDroppedTick());
        assertEquals(2, frame.firstRetainedSequence());
        assertEquals(1, frame.firstRetainedTick());
        assertFalse(frame.isCompleteFromTick(0));
        assertTrue(frame.isCompleteFromTick(1));
        try {
            frame.events().clear();
            fail("frame event list must be immutable");
        } catch (UnsupportedOperationException expected) {
            // expected
        }
    }

    @Test
    public void preparedEventsAreInvisibleUntilCommitAndBatchSequencesStayOrdered() {
        PublicMarketActivityJournal journal = new PublicMarketActivityJournal();
        PublicMarketActivityJournal.PreparedEvent[] prepared = journal.prepareBatch(List.of(
                new PublicMarketActivityJournal.Draft(
                        PublicMarketActivityEvent.Kind.TRADE_SETTLED, OrderSide.BUY, 10, 1),
                new PublicMarketActivityJournal.Draft(
                        PublicMarketActivityEvent.Kind.TRADE_SETTLED, OrderSide.SELL, 11, 2)));

        assertEquals(0, journal.snapshot().latestSequence());
        assertTrue(journal.snapshot().events().isEmpty());
        journal.commitPrepared(prepared[0], 4);
        journal.commitPrepared(prepared[1], 5);

        PublicMarketActivityFrame frame = journal.snapshot();
        assertEquals(List.of(1L, 2L),
                frame.events().stream().map(PublicMarketActivityEvent::sequence).toList());
        assertEquals(List.of(4L, 5L),
                frame.events().stream().map(PublicMarketActivityEvent::logicalTick).toList());
        assertEquals(2, frame.latestSequence());
    }

    @Test
    public void invalidPreparedEventFailsClosedAsDroppedHistory() {
        PublicMarketActivityJournal journal = new PublicMarketActivityJournal();
        PublicMarketActivityJournal.PreparedEvent prepared = journal.prepare(null,
                OrderSide.BUY, 10, 1);

        journal.commitPrepared(prepared, 7);

        PublicMarketActivityFrame frame = journal.snapshot();
        assertTrue(frame.events().isEmpty());
        assertEquals(1, frame.droppedEventCount());
        assertEquals(7, frame.lastDroppedTick());
        assertFalse(frame.isCompleteFromTick(7));
    }

    @Test
    public void restoredModelMarksEarlierActivityHistoryIncomplete() {
        try (StockMarketModel model = StockMarketModel.createRestoreCandidate(
                42L, Clock.systemUTC())) {
            model.restoreDetachedCoreState(50, 0, null);
            TestTrader buyer = new TestTrader("buyer", 1_000, 0);
            model.getOrderBook().submitBuyOrder(
                    Order.createLimitBuyOrder(10, 1, buyer), 10);

            PublicMarketActivityFrame frame = model.getOrderBook().publicMarketActivityFrame();
            assertEquals(50, frame.earliestCompleteTick());
            assertFalse(frame.isCompleteFromTick(49));
            assertTrue(frame.isCompleteFromTick(50));
            assertEquals(50, frame.events().get(0).logicalTick());
        }
    }

    @Test
    public void publicEventShapeContainsOnlyAnonymousScalarAndEnumFields() {
        for (var field : PublicMarketActivityEvent.class.getDeclaredFields()) {
            Class<?> type = field.getType();
            assertFalse(Order.class.isAssignableFrom(type));
            assertFalse(Trader.class.isAssignableFrom(type));
            assertFalse(UserAccount.class.isAssignableFrom(type));
            assertFalse(type == String.class);
        }
    }

    private static final class TestTrader implements Trader {
        private final String type;
        private final UserAccount account;

        private TestTrader(String type, double funds, int stocks) {
            this.type = type;
            this.account = new UserAccount(funds, stocks);
        }

        @Override public UserAccount getAccount() { return account; }
        @Override public String getTraderType() { return type; }
        @Override public void updateAfterTransaction(String side, int volume, double price) { }
        @Override public void updateAverageCostPrice(String side, int volume, double price) { }
    }
}
