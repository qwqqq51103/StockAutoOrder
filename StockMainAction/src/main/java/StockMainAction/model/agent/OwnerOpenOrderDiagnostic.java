package StockMainAction.model.agent;

import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.ObservedOrderStatus;
import StockMainAction.model.belief.ObservedOrderType;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.Trader;
import java.util.Objects;

/**
 * Bounded owner-filtered order projection used only by runtime diagnostics.
 *
 * <p>This is deliberately separate from {@code OwnOrderObservation}: the
 * Belief boundary still drops order IDs and never receives this projection.
 * The ID is retained only inside the runtime diagnostic collector so an
 * active order can be correlated with its later terminal observation without
 * creating a second order state or exposing private data to the Belief
 * interpreter/UI.</p>
 */
public record OwnerOpenOrderDiagnostic(
        String ownerAgentId,
        String orderId,
        ObservedOrderSide side,
        ObservedOrderType type,
        double price,
        int originalQuantity,
        int remainingQuantity,
        ObservedOrderStatus status) {

    public OwnerOpenOrderDiagnostic {
        ownerAgentId = requireNonBlank(ownerAgentId, "ownerAgentId");
        orderId = requireNonBlank(orderId, "orderId");
        side = Objects.requireNonNull(side, "side");
        type = Objects.requireNonNull(type, "type");
        status = Objects.requireNonNull(status, "status");
        if (!Double.isFinite(price) || price < 0.0
                || originalQuantity <= 0 || remainingQuantity < 0
                || remainingQuantity > originalQuantity) {
            throw new IllegalArgumentException("invalid owner open-order diagnostic");
        }
    }

    /** Creates a diagnostic row only after an identity-based owner check. */
    public static OwnerOpenOrderDiagnostic fromOwnedOrder(
            Order order, Trader expectedOwner, String ownerAgentId) {
        Objects.requireNonNull(order, "order");
        Objects.requireNonNull(expectedOwner, "expectedOwner");
        if (order.getTrader() != expectedOwner) return null;
        return new OwnerOpenOrderDiagnostic(
                ownerAgentId,
                order.getId(),
                order.getSide() == StockMainAction.model.core.OrderSide.BUY
                        ? ObservedOrderSide.BUY : ObservedOrderSide.SELL,
                ObservedOrderType.valueOf(order.getOrderType().name()),
                order.getPrice(), order.getOriginalVolume(), order.getVolume(),
                ObservedOrderStatus.valueOf(order.getStatus().name()));
    }

    /** Working means the row can still participate in the real OrderBook. */
    public boolean working() {
        return remainingQuantity > 0 && status.working();
    }

    public boolean terminal() {
        return status.terminal();
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
