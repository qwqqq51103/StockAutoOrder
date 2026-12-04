package StockMainAction.view.trading;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.application.formal.FormalTradingViewSnapshot;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import java.util.List;
import org.junit.Test;

public class WorkingOrderSelectionModelTest {
    @Test
    public void selectionFollowsStableOrderIdAcrossRefreshAndReorder() {
        WorkingOrderSelectionModel selection = new WorkingOrderSelectionModel();
        selection.replace(List.of(order("A", OrderStatus.OPEN, 10),
                order("B", OrderStatus.PARTIALLY_FILLED, 4),
                order("C", OrderStatus.NEW, 8)));
        selection.select("A");
        selection.select("B");

        selection.replace(List.of(order("B", OrderStatus.PARTIALLY_FILLED, 3),
                order("A", OrderStatus.OPEN, 10),
                order("D", OrderStatus.NEW, 2)));

        assertEquals(List.of("B", "A"), selection.selectedCancellableIds());
        assertTrue(selection.isSelected("A"));
        assertTrue(selection.isSelected("B"));
        assertFalse(selection.isSelected("D"));

        selection.replace(List.of(order("A", OrderStatus.OPEN, 10),
                order("D", OrderStatus.NEW, 2)));
        assertEquals(List.of("A"), selection.selectedCancellableIds());
        assertFalse(selection.isSelected("B"));
    }

    @Test
    public void selectAllOnlySelectsCancellableOrdersInCurrentSnapshot() {
        WorkingOrderSelectionModel selection = new WorkingOrderSelectionModel();
        selection.replace(List.of(order("A", OrderStatus.NEW, 10),
                order("B", OrderStatus.FILLED, 1),
                order("C", OrderStatus.CANCELLED, 1)));

        selection.selectAllCancellable();

        assertEquals(List.of("A"), selection.selectedCancellableIds());
        selection.replace(List.of(order("A", OrderStatus.OPEN, 8),
                order("D", OrderStatus.NEW, 4)));
        assertEquals(List.of("A"), selection.selectedCancellableIds());
    }

    private static FormalTradingViewSnapshot.WorkingOrder order(
            String id, OrderStatus status, int remaining) {
        return new FormalTradingViewSnapshot.WorkingOrder(
                id, OrderSide.BUY, OrderType.LIMIT, status,
                100.0, 10, remaining, Math.abs(id.hashCode()) + 1L,
                0L, 1);
    }
}
