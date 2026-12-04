package StockMainAction.application.formal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.game.GameMode;
import StockMainAction.model.intelligence.FactAvailability;
import StockMainAction.model.testing.CareerModelTestAccess;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.function.Supplier;
import org.junit.Test;

/** Phase 3A detached projection and single-generation evidence. */
public class FormalTradingQueryFacadeTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void careerSnapshotAggregatesPublicLevelsAndRetainsUnavailableStatus() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(801L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            assertTrue(model.openCareerMarket());
            SessionGeneration generation = runtime.currentGeneration();
            OrderBook book = CareerModelTestAccess.orderBook(model);
            double price = CareerModelTestAccess.stock(model).getPrice();
            double bid = price - 0.03;
            double ask = price + 0.01;
            assertTrue(runtime.executeLimitBuyResult(generation, 2, bid).accepted());
            assertTrue(runtime.executeLimitBuyResult(generation, 3, bid).accepted());
            withCareerTickAdmission(model, () -> {
                assertTrue(book.submitSellOrderResult(Order.createLimitSellOrder(
                        ask, 2, CareerModelTestAccess.noiseTrader(model, 0)), price).accepted());
                assertTrue(book.submitSellOrderResult(Order.createLimitSellOrder(
                        ask, 3, CareerModelTestAccess.noiseTrader(model, 1)), price).accepted());
                return null;
            });

            FormalTradingQueryFacade facade = new FormalTradingQueryFacade(runtime);
            FormalTradingViewSnapshot snapshot = facade.snapshot();
            var facts = model.captureFormalTradingOrderBookFacts();
            assertEquals(generation.value(), snapshot.generation());
            assertEquals(model.getTimeStep(), snapshot.tick());
            assertEquals(FactAvailability.AVAILABLE, snapshot.market().bidAvailability());
            assertEquals(FactAvailability.AVAILABLE, snapshot.market().askAvailability());
            assertEquals(2, book.getBuyOrders().get(0).getVolume());
            assertEquals(2, book.getSellOrders().get(0).getVolume());
            assertEquals(5L, snapshot.market().bestBidVolume());
            assertEquals(5L, snapshot.market().bestAskVolume());
            assertEquals(snapshot.market().bestBidVolume(), facts.legacyBestBidVolume());
            assertEquals(snapshot.market().bestAskVolume(), facts.legacyBestAskVolume());
            assertEquals(snapshot.market().bestBid(), snapshot.buyLevels().get(0).price(), 0.0);
            assertEquals(snapshot.market().bestAsk(), snapshot.sellLevels().get(0).price(), 0.0);
            assertEquals(5L, snapshot.buyLevels().get(0).volume());
            assertEquals(5L, snapshot.sellLevels().get(0).volume());
            assertEquals(2, snapshot.workingOrders().size());
            assertFalse(snapshot.toString().contains("StockMarketModel"));
            assertFalse(snapshot.toString().contains("UserAccount"));
            assertFalse(snapshot.toString().contains("Belief"));
            assertFalse(snapshot.toString().contains("Goal"));
            try {
                snapshot.buyLevels().clear();
                org.junit.Assert.fail("snapshot levels must be immutable");
            } catch (UnsupportedOperationException expected) {
                // Detached lists do not expose the live order book.
            }

            assertTrue(runtime.executeLimitBuyResult(generation, 1, bid).accepted());
            assertEquals(5L, snapshot.market().bestBidVolume());
            assertEquals(5L, snapshot.buyLevels().get(0).volume());
            assertEquals(2, snapshot.workingOrders().size());
            assertEquals(6L, facade.snapshot().market().bestBidVolume());

            // Null is a test-only unavailable source; restore before session cleanup.
            Field bookField = StockMarketModel.class.getDeclaredField("orderBook");
            bookField.setAccessible(true);
            try {
                bookField.set(model, null);
                FormalTradingViewSnapshot unavailable = facade.snapshot();
                assertEquals(generation.value(), unavailable.generation());
                assertEquals(FactAvailability.UNAVAILABLE, unavailable.market().bidAvailability());
                assertEquals(FactAvailability.UNAVAILABLE, unavailable.market().askAvailability());
                assertEquals(FactAvailability.UNAVAILABLE, unavailable.market().tickSizeAvailability());
                assertEquals(0.0, unavailable.market().bestBid(), 0.0);
                assertEquals(0L, unavailable.market().bestBidVolume());
                assertEquals(0.0, unavailable.market().bestAsk(), 0.0);
                assertEquals(0L, unavailable.market().bestAskVolume());
                assertTrue(unavailable.buyLevels().isEmpty());
                assertTrue(unavailable.sellLevels().isEmpty());
                assertEquals(FactAvailability.UNAVAILABLE, unavailable.workingOrdersAvailability());
                assertTrue(unavailable.workingOrders().isEmpty());
                assertEquals(0L, model.captureFormalTradingOrderBookFacts().legacyBestBidVolume());
                assertEquals(0L, model.captureFormalTradingOrderBookFacts().legacyBestAskVolume());
            } finally {
                bookField.set(model, book);
            }
        }
    }

    @Test
    public void generalAndNewsSandboxKeepFirstOrderVolumeCompatibility() {
        assertFirstOrderVolumes(new StockMarketModel(801L, CLOCK));
        assertFirstOrderVolumes(StockMarketModel.createNewsSandboxSession(
                801L, CLOCK, GameMode.SANDBOX));
    }

    private static void assertFirstOrderVolumes(StockMarketModel model) {
        try (model; GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            double price = model.getStock().getPrice();
            double bid = price - 0.03;
            double ask = price + 0.01;
            assertTrue(runtime.executeLimitBuyResult(2, bid).accepted());
            assertTrue(runtime.executeLimitBuyResult(3, bid).accepted());
            OrderBook book = model.getOrderBook();
            assertTrue(book.submitSellOrderResult(Order.createLimitSellOrder(
                    ask, 2, model.getMarketMakers().get(0)), price).accepted());
            assertTrue(book.submitSellOrderResult(Order.createLimitSellOrder(
                    ask, 3, model.getMarketMakers().get(1)), price).accepted());

            var facts = model.captureFormalTradingOrderBookFacts();
            FormalTradingViewSnapshot snapshot = new FormalTradingQueryFacade(runtime).snapshot();
            assertEquals(2, book.getBuyOrders().get(0).getVolume());
            assertEquals(2, book.getSellOrders().get(0).getVolume());
            assertEquals(2L, facts.legacyBestBidVolume());
            assertEquals(2L, facts.legacyBestAskVolume());
            assertEquals(facts.legacyBestBidVolume(), snapshot.market().bestBidVolume());
            assertEquals(facts.legacyBestAskVolume(), snapshot.market().bestAskVolume());
            assertEquals(5L, snapshot.buyLevels().get(0).volume());
            assertEquals(5L, snapshot.sellLevels().get(0).volume());
        }
    }

    private static <T> T withCareerTickAdmission(StockMarketModel model, Supplier<T> action)
            throws ReflectiveOperationException {
        Class<?> purposeType = Class.forName(
                "StockMainAction.model.StockMarketModel$CareerAdmissionPurpose");
        Object purpose = Arrays.stream(purposeType.getEnumConstants())
                .filter(value -> "TICK".equals(value.toString())).findFirst().orElseThrow();
        Method admission = StockMarketModel.class.getDeclaredMethod(
                "withCareerOrderAdmission", purposeType, Supplier.class);
        admission.setAccessible(true);
        Field lifecycleLock = StockMarketModel.class.getDeclaredField("simulationLifecycleLock");
        lifecycleLock.setAccessible(true);
        synchronized (lifecycleLock.get(model)) {
            try {
                @SuppressWarnings("unchecked")
                T result = (T) admission.invoke(model, purpose, action);
                return result;
            } catch (InvocationTargetException failure) {
                Throwable cause = failure.getCause();
                if (cause instanceof RuntimeException runtime) throw runtime;
                if (cause instanceof Error error) throw error;
                throw new IllegalStateException(cause);
            }
        }
    }

    @Test
    public void snapshotIsOneCoherentDetachedAggregate() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FormalTradingViewSnapshot before = new FormalTradingQueryFacade(runtime).snapshot();
            assertEquals(1L, before.generation());
            assertEquals(0, before.tick());
            assertEquals(model.getStock().getPrice(), before.market().price(), 0.000001);
            assertEquals(before.account().totalShares(),
                    before.account().availableShares() + before.account().frozenShares());
            assertNotNull(before.candles());

            runtime.runSimulationTick();
            FormalTradingViewSnapshot after = new FormalTradingQueryFacade(runtime).snapshot();
            assertEquals(1L, after.generation());
            assertEquals(1, after.tick());
            assertTrue(after.session().clockMillis() >= 0);
            assertTrue(after.candles().size() >= 1);
            FormalTradingViewSnapshot.CandleView candle = after.candles().get(after.candles().size() - 1);
            assertTrue(candle.open() > 0);
            assertTrue(candle.high() >= candle.open());
            assertTrue(candle.high() >= candle.close());
            assertTrue(candle.low() <= candle.open());
            assertTrue(candle.low() <= candle.close());
            assertTrue(candle.volume() >= 0);
        }
    }

    @Test
    public void playerAccountProjectionIsGenerationBoundAndDetached() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            SessionGeneration generation = runtime.currentGeneration();
            PlayerAccountSnapshot playerAccount = runtime.readPlayerAccount(generation);
            FormalTradingViewSnapshot aggregate = new FormalTradingQueryFacade(runtime).snapshot();

            assertEquals(generation.value(), playerAccount.generation());
            assertEquals(aggregate.account(), playerAccount.toView(model.getStock().getPrice()));
            assertTrue(playerAccount.account().totalCashCents() >= 0);
            assertTrue(playerAccount.account().totalStocks() >= 0);
            assertTrue(playerAccount.averageCostPrice() >= 0);
            assertFalse(playerAccount.toString().contains("StockMarketModel"));
            assertFalse(playerAccount.toString().contains("UserAccount"));

            for (Field field : PlayerAccountSnapshot.class.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) continue;
                String type = field.getGenericType().getTypeName();
                assertFalse(type, type.contains("StockMarketModel"));
                assertFalse(type, type.contains("UserAccount"));
                assertFalse(type, type.contains("StockMainAction.model.core.Trader"));
                assertFalse(type, type.contains("StockMainAction.model.core.Order"));
            }

            SessionGeneration stale = new SessionGeneration(generation.value() + 1L);
            try {
                runtime.readPlayerAccount(stale);
                org.junit.Assert.fail("stale generation must be rejected");
            } catch (StockMainAction.persistence.session.SessionPublishException expected) {
                assertEquals(StockMainAction.persistence.session.SessionPublishException.Code
                                .STALE_SESSION_GENERATION,
                        expected.code());
            }
        }
    }

    @Test
    public void workingOrdersArePlayerOnlyAndDetached() {
        try (StockMarketModel model = new StockMarketModel(1001L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            double price = model.getStock().getPrice() * 0.5;
            assertTrue(model.executeLimitBuyResult(2, price).accepted());
            FormalTradingViewSnapshot snapshot = new FormalTradingQueryFacade(runtime).snapshot();
            assertEquals(1, snapshot.workingOrders().size());
            assertEquals(2, snapshot.workingOrders().get(0).remainingVolume());
            assertFalse(snapshot.workingOrders().get(0).orderId().isBlank());
            assertTrue(snapshot.toString().indexOf("StockMarketModel") < 0);
            assertTrue(snapshot.toString().indexOf("UserAccount") < 0);
        }
    }

    @Test
    public void playerTradeHistoryUsesGenerationBoundDetachedProjection() {
        try (StockMarketModel model = new StockMarketModel(1001L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            SessionGeneration generation = runtime.currentGeneration();
            double price = model.getStock().getPrice();
            Order sell = Order.createLimitSellOrder(
                    price, 2, model.getMarketMakers().get(0));
            assertTrue(model.getOrderBook().submitSellOrderResult(sell, price).accepted());
            assertTrue(runtime.executeMarketBuyResult(generation, 2).isFilled());

            FormalTradingQueryFacade facade = new FormalTradingQueryFacade(runtime);
            PlayerTradeHistorySnapshot snapshot = facade.playerTradeHistory(generation);
            FormalTradingViewSnapshot aggregate = facade.snapshot();

            assertEquals(generation.value(), snapshot.generation());
            assertEquals(1, snapshot.trades().size());
            assertEquals(snapshot.trades(), aggregate.playerTrades());
            FormalTradingViewSnapshot.TradeView trade = snapshot.trades().get(0);
            assertEquals(OrderSide.BUY, trade.playerSide());
            assertEquals(2, trade.volume());
            assertEquals(price, trade.price(), 0.0);
            assertTrue(trade.simulationTick() >= 0);
            assertFalse(trade.transactionId().isBlank());
            try {
                snapshot.trades().clear();
                org.junit.Assert.fail("trade-history projection must be immutable");
            } catch (UnsupportedOperationException expected) {
                // The generation-bound projection owns an immutable list.
            }

            SessionGeneration stale = new SessionGeneration(generation.value() + 1L);
            try {
                facade.playerTradeHistory(stale);
                org.junit.Assert.fail("stale generation must be rejected");
            } catch (StockMainAction.persistence.session.SessionPublishException expected) {
                assertEquals(StockMainAction.persistence.session.SessionPublishException.Code
                                .STALE_SESSION_GENERATION,
                        expected.code());
            }
        }
    }

    @Test
    public void projectionDoesNotCarryPrivateCognitionOrLiveCoreTypes() {
        for (Field field : FormalTradingViewSnapshot.class.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers())) continue;
            String type = field.getGenericType().getTypeName();
            assertFalse(type, type.contains("StockMarketModel"));
            assertFalse(type, type.contains("UserAccount"));
            assertFalse(type, type.contains("StockMainAction.model.core.Trader"));
            assertFalse(type, type.contains("StockMainAction.model.core.Order"));
        }
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FormalTradingViewSnapshot snapshot = new FormalTradingQueryFacade(runtime).snapshot();
            assertFalse(snapshot.toString().contains("Belief"));
            assertFalse(snapshot.toString().contains("Goal"));
            assertFalse(snapshot.toString().contains("Risk"));
            assertTrue(snapshot.participants().stream()
                    .allMatch(participant -> !participant.publicDescription().contains("Belief")));
        }
    }
}
