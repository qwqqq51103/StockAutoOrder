package StockMainAction.application.formal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import StockMainAction.persistence.session.SessionPublishException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

public class PlayerWorkingOrdersQueryTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void careerQueryReturnsGenerationBoundPlayerOrdersOnly() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(7401L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            assertTrue(model.openCareerMarket());
            SessionGeneration generation = runtime.currentGeneration();
            double price = StockMainAction.model.testing.CareerModelTestAccess
                    .stock(model).getPrice() * 0.5;
            var submission = runtime.executeLimitBuyResult(generation, 2, price);
            assertTrue(submission.accepted());

            PlayerWorkingOrdersSnapshot snapshot = new FormalTradingQueryFacade(runtime)
                    .playerWorkingOrders(generation);

            assertEquals(generation.value(), snapshot.generation());
            assertEquals(1, snapshot.workingOrders().size());
            FormalTradingViewSnapshot.WorkingOrder order = snapshot.workingOrders().get(0);
            assertEquals(submission.orderId(), order.orderId());
            assertEquals(OrderSide.BUY, order.side());
            assertEquals(OrderType.LIMIT, order.orderType());
            assertTrue(order.status() == OrderStatus.NEW || order.status() == OrderStatus.OPEN
                    || order.status() == OrderStatus.PARTIALLY_FILLED);
            assertEquals(price, order.price(), 0.0);
            assertEquals(2, order.originalVolume());
            assertEquals(2, order.remainingVolume());
            assertTrue(order.sequence() > 0);
            assertEquals(CLOCK.millis(), order.timestamp());
            assertEquals(0, order.placementTick());
            try {
                snapshot.workingOrders().clear();
                fail("working-order projection must be immutable");
            } catch (UnsupportedOperationException expected) {
                // The application projection owns an immutable snapshot.
            }

            SessionGeneration stale = new SessionGeneration(generation.value() + 1);
            try {
                runtime.readPlayerWorkingOrders(stale);
                fail("stale generation must be rejected");
            } catch (SessionPublishException expected) {
                assertEquals(SessionPublishException.Code.STALE_SESSION_GENERATION,
                        expected.code());
            }
        }
    }

    @Test
    public void legacyQueryPreservesPlayerWorkingOrderFields() {
        try (StockMarketModel model = new StockMarketModel(7402L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            SessionGeneration generation = runtime.currentGeneration();
            double price = model.getStock().getPrice() * 0.5;
            var submission = runtime.executeLimitBuyResult(generation, 3, price);
            assertTrue(submission.accepted());

            PlayerWorkingOrdersSnapshot snapshot = runtime.readPlayerWorkingOrders(generation);

            assertEquals(1, snapshot.workingOrders().size());
            FormalTradingViewSnapshot.WorkingOrder order = snapshot.workingOrders().get(0);
            assertEquals(submission.orderId(), order.orderId());
            assertEquals(OrderSide.BUY, order.side());
            assertEquals(3, order.originalVolume());
            assertEquals(3, order.remainingVolume());
            assertFalse(order.orderId().isBlank());
        }
    }
}
