package StockMainAction.model.agent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.RetailInvestorAI;
import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.PublicMarketDepthObservation;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderType;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.Test;

public class PublicMarketDepthProjectorTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-12T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void aggregatesExactPricesSortsSidesAndKeepsFiveLevels() {
        RetailInvestorAI trader = new RetailInvestorAI(10_000.0, "fixture", null,
                new Random(1), CLOCK);
        List<Order> bids = List.of(
                order(OrderSide.BUY, 99.0, 2, trader),
                order(OrderSide.BUY, 100.0, 3, trader),
                order(OrderSide.BUY, 99.0, 6, trader),
                order(OrderSide.BUY, 98.0, 1, trader),
                order(OrderSide.BUY, 97.0, 1, trader),
                order(OrderSide.BUY, 96.0, 1, trader),
                order(OrderSide.BUY, 95.0, 1, trader));
        List<Order> asks = List.of(
                order(OrderSide.SELL, 105.0, 2, trader),
                order(OrderSide.SELL, 101.0, 3, trader),
                order(OrderSide.SELL, 101.0, 4, trader),
                order(OrderSide.SELL, 102.0, 1, trader),
                order(OrderSide.SELL, 103.0, 1, trader),
                order(OrderSide.SELL, 104.0, 1, trader),
                order(OrderSide.SELL, 106.0, 1, trader));

        PublicMarketDepthObservation observation = PublicMarketDepthProjector.fromSnapshots(7, bids, asks);

        assertEquals(7, observation.tick());
        assertEquals(PublicMarketDepthObservation.Availability.AVAILABLE,
                observation.bids().availability());
        assertEquals(List.of(100.0, 99.0, 98.0, 97.0, 96.0),
                prices(observation.bids().levels()));
        assertEquals(8L, observation.bids().levels().get(1).remainingVolume());
        assertEquals(List.of(101.0, 102.0, 103.0, 104.0, 105.0),
                prices(observation.asks().levels()));
        assertEquals(7L, observation.asks().levels().get(0).remainingVolume());
        assertEquals(ObservedOrderSide.BUY, observation.bids().side());
        assertEquals(ObservedOrderSide.SELL, observation.asks().side());
    }

    @Test
    public void emptyBookIsAvailableAndInvalidSourceIsUnavailable() {
        PublicMarketDepthObservation empty = PublicMarketDepthProjector.fromSnapshots(4, List.of(), List.of());
        PublicMarketDepthObservation missing = PublicMarketDepthProjector.fromSnapshots(4, null, List.of());

        assertEquals(PublicMarketDepthObservation.Availability.AVAILABLE,
                empty.bids().availability());
        assertTrue(empty.bids().levels().isEmpty());
        assertEquals(PublicMarketDepthObservation.Availability.UNAVAILABLE,
                missing.bids().availability());
        assertTrue(missing.bids().levels().isEmpty());
        assertEquals(PublicMarketDepthObservation.Availability.AVAILABLE,
                missing.asks().availability());
    }

    @Test
    public void observationDtoContainsOnlyScalarAndImmutableProjectionComponents() {
        assertEquals(List.of("tick", "bids", "asks"), componentNames(PublicMarketDepthObservation.class));
        assertEquals(List.of("side", "availability", "levels"),
                componentNames(PublicMarketDepthObservation.SideDepth.class));
        assertEquals(List.of("price", "remainingVolume"),
                componentNames(PublicMarketDepthObservation.Level.class));
        assertFalse(Arrays.stream(PublicMarketDepthObservation.Level.class.getRecordComponents())
                .anyMatch(component -> component.getName().toLowerCase().contains("owner")
                        || component.getName().toLowerCase().contains("order")));
    }

    private static Order order(OrderSide side, double price, int volume, RetailInvestorAI trader) {
        return new Order(side, price, volume, trader, false, OrderType.LIMIT, CLOCK);
    }

    private static List<Double> prices(List<PublicMarketDepthObservation.Level> levels) {
        return levels.stream().map(PublicMarketDepthObservation.Level::price).toList();
    }

    private static List<String> componentNames(Class<?> recordType) {
        return Arrays.stream(recordType.getRecordComponents())
                .map(java.lang.reflect.RecordComponent::getName)
                .toList();
    }
}
