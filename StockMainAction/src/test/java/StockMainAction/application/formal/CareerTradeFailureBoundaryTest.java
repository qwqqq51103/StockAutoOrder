package StockMainAction.application.formal;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.PersonalAI;
import StockMainAction.model.core.ExecutionResult;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.OrderSubmissionResult;
import StockMainAction.model.core.Trader;
import StockMainAction.model.core.CareerTradeFailureMessages;
import StockMainAction.controller.trading.PersonalTradeCoordinator;
import StockMainAction.controller.trading.TradeOutcomeStatus;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.repository.FileGameSaveRepository;
import StockMainAction.persistence.service.GameSessionPersistenceService;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class CareerTradeFailureBoundaryTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void careerRetainsBusinessRejectionsAndHidesInternalFailures() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(1201L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            assertTrue(model.openCareerMarket());
            FormalTradingCommandGateway gateway = gateway(runtime);
            SessionGeneration generation = runtime.currentGeneration();
            double price = StockMainAction.model.testing.CareerModelTestAccess
                    .stock(model).getPrice();

            var marketRejection = gateway.marketSell(generation, Integer.MAX_VALUE);
            assertEquals(FormalCommandStatus.REJECTED, marketRejection.status());
            assertEquals("可用持股不足", marketRejection.message());
            assertEquals("可用持股不足", marketRejection.value().failureReason());

            var limitRejection = gateway.limitSell(generation, Integer.MAX_VALUE, price);
            assertEquals(FormalCommandStatus.REJECTED, limitRejection.status());
            assertEquals("可用持股不足", limitRejection.message());
            assertEquals("可用持股不足", limitRejection.value().failureReason());

            var cancellationUnknown = gateway.cancel(generation, "missing-order");
            assertEquals(FormalCommandStatus.FAILED, cancellationUnknown.status());
            assertEquals(CareerTradeFailureMessages.CANCELLATION_RESULT_UNKNOWN,
                    cancellationUnknown.message());
            assertEquals(Boolean.FALSE, cancellationUnknown.value());

            try {
                model.executeLimitBuyResult(1, Double.MAX_VALUE);
                throw new AssertionError("overflowing risk calculation should fail closed");
            } catch (IllegalStateException failure) {
                assertEquals(CareerTradeFailureMessages.INTERNAL_FAILURE, failure.getMessage());
                assertNull(failure.getCause());
                assertEquals(0, failure.getSuppressed().length);
            }

            var internalFailure = gateway.limitBuy(generation, 1, Double.MAX_VALUE);
            assertEquals(FormalCommandStatus.FAILED, internalFailure.status());
            assertEquals(CareerTradeFailureMessages.INTERNAL_FAILURE, internalFailure.message());
            assertNull(internalFailure.value());
        }
    }

    @Test
    public void formalGatewayDoesNotClassifyAnExceptionByItsBusinessLikeText() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(1205L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            assertTrue(model.openCareerMarket());
            PersonalAI player = StockMainAction.model.testing.CareerModelTestAccess
                    .userInvestor(model);
            OrderBook originalBook = StockMainAction.model.testing.CareerModelTestAccess
                    .orderBook(model);
            FaultingOrderBook proxy = new FaultingOrderBook(model, null);
            proxy.marketBuyFailure = new IllegalStateException("insufficient stocks");
            setPersonalOrderBook(player, proxy);
            try {
                var result = gateway(runtime).marketBuy(runtime.currentGeneration(), 1);

                assertEquals(FormalCommandStatus.FAILED, result.status());
                assertEquals(CareerTradeFailureMessages.INTERNAL_FAILURE, result.message());
                assertNull(result.value());
            } finally {
                setPersonalOrderBook(player, originalBook);
                proxy.close();
            }
        }
    }

    @Test
    public void coordinatorSeparatesCareerBusinessRejectionFromInternalResult() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(1206L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            assertTrue(model.openCareerMarket());
            PersonalTradeCoordinator coordinator = new PersonalTradeCoordinator(runtime);

            var businessRejection = coordinator.marketSell(Integer.MAX_VALUE);
            assertEquals(TradeOutcomeStatus.REJECTED, businessRejection.status());
            assertEquals("可用持股不足", businessRejection.reason());

            PersonalAI player = StockMainAction.model.testing.CareerModelTestAccess
                    .userInvestor(model);
            OrderBook originalBook = StockMainAction.model.testing.CareerModelTestAccess
                    .orderBook(model);
            FaultingOrderBook proxy = new FaultingOrderBook(model, null);
            proxy.marketBuyResult = new ExecutionResult(1, 0, 0.0, 0.0,
                    CareerTradeFailureMessages.INTERNAL_FAILURE);
            proxy.limitBuyResult = new OrderSubmissionResult(null, false,
                    CareerTradeFailureMessages.INTERNAL_FAILURE);
            setPersonalOrderBook(player, proxy);
            try {
                var marketInternalFailure = coordinator.marketBuy(1);
                assertEquals(TradeOutcomeStatus.FAILED, marketInternalFailure.status());
                assertEquals(CareerTradeFailureMessages.INTERNAL_FAILURE,
                        marketInternalFailure.reason());

                var limitInternalFailure = coordinator.limitBuy(1, 1.0);
                assertEquals(TradeOutcomeStatus.FAILED, limitInternalFailure.status());
                assertEquals(CareerTradeFailureMessages.INTERNAL_FAILURE,
                        limitInternalFailure.reason());
            } finally {
                setPersonalOrderBook(player, originalBook);
                proxy.close();
            }
        }
    }

    @Test
    public void cancellationExceptionHidesMatchingBusinessTextAndStopsBatchAfterPartialProgress()
            throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(1207L, CLOCK)) {
            assertTrue(model.openCareerMarket());
            double price = StockMainAction.model.testing.CareerModelTestAccess
                    .stock(model).getPrice() * 0.5;
            assertTrue(model.executeLimitBuyResult(1, price).accepted());
            assertTrue(model.executeLimitBuyResult(1, price).accepted());

            OrderBook originalBook = StockMainAction.model.testing.CareerModelTestAccess
                    .orderBook(model);
            FaultingOrderBook proxy = new FaultingOrderBook(
                    model, originalBook, new IllegalStateException("insufficient stocks"));
            Field orderBookField = StockMarketModel.class.getDeclaredField("orderBook");
            orderBookField.setAccessible(true);
            orderBookField.set(model, proxy);

            try {
                model.cancelAllOrders();
                throw new AssertionError("the injected cancellation exception should be surfaced");
            } catch (IllegalStateException failure) {
                assertEquals(CareerTradeFailureMessages.INTERNAL_FAILURE, failure.getMessage());
                assertNull(failure.getCause());
                assertEquals(0, failure.getSuppressed().length);
            }

            assertEquals(1, proxy.cancelCalls);
            assertEquals(1, originalBook.getBuyOrders().size());
        }
    }

    @Test
    public void legacyAndNewsSandboxKeepTheirExistingTradeFailureReasons() {
        assertLegacyAndSandboxKeepExistingTradeFailureReasons(
                new StockMarketModel(1202L, CLOCK));
        assertLegacyAndSandboxKeepExistingTradeFailureReasons(
                StockMarketModel.createNewsSandboxSession(1203L, CLOCK,
                        StockMainAction.model.game.GameMode.SANDBOX));
    }

    @Test
    public void careerPartialMarketFillPreservesCommittedResultFacts() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(1204L, CLOCK)) {
            assertTrue(model.openCareerMarket());
            model.runSimulationTick();
            var player = StockMainAction.model.testing.CareerModelTestAccess
                    .userInvestor(model);
            int playerStocksBefore = player.getAccount().getTotalStocks();

            var result = model.executeMarketBuyResult(Integer.MAX_VALUE);

            assertTrue(result.isPartiallyFilled());
            assertEquals(Integer.MAX_VALUE, result.requestedVolume());
            assertTrue(result.filledVolume() > 0);
            assertEquals(playerStocksBefore + result.filledVolume(),
                    player.getAccount().getTotalStocks());
            assertTrue(result.averagePrice() > 0);
            assertEquals(result.totalValue() / result.filledVolume(),
                    result.averagePrice(), 0.0);
        }
    }

    private void assertLegacyAndSandboxKeepExistingTradeFailureReasons(StockMarketModel model) {
        try (model; GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FormalTradingCommandGateway gateway = gateway(runtime);
            SessionGeneration generation = runtime.currentGeneration();

            var businessRejection = gateway.marketSell(generation, Integer.MAX_VALUE);
            assertEquals(FormalCommandStatus.REJECTED, businessRejection.status());
            assertEquals("insufficient stocks", businessRejection.message());

            var internalFailure = gateway.limitBuy(generation, 1, Double.MAX_VALUE);
            assertEquals(FormalCommandStatus.FAILED, internalFailure.status());
            assertTrue(internalFailure.message() != null);
            assertFalse(CareerTradeFailureMessages.INTERNAL_FAILURE.equals(
                    internalFailure.message()));
        }
    }

    private FormalTradingCommandGateway gateway(GameSessionRuntime runtime) {
        Path directory;
        try {
            directory = temporaryFolder.newFolder().toPath();
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
        GameSessionPersistenceService persistence = new GameSessionPersistenceService(
                runtime, new GameSessionSaveCodec(),
                new FileGameSaveRepository(directory), CLOCK);
        return new FormalTradingCommandGateway(runtime, persistence);
    }

    private static void setPersonalOrderBook(PersonalAI player, OrderBook orderBook)
            throws ReflectiveOperationException {
        Field field = PersonalAI.class.getDeclaredField("orderBook");
        field.setAccessible(true);
        field.set(player, orderBook);
    }

    private static final class FaultingOrderBook extends OrderBook {
        private final OrderBook delegate;
        private final RuntimeException cancelFailure;
        private RuntimeException marketBuyFailure;
        private ExecutionResult marketBuyResult;
        private OrderSubmissionResult limitBuyResult;
        private int cancelCalls;

        private FaultingOrderBook(StockMarketModel model, OrderBook delegate) {
            this(model, delegate, null);
        }

        private FaultingOrderBook(
                StockMarketModel model, OrderBook delegate, RuntimeException cancelFailure) {
            super(null, CLOCK);
            this.delegate = delegate;
            this.cancelFailure = cancelFailure;
        }

        @Override
        public ExecutionResult marketBuy(Trader trader, int quantity) {
            if (marketBuyFailure != null) throw marketBuyFailure;
            if (marketBuyResult != null) return marketBuyResult;
            return delegate.marketBuy(trader, quantity);
        }

        @Override
        public OrderSubmissionResult submitBuyOrderResult(Order order, double currentPrice) {
            if (limitBuyResult != null) return limitBuyResult;
            return delegate.submitBuyOrderResult(order, currentPrice);
        }

        @Override
        public List<StockMainAction.model.core.Order> getBuyOrders() {
            return delegate.getBuyOrders();
        }

        @Override
        public List<StockMainAction.model.core.Order> getSellOrders() {
            return delegate.getSellOrders();
        }

        @Override
        public boolean cancelOrder(String orderId) {
            if (delegate == null) return false;
            boolean cancelled = delegate.cancelOrder(orderId);
            cancelCalls++;
            if (cancelled && cancelCalls == 1 && cancelFailure != null) {
                throw cancelFailure;
            }
            return cancelled;
        }

        @Override
        public void close() {
            try {
                super.close();
            } finally {
                if (delegate != null) delegate.close();
            }
        }
    }
}
