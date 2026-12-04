package StockMainAction.model;

import StockMainAction.model.core.CommittedTradePublicationException;
import StockMainAction.model.core.CareerTradeFailureMessages;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderSubmissionResult;
import StockMainAction.model.core.Stock;
import StockMainAction.model.testing.CareerModelTestAccess;
import StockMainAction.model.game.CareerSimulationSpeed;
import StockMainAction.model.game.CareerCloseResult;
import StockMainAction.model.game.CareerCloseStatus;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.user.UserAccount;
import StockMainAction.persistence.capture.SnapshotCaptureException;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.junit.Test;
import static org.junit.Assert.*;

public class StockMarketModelCareerLifecycleTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void careerRootAndLiveCaptureRemainClosedWithoutOtherLatches() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(709L, CLOCK);
                GameSessionRuntime root = new GameSessionRuntime(model)) {
            // Simulate a future G-06 continuation so this check proves the independent E3 gate.
            setField(model, "anonymousPlayerTraceLatched", false);
            assertFalse(model.isSnapshotCaptureSupported());
            IllegalStateException preflight = expectFailure(IllegalStateException.class,
                    root::assertCurrentSessionPersistenceAllowed);
            assertTrue(preflight.getMessage().contains("Career E3 exact continuation"));
            SnapshotCaptureException capture = expectFailure(SnapshotCaptureException.class,
                    root::captureSnapshot);
            assertEquals(SnapshotCaptureException.Code.UNSUPPORTED_CONTINUATION, capture.code());
            assertTrue(capture.getMessage().contains("Career E3 exact continuation"));
        }
    }

    @Test
    public void premarketAndAfterCloseTicksDoNotAdvanceLogicalState() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(701L, CLOCK)) {
            var rngBefore = CareerModelTestAccess.rngSnapshot(model);
            model.runSimulationTick();
            assertEquals(0, model.getTimeStep());
            assertEquals(CareerTradingPhase.PRE_MARKET,
                    model.getCareerTradingDaySnapshot().phase());
            assertEquals(rngBefore, CareerModelTestAccess.rngSnapshot(model));

            assertTrue(model.openCareerMarket());
            setField(model, "careerTradingTicksCompleted", 179);
            model.runSimulationTick();
            assertEquals(180, model.getCareerTradingDaySnapshot().tradingTicksCompleted());
            assertEquals(CareerTradingPhase.INTRADAY,
                    model.getCareerTradingDaySnapshot().phase());

            setField(model, "careerTradingTicksCompleted", 959);
            model.runSimulationTick();
            assertEquals(960, model.getCareerTradingDaySnapshot().tradingTicksCompleted());
            assertEquals(CareerTradingPhase.LATE,
                    model.getCareerTradingDaySnapshot().phase());

            setField(model, "careerTradingTicksCompleted", 1_199);
            model.runSimulationTick();
            assertEquals(1_200, model.getCareerTradingDaySnapshot().tradingTicksCompleted());
            assertEquals(CareerTradingPhase.CLOSE_PENDING,
                    model.getCareerTradingDaySnapshot().phase());

            int closedTick = model.getTimeStep();
            var closedRng = CareerModelTestAccess.rngSnapshot(model);
            model.runSimulationTick();
            assertEquals(closedTick, model.getTimeStep());
            assertEquals(closedRng, CareerModelTestAccess.rngSnapshot(model));
        }
    }

    @Test
    public void directOrderBookApisRejectBeforeSequenceOrAccountMutation() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(702L, CLOCK)) {
            assertTrue(model.openCareerMarket());
            var book = CareerModelTestAccess.orderBook(model);
            var player = CareerModelTestAccess.userInvestor(model);
            var backgroundSeller = CareerModelTestAccess.noiseTrader(model, 0);
            double price = CareerModelTestAccess.stock(model).getPrice();

            OrderSubmissionResult ownedOrder = model.executeLimitBuyResult(1, price);
            assertTrue(ownedOrder.accepted());
            long sequenceBefore = book.currentOrderSequence();
            var playerBefore = player.getAccount().snapshot();
            var sellerBefore = backgroundSeller.getAccount().snapshot();
            var buysBefore = orderStates(book.getBuyOrders());
            var sellsBefore = orderStates(book.getSellOrders());
            double priceBefore = CareerModelTestAccess.stock(model).getPrice();
            var transactionsBefore = CareerModelTestAccess.transactionHistory(model);

            expectFailure(IllegalStateException.class,
                    () -> book.createLimitOrder(OrderSide.BUY, price, 1, player));
            expectFailure(IllegalStateException.class,
                    () -> book.submitBuyOrderResult(
                            Order.createLimitBuyOrder(price, 1, player), price));
            expectFailure(IllegalStateException.class,
                    () -> book.submitSellOrderResult(
                            Order.createLimitSellOrder(price, 1, backgroundSeller), price));
            expectFailure(IllegalStateException.class, () -> book.marketBuy(player, 1));
            expectFailure(IllegalStateException.class,
                    () -> book.marketSell(backgroundSeller, 1));
            expectFailure(IllegalStateException.class,
                    () -> book.submitFokBuyOrderResult(price, 1, player));
            expectFailure(IllegalStateException.class,
                    () -> book.submitFokSellOrderResult(price, 1, backgroundSeller));
            expectFailure(IllegalStateException.class,
                    () -> book.processOrders(CareerModelTestAccess.stock(model)));
            expectFailure(IllegalStateException.class, () -> book.cancelOrder(ownedOrder.orderId()));

            assertEquals(sequenceBefore, book.currentOrderSequence());
            assertEquals(playerBefore, player.getAccount().snapshot());
            assertEquals(sellerBefore, backgroundSeller.getAccount().snapshot());
            assertEquals(buysBefore, orderStates(book.getBuyOrders()));
            assertEquals(sellsBefore, orderStates(book.getSellOrders()));
            assertEquals(priceBefore, CareerModelTestAccess.stock(model).getPrice(), 0.0);
            assertEquals(transactionsBefore, CareerModelTestAccess.transactionHistory(model));
        }
    }

    @Test
    public void closeBoundaryWaitsForAdmittedFillPublicationAndThenClosesAdmission() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(703L, CLOCK);
                GameSessionRuntime root = new GameSessionRuntime(model)) {
            assertTrue(root.openCareerMarket(root.currentGeneration(), 1));
            var generation = root.currentGeneration();
            setField(model, "careerTradingPhase", CareerTradingPhase.LATE);
            setField(model, "careerTradingTicksCompleted", 1_199);

            var book = CareerModelTestAccess.orderBook(model);
            var player = CareerModelTestAccess.userInvestor(model);
            var seller = CareerModelTestAccess.noiseTrader(model, 0);
            assertTrue(seller.getAccount().getStockInventory() > 0);
            int playerStocksBefore = player.getAccount().getTotalStocks();
            int sellerStocksBefore = seller.getAccount().getTotalStocks();
            double price = CareerModelTestAccess.stock(model).getPrice();

            CountDownLatch admitted = new CountDownLatch(1);
            CountDownLatch finishFill = new CountDownLatch(1);
            CountDownLatch closeAttempting = new CountDownLatch(1);
            AtomicReference<Thread> closeThread = new AtomicReference<>();
            ExecutorService workers = Executors.newFixedThreadPool(2);
            try {
                Future<Boolean> fill = workers.submit(() -> withTickAdmission(model, () -> {
                    assertTrue(book.submitBuyOrderResult(
                            Order.createLimitBuyOrder(price, 1, player), price).accepted());
                    admitted.countDown();
                    await(finishFill);
                    assertTrue(book.submitSellOrderResult(
                            Order.createLimitSellOrder(price, 1, seller), price).accepted());
                    book.processOrders(CareerModelTestAccess.stock(model));
                    return true;
                }));

                assertTrue(admitted.await(5, TimeUnit.SECONDS));
                Future<CareerCloseResult> close = workers.submit(() -> {
                    closeThread.set(Thread.currentThread());
                    closeAttempting.countDown();
                    withRootModelLifecycle(root, model,
                            () -> invokeNoArg(model, "advanceCareerTradingPhaseAfterTick"));
                    return root.closeCareerTradingDay(generation, 1);
                });
                assertTrue(closeAttempting.await(5, TimeUnit.SECONDS));
                awaitThreadState(closeThread, Thread.State.BLOCKED);
                assertFalse(close.isDone());

                finishFill.countDown();
                assertTrue(fill.get(10, TimeUnit.SECONDS));
                CareerCloseResult closeResult = close.get(10, TimeUnit.SECONDS);

                assertEquals(CareerCloseStatus.COMPLETED, closeResult.status());
                assertTrue(closeResult.summary().hadTrade());
                assertEquals(CareerTradingPhase.AFTER_MARKET,
                        model.getCareerTradingDaySnapshot().phase());
                assertEquals(1_200, model.getCareerTradingDaySnapshot().tradingTicksCompleted());
                assertFalse(model.getCareerTradingDaySnapshot().tradingFrozen());
                assertTrue(((java.util.Map<?, ?>) field(
                        "careerInFlightAdmissionReceipts").get(model)).isEmpty());
                assertEquals(1, CareerModelTestAccess.transactionHistory(model).size());
                assertEquals(0, CareerModelTestAccess.transactionHistory(model)
                        .get(0).getSimulationTick());
                assertEquals(playerStocksBefore + 1, player.getAccount().getTotalStocks());
                assertEquals(sellerStocksBefore - 1, seller.getAccount().getTotalStocks());

                long sequenceBeforePostCloseAttempt = book.currentOrderSequence();
                var accountBeforePostCloseAttempt = player.getAccount().snapshot();
                expectFailure(IllegalStateException.class,
                        () -> model.executeLimitBuyResult(1, price));
                assertEquals(sequenceBeforePostCloseAttempt, book.currentOrderSequence());
                assertEquals(accountBeforePostCloseAttempt, player.getAccount().snapshot());
            } finally {
                finishFill.countDown();
                workers.shutdownNow();
            }
        }
    }

    @Test
    public void unknownCommittedFillOwnerFreezesCareerWithoutRetryingSettlement() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(704L, CLOCK)) {
            assertTrue(model.openCareerMarket());
            var book = CareerModelTestAccess.orderBook(model);
            var player = CareerModelTestAccess.userInvestor(model);
            double price = CareerModelTestAccess.stock(model).getPrice();
            MarketBehavior unregisteredSeller = new MarketBehavior(
                    price, 100_000, 5, model, book, new Random(704L), CLOCK);
            // Use the production binding path, but leave the test actor unregistered so
            // this still exercises committed-fill publication failure after settlement.
            Method bindAccount = StockMarketModel.class.getDeclaredMethod(
                    "bindAccountRestoreMutationGuard", UserAccount.class);
            bindAccount.setAccessible(true);
            bindAccount.invoke(model, unregisteredSeller.getAccount());
            int playerStocksBefore = player.getAccount().getTotalStocks();
            int sellerStocksBefore = unregisteredSeller.getAccount().getTotalStocks();

            CommittedTradePublicationException failure = expectFailure(
                    CommittedTradePublicationException.class,
                    () -> withTickAdmission(model, () -> {
                        assertTrue(book.submitBuyOrderResult(
                                Order.createLimitBuyOrder(price, 1, player), price).accepted());
                        assertTrue(book.submitSellOrderResult(
                                Order.createLimitSellOrder(price, 1, unregisteredSeller), price).accepted());
                        book.processOrders(CareerModelTestAccess.stock(model));
                        return null;
                    }));

            assertEquals(CareerTradeFailureMessages.COMMITTED_TRADE_FAILURE,
                    failure.getMessage());
            assertNull(failure.getCause());
            assertEquals(0, failure.getSuppressed().length);
            assertEquals(CareerTradeFailureMessages.COMMITTED_TRADE_FAILURE,
                    model.getCareerTradingDaySnapshot().freezeReason());
            assertTrue(model.getCareerTradingDaySnapshot().tradingFrozen());
            assertEquals(playerStocksBefore + 1, player.getAccount().getTotalStocks());
            assertEquals(sellerStocksBefore - 1, unregisteredSeller.getAccount().getTotalStocks());
            long committedSequence = book.currentOrderSequence();
            var committedAccount = player.getAccount().snapshot();
            CommittedTradePublicationException tickRetry = expectFailure(
                    CommittedTradePublicationException.class, model::runSimulationTick);
            assertEquals(CareerTradeFailureMessages.COMMITTED_TRADE_FAILURE,
                    tickRetry.getMessage());
            CommittedTradePublicationException tradeRetry = expectFailure(
                    CommittedTradePublicationException.class,
                    () -> model.executeLimitBuyResult(1, price));
            assertEquals(CareerTradeFailureMessages.FROZEN_RETRY, tradeRetry.getMessage());
            assertNull(tradeRetry.getCause());
            assertEquals(0, tradeRetry.getSuppressed().length);
            assertEquals(committedSequence, book.currentOrderSequence());
            assertEquals(committedAccount, player.getAccount().snapshot());
            assertEquals(0, model.getTimeStep());
        }
    }

    @Test
    public void careerCommittedFillUpdatesModelOwnedPriceAndPreviousPrice() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(705L, CLOCK)) {
            assertTrue(model.openCareerMarket());
            Stock stock = CareerModelTestAccess.stock(model);
            double previousPrice = stock.getPrice();
            double executionPrice = previousPrice + 1.0;
            var book = CareerModelTestAccess.orderBook(model);
            var player = CareerModelTestAccess.userInvestor(model);
            var seller = CareerModelTestAccess.noiseTrader(model, 0);

            withTickAdmission(model, () -> {
                assertTrue(book.submitBuyOrderResult(
                        Order.createLimitBuyOrder(executionPrice, 1, player), executionPrice)
                        .accepted());
                assertTrue(book.submitSellOrderResult(
                        Order.createLimitSellOrder(executionPrice, 1, seller), executionPrice)
                        .accepted());
                book.processOrders(stock);
                return null;
            });

            assertEquals(executionPrice, stock.getPrice(), 0.0);
            assertEquals(previousPrice, stock.getPreviousPrice(), 0.0);
        }
    }

    @Test
    public void careerPlayerMarketBuyFillWritesPriceUnderPlayerReceipt() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(704L, CLOCK)) {
            assertTrue(model.openCareerMarket());
            Stock stock = CareerModelTestAccess.stock(model);
            double previousPrice = stock.getPrice();
            double executionPrice = previousPrice + 0.5;
            var book = CareerModelTestAccess.orderBook(model);
            var seller = CareerModelTestAccess.noiseTrader(model, 0);

            withTickAdmission(model, () -> {
                assertTrue(book.submitSellOrderResult(
                        Order.createLimitSellOrder(executionPrice, 1, seller), executionPrice)
                        .accepted());
                return null;
            });

            var trade = model.executeMarketBuyResult(1);

            assertTrue(trade.isFilled());
            assertEquals(1, trade.filledVolume());
            assertEquals(executionPrice, trade.averagePrice(), 0.0);
            assertEquals(executionPrice, stock.getPrice(), 0.0);
            assertEquals(previousPrice, stock.getPreviousPrice(), 0.0);
        }
    }

    @Test
    public void committedFillIsPublishedBeforeIdentifiableEngineFailureFreezesCareer() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(706L, CLOCK)) {
            assertTrue(model.openCareerMarket());
            var book = CareerModelTestAccess.orderBook(model);
            var player = CareerModelTestAccess.userInvestor(model);
            var seller = CareerModelTestAccess.noiseTrader(model, 0);
            double price = CareerModelTestAccess.stock(model).getPrice();
            FailingAfterCommitStock failingStock = new FailingAfterCommitStock(
                    CareerModelTestAccess.stock(model).getName(), price,
                    CareerModelTestAccess.stock(model).getVolume());
            setField(model, "stock", failingStock);
            int playerStocksBefore = player.getAccount().getTotalStocks();
            int sellerStocksBefore = seller.getAccount().getTotalStocks();

            CommittedTradePublicationException failure = expectFailure(
                    CommittedTradePublicationException.class,
                    () -> withTickAdmission(model, () -> {
                        assertTrue(book.submitBuyOrderResult(
                                Order.createLimitBuyOrder(price, 1, player), price).accepted());
                        assertTrue(book.submitSellOrderResult(
                                Order.createLimitSellOrder(price, 1, seller), price).accepted());
                        book.processOrders(failingStock);
                        return null;
                    }));

            assertEquals(CareerTradeFailureMessages.COMMITTED_TRADE_FAILURE,
                    failure.getMessage());
            assertNull(failure.getCause());
            assertEquals(0, failure.getSuppressed().length);
            assertEquals(CareerTradeFailureMessages.COMMITTED_TRADE_FAILURE,
                    model.getCareerTradingDaySnapshot().freezeReason());
            assertTrue(model.getCareerTradingDaySnapshot().tradingFrozen());
            assertEquals(playerStocksBefore + 1, player.getAccount().getTotalStocks());
            assertEquals(sellerStocksBefore - 1, seller.getAccount().getTotalStocks());
            assertEquals(1, CareerModelTestAccess.transactionHistory(model).size());
            assertEquals(0, CareerModelTestAccess.transactionHistory(model)
                    .get(0).getSimulationTick());

            long committedSequence = book.currentOrderSequence();
            var committedAccount = player.getAccount().snapshot();
            expectFailure(CommittedTradePublicationException.class, model::runSimulationTick);
            assertEquals(committedSequence, book.currentOrderSequence());
            assertEquals(committedAccount, player.getAccount().snapshot());
            assertEquals(1, CareerModelTestAccess.transactionHistory(model).size());
        }
    }

    @Test
    public void careerSpeedChangesPacingButNotSeededTickResultsOrRng() {
        try (StockMarketModel normalModel = StockMarketModel.createCareerSession(707L, CLOCK);
                StockMarketModel turboModel = StockMarketModel.createCareerSession(707L, CLOCK)) {
            try (GameSessionRuntime normalRoot = new GameSessionRuntime(normalModel);
                    GameSessionRuntime turboRoot = new GameSessionRuntime(turboModel)) {
                assertTrue(normalRoot.openCareerMarket(normalRoot.currentGeneration(), 1));
                assertTrue(turboRoot.openCareerMarket(turboRoot.currentGeneration(), 1));
                normalRoot.setCareerSimulationSpeed(CareerSimulationSpeed.NORMAL);
                turboRoot.setCareerSimulationSpeed(CareerSimulationSpeed.TURBO);
                assertEquals(1_000, normalModel.getSimulationPeriodMillis());
                assertEquals(250, turboModel.getSimulationPeriodMillis());

                for (int tick = 0; tick < 4; tick++) {
                    normalRoot.runSimulationTick();
                    turboRoot.runSimulationTick();
                    assertEquals(normalModel.getTimeStep(), turboModel.getTimeStep());
                    assertEquals(CareerModelTestAccess.stock(normalModel).getPrice(),
                            CareerModelTestAccess.stock(turboModel).getPrice(), 0.0);
                    assertEquals(CareerModelTestAccess.userInvestor(normalModel).getAccount().snapshot(),
                            CareerModelTestAccess.userInvestor(turboModel).getAccount().snapshot());
                    assertEquals(CareerModelTestAccess.rngSnapshot(normalModel),
                            CareerModelTestAccess.rngSnapshot(turboModel));
                }
            }
        }
    }

    @Test
    public void legacySessionKeepsItsSpeedTickAndDirectOrderBookBehavior() {
        try (StockMarketModel model = new StockMarketModel(708L, CLOCK)) {
            model.setSimulationPeriodMillis(333);
            assertEquals(333, model.getSimulationPeriodMillis());

            var book = model.getOrderBook();
            var player = CareerModelTestAccess.userInvestor(model);
            var seller = CareerModelTestAccess.noiseTrader(model, 0);
            double price = model.getStock().getPrice();
            int playerStocksBefore = player.getAccount().getTotalStocks();
            int sellerStocksBefore = seller.getAccount().getTotalStocks();
            int transactionsBefore = CareerModelTestAccess.transactionHistory(model).size();
            assertTrue(book.submitBuyOrderResult(
                    Order.createLimitBuyOrder(price, 1, player), price).accepted());
            assertTrue(book.submitSellOrderResult(
                    Order.createLimitSellOrder(price, 1, seller), price).accepted());
            book.processOrders(model.getStock());

            assertEquals(playerStocksBefore + 1, player.getAccount().getTotalStocks());
            assertEquals(sellerStocksBefore - 1, seller.getAccount().getTotalStocks());
            assertEquals(transactionsBefore + 1,
                    CareerModelTestAccess.transactionHistory(model).size());

            model.runSimulationTick();
            assertEquals(1, model.getTimeStep());
        }
    }

    @Test
    public void rootOwnsCareerTicksAndRetimeablePausedScheduler() {
        StockMarketModel model = StockMarketModel.createCareerSession(705L, CLOCK);
        model.startAutoPriceFluctuation();
        assertTrue(model.isRunning());
        try (GameSessionRuntime root = new GameSessionRuntime(model)) {
            assertFalse(model.isRunning());
            assertTrue(root.isRunning());
            expectFailure(IllegalStateException.class, () -> new GameSessionRuntime(model));
            expectFailure(IllegalStateException.class, model::runSimulationTick);
            expectFailure(IllegalStateException.class,
                    () -> model.setCareerSimulationSpeed(CareerSimulationSpeed.NORMAL));

            root.setCareerSimulationSpeed(CareerSimulationSpeed.PAUSED);
            assertFalse(root.isRunning());
            assertTrue(root.openCareerMarket(root.currentGeneration(), 1));
            int pausedTick = model.getTimeStep();
            var pausedRng = CareerModelTestAccess.rngSnapshot(model);
            var pausedIntelligence = root.publicIntelligenceMetrics();
            root.runSimulationTick();
            assertEquals(pausedTick, model.getTimeStep());
            assertEquals(pausedRng, CareerModelTestAccess.rngSnapshot(model));
            assertEquals(pausedIntelligence, root.publicIntelligenceMetrics());

            root.stopAutoPriceFluctuation();
            root.setCareerSimulationSpeed(CareerSimulationSpeed.NORMAL);
            assertFalse(root.isRunning());
            root.runSimulationTick();
            assertEquals(pausedTick + 1, model.getTimeStep());

            root.startAutoPriceFluctuation();
            assertTrue(root.isRunning());
            root.setCareerSimulationSpeed(CareerSimulationSpeed.FAST);
            assertEquals(CareerSimulationSpeed.FAST, model.getCareerSimulationSpeed());
            assertEquals(500, model.getSimulationPeriodMillis());
            assertTrue(root.isRunning());
            root.setCareerSimulationSpeed(CareerSimulationSpeed.TURBO);
            assertEquals(250, model.getSimulationPeriodMillis());
            assertTrue(root.isRunning());
            root.setCareerSimulationSpeed(CareerSimulationSpeed.PAUSED);
            assertFalse(root.isRunning());
            root.setCareerSimulationSpeed(CareerSimulationSpeed.NORMAL);
            assertEquals(1_000, model.getSimulationPeriodMillis());
            assertTrue(root.isRunning());
        }
    }

    private static <T> T withTickAdmission(StockMarketModel model, Supplier<T> action) {
        try {
            Class<?> purposeType = Class.forName(
                    "StockMainAction.model.StockMarketModel$CareerAdmissionPurpose");
            Object tickPurpose = Arrays.stream(purposeType.getEnumConstants())
                    .filter(value -> "TICK".equals(value.toString()))
                    .findFirst().orElseThrow();
            Method admission = StockMarketModel.class.getDeclaredMethod(
                    "withCareerOrderAdmission", purposeType, Supplier.class);
            admission.setAccessible(true);
            Object lifecycleLock = field("simulationLifecycleLock").get(model);
            synchronized (lifecycleLock) {
                try {
                    @SuppressWarnings("unchecked")
                    T result = (T) admission.invoke(model, tickPurpose, action);
                    return result;
                } catch (InvocationTargetException failure) {
                    Throwable cause = failure.getCause();
                    if (cause instanceof RuntimeException runtime) throw runtime;
                    if (cause instanceof Error error) throw error;
                    throw new IllegalStateException(cause);
                }
            }
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static void withRootModelLifecycle(
            GameSessionRuntime root, StockMarketModel model, Runnable operation) {
        try {
            Field rootLockField = GameSessionRuntime.class.getDeclaredField("lifecycleLock");
            rootLockField.setAccessible(true);
            ReentrantLock rootLock = (ReentrantLock) rootLockField.get(root);
            Object modelLock = field("simulationLifecycleLock").get(model);
            rootLock.lock();
            try {
                synchronized (modelLock) {
                    operation.run();
                }
            } finally {
                rootLock.unlock();
            }
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("test root/model lifecycle fixture failed", failure);
        }
    }

    private static void invokeNoArg(StockMarketModel model, String methodName) {
        try {
            Method method = StockMarketModel.class.getDeclaredMethod(methodName);
            method.setAccessible(true);
            method.invoke(model);
        } catch (InvocationTargetException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof RuntimeException runtime) throw runtime;
            if (cause instanceof Error error) throw error;
            throw new IllegalStateException(cause);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static void setField(Object target, String fieldName, Object value) throws Exception {
        Field field = field(fieldName);
        field.set(target, value);
    }

    private static Field field(String name) throws ReflectiveOperationException {
        Field field = StockMarketModel.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError("timed out waiting for test coordination");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError("test coordination was interrupted", interrupted);
        }
    }

    private static void awaitThreadState(AtomicReference<Thread> threadReference,
            Thread.State expectedState) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            Thread thread = threadReference.get();
            if (thread != null && thread.getState() == expectedState) return;
            if (thread != null && !thread.isAlive()) {
                throw new AssertionError("worker finished before reaching " + expectedState);
            }
            Thread.yield();
        }
        Thread thread = threadReference.get();
        throw new AssertionError("worker did not reach " + expectedState
                + "; final state=" + (thread == null ? "missing" : thread.getState()));
    }

    private static final class FailingAfterCommitStock extends Stock {
        private boolean failOnNextPriceUpdate = true;

        private FailingAfterCommitStock(String name, double price, int volume) {
            super(name, price, volume);
        }

        @Override
        public synchronized void setPrice(double newPrice) {
            super.setPrice(newPrice);
            if (failOnNextPriceUpdate) {
                failOnNextPriceUpdate = false;
                throw new IllegalStateException("injected failure after stock price commit");
            }
        }
    }

    private static java.util.List<String> orderStates(java.util.List<Order> orders) {
        return orders.stream()
                .map(order -> order.getId() + "|" + order.getSequence() + "|"
                        + order.getSide() + "|" + order.getPrice() + "|"
                        + order.getVolume() + "|" + order.getStatus())
                .toList();
    }

    private static <T extends Throwable> T expectFailure(
            Class<T> expectedType, ThrowingRunnable action) {
        Throwable failure = null;
        try {
            action.run();
        } catch (Throwable thrown) {
            failure = thrown;
        }
        if (failure == null) {
            fail("expected " + expectedType.getSimpleName());
        }
        if (!expectedType.isInstance(failure)) {
            throw new AssertionError("expected " + expectedType.getSimpleName()
                    + " but got " + failure, failure);
        }
        return expectedType.cast(failure);
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Throwable;
    }
}
