package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.application.formal.PlayerOrderBookExposureSnapshot;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.intelligence.PlayerOrderBookExposureFacts;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

public class PlayerOrderBookExposureProjectorTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void aggregatesSamePriceByRemainingVolumeAndKeepsOnlyBestFiveDistinctLevels() {
        try (StockMarketModel model = new StockMarketModel(17L, CLOCK)) {
            var player = model.getUserInvestor();
            var other = model.getMarketMakers().get(0);
            List<Order> buys = List.of(
                    Order.createLimitBuyOrder(105.0, 2, player),
                    Order.createLimitBuyOrder(105.0, 3, other),
                    Order.createLimitBuyOrder(104.0, 7, other),
                    Order.createLimitBuyOrder(103.0, 4, player),
                    Order.createLimitBuyOrder(102.0, 5, other),
                    Order.createLimitBuyOrder(101.0, 1, other),
                    Order.createLimitBuyOrder(100.0, 10, player));
            List<Order> sells = List.of(
                    Order.createLimitSellOrder(108.0, 2, player),
                    Order.createLimitSellOrder(108.0, 3, other),
                    Order.createLimitSellOrder(109.0, 4, other));

            PlayerOrderBookExposureFacts facts = PlayerOrderBookExposureProjector.project(
                    9, buys, sells, player);
            PlayerOrderBookExposureSnapshot snapshot = PlayerOrderBookExposureSnapshot.fromFacts(
                    2L, facts);

            assertEquals(2L, snapshot.generation());
            assertEquals(9, snapshot.tick());
            assertEquals(5, snapshot.buyLevels().size());
            assertEquals(105.0, snapshot.buyLevels().get(0).price(), 0.0);
            assertEquals(5L, snapshot.buyLevels().get(0).totalRemainingVolume());
            assertEquals(2L, snapshot.buyLevels().get(0).playerRemainingVolume());
            assertEquals(0.4, snapshot.buyLevels().get(0).playerShare(), 0.000001);
            assertEquals(101.0, snapshot.buyLevels().get(4).price(), 0.0);
            assertEquals(2, snapshot.sellLevels().size());
            assertEquals(OrderSide.SELL, snapshot.sellLevels().get(0).side());
            assertEquals(108.0, snapshot.sellLevels().get(0).price(), 0.0);
            assertEquals(5L, snapshot.sellLevels().get(0).totalRemainingVolume());
            assertEquals(2L, snapshot.sellLevels().get(0).playerRemainingVolume());
            assertTrue(snapshot.toString().indexOf("StockMarketModel") < 0);
        }
    }

    @Test
    public void emptySideHasNoExposureLevels() {
        try (StockMarketModel model = new StockMarketModel(18L, CLOCK)) {
            PlayerOrderBookExposureFacts facts = PlayerOrderBookExposureProjector.project(
                    0, List.of(), List.of(), model.getUserInvestor());
            PlayerOrderBookExposureSnapshot snapshot = PlayerOrderBookExposureSnapshot.fromFacts(
                    1L, facts);

            assertTrue(snapshot.buyLevels().isEmpty());
            assertTrue(snapshot.sellLevels().isEmpty());
        }
    }

    @Test
    public void rejectsAnOrderPlacedInTheWrongSideSnapshot() {
        try (StockMarketModel model = new StockMarketModel(19L, CLOCK)) {
            try {
                PlayerOrderBookExposureProjector.project(0,
                        List.of(Order.createLimitSellOrder(100.0, 1, model.getUserInvestor())),
                        List.of(), model.getUserInvestor());
            } catch (IllegalArgumentException expected) {
                return;
            }
            throw new AssertionError("wrong-side order must fail closed");
        }
    }

    @Test
    public void rejectsExposureReadAfterModelRetirement() {
        StockMarketModel model = new StockMarketModel(20L, CLOCK);
        model.retireSession();
        assertExposureUnavailable(model);
        model.close();
    }

    @Test
    public void rejectsExposureReadAfterModelClose() {
        StockMarketModel model = new StockMarketModel(21L, CLOCK);
        model.close();
        assertExposureUnavailable(model);
    }

    private static void assertExposureUnavailable(StockMarketModel model) {
        try {
            model.capturePlayerOrderBookExposureFacts();
        } catch (IllegalStateException expected) {
            return;
        }
        throw new AssertionError("exposure must be unavailable after model retirement or close");
    }

    @Test
    public void snapshotFieldsContainNoLiveCoreReferences() {
        Set<Class<?>> visited = new HashSet<>();
        for (Class<?> projectionType : List.of(
                PlayerOrderBookExposureFacts.class,
                PlayerOrderBookExposureFacts.Level.class,
                PlayerOrderBookExposureSnapshot.class,
                PlayerOrderBookExposureSnapshot.Level.class)) {
            assertTrue(projectionType.getName(), projectionType.isRecord());
            for (RecordComponent component : projectionType.getRecordComponents()) {
                assertDetachedType(component.getGenericType(), visited);
            }
        }
    }

    private static void assertDetachedType(Type type, Set<Class<?>> visited) {
        if (type instanceof ParameterizedType parameterizedType) {
            assertEquals(List.class, parameterizedType.getRawType());
            Type[] arguments = parameterizedType.getActualTypeArguments();
            assertEquals(1, arguments.length);
            assertDetachedType(arguments[0], visited);
            return;
        }
        if (!(type instanceof Class<?> valueType)) {
            throw new AssertionError("unsupported projection component type: " + type);
        }
        if (valueType.isPrimitive() || valueType.isEnum() || valueType == String.class
                || valueType == Boolean.class || valueType == Byte.class
                || valueType == Short.class || valueType == Integer.class
                || valueType == Long.class || valueType == Float.class
                || valueType == Double.class || valueType == Character.class) {
            return;
        }
        assertTrue("unsupported projection reference type: " + valueType.getName(),
                valueType.isRecord());
        if (!visited.add(valueType)) return;
        for (RecordComponent component : valueType.getRecordComponents()) {
            assertDetachedType(component.getGenericType(), visited);
        }
    }
}
