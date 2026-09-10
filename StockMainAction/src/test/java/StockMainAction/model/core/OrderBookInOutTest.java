package StockMainAction.model.core;

import StockMainAction.view.OrderBookView;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.Transaction;
import java.time.Clock;
import java.util.List;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;

public class OrderBookInOutTest {
    @Test public void quoteRefreshCannotOverwriteExecutedFlowAndQuotesCannotReclassifyTrades() throws Exception {
        try (StockMarketModel model = new StockMarketModel(42, Clock.systemUTC())) {
            SwingUtilities.invokeAndWait(() -> {
                OrderBookView view = new OrderBookView();
                long[] observed = new long[3];
                int[] updates = {0};
                view.setInOutListener((inner, outer, pct) -> {
                    observed[0] = inner; observed[1] = outer; observed[2] = pct; updates[0]++;
                });
                Transaction buy = new Transaction("buy", null, null, 10.0, 300, 1L);
                buy.setBuyerInitiated(true);
                Transaction sell = new Transaction("sell", null, null, 10.0, 100, 2L);
                sell.setBuyerInitiated(false);
                // Current quotes are above historical trade price: old code misclassified both as inner.
                view.updateInOutRatioByTrades(List.of(buy, sell), 20, 21);
                assertArrayEquals(new long[]{100, 300, 25}, observed);
                int before = updates[0];
                model.getOrderBook().submitBuyOrder(Order.createLimitBuyOrder(9, 100000,
                        model.getRetailInvestors().get(0)), 10);
                view.updateOrderBookDisplay(model.getOrderBook());
                assertEquals(before, updates[0]);
                assertArrayEquals(new long[]{100, 300, 25}, observed);
                view.recordTransaction(buy);
                assertEquals(before, updates[0]);
                view.updateInOutRatioByTrades(List.of(), 20, 21);
                assertArrayEquals(new long[]{0, 0, 0}, observed);
            });
        }
    }
}
