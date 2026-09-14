package StockMainAction.model.belief;

import java.util.List;

/** Own-order projection. It deliberately drops order ID, Trader and timestamp. */
public record OwnOrderObservation(long tick, List<OrderSummary> orders) {
    public OwnOrderObservation {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        orders = orders == null ? List.of() : List.copyOf(orders);
    }

    public record OrderSummary(
            ObservedOrderSide side,
            ObservedOrderType type,
            double price,
            int originalVolume,
            int remainingVolume,
            ObservedOrderStatus status) {
        public OrderSummary {
            if (side == null || type == null || status == null || !Double.isFinite(price)
                    || price < 0.0 || originalVolume <= 0 || remainingVolume < 0
                    || remainingVolume > originalVolume) {
                throw new IllegalArgumentException("invalid own order summary");
            }
        }
    }
}
