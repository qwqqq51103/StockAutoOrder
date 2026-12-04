package StockMainAction.model;

import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.intelligence.PlayerWorkingOrdersFacts;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/** Model-internal player-owner filter; raw Order and Trader references never leave. */
final class PlayerWorkingOrderProjector {
    private PlayerWorkingOrderProjector() { }

    static PlayerWorkingOrdersFacts project(
            List<Order> buys,
            List<Order> sells,
            PersonalAI player) {
        Objects.requireNonNull(buys, "buys");
        Objects.requireNonNull(sells, "sells");
        Objects.requireNonNull(player, "player");
        List<PlayerWorkingOrdersFacts.WorkingOrder> projected = Stream.concat(
                        buys.stream(), sells.stream())
                .filter(order -> order != null && order.getTrader() == player
                        && order.getVolume() > 0 && isWorking(order.getStatus()))
                .sorted(java.util.Comparator.comparingLong(Order::getSequence))
                .map(order -> new PlayerWorkingOrdersFacts.WorkingOrder(
                        order.getId(), order.getSide(), order.getOrderType(), order.getStatus(),
                        order.getPrice(), order.getOriginalVolume(), order.getVolume(),
                        order.getSequence(), Math.max(0L, order.getTimestamp()),
                        order.getLogicalPlacementTick()))
                .toList();
        return new PlayerWorkingOrdersFacts(projected);
    }

    private static boolean isWorking(OrderStatus status) {
        return status == OrderStatus.NEW || status == OrderStatus.OPEN
                || status == OrderStatus.PARTIALLY_FILLED;
    }
}
