package StockMainAction.model.intelligence;

import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import java.util.List;
import java.util.Objects;

/** Detached private facts for the current player's active working orders. */
public record PlayerWorkingOrdersFacts(List<WorkingOrder> workingOrders) {
    public PlayerWorkingOrdersFacts {
        workingOrders = List.copyOf(Objects.requireNonNull(workingOrders, "workingOrders"));
        for (WorkingOrder order : workingOrders) Objects.requireNonNull(order, "working order");
    }

    public record WorkingOrder(
            String orderId,
            OrderSide side,
            OrderType orderType,
            OrderStatus status,
            double price,
            int originalVolume,
            int remainingVolume,
            long sequence,
            long timestamp,
            long placementTick) {
        public WorkingOrder {
            orderId = requireText(orderId, "orderId");
            side = Objects.requireNonNull(side, "side");
            orderType = Objects.requireNonNull(orderType, "orderType");
            status = Objects.requireNonNull(status, "status");
            if (!Double.isFinite(price) || price <= 0 || originalVolume <= 0
                    || remainingVolume <= 0 || remainingVolume > originalVolume
                    || sequence <= 0 || timestamp < 0 || placementTick < -1) {
                throw new IllegalArgumentException("invalid player working order");
            }
        }
    }

    private static String requireText(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
