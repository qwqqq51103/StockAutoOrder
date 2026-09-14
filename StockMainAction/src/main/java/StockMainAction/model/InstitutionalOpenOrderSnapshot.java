package StockMainAction.model;

import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.core.Trader;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Read-only, owner-scoped projection of the existing OrderBook orders. */
public record InstitutionalOpenOrderSnapshot(
        List<OwnedOrder> buyOrders,
        List<OwnedOrder> sellOrders) {

    public InstitutionalOpenOrderSnapshot {
        buyOrders = buyOrders == null ? List.of() : List.copyOf(buyOrders);
        sellOrders = sellOrders == null ? List.of() : List.copyOf(sellOrders);
    }

    public List<OwnedOrder> allOrders() {
        List<OwnedOrder> result = new ArrayList<>(buyOrders.size() + sellOrders.size());
        result.addAll(buyOrders);
        result.addAll(sellOrders);
        return List.copyOf(result);
    }

    public int orderCount() {
        return buyOrders.size() + sellOrders.size();
    }

    public int pendingBuyShares() {
        return buyOrders.stream().mapToInt(OwnedOrder::remainingVolume).sum();
    }

    public int pendingSellShares() {
        return sellOrders.stream().mapToInt(OwnedOrder::remainingVolume).sum();
    }

    public static InstitutionalOpenOrderSnapshot ownedBy(OrderBook orderBook, Trader owner) {
        Objects.requireNonNull(orderBook, "orderBook");
        Objects.requireNonNull(owner, "owner");
        return new InstitutionalOpenOrderSnapshot(
                owned(orderBook.getBuyOrders(), owner), owned(orderBook.getSellOrders(), owner));
    }

    private static List<OwnedOrder> owned(List<Order> orders, Trader owner) {
        return orders.stream()
                .filter(order -> order.getTrader() == owner)
                .map(OwnedOrder::from)
                .toList();
    }

    public record OwnedOrder(
            String id,
            OrderSide side,
            OrderType type,
            OrderStatus status,
            double price,
            int originalVolume,
            int remainingVolume,
            long timestamp,
            long sequence) {
        public OwnedOrder {
            id = Objects.requireNonNull(id, "id");
            side = Objects.requireNonNull(side, "side");
            type = Objects.requireNonNull(type, "type");
            status = Objects.requireNonNull(status, "status");
            if (!Double.isFinite(price) || originalVolume <= 0 || remainingVolume < 0) {
                throw new IllegalArgumentException("invalid owned order snapshot");
            }
        }

        private static OwnedOrder from(Order order) {
            return new OwnedOrder(order.getId(), order.getSide(), order.getOrderType(),
                    order.getStatus(), order.getPrice(), order.getOriginalVolume(),
                    order.getVolume(), order.getTimestamp(), order.getSequence());
        }
    }
}
