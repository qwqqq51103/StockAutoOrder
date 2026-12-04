package StockMainAction.model;

import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.intelligence.FactAvailability;
import StockMainAction.model.intelligence.PublicMarketOrderBookFacts;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/** Model-side projection that strips order and participant ownership from public depth. */
final class PublicMarketOrderBookProjector {
    private static final int LEVEL_LIMIT = 5;

    private PublicMarketOrderBookProjector() { }

    static PublicMarketOrderBookFacts project(OrderBook orderBook, double currentPrice) {
        return capture(orderBook, currentPrice).publicFacts();
    }

    static PublicMarketOrderBookFacts projectCareerQuoteDepth(
            OrderBook orderBook, double currentPrice,
            OrderBook.CareerQuoteDepthOrderBookSnapshot source) {
        if (orderBook == null || source == null) {
            return PublicMarketOrderBookFacts.unavailable();
        }
        PublicMarketOrderBookFacts.TickSizeFacts tick = tickSize(orderBook, currentPrice);
        return new PublicMarketOrderBookFacts(tick,
                projectQuoteSide(OrderSide.BUY, source.buyOrders()),
                projectQuoteSide(OrderSide.SELL, source.sellOrders()));
    }

    static CapturedOrderBook capture(OrderBook orderBook, double currentPrice) {
        if (orderBook == null) {
            return new CapturedOrderBook(PublicMarketOrderBookFacts.unavailable(),
                    List.of(), List.of(), false, false);
        }
        PublicMarketOrderBookFacts.TickSizeFacts tick = tickSize(orderBook, currentPrice);
        SideCapture bids = side(orderBook, OrderSide.BUY);
        SideCapture asks = side(orderBook, OrderSide.SELL);
        PublicMarketOrderBookFacts facts = new PublicMarketOrderBookFacts(
                tick, bids.facts(), asks.facts());
        return new CapturedOrderBook(facts, bids.orders(), asks.orders(),
                bids.available(), asks.available());
    }

    private static PublicMarketOrderBookFacts.TickSizeFacts tickSize(
            OrderBook orderBook, double currentPrice) {
        if (!Double.isFinite(currentPrice) || currentPrice <= 0) {
            return PublicMarketOrderBookFacts.TickSizeFacts.unavailable();
        }
        try {
            double tickSize = orderBook.getTickSize(currentPrice);
            return Double.isFinite(tickSize) && tickSize > 0
                    ? new PublicMarketOrderBookFacts.TickSizeFacts(FactAvailability.AVAILABLE, tickSize)
                    : PublicMarketOrderBookFacts.TickSizeFacts.unavailable();
        } catch (RuntimeException unavailableSource) {
            return PublicMarketOrderBookFacts.TickSizeFacts.unavailable();
        }
    }

    private static SideCapture side(OrderBook book, OrderSide side) {
        try {
            List<Order> orders = side == OrderSide.BUY ? book.getBuyOrders() : book.getSellOrders();
            if (orders == null) return SideCapture.unavailable(side);
            List<Order> detachedOrders = List.copyOf(orders);
            PublicMarketOrderBookFacts.SideFacts facts = projectSide(side, detachedOrders);
            boolean available = facts.availability() == FactAvailability.AVAILABLE;
            return new SideCapture(facts, available ? detachedOrders : List.of(), available);
        } catch (RuntimeException unavailableSource) {
            return SideCapture.unavailable(side);
        }
    }

    private static PublicMarketOrderBookFacts.SideFacts projectQuoteSide(
            OrderSide side, List<OrderBook.CareerQuoteDepthOrder> orders) {
        if (orders == null) return PublicMarketOrderBookFacts.SideFacts.unavailable(side);
        List<QuoteDepthValue> values = new ArrayList<>(orders.size());
        for (OrderBook.CareerQuoteDepthOrder order : orders) {
            if (order == null) return PublicMarketOrderBookFacts.SideFacts.unavailable(side);
            values.add(new QuoteDepthValue(order.price(), order.volume()));
        }
        return projectDepthValues(side, values);
    }

    private static PublicMarketOrderBookFacts.SideFacts projectSide(
            OrderSide side, List<Order> orders) {
        if (orders == null) return PublicMarketOrderBookFacts.SideFacts.unavailable(side);
        List<QuoteDepthValue> values = new ArrayList<>(orders.size());
        for (Order order : orders) {
            if (order == null || order.getSide() != side) {
                return PublicMarketOrderBookFacts.SideFacts.unavailable(side);
            }
            values.add(new QuoteDepthValue(order.getPrice(), order.getVolume()));
        }
        return projectDepthValues(side, values);
    }

    private record QuoteDepthValue(double price, int volume) { }

    private static PublicMarketOrderBookFacts.SideFacts projectDepthValues(
            OrderSide side, List<QuoteDepthValue> orders) {
        if (orders == null) return PublicMarketOrderBookFacts.SideFacts.unavailable(side);
        Comparator<Double> comparator = side == OrderSide.BUY
                ? Comparator.reverseOrder() : Comparator.naturalOrder();
        Map<Double, MutableLevel> byPrice = new TreeMap<>(comparator);
        try {
            for (QuoteDepthValue order : orders) {
                if (order == null || !Double.isFinite(order.price()) || order.price() <= 0
                        || order.volume() <= 0) {
                    return PublicMarketOrderBookFacts.SideFacts.unavailable(side);
                }
                MutableLevel aggregate = byPrice.computeIfAbsent(
                        order.price(), ignored -> new MutableLevel());
                aggregate.volume = Math.addExact(aggregate.volume, order.volume());
                aggregate.orderCount = Math.addExact(aggregate.orderCount, 1);
            }
            List<PublicMarketOrderBookFacts.Level> levels = new ArrayList<>(LEVEL_LIMIT);
            long visibleDepth = 0;
            for (Map.Entry<Double, MutableLevel> entry : byPrice.entrySet()) {
                if (levels.size() == LEVEL_LIMIT) break;
                visibleDepth = Math.addExact(visibleDepth, entry.getValue().volume);
                levels.add(new PublicMarketOrderBookFacts.Level(
                        entry.getKey(), entry.getValue().volume, entry.getValue().orderCount));
            }
            return new PublicMarketOrderBookFacts.SideFacts(
                    side, FactAvailability.AVAILABLE, levels, visibleDepth);
        } catch (ArithmeticException | IllegalArgumentException invalidOrOverflow) {
            return PublicMarketOrderBookFacts.SideFacts.unavailable(side);
        }
    }

    record CapturedOrderBook(
            PublicMarketOrderBookFacts publicFacts,
            List<Order> buyOrders,
            List<Order> sellOrders,
            boolean buyAvailable,
            boolean sellAvailable) { }

    private record SideCapture(
            PublicMarketOrderBookFacts.SideFacts facts,
            List<Order> orders,
            boolean available) {
        private static SideCapture unavailable(OrderSide side) {
            return new SideCapture(PublicMarketOrderBookFacts.SideFacts.unavailable(side),
                    List.of(), false);
        }
    }

    private static final class MutableLevel {
        private long volume;
        private int orderCount;
    }
}
