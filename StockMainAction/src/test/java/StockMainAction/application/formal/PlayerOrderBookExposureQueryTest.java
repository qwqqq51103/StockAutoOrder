package StockMainAction.application.formal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.core.Order;
import StockMainAction.model.testing.CareerModelTestAccess;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import StockMainAction.persistence.session.SessionPublishException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.Test;

public class PlayerOrderBookExposureQueryTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void runtimeQueryReportsPartialPlayerOrderExposureWithoutSideEffects() {
        try (StockMarketModel model = new StockMarketModel(1001L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            double currentPrice = model.getStock().getPrice();
            double levelPrice = currentPrice * 0.5;
            assertTrue(model.executeLimitBuyResult(10, levelPrice).accepted());

            var marketMakers = model.getMarketMakers();
            Order otherBuy = Order.createLimitBuyOrder(levelPrice, 5, marketMakers.get(0));
            assertTrue(CareerModelTestAccess.orderBook(model).submitBuyOrderResult(otherBuy, currentPrice).accepted());
            var incomingSell = CareerModelTestAccess.orderBook(model).submitFokSellOrderResult(
                    levelPrice, 6, marketMakers.get(1));
            assertTrue(incomingSell.isFilled());

            SessionGeneration generation = runtime.currentGeneration();
            int tickBefore = model.getTimeStep();
            var accountBefore = model.getUserInvestor().getAccount().snapshot();
            int transactionCountBefore = model.getTransactionHistory().size();
            List<String> ordersBefore = orderSignature(model);

            PlayerOrderBookExposureSnapshot snapshot = new FormalTradingQueryFacade(runtime)
                    .playerOrderBookExposure(generation);

            assertEquals(generation.value(), snapshot.generation());
            assertEquals(tickBefore, snapshot.tick());
            PlayerOrderBookExposureSnapshot.Level playerLevel = snapshot.buyLevels().stream()
                    .filter(level -> level.price() == levelPrice)
                    .findFirst().orElseThrow(AssertionError::new);
            assertEquals(9L, playerLevel.totalRemainingVolume());
            assertEquals(4L, playerLevel.playerRemainingVolume());
            assertEquals(4.0 / 9.0, playerLevel.playerShare(), 0.000001);
            assertTrue(snapshot.sellLevels().isEmpty());
            assertEquals(tickBefore, model.getTimeStep());
            assertEquals(accountBefore, model.getUserInvestor().getAccount().snapshot());
            assertEquals(transactionCountBefore, model.getTransactionHistory().size());
            assertEquals(ordersBefore, orderSignature(model));
            assertNotNull(snapshot.buyLevels());
            try {
                snapshot.buyLevels().clear();
            } catch (UnsupportedOperationException expected) {
                return;
            }
            throw new AssertionError("exposure lists must be immutable");
        }
    }

    @Test
    public void careerExposureUsesTheCurrentPlayersIdentityThroughTypedRuntimeQuery() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(1003L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            assertTrue(model.openCareerMarket());
            SessionGeneration generation = runtime.currentGeneration();
            double orderPrice = StockMainAction.model.testing.CareerModelTestAccess
                    .stock(model).getPrice() * 0.5;
            assertTrue(runtime.executeLimitBuyResult(generation, 10, orderPrice).accepted());

            PlayerOrderBookExposureSnapshot snapshot = new FormalTradingQueryFacade(runtime)
                    .playerOrderBookExposure(generation);

            assertEquals(generation.value(), snapshot.generation());
            assertEquals(model.getTimeStep(), snapshot.tick());
            PlayerOrderBookExposureSnapshot.Level playerLevel = snapshot.buyLevels().stream()
                    .filter(level -> level.price() == orderPrice)
                    .findFirst().orElseThrow(AssertionError::new);
            assertEquals(10L, playerLevel.totalRemainingVolume());
            assertEquals(10L, playerLevel.playerRemainingVolume());
            assertTrue(snapshot.sellLevels().isEmpty());
        }
    }

    @Test
    public void rejectsAStaleExpectedGeneration() {
        try (StockMarketModel model = new StockMarketModel(1002L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            SessionGeneration stale = new SessionGeneration(runtime.currentGeneration().value() + 1);
            try {
                new FormalTradingQueryFacade(runtime).playerOrderBookExposure(stale);
            } catch (SessionPublishException expected) {
                assertEquals(SessionPublishException.Code.STALE_SESSION_GENERATION,
                        expected.code());
                return;
            }
            throw new AssertionError("stale generation must be rejected");
        }
    }

    private static List<String> orderSignature(StockMarketModel model) {
        return java.util.stream.Stream.concat(
                        CareerModelTestAccess.orderBook(model).getBuyOrders().stream(),
                        CareerModelTestAccess.orderBook(model).getSellOrders().stream())
                .map(order -> order.getId() + ":" + order.getSide() + ":" + order.getPrice()
                        + ":" + order.getVolume() + ":" + order.getStatus())
                .collect(Collectors.toList());
    }
}
