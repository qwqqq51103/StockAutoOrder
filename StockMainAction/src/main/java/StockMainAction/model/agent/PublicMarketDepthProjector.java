package StockMainAction.model.agent;

import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.PublicMarketDepthObservation;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;

/** Projects only anonymous public limit-order depth; owner and order identity are discarded. */
public final class PublicMarketDepthProjector {
    private PublicMarketDepthProjector() { }

    /** Projects already-detached snapshots so callers can reuse them for other public views. */
    public static PublicMarketDepthObservation fromSnapshots(
            long tick, Collection<Order> buyOrders, Collection<Order> sellOrders) {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        return new PublicMarketDepthObservation(tick,
                projectSide(ObservedOrderSide.BUY, OrderSide.BUY, buyOrders),
                projectSide(ObservedOrderSide.SELL, OrderSide.SELL, sellOrders));
    }

    private static PublicMarketDepthObservation.SideDepth projectSide(
            ObservedOrderSide observedSide, OrderSide orderSide, Collection<Order> orders) {
        if (orders == null) {
            return PublicMarketDepthObservation.SideDepth.unavailable(observedSide);
        }
        Comparator<Double> priceOrder = orderSide == OrderSide.BUY
                ? Comparator.reverseOrder() : Comparator.naturalOrder();
        NavigableMap<Double, Long> volumes = new TreeMap<>(priceOrder);
        try {
            for (Order order : orders) {
                if (!validWorkingLimit(order, orderSide)) {
                    return PublicMarketDepthObservation.SideDepth.unavailable(observedSide);
                }
                volumes.merge(order.getPrice(), (long) order.getVolume(), Math::addExact);
            }
        } catch (RuntimeException ex) {
            return PublicMarketDepthObservation.SideDepth.unavailable(observedSide);
        }

        List<PublicMarketDepthObservation.Level> levels = new ArrayList<>(
                PublicMarketDepthObservation.MAX_LEVELS_PER_SIDE);
        for (var entry : volumes.entrySet()) {
            if (levels.size() == PublicMarketDepthObservation.MAX_LEVELS_PER_SIDE) break;
            levels.add(new PublicMarketDepthObservation.Level(entry.getKey(), entry.getValue()));
        }
        return PublicMarketDepthObservation.SideDepth.available(observedSide, levels);
    }

    private static boolean validWorkingLimit(Order order, OrderSide expectedSide) {
        if (order == null || order.getSide() != expectedSide || order.getOrderType() != OrderType.LIMIT) {
            return false;
        }
        OrderStatus status = order.getStatus();
        if (status != OrderStatus.NEW && status != OrderStatus.OPEN
                && status != OrderStatus.PARTIALLY_FILLED) {
            return false;
        }
        double price = order.getPrice();
        int remaining = order.getVolume();
        return Double.isFinite(price) && price > 0.0
                && remaining > 0 && order.getOriginalVolume() >= remaining;
    }
}
