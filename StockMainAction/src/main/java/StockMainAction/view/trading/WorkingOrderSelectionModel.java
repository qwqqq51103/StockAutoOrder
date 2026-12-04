package StockMainAction.view.trading;

import StockMainAction.application.formal.FormalTradingViewSnapshot;
import StockMainAction.model.core.OrderStatus;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * UI-only selection state for the current detached working-order projection.
 *
 * <p>The selection stores stable order IDs, never table row indexes.  The
 * current projection is replaced on every refresh, which removes terminal or
 * disappeared orders while retaining a partially filled order that still has
 * remaining quantity.  It deliberately has no command or domain reference.</p>
 */
final class WorkingOrderSelectionModel {
    private final Map<String, FormalTradingViewSnapshot.WorkingOrder> current =
            new LinkedHashMap<>();
    private final Set<String> selected = new LinkedHashSet<>();

    void replace(List<FormalTradingViewSnapshot.WorkingOrder> orders) {
        current.clear();
        if (orders != null) {
            for (FormalTradingViewSnapshot.WorkingOrder order : orders) {
                if (order != null && isCancellable(order)) {
                    current.put(order.orderId(), order);
                }
            }
        }
        selected.retainAll(current.keySet());
    }

    void select(String orderId) {
        if (orderId != null && current.containsKey(orderId)) selected.add(orderId);
    }

    void deselect(String orderId) {
        if (orderId != null) selected.remove(orderId);
    }

    void selectAllCancellable() {
        selected.clear();
        selected.addAll(current.keySet());
    }

    void clear() {
        selected.clear();
    }

    boolean isSelected(String orderId) {
        return orderId != null && selected.contains(orderId);
    }

    boolean hasSelection() {
        return !selectedCancellableIds().isEmpty();
    }

    Set<String> selectedIds() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(selected));
    }

    List<String> selectedCancellableIds() {
        List<String> ids = new ArrayList<>();
        for (String orderId : current.keySet()) {
            if (selected.contains(orderId)) ids.add(orderId);
        }
        return List.copyOf(ids);
    }

    static boolean isCancellable(FormalTradingViewSnapshot.WorkingOrder order) {
        return order != null && order.remainingVolume() > 0
                && (order.status() == OrderStatus.NEW
                        || order.status() == OrderStatus.OPEN
                        || order.status() == OrderStatus.PARTIALLY_FILLED);
    }
}
