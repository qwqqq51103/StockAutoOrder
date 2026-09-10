package StockMainAction.model.core;

import StockMainAction.model.StockMarketModel;
import StockMainAction.view.transaction.TransactionTableModel;
import java.time.Clock;
import org.junit.Test;
import static org.junit.Assert.*;

public class TransactionIdentityTest {
    @Test public void marketBuyAndSellKeepBothActualParticipants() {
        try (StockMarketModel model = new StockMarketModel(42, Clock.systemUTC())) {
            OrderBook book = model.getOrderBook();
            Trader buyer = model.getRetailInvestors().get(0);
            Trader seller = model.getMarketMakers().get(0);
            book.submitSellOrder(Order.createLimitSellOrder(10, 10, seller), 10);
            book.marketBuy(buyer, 5);
            Transaction buy = model.getRecentTransactions(1).get(0);
            assertTrue(buy.isMarketOrder());
            assertSame(buyer, buy.getBuyer());
            assertSame(seller, buy.getSeller());
            assertEquals(buyer.getDisplayName(), buy.getBuyerName());
            assertEquals("做市商 1", buy.getSellerName());
            book.submitBuyOrder(Order.createLimitBuyOrder(10, 5, seller), 10);
            book.marketSell(buyer, 5);
            Transaction sell = model.getRecentTransactions(1).get(0);
            assertSame(seller, sell.getBuyer());
            assertSame(buyer, sell.getSeller());
            TransactionTableModel table = new TransactionTableModel(10);
            table.addTransaction(buy);
            table.addTransaction(sell);
            assertEquals(buyer.getDisplayName() + "（主動）", table.getValueAt(0, 7));
            assertEquals("做市商 1", table.getValueAt(0, 8));
            assertEquals(buyer.getDisplayName() + "（主動）", table.getValueAt(1, 8));
            assertNotEquals(model.getRetailInvestors().get(0).getDisplayName(),
                    model.getRetailInvestors().get(1).getDisplayName());
            assertNotEquals(model.getMarketMakers().get(0).getDisplayName(),
                    model.getMarketMakers().get(1).getDisplayName());
        }
    }

    @Test public void legacyMarketRecordUsesStoredCategoryWithoutInventingIdentity() {
        Transaction legacy = new Transaction("old", "PERSONAL", "MARKET_BUY", 2, 10, 10);
        legacy.addFillRecord(10, 2, "NoiseTrader3", 1);
        assertEquals("用戶", legacy.getBuyerName());
        assertEquals("NoiseTrader3", legacy.getSellerName());
    }
}
