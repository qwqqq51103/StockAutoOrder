package StockMainAction.model;

import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.intelligence.PlayerOrderBookExposureFacts;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/** Model-internal projection; raw orders and the player identity never leave this package. */
final class PlayerOrderBookExposureProjector {
    private static final int MAX_LEVELS_PER_SIDE = 5;

    private PlayerOrderBookExposureProjector() { }

    static PlayerOrderBookExposureFacts project(
            int tick,
            List<Order> buyOrders,
            List<Order> sellOrders,
            PersonalAI player) {
        Objects.requireNonNull(player, "player");
        return new PlayerOrderBookExposureFacts(
                tick,
                projectSide(buyOrders, OrderSide.BUY, player),
                projectSide(sellOrders, OrderSide.SELL, player));
    }

    private static List<PlayerOrderBookExposureFacts.Level> projectSide(
            List<Order> orders, OrderSide expectedSide, PersonalAI player) {
        Objects.requireNonNull(orders, "orders");
        Comparator<Double> priceOrder = expectedSide == OrderSide.BUY
                ? Comparator.reverseOrder() : Comparator.naturalOrder();
        Map<Double, MutableLevel> byPrice = new TreeMap<>(priceOrder);
        try {
            for (Order order : orders) {
                validate(order, expectedSide);
                MutableLevel level = byPrice.computeIfAbsent(order.getPrice(), ignored -> new MutableLevel());
                level.totalRemainingVolume = Math.addExact(level.totalRemainingVolume, order.getVolume());
                if (order.getTrader() == player) {
                    level.playerRemainingVolume = Math.addExact(
                            level.playerRemainingVolume, order.getVolume());
                }
            }
        } catch (ArithmeticException overflow) {
            throw new IllegalArgumentException("order-book volume aggregation overflow", overflow);
        }

        List<PlayerOrderBookExposureFacts.Level> result = new ArrayList<>(MAX_LEVELS_PER_SIDE);
        for (Map.Entry<Double, MutableLevel> entry : byPrice.entrySet()) {
            if (result.size() == MAX_LEVELS_PER_SIDE) break;
            MutableLevel level = entry.getValue();
            result.add(new PlayerOrderBookExposureFacts.Level(expectedSide, entry.getKey(),
                    level.totalRemainingVolume, level.playerRemainingVolume));
        }
        return List.copyOf(result);
    }

    private static void validate(Order order, OrderSide expectedSide) {
        if (order == null || order.getTrader() == null
                || order.getSide() != expectedSide
                || order.getOrderType() != OrderType.LIMIT
                || !isWorking(order.getStatus())
                || !Double.isFinite(order.getPrice()) || order.getPrice() <= 0.0
                || order.getVolume() <= 0) {
            throw new IllegalArgumentException("invalid working order in order-book snapshot");
        }
    }

    private static boolean isWorking(OrderStatus status) {
        return status == OrderStatus.NEW || status == OrderStatus.OPEN
                || status == OrderStatus.PARTIALLY_FILLED;
    }

    private static final class MutableLevel {
        private long totalRemainingVolume;
        private long playerRemainingVolume;
    }
}
