package StockMainAction.view.trading;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.application.formal.FormalTradingViewSnapshot;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import org.junit.Test;

public class TradingDetailPanelSelectionTest {
    @Test
    public void refreshReorderKeepsSelectionAndBatchUsesCurrentOrderIds() throws Exception {
        AtomicReference<TradingDetailPanel> panelRef = new AtomicReference<>();
        List<List<String>> requestedBatches = new ArrayList<>();

        SwingUtilities.invokeAndWait(() -> {
            TradingDetailPanel panel = new TradingDetailPanel(new PortfolioSummaryPanel(),
                    new TradingDetailPanel.Listener() {
                        @Override public void onCancel(String orderId) {
                            requestedBatches.add(List.of(orderId));
                        }

                        @Override public void onCancelBatch(List<String> orderIds) {
                            requestedBatches.add(List.copyOf(orderIds));
                        }
                    });
            panelRef.set(panel);
            panel.apply(snapshot(List.of(order("A", OrderStatus.OPEN, 10),
                    order("B", OrderStatus.PARTIALLY_FILLED, 4))));
            panel.ordersTable().setRowSelectionInterval(0, 0);
            assertEquals(List.of("A"), panel.selectedOrderIds());

            panel.apply(snapshot(List.of(order("B", OrderStatus.PARTIALLY_FILLED, 3),
                    order("A", OrderStatus.OPEN, 10))));
            assertEquals(List.of("A"), panel.selectedOrderIds());
            assertEquals(1, panel.ordersTable().getSelectedRow());

            panel.cancelSelectedOrders();
        });

        assertEquals(List.of(List.of("A")), requestedBatches);
        assertTrue(panelRef.get().selectedOrderIds().contains("A"));
    }

    private static FormalTradingViewSnapshot snapshot(
            List<FormalTradingViewSnapshot.WorkingOrder> orders) {
        return new FormalTradingViewSnapshot(
                new FormalTradingViewSnapshot.SessionView(1, 1, 0, "台積電"),
                new FormalTradingViewSnapshot.MarketSummary(
                        100, 99, 1, 100.0 / 99.0 * 100.0,
                        0, 0, 99, 10, 101, 10,
                        Double.NaN, Double.NaN, 0, Double.NaN, 0),
                new FormalTradingViewSnapshot.PlayerAccount(
                        100_000, 0, 100_000, 100, 0, 100, 110_000, 100),
                List.of(), List.of(), orders, List.of(), List.of(), List.of(), List.of());
    }

    private static FormalTradingViewSnapshot.WorkingOrder order(
            String id, OrderStatus status, int remaining) {
        return new FormalTradingViewSnapshot.WorkingOrder(
                id, OrderSide.BUY, OrderType.LIMIT, status,
                100.0, 10, remaining, Math.abs(id.hashCode()) + 1L,
                0L, 1);
    }
}
