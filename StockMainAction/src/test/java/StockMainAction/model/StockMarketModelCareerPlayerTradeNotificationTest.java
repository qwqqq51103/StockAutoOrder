package StockMainAction.model;

import static org.junit.Assert.*;

import StockMainAction.model.core.ExecutionResult;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.Stock;
import StockMainAction.model.core.Trader;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.testing.CareerModelTestAccess;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import StockMainAction.persistence.session.SessionPublishException;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.junit.Test;

/** Focused evidence for the Career player-fill bridge, not Career UI or publication. */
public class StockMarketModelCareerPlayerTradeNotificationTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-12T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void committedBuyerSellerAndNpcFillsProduceOnlyOrderedPlayerFacts() throws Exception {
        try (Fixture f = new Fixture(9101L)) {
            List<PlayerTradeFill> delivered = new CopyOnWriteArrayList<>();
            CountDownLatch threePlayerFills = new CountDownLatch(3);
            var subscription = f.root.subscribeCareerPlayerTradeStatistics(f.generation, fill -> {
                delivered.add(fill);
                threePlayerFills.countDown();
            });
            double price = f.stock.getPrice();

            f.ask(price, 2);
            assertTrue(f.root.executeMarketBuyResult(f.generation, 2).isFilled());
            f.bid(price, 1);
            assertTrue(f.model.executeMarketSellResult(1).isFilled());
            f.npcTrade(price);
            f.ask(price, 1);
            assertTrue(f.root.executeMarketBuyResult(f.generation, 1).isFilled());

            assertTrue(threePlayerFills.await(5, TimeUnit.SECONDS));
            assertEquals(List.of(new PlayerTradeFill(OrderSide.BUY, price, 2),
                    new PlayerTradeFill(OrderSide.SELL, price, 1),
                    new PlayerTradeFill(OrderSide.BUY, price, 1)), delivered);
            List<Transaction> journal = CareerModelTestAccess.transactionHistory(f.model);
            assertEquals(4, journal.size());
            assertSame(f.player, journal.get(0).getBuyer());
            assertSame(f.player, journal.get(1).getSeller());
            assertNotSame(f.player, journal.get(2).getBuyer());
            assertNotSame(f.player, journal.get(2).getSeller());
            assertFalse(subscription.mayBeIncomplete());
        }
    }

    @Test
    public void playerFillProjectionUsesIdentityAndKeepsBuyBeforeSell() throws Exception {
        try (Fixture f = new Fixture(9102L)) {
            Trader impostor = new PersonalAI(100_000, "other-personal", f.model, f.book, f.stock);
            assertNotSame(f.player, impostor);
            assertEquals(f.player.getTraderType(), impostor.getTraderType());
            double price = f.stock.getPrice();

            List<PlayerTradeFill> impostorProjection =
                    StockMarketModel.projectCareerPlayerTradeFills(
                            transaction("other-personal", impostor,
                                    CareerModelTestAccess.noiseTrader(f.model, 0), price, 3),
                            f.player);
            assertTrue("same trader type is not player identity", impostorProjection.isEmpty());

            List<PlayerTradeFill> selfSideProjection =
                    StockMarketModel.projectCareerPlayerTradeFills(
                            transaction("both-player-sides", f.player, f.player, price, 2),
                            f.player);
            assertEquals(List.of(new PlayerTradeFill(OrderSide.BUY, price, 2),
                    new PlayerTradeFill(OrderSide.SELL, price, 2)), selfSideProjection);
            assertTrue(PlayerTradeFill.class.isRecord());
            assertEquals(List.of("side", "price", "quantity"), Arrays.stream(
                    PlayerTradeFill.class.getRecordComponents()).map(RecordComponent::getName).toList());
            assertEquals(List.of(OrderSide.class, double.class, int.class), Arrays.stream(
                    PlayerTradeFill.class.getRecordComponents()).map(RecordComponent::getType).toList());
        }
    }

    @Test
    public void activeTickReceiptCannotPublishSyntheticCareerTransaction() throws Exception {
        try (Fixture f = new Fixture(9105L)) {
            double price = f.stock.getPrice();
            double closeReferenceBefore = (double) field(
                    f.model, "careerTradingDayLastTradePrice");
            int journalSizeBefore = CareerModelTestAccess.transactionHistory(f.model).size();
            Transaction synthetic = transaction("synthetic", f.player,
                    CareerModelTestAccess.noiseTrader(f.model, 0), price + 5.0, 4);

            withTickAdmission(f.model, () -> {
                assertCareerTransactionRejected(() -> f.model.addTransaction(synthetic));
                assertCareerTransactionRejected(() -> f.model.addTransaction(synthetic, 17));
                return null;
            });

            assertEquals(0, f.model.getLastTradeVolume());
            assertEquals(journalSizeBefore,
                    CareerModelTestAccess.transactionHistory(f.model).size());
            assertEquals(closeReferenceBefore,
                    (double) field(f.model, "careerTradingDayLastTradePrice"), 0.0);
            assertEquals(Boolean.FALSE, field(f.model, "careerTradingDayHadTrade"));
        }
    }

    @Test
    public void committedTradeScopeRejectsMismatchesNestingAndReuse() throws Exception {
        try (Fixture f = new Fixture(9107L); Fixture other = new Fixture(9108L)) {
            var authority = (StockMarketModel.CareerOrderBookTradePublicationAuthority)
                    field(f.model, "careerOrderBookTradePublicationAuthority");
            double price = f.stock.getPrice();
            Transaction bound = transaction("bound", f.player,
                    CareerModelTestAccess.noiseTrader(f.model, 0), price, 1);
            Transaction otherTransaction = transaction("other", f.player,
                    CareerModelTestAccess.noiseTrader(f.model, 0), price, 1);

            withTickAdmission(f.model, () -> {
                assertCareerTransactionRejected(() -> authority.openScope(
                        CareerModelTestAccess.orderBook(other.model), bound, 18));

                CareerTransactionHistoryOwnerSnapshot.TransactionValue immutableValue =
                        immutableValueForTest(f.model, bound, 18);
                StockMarketModel.CareerCommittedTradePublicationScope scope =
                        authority.openScope(f.book, bound, 18, null, List.of(), immutableValue);
                try {
                    assertCareerTransactionRejected(() -> f.model.addTransaction(otherTransaction, 18));
                    assertCareerTransactionRejected(() -> f.model.addTransaction(bound, 19));
                    assertCareerTransactionRejected(() -> authority.openScope(f.book, bound, 18));
                    AtomicReference<Throwable> crossThreadFailure = new AtomicReference<>();
                    Thread wrongThread = new Thread(() -> {
                        try {
                            f.model.addTransaction(bound, 18);
                        } catch (Throwable failure) {
                            crossThreadFailure.set(failure);
                        }
                    });
                    wrongThread.start();
                    try {
                        wrongThread.join(2_000);
                    } catch (InterruptedException failure) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(failure);
                    }
                    assertFalse("wrong-thread publication should finish immediately",
                            wrongThread.isAlive());
                    assertTrue(crossThreadFailure.get() instanceof IllegalStateException);
                    consumeCareerTradeScopeForTest(f.model, bound, 18);
                    assertCareerTransactionRejected(() -> f.model.addTransaction(bound, 18));
                } finally {
                    scope.close();
                }
                assertCareerTransactionRejected(() -> f.model.addTransaction(bound, 18));
                return null;
            });

            assertTrue(CareerModelTestAccess.transactionHistory(f.model).isEmpty());
            assertEquals(0, f.model.getLastTradeVolume());
            assertEquals(Boolean.FALSE, field(f.model, "careerTradingDayHadTrade"));
        }
    }

    @Test
    public void partialAndFokFillsEachPublishTheirCommittedTransactionInOrder() throws Exception {
        try (Fixture f = new Fixture(9106L)) {
            List<PlayerTradeFill> delivered = new CopyOnWriteArrayList<>();
            CountDownLatch threeFills = new CountDownLatch(3);
            f.root.subscribeCareerPlayerTradeStatistics(f.generation, fill -> {
                delivered.add(fill);
                threeFills.countDown();
            });
            double price = f.stock.getPrice();

            f.ask(price, 1);
            ExecutionResult partial = f.root.executeMarketBuyResult(f.generation, 2);
            assertTrue(partial.isPartiallyFilled());

            f.ask(price, 1);
            f.ask(price, 2);
            ExecutionResult fok = withTickAdmission(f.model,
                    () -> f.book.submitFokBuyOrderResult(price, 3, f.player));
            assertTrue(fok.isFilled());

            assertTrue(threeFills.await(5, TimeUnit.SECONDS));
            assertEquals(List.of(new PlayerTradeFill(OrderSide.BUY, price, 1),
                    new PlayerTradeFill(OrderSide.BUY, price, 1),
                    new PlayerTradeFill(OrderSide.BUY, price, 2)), delivered);
            List<Transaction> transactions = CareerModelTestAccess.transactionHistory(f.model);
            assertEquals(3, transactions.size());
            assertEquals(List.of(0L, 0L, 0L), transactions.stream()
                    .map(Transaction::getSimulationTick).toList());
        }
    }

    @Test
    public void expectedGenerationAndRouteTokenRejectStaleEventsWithoutBackfill() throws Exception {
        try (Fixture f = new Fixture(9103L)) {
            double price = f.stock.getPrice();
            f.ask(price, 1);
            assertTrue(f.model.executeMarketBuyResult(1).isFilled());
            try {
                f.root.subscribeCareerPlayerTradeStatistics(f.generation.next(), fill -> { });
                fail("wrong expected generation must be rejected");
            } catch (SessionPublishException expected) {
                assertEquals(SessionPublishException.Code.STALE_SESSION_GENERATION, expected.code());
            }

            List<PlayerTradeFill> delivered = new CopyOnWriteArrayList<>();
            CountDownLatch valid = new CountDownLatch(1);
            var subscription = f.root.subscribeCareerPlayerTradeStatistics(f.generation, fill -> {
                delivered.add(fill);
                valid.countDown();
            });
            Object token = field(subscription, "routeToken");
            enqueue(f.root, f.model, new Object(), f.generation.value(),
                    new PlayerTradeFill(OrderSide.SELL, price, 7));
            enqueue(f.root, f.model, token, f.generation.next().value(),
                    new PlayerTradeFill(OrderSide.SELL, price, 8));
            f.ask(price, 2);
            assertTrue(f.root.executeMarketBuyResult(f.generation, 2).isFilled());
            assertTrue(valid.await(5, TimeUnit.SECONDS));
            assertEquals(List.of(new PlayerTradeFill(OrderSide.BUY, price, 2)), delivered);
            assertTrue(subscription.mayBeIncomplete());
        }
    }

    @Test
    public void detachDiscardsUnclaimedOldRouteAndAllowsClaimedCallbackToFinish() throws Exception {
        try (Fixture f = new Fixture(9104L)) {
            CountDownLatch entered = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            CountDownLatch finished = new CountDownLatch(1);
            List<PlayerTradeFill> oldFills = new CopyOnWriteArrayList<>();
            List<PlayerTradeFill> newFills = new CopyOnWriteArrayList<>();
            CountDownLatch newDelivered = new CountDownLatch(1);
            var old = f.root.subscribeCareerPlayerTradeStatistics(f.generation, fill -> {
                oldFills.add(fill);
                entered.countDown();
                await(release);
                finished.countDown();
            });
            try {
                double price = f.stock.getPrice();
                f.ask(price, 1);
                assertTrue(f.root.executeMarketBuyResult(f.generation, 1).isFilled());
                assertTrue(entered.await(5, TimeUnit.SECONDS));
                f.ask(price, 2);
                assertTrue(f.model.executeMarketBuyResult(2).isFilled());
                old.close();
                assertTrue(old.mayBeIncomplete());
                f.root.subscribeCareerPlayerTradeStatistics(f.generation, fill -> {
                    newFills.add(fill);
                    newDelivered.countDown();
                });
                f.ask(price, 3);
                assertTrue(f.root.executeMarketBuyResult(f.generation, 3).isFilled());
                release.countDown();
                assertTrue(finished.await(5, TimeUnit.SECONDS));
                assertTrue(newDelivered.await(5, TimeUnit.SECONDS));
                assertEquals(List.of(new PlayerTradeFill(OrderSide.BUY, price, 1)), oldFills);
                assertEquals(List.of(new PlayerTradeFill(OrderSide.BUY, price, 3)), newFills);
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    public void directModelFillWaitsForClaimBarrierAndCallbackHoldsNoLifecycleLocks()
            throws Exception {
        try (Fixture f = new Fixture(9105L)) {
            Object modelLock = field(f.model, "simulationLifecycleLock");
            ReentrantLock rootLock = (ReentrantLock) field(f.root, "lifecycleLock");
            ReentrantLock engineLock = (ReentrantLock) field(f.book, "engineLock");
            CountDownLatch delivered = new CountDownLatch(1);
            AtomicReference<List<Boolean>> lockStates = new AtomicReference<>();
            f.root.subscribeCareerPlayerTradeStatistics(f.generation, fill -> {
                lockStates.set(List.of(rootLock.isHeldByCurrentThread(),
                        Thread.holdsLock(modelLock), engineLock.isHeldByCurrentThread()));
                delivered.countDown();
            });
            double price = f.stock.getPrice();
            f.ask(price, 1);
            synchronized (modelLock) {
                assertTrue(f.model.executeMarketBuyResult(1).isFilled());
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                while (!rootLock.isLocked() && System.nanoTime() < deadline) {
                    Thread.yield();
                }
                assertTrue("worker must reach root-to-model claim barrier", rootLock.isLocked());
                assertEquals("callback cannot run while producer owns model lock", 1L,
                        delivered.getCount());
            }
            assertTrue(delivered.await(5, TimeUnit.SECONDS));
            assertEquals(List.of(false, false, false), lockStates.get());
        }
    }

    @Test
    public void consumerFailureMarksIncompleteWithoutRollingBackCommittedFill() throws Exception {
        try (Fixture f = new Fixture(9106L)) {
            CountDownLatch failedCallback = new CountDownLatch(1);
            var subscription = f.root.subscribeCareerPlayerTradeStatistics(f.generation, fill -> {
                failedCallback.countDown();
                throw new IllegalStateException("test observer failure");
            });
            double price = f.stock.getPrice();
            int playerStocks = f.player.getAccount().getTotalStocks();
            double playerFunds = f.player.getAccount().getTotalFunds();
            Order sell = f.ask(price, 2);
            ExecutionResult result = f.root.executeMarketBuyResult(f.generation, 2);
            assertTrue(result.isFilled());
            assertTrue(failedCallback.await(5, TimeUnit.SECONDS));
            awaitIncomplete(subscription);

            assertEquals(OrderStatus.FILLED, sell.getStatus());
            assertEquals(playerStocks + 2, f.player.getAccount().getTotalStocks());
            assertEquals(playerFunds - price * 2, f.player.getAccount().getTotalFunds(), 0.01);
            assertEquals(1, CareerModelTestAccess.transactionHistory(f.model).size());
            assertFalse(f.model.getCareerTradingDaySnapshot().tradingFrozen());
            f.ask(price, 1);
            assertTrue("a later trade remains admissible",
                    f.model.executeMarketBuyResult(1).isFilled());
            assertEquals(2, CareerModelTestAccess.transactionHistory(f.model).size());
        }
    }

    @Test
    public void fullBoundedQueueRejectsNewestFillAndMarksSubscriptionIncomplete() throws Exception {
        try (Fixture f = new Fixture(9107L)) {
            CountDownLatch firstCallbackEntered = new CountDownLatch(1);
            CountDownLatch releaseFirstCallback = new CountDownLatch(1);
            CountDownLatch acceptedCallbacksDelivered = new CountDownLatch(1025);
            AtomicBoolean holdFirstCallback = new AtomicBoolean(true);
            List<PlayerTradeFill> delivered = new CopyOnWriteArrayList<>();
            var subscription = f.root.subscribeCareerPlayerTradeStatistics(f.generation, fill -> {
                if (holdFirstCallback.compareAndSet(true, false)) {
                    firstCallbackEntered.countDown();
                    await(releaseFirstCallback);
                }
                delivered.add(fill);
                acceptedCallbacksDelivered.countDown();
            });
            Object routeToken = field(subscription, "routeToken");
            ThreadPoolExecutor executor = (ThreadPoolExecutor) field(
                    f.root, "careerPlayerTradeExecutor");
            int queueCapacity = executor.getQueue().remainingCapacity();
            assertEquals("the configured bounded queue capacity", 1024, queueCapacity);

            try {
                List<PlayerTradeFill> acceptedFills = new ArrayList<>(queueCapacity + 1);
                PlayerTradeFill firstFill = new PlayerTradeFill(OrderSide.BUY, 100.0, 1);
                acceptedFills.add(firstFill);
                enqueue(f.root, f.model, routeToken, f.generation.value(), firstFill);
                assertTrue(firstCallbackEntered.await(5, TimeUnit.SECONDS));
                for (int index = 0; index < queueCapacity; index++) {
                    PlayerTradeFill queuedFill = new PlayerTradeFill(
                            OrderSide.BUY, 100.0, index + 2);
                    acceptedFills.add(queuedFill);
                    enqueue(f.root, f.model, routeToken, f.generation.value(), queuedFill);
                }
                assertEquals(0, executor.getQueue().remainingCapacity());
                assertFalse("filling the queue alone does not mark it incomplete",
                        subscription.mayBeIncomplete());

                PlayerTradeFill overflowFill = new PlayerTradeFill(
                        OrderSide.BUY, 100.0, queueCapacity + 2);
                enqueue(f.root, f.model, routeToken, f.generation.value(), overflowFill);
                assertTrue("a rejected notification marks the feed incomplete",
                        subscription.mayBeIncomplete());

                releaseFirstCallback.countDown();
                assertTrue("all accepted callbacks drain after releasing the consumer",
                        acceptedCallbacksDelivered.await(10, TimeUnit.SECONDS));

                CountDownLatch fifoBarrier = new CountDownLatch(1);
                executor.execute(fifoBarrier::countDown);
                assertTrue("the FIFO barrier runs after every queued callback",
                        fifoBarrier.await(5, TimeUnit.SECONDS));
                assertEquals(acceptedFills, delivered);
                assertFalse("the overflow sentinel is not delivered",
                        delivered.contains(overflowFill));
            } finally {
                releaseFirstCallback.countDown();
            }
        }
    }

    private static final class Fixture implements AutoCloseable {
        final StockMarketModel model;
        final GameSessionRuntime root;
        final SessionGeneration generation;
        final OrderBook book;
        final Stock stock;
        final Trader player;

        Fixture(long seed) {
            model = StockMarketModel.createCareerSession(seed, CLOCK);
            root = new GameSessionRuntime(model);
            generation = root.currentGeneration();
            book = CareerModelTestAccess.orderBook(model);
            stock = CareerModelTestAccess.stock(model);
            player = CareerModelTestAccess.userInvestor(model);
            assertTrue(root.openCareerMarket(generation, 1));
        }

        Order ask(double price, int quantity) {
            Order order = Order.createLimitSellOrder(price, quantity,
                    CareerModelTestAccess.noiseTrader(model, 0));
            withTickAdmission(model, () -> {
                assertTrue(book.submitSellOrderResult(order, price).accepted());
                return null;
            });
            return order;
        }

        void bid(double price, int quantity) {
            Order order = Order.createLimitBuyOrder(price, quantity,
                    CareerModelTestAccess.noiseTrader(model, 1));
            withTickAdmission(model, () -> {
                assertTrue(book.submitBuyOrderResult(order, price).accepted());
                return null;
            });
        }

        void npcTrade(double price) {
            withTickAdmission(model, () -> {
                assertTrue(book.submitBuyOrderResult(Order.createLimitBuyOrder(price, 1,
                        CareerModelTestAccess.noiseTrader(model, 1)), price).accepted());
                assertTrue(book.submitSellOrderResult(Order.createLimitSellOrder(price, 1,
                        CareerModelTestAccess.noiseTrader(model, 0)), price).accepted());
                book.processOrders(stock);
                return null;
            });
        }

        @Override
        public void close() {
            root.close();
        }
    }

    private static Transaction transaction(String id, Trader buyer, Trader seller,
            double price, int quantity) {
        return new Transaction(id, Order.createLimitBuyOrder(price, quantity, buyer),
                Order.createLimitSellOrder(price, quantity, seller), price, quantity,
                CLOCK.millis(), CLOCK);
    }

    private static void enqueue(GameSessionRuntime root, StockMarketModel model, Object token,
            long generation, PlayerTradeFill fill) throws Exception {
        Method method = GameSessionRuntime.class.getDeclaredMethod("enqueueCareerPlayerTradeFill",
                StockMarketModel.class, Object.class, long.class, PlayerTradeFill.class);
        method.setAccessible(true);
        method.invoke(root, model, token, generation, fill);
    }

    private static Object field(Object instance, String name) throws Exception {
        Field field = instance.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(instance);
    }

    private static <T> T withTickAdmission(StockMarketModel model, Supplier<T> action) {
        try {
            Class<?> type = Class.forName("StockMainAction.model.StockMarketModel$CareerAdmissionPurpose");
            Object tick = Arrays.stream(type.getEnumConstants())
                    .filter(value -> "TICK".equals(value.toString())).findFirst().orElseThrow();
            Method admission = StockMarketModel.class.getDeclaredMethod(
                    "withCareerOrderAdmission", type, Supplier.class);
            admission.setAccessible(true);
            synchronized (field(model, "simulationLifecycleLock")) {
                @SuppressWarnings("unchecked")
                T result = (T) admission.invoke(model, tick, action);
                return result;
            }
        } catch (InvocationTargetException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof RuntimeException runtime) throw runtime;
            if (cause instanceof Error error) throw error;
            throw new IllegalStateException(cause);
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static void assertCareerTransactionRejected(Runnable action) {
        try {
            action.run();
            fail("Career transaction publication requires an OrderBook committed fill");
        } catch (IllegalStateException expected) {
            // The active TICK receipt does not establish a committed-fill source.
        }
    }

    private static void consumeCareerTradeScopeForTest(
            StockMarketModel model, Transaction transaction, int logicalTick) {
        try {
            Method consumeScope = StockMarketModel.class.getDeclaredMethod(
                    "consumeCareerCommittedTradePublicationScope",
                    Transaction.class, int.class);
            consumeScope.setAccessible(true);
            consumeScope.invoke(model, transaction, logicalTick);
        } catch (InvocationTargetException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof RuntimeException runtime) throw runtime;
            if (cause instanceof Error error) throw error;
            throw new IllegalStateException(cause);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static CareerTransactionHistoryOwnerSnapshot.TransactionValue immutableValueForTest(
            StockMarketModel model, Transaction transaction, int logicalTick) {
        transaction.bindSimulationTick(logicalTick);
        try {
            Method copyValue = StockMarketModel.class.getDeclaredMethod(
                    "copyCareerTransactionHistoryValue", Transaction.class);
            copyValue.setAccessible(true);
            return (CareerTransactionHistoryOwnerSnapshot.TransactionValue)
                    copyValue.invoke(model, transaction);
        } catch (InvocationTargetException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof RuntimeException runtime) throw runtime;
            if (cause instanceof Error error) throw error;
            throw new IllegalStateException(cause);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) throw new AssertionError("latch timed out");
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new AssertionError(failure);
        }
    }

    private static void awaitIncomplete(GameSessionRuntime.CareerPlayerTradeSubscription subscription) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!subscription.mayBeIncomplete() && System.nanoTime() < deadline) Thread.yield();
        assertTrue("consumer failure must mark statistics incomplete", subscription.mayBeIncomplete());
    }
}
