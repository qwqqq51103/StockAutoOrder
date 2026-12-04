package StockMainAction.view.trading;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import StockMainAction.application.formal.FormalTradingViewSnapshot;
import StockMainAction.application.formal.FormalTradingViewSnapshot.CandleView;
import StockMainAction.application.formal.FormalTradingViewSnapshot.MarketSummary;
import StockMainAction.application.formal.FormalTradingViewSnapshot.PlayerAccount;
import StockMainAction.application.formal.FormalTradingViewSnapshot.SessionView;
import StockMainAction.application.formal.FormalTradingViewSnapshot.OrderLevel;
import StockMainAction.view.ui.UiTokens;
import java.awt.Component;
import java.awt.Container;
import java.util.List;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import org.junit.Test;

/** Player-facing five-level ordering evidence; the source projection remains unchanged. */
public class OrderBookPanelTest {
    @Test
    public void displaysSellFiveToSellOneAndBuyOneToBuyFive() throws Exception {
        OrderBookPanel[] panel = new OrderBookPanel[1];
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new OrderBookPanel();
            panel[0].apply(snapshot());
        });
        JTable sell = findTable(panel[0], "trading-order-book-sell");
        JTable buy = findTable(panel[0], "trading-order-book-buy");
        assertNotNull(sell);
        assertNotNull(buy);
        assertEquals(5, sell.getRowCount());
        assertEquals(5, buy.getRowCount());
        assertEquals("賣5", sell.getValueAt(0, 0));
        assertEquals("賣1", sell.getValueAt(4, 0));
        assertEquals("買1", buy.getValueAt(0, 0));
        assertEquals("買5", buy.getValueAt(4, 0));
        assertEquals("101.00", sell.getValueAt(4, 1));
        assertEquals("99.00", buy.getValueAt(0, 1));
        assertEquals(ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER,
                findScrollAncestor(sell).getVerticalScrollBarPolicy());
        assertEquals(ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER,
                findScrollAncestor(buy).getVerticalScrollBarPolicy());
        assertEquals(UiTokens.COMPACT_TABLE_ROW_HEIGHT, sell.getRowHeight());
    }

    @Test
    public void padsMissingLevelsWithoutChangingProjectionOrder() throws Exception {
        List<OrderLevel> sells = List.of(level(101));
        List<OrderLevel> buys = List.of(level(99), level(98));
        OrderBookPanel[] panel = new OrderBookPanel[1];
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new OrderBookPanel();
            panel[0].apply(snapshot(sells, buys));
        });
        JTable sell = findTable(panel[0], "trading-order-book-sell");
        JTable buy = findTable(panel[0], "trading-order-book-buy");
        assertEquals(5, sell.getRowCount());
        assertEquals(5, buy.getRowCount());
        assertEquals("賣5", sell.getValueAt(0, 0));
        assertEquals("--", sell.getValueAt(0, 1));
        assertEquals("賣1", sell.getValueAt(4, 0));
        assertEquals("101.00", sell.getValueAt(4, 1));
        assertEquals("買1", buy.getValueAt(0, 0));
        assertEquals("99.00", buy.getValueAt(0, 1));
        assertEquals("買3", buy.getValueAt(2, 0));
        assertEquals("--", buy.getValueAt(2, 1));
        assertTrue(sells.get(0).price() == 101);
        assertTrue(buys.get(0).price() == 99);
        assertTrue(buys.get(1).price() == 98);
    }

    private static JTable findTable(Component component, String name) {
        if (component instanceof JTable table && name.equals(table.getName())) return table;
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                JTable found = findTable(child, name);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static JScrollPane findScrollAncestor(Component component) {
        Component current = component;
        while (current != null) {
            if (current instanceof JScrollPane scroll) return scroll;
            current = current.getParent();
        }
        return null;
    }

    private static FormalTradingViewSnapshot snapshot() {
        return snapshot(
                List.of(level(101), level(102), level(103), level(104), level(105)),
                List.of(level(99), level(98), level(97), level(96), level(95)));
    }

    private static FormalTradingViewSnapshot snapshot(List<OrderLevel> sells,
            List<OrderLevel> buys) {
        return new FormalTradingViewSnapshot(
                new SessionView(1, 1, 0, "台積電"),
                new MarketSummary(100, 99, 1, 1, 100, 10, 99, 20, 101, 20,
                        100, 100, 0.2, 50, 0.1),
                new PlayerAccount(10_000, 0, 10_000, 0, 0, 0, 10_000, 0),
                buys,
                sells,
                List.of(), List.of(), List.<CandleView>of(), List.of(), List.of());
    }

    private static OrderLevel level(double price) {
        return new OrderLevel(price, 10, 1);
    }
}
