package StockMainAction.model;

import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.CareerCloseCancellationOutcome;
import StockMainAction.model.user.CareerAccountMutationGate;
import StockMainAction.model.user.UserAccount;
import StockMainAction.model.testing.CareerModelTestAccess;
import StockMainAction.model.core.PublicMarketActivityEvent;
import StockMainAction.model.game.CareerCloseResult;
import StockMainAction.model.game.CareerCloseStatus;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.persistence.session.SessionPublishException;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import StockMainAction.util.logging.MarketLogger;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;
import java.util.function.Consumer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;

public class StockMarketModelCareerCloseTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void closeCancelsInSequenceReleasesReservationsAndAdvancesWithoutChangingLogicalTime()
            throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(801L, CLOCK);
                GameSessionRuntime root = new GameSessionRuntime(model)) {
            assertTrue(root.openCareerMarket(root.currentGeneration(), 1));
            SessionGeneration generation = root.currentGeneration();
            OrderBook book = CareerModelTestAccess.orderBook(model);
            var player = CareerModelTestAccess.userInvestor(model);
            var firstSeller = CareerModelTestAccess.noiseTrader(model, 0);
            var secondSeller = CareerModelTestAccess.noiseTrader(model, 1);
            double marketPrice = CareerModelTestAccess.stock(model).getPrice();
            double buyPrice = marketPrice - 0.03;
            double firstSellPrice = marketPrice + 0.01;
            double secondSellPrice = marketPrice + 0.02;
            var playerBefore = player.getAccount().snapshot();
            var firstSellerBefore = firstSeller.getAccount().snapshot();
            var secondSellerBefore = secondSeller.getAccount().snapshot();

            assertTrue(root.executeLimitBuyResult(generation, 1, buyPrice).accepted());
            withTickAdmission(model, () -> {
                assertTrue(book.submitSellOrderResult(
                        Order.createLimitSellOrder(firstSellPrice, 2, firstSeller),
                        marketPrice).accepted());
                assertTrue(book.submitSellOrderResult(
                        Order.createLimitSellOrder(secondSellPrice, 3, secondSeller),
                        marketPrice).accepted());
                return null;
            });
            List<Order> expectedOrderSequence = new ArrayList<>(book.getBuyOrders());
            expectedOrderSequence.addAll(book.getSellOrders());
            expectedOrderSequence.sort(Comparator.comparingLong(Order::getSequence));
            assertEquals(3, expectedOrderSequence.size());
            setClosePending(model);
            List<CareerCloseCancellationOutcome> typedOutcomes = new ArrayList<>();
            setCloseOutcomeTestObserver(book, typedOutcomes::add);

            Order playerOrder = book.getBuyOrders().get(0);
            expectFailure(IllegalStateException.class,
                    () -> book.cancelOrder(playerOrder.getId()));
            assertEquals(3, book.getBuyOrders().size() + book.getSellOrders().size());

            CareerCloseResult result = root.closeCareerTradingDay(generation, 1);
            assertEquals(CareerCloseStatus.COMPLETED, result.status());
            assertEquals(expectedOrderSequence.size(), typedOutcomes.size());
            boolean historyOwnerPresent = field("careerPlayerLimitOrderHistoryOwner")
                    .get(model) != null;
            for (int index = 0; index < typedOutcomes.size(); index++) {
                CareerCloseCancellationOutcome outcome = typedOutcomes.get(index);
                Order order = expectedOrderSequence.get(index);
                assertEquals(CareerCloseCancellationOutcome.Status.SUCCESS, outcome.status());
                assertEquals(CareerCloseCancellationOutcome.Scope.CONFIRMED_COMMITTED,
                        outcome.accountRelease());
                assertEquals(CareerCloseCancellationOutcome.Scope.CONFIRMED_COMMITTED,
                        outcome.orderBook());
                assertEquals(CareerCloseCancellationOutcome.Scope.CONFIRMED_COMMITTED,
                        outcome.publicActivity());
                if (order.getTrader() == player
                        && order.getOrderType()
                                == StockMainAction.model.core.OrderType.LIMIT) {
                    assertEquals(historyOwnerPresent
                                    ? CareerCloseCancellationOutcome.Scope.CONFIRMED_COMMITTED
                                    : CareerCloseCancellationOutcome.Scope.NOT_PROVIDED,
                            outcome.playerLimitHistory());
                    assertEquals(historyOwnerPresent
                                    ? CareerCloseCancellationOutcome.Scope.CONFIRMED_PUBLISHED
                                    : CareerCloseCancellationOutcome.Scope.NOT_PROVIDED,
                            outcome.historyReservation());
                } else {
                    assertEquals(CareerCloseCancellationOutcome.Scope.NOT_REQUIRED,
                            outcome.playerLimitHistory());
                    assertEquals(CareerCloseCancellationOutcome.Scope.NOT_REQUIRED,
                            outcome.historyReservation());
                }
            }
            assertNotNull(result.summary());
            assertEquals(1, result.summary().day());
            assertFalse(result.summary().hadTrade());
            assertEquals(marketPrice, result.summary().referencePrice(), 0.0);
            assertEquals(CareerTradingPhase.AFTER_MARKET,
                    model.getCareerTradingDaySnapshot().phase());
            assertTrue(book.getBuyOrders().isEmpty());
            assertTrue(book.getSellOrders().isEmpty());
            assertEquals(0L, player.getAccount().snapshot().frozenCashCents());
            assertEquals(0, firstSeller.getAccount().snapshot().frozenStocks());
            assertEquals(0, secondSeller.getAccount().snapshot().frozenStocks());
            assertEquals(playerBefore.totalCashCents(),
                    player.getAccount().snapshot().totalCashCents());
            assertEquals(firstSellerBefore.totalStocks(),
                    firstSeller.getAccount().snapshot().totalStocks());
            assertEquals(secondSellerBefore.totalStocks(),
                    secondSeller.getAccount().snapshot().totalStocks());
            assertEquals(0, CareerModelTestAccess.transactionHistory(model).size());
            assertEquals(marketPrice, CareerModelTestAccess.stock(model).getPrice(), 0.0);

            List<PublicMarketActivityEvent> cancelled = book.publicMarketActivityFrame().events()
                    .stream()
                    .filter(event -> event.kind()
                            == PublicMarketActivityEvent.Kind.LIMIT_ORDER_CANCELLED)
                    .toList();
            assertEquals(3, cancelled.size());
            assertEquals(expectedOrderSequence.stream().map(Order::getPrice).toList(),
                    cancelled.stream().map(PublicMarketActivityEvent::price).toList());

            long activitySequence = book.publicMarketActivityFrame().latestSequence();
            assertEquals(result, root.closeCareerTradingDay(generation, 1));
            assertEquals(activitySequence, book.publicMarketActivityFrame().latestSequence());

            int globalTickBeforeNextDay = model.getTimeStep();
            var playerAfterClose = player.getAccount().snapshot();
            var nextDay = root.advanceCareerDay(generation, 1);
            assertEquals(2, nextDay.day());
            assertEquals(CareerTradingPhase.PRE_MARKET, nextDay.phase());
            assertEquals(0, nextDay.tradingTicksCompleted());
            assertEquals(globalTickBeforeNextDay, model.getTimeStep());
            assertEquals(playerAfterClose, player.getAccount().snapshot());
            assertTrue(root.openCareerMarket(root.currentGeneration(), 2));
            assertEquals(CareerTradingPhase.OPEN, model.getCareerTradingDaySnapshot().phase());
            expectFailure(IllegalStateException.class,
                    () -> root.closeCareerTradingDay(generation, 1));

            setClosePending(model);
            CareerCloseResult secondDay = root.closeCareerTradingDay(generation, 2);
            assertEquals(CareerCloseStatus.COMPLETED, secondDay.status());
            assertEquals(2, secondDay.summary().day());
            assertFalse(secondDay.summary().hadTrade());
            assertEquals(marketPrice, secondDay.summary().referencePrice(), 0.0);
        }
    }

    @Test
    public void aTradeBeforeTheFirstLogicalTickIsIncludedInCloseSummary() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(802L, CLOCK);
                GameSessionRuntime root = new GameSessionRuntime(model)) {
            assertTrue(root.openCareerMarket(root.currentGeneration(), 1));
            SessionGeneration generation = root.currentGeneration();
            OrderBook book = CareerModelTestAccess.orderBook(model);
            var player = CareerModelTestAccess.userInvestor(model);
            var seller = CareerModelTestAccess.noiseTrader(model, 0);
            double initialPrice = CareerModelTestAccess.stock(model).getPrice();
            double tradePrice = initialPrice + 0.05;
            withTickAdmission(model, () -> {
                assertTrue(book.submitBuyOrderResult(
                        Order.createLimitBuyOrder(tradePrice, 1, player), initialPrice).accepted());
                assertTrue(book.submitSellOrderResult(
                        Order.createLimitSellOrder(tradePrice, 1, seller), initialPrice).accepted());
                book.processOrders(CareerModelTestAccess.stock(model));
                return null;
            });
            assertEquals(0, model.getTimeStep());
            assertEquals(1, CareerModelTestAccess.transactionHistory(model).size());
            assertEquals(0, CareerModelTestAccess.transactionHistory(model).get(0).getSimulationTick());
            setClosePending(model);

            CareerCloseResult result = root.closeCareerTradingDay(generation, 1);

            assertEquals(CareerCloseStatus.COMPLETED, result.status());
            assertTrue(result.summary().hadTrade());
            double lastTradePrice = CareerModelTestAccess.transactionHistory(model).get(0).getPrice();
            assertNotEquals(initialPrice, lastTradePrice, 0.0);
            assertEquals(lastTradePrice, result.summary().referencePrice(), 0.0);
            assertEquals(1, CareerModelTestAccess.transactionHistory(model).size());

            root.advanceCareerDay(generation, 1);
            assertTrue(root.openCareerMarket(root.currentGeneration(), 2));
            setClosePending(model);
            CareerCloseResult noTradeDay = root.closeCareerTradingDay(generation, 2);
            assertEquals(CareerCloseStatus.COMPLETED, noTradeDay.status());
            assertFalse(noTradeDay.summary().hadTrade());
            assertEquals(lastTradePrice, noTradeDay.summary().referencePrice(), 0.0);
            expectFailure(IllegalStateException.class,
                    () -> root.advanceCareerDay(generation, 1));
        }
    }

    @Test
    public void notCommittedCloseCanRetryAfterReservationRepairWithoutDuplicateActivity()
            throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(803L, CLOCK);
                GameSessionRuntime root = new GameSessionRuntime(model)) {
            assertTrue(root.openCareerMarket(root.currentGeneration(), 1));
            SessionGeneration generation = root.currentGeneration();
            assertTrue(root.executeLimitBuyResult(generation, 2, 9.99).accepted());
            OrderBook originalBook = CareerModelTestAccess.orderBook(model);
            var account = CareerModelTestAccess.userInvestor(model).getAccount();
            var fullyReserved = account.snapshot();
            String orderId = originalBook.getBuyOrders().get(0).getId();
            expectFailure(IllegalStateException.class, () -> originalBook.cancelOrder(orderId));
            assertEquals(1, originalBook.getBuyOrders().size());
            assertEquals(fullyReserved, account.snapshot());
            assertTrue(account.unfreezeFunds(1.0));
            var damagedReservation = account.snapshot();
            setClosePending(model);
            AtomicReference<CareerCloseCancellationOutcome> typedOutcome =
                    new AtomicReference<>();
            setCloseOutcomeTestObserver(originalBook, typedOutcome::set);

            CareerCloseResult first = root.closeCareerTradingDay(generation, 1);
            assertEquals(CareerCloseStatus.RETRY_REQUIRED, first.status());
            assertNotNull(typedOutcome.get());
            assertEquals(CareerCloseCancellationOutcome.Status.NOT_COMMITTED,
                    typedOutcome.get().status());
            assertEquals(CareerCloseCancellationOutcome.Scope.CONFIRMED_NOT_COMMITTED,
                    typedOutcome.get().accountRelease());
            assertEquals(CareerCloseCancellationOutcome.Scope.CONFIRMED_NOT_COMMITTED,
                    typedOutcome.get().orderBook());
            assertEquals(CareerCloseCancellationOutcome.Scope.NOT_STARTED,
                    typedOutcome.get().publicActivity());
            assertEquals(CareerTradingPhase.CLOSE_PENDING,
                    model.getCareerTradingDaySnapshot().phase());
            assertEquals(1, originalBook.getBuyOrders().size());
            assertEquals(damagedReservation, account.snapshot());
            assertEquals(0, cancelledActivities(originalBook).size());

            assertTrue(account.freezeFunds(1.0));
            assertEquals(fullyReserved, account.snapshot());
            CareerCloseResult retried = root.closeCareerTradingDay(generation, 1);
            assertEquals(CareerCloseStatus.COMPLETED, retried.status());
            assertTrue(originalBook.getBuyOrders().isEmpty());
            assertEquals(0L, account.snapshot().frozenCashCents());
            assertEquals(1, cancelledActivities(originalBook).size());
        }
    }

    @Test
    public void notCommittedFatalErrorSurvivesReservationReleaseFailure() throws Exception {
        try (GameSessionRuntime root = GameSessionRuntime.createCareer(809L, CLOCK)) {
            StockMarketModel model = careerModel(root);
            assertTrue(root.openCareerMarket(root.currentGeneration(), 1));
            SessionGeneration generation = root.currentGeneration();
            assertTrue(root.executeLimitBuyResult(generation, 1, 9.99).accepted());
            OrderBook book = CareerModelTestAccess.orderBook(model);
            var account = CareerModelTestAccess.userInvestor(model).getAccount();
            String orderId = book.getBuyOrders().get(0).getId();
            expectFailure(IllegalStateException.class, () -> book.cancelOrder(orderId));
            assertTrue(account.unfreezeFunds(1.0));
            var damagedReservation = account.snapshot();
            Object historyOwner = field("careerPlayerLimitOrderHistoryOwner").get(model);
            assertNotNull("trusted Career factory must provide player limit history", historyOwner);
            AssertionError expected = new AssertionError(
                    "injected fatal error from confirmed-not-committed account release");
            setOrderBookField(book, "careerCloseNotCommittedTestError", expected);
            AtomicBoolean cleanupHookRan = new AtomicBoolean();
            setCloseBeforeNotCommittedReservationReleaseTestHook(book, () -> {
                cleanupHookRan.set(true);
                try {
                    setField(model, "careerPlayerLimitOrderHistoryOwner", null);
                } catch (Exception failure) {
                    throw new IllegalStateException(failure);
                }
            });
            setClosePending(model);

            AssertionError actual;
            try {
                actual = expectFailure(AssertionError.class,
                        () -> root.closeCareerTradingDay(generation, 1));
            } finally {
                setField(model, "careerPlayerLimitOrderHistoryOwner", historyOwner);
            }

            assertSame(expected, actual);
            assertTrue("reservation cleanup test hook must run", cleanupHookRan.get());
            assertTrue("cleanup failure should be attached to the original Error: "
                            + Arrays.toString(actual.getSuppressed()),
                    Arrays.stream(actual.getSuppressed()).anyMatch(
                            suppressed -> suppressed instanceof RuntimeException));
            assertEquals(damagedReservation, account.snapshot());
            assertEquals(1, book.getBuyOrders().size());
            assertEquals(CareerCloseStatus.IN_DOUBT,
                    root.closeCareerTradingDay(generation, 1).status());
        }
    }

    @Test
    public void incompleteHistoryLatchErrorIsRethrownWhenNoEarlierFailureExists()
            throws Exception {
        try (GameSessionRuntime root = GameSessionRuntime.createCareer(811L, CLOCK)) {
            StockMarketModel model = careerModel(root);
            assertTrue(root.openCareerMarket(root.currentGeneration(), 1));
            SessionGeneration generation = root.currentGeneration();
            OrderBook book = CareerModelTestAccess.orderBook(model);
            var seller = CareerModelTestAccess.noiseTrader(model, 0);
            double marketPrice = CareerModelTestAccess.stock(model).getPrice();
            withTickAdmission(model, () -> {
                assertTrue(book.submitSellOrderResult(
                        Order.createLimitSellOrder(marketPrice + 1.0, 1, seller),
                        marketPrice).accepted());
                return null;
            });
            AssertionError expected = new AssertionError(
                    "injected fatal error from the incomplete-history latch");
            setField(model, "careerCloseHistoryIncompleteTestError", expected);
            setField(model, "timeStep", 1_200);
            Field journalField = OrderBook.class.getDeclaredField("publicMarketActivityJournal");
            journalField.setAccessible(true);
            Object activityJournal = journalField.get(book);
            Field lastRecordedTick = activityJournal.getClass().getDeclaredField("lastRecordedTick");
            lastRecordedTick.setAccessible(true);
            lastRecordedTick.setLong(activityJournal, 1_201L);
            setClosePending(model);

            AssertionError actual = expectFailure(AssertionError.class,
                    () -> root.closeCareerTradingDay(generation, 1));

            assertSame(expected, actual);
            assertTrue(book.getSellOrders().isEmpty());
            assertTrue(book.publicMarketActivityFrame().droppedEventCount() > 0);
            assertEquals(CareerCloseStatus.IN_DOUBT,
                    root.closeCareerTradingDay(generation, 1).status());
        }
    }

    @Test
    public void incompleteHistoryLatchErrorPromotesOverRuntimePrimary() throws Exception {
        try (GameSessionRuntime root = GameSessionRuntime.createCareer(812L, CLOCK)) {
            StockMarketModel model = careerModel(root);
            RuntimeException primary = new IllegalStateException("existing close failure");
            AssertionError expected = new AssertionError("injected fatal incomplete-history error");
            setField(model, "careerCloseHistoryIncompleteTestError", expected);
            Method recordFailure = StockMarketModel.class.getDeclaredMethod(
                    "recordCareerCloseFailure", String.class, Throwable.class);
            recordFailure.setAccessible(true);

            try {
                recordFailure.invoke(model, "order-runtime-primary", primary);
                fail("history latch Error should be promoted over a RuntimeException");
            } catch (InvocationTargetException thrown) {
                assertSame(expected, thrown.getCause());
            }

            assertTrue("prior RuntimeException should be preserved as suppressed",
                    Arrays.asList(expected.getSuppressed()).contains(primary));
        }
    }

    @Test
    public void reentrantCloseCallbackCannotCancelAnotherOrderAndNestedCloseLatchesInDoubt()
            throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(805L, CLOCK);
                GameSessionRuntime root = new GameSessionRuntime(model)) {
            assertTrue(root.openCareerMarket(root.currentGeneration(), 1));
            SessionGeneration generation = root.currentGeneration();
            assertTrue(root.executeLimitBuyResult(generation, 1, 9.91).accepted());
            assertTrue(root.executeLimitBuyResult(generation, 1, 9.92).accepted());
            OrderBook book = CareerModelTestAccess.orderBook(model);
            String laterOrderId = book.getBuyOrders().stream()
                    .max(Comparator.comparingLong(Order::getSequence))
                    .orElseThrow().getId();
            setClosePending(model);

            AtomicBoolean invoked = new AtomicBoolean();
            AtomicReference<Throwable> crossOrderFailure = new AtomicReference<>();
            AtomicReference<CareerCloseResult> nestedResult = new AtomicReference<>();
            setClosePostCommitTestHook(book, () -> {
                invoked.set(true);
                try {
                    book.cancelOrder(laterOrderId);
                } catch (Throwable failure) {
                    crossOrderFailure.set(failure);
                }
                nestedResult.set(root.closeCareerTradingDay(generation, 1));
            });

            CareerCloseResult result = root.closeCareerTradingDay(generation, 1);

            assertTrue(invoked.get());
            assertTrue(crossOrderFailure.get() instanceof IllegalStateException);
            assertEquals(CareerCloseStatus.IN_DOUBT, nestedResult.get().status());
            assertEquals(CareerCloseStatus.IN_DOUBT, result.status());
            assertEquals(CareerTradingPhase.CLOSE_PENDING,
                    model.getCareerTradingDaySnapshot().phase());
            assertEquals(1, book.getBuyOrders().size());
            assertEquals(laterOrderId, book.getBuyOrders().get(0).getId());
            assertTrue(CareerModelTestAccess.userInvestor(model).getAccount()
                    .snapshot().frozenCashCents() > 0);
        }
    }

    @Test
    public void careerCloseReturnsAndDiagnosticsStayOffGlobalListener()
            throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(809L, CLOCK);
                GameSessionRuntime root = new GameSessionRuntime(model)) {
            assertTrue(root.openCareerMarket(root.currentGeneration(), 1));
            SessionGeneration generation = root.currentGeneration();
            assertTrue(root.executeLimitBuyResult(generation, 1, 9.99).accepted());
            OrderBook originalBook = CareerModelTestAccess.orderBook(model);
            String orderId = originalBook.getBuyOrders().get(0).getId();
            setClosePostCommitTestHook(originalBook,
                    () -> { throw new IllegalStateException(
                            "injected post-commit cancellation exception"); });
            setClosePending(model);
            SwingUtilities.invokeAndWait(() -> { });

            ExecutorService commandWorker = Executors.newSingleThreadExecutor();
            AtomicBoolean cancellationDiagnosticLeaked = new AtomicBoolean();
            AtomicBoolean closeFailureDiagnosticLeaked = new AtomicBoolean();
            MarketLogger.LogListener listener = (timestamp, level, category, message) -> {
                if ("PERSONAL_AI".equals(category) && message.contains("ID=" + orderId)) {
                    cancellationDiagnosticLeaked.set(true);
                }
                if ("CAREER_CLOSE".equals(category)
                        && message.equals("Career close entered IN_DOUBT for an order")) {
                    closeFailureDiagnosticLeaked.set(true);
                }
            };
            MarketLogger logger = MarketLogger.getInstance();
            logger.addLogListener(listener);
            try {
                CareerCloseResult result = commandWorker
                        .submit(() -> root.closeCareerTradingDay(generation, 1))
                        .get(3, TimeUnit.SECONDS);
                assertEquals(CareerCloseStatus.IN_DOUBT, result.status());
                assertTrue(originalBook.getBuyOrders().isEmpty());
                SwingUtilities.invokeAndWait(() -> { });
                assertFalse("Career cancellation diagnostic reached global listener",
                        cancellationDiagnosticLeaked.get());
                assertFalse("Career close diagnostic reached global listener",
                        closeFailureDiagnosticLeaked.get());
            } finally {
                logger.removeLogListener(listener);
                commandWorker.shutdownNow();
            }
        }
    }

    @Test
    public void postCommitCancelExceptionLatchesInDoubtAndRejectsBlindRetry() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(804L, CLOCK);
                GameSessionRuntime root = new GameSessionRuntime(model)) {
            assertTrue(root.openCareerMarket(root.currentGeneration(), 1));
            SessionGeneration generation = root.currentGeneration();
            assertTrue(root.executeLimitBuyResult(generation, 1, 9.99).accepted());
            OrderBook originalBook = CareerModelTestAccess.orderBook(model);
            setClosePostCommitTestHook(originalBook,
                    () -> { throw new IllegalStateException(
                            "injected post-commit cancellation exception"); });
            setClosePending(model);

            CareerCloseResult first = root.closeCareerTradingDay(generation, 1);
            assertEquals(CareerCloseStatus.IN_DOUBT, first.status());
            assertEquals(CareerTradingPhase.CLOSE_PENDING,
                    model.getCareerTradingDaySnapshot().phase());
            assertTrue(originalBook.getBuyOrders().isEmpty());
            assertEquals(0L, CareerModelTestAccess.userInvestor(model).getAccount()
                    .snapshot().frozenCashCents());
            assertEquals(1, cancelledActivities(originalBook).size());
            long committedActivitySequence = originalBook.publicMarketActivityFrame().latestSequence();

            assertEquals(first, root.closeCareerTradingDay(generation, 1));
            assertEquals(committedActivitySequence,
                    originalBook.publicMarketActivityFrame().latestSequence());
            expectFailure(IllegalStateException.class,
                    () -> root.advanceCareerDay(generation, 1));
        }
    }

    @Test
    public void postCommitCancelErrorLatchesBeforeItIsRethrown() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(806L, CLOCK);
                GameSessionRuntime root = new GameSessionRuntime(model)) {
            assertTrue(root.openCareerMarket(root.currentGeneration(), 1));
            SessionGeneration generation = root.currentGeneration();
            assertTrue(root.executeLimitBuyResult(generation, 1, 9.99).accepted());
            OrderBook originalBook = CareerModelTestAccess.orderBook(model);
            setClosePending(model);

            AssertionError expected = new AssertionError("injected post-commit cancellation error");
            setClosePostCommitTestHook(originalBook, () -> { throw expected; });
            AssertionError actual = expectFailure(AssertionError.class,
                    () -> root.closeCareerTradingDay(generation, 1));
            assertSame(expected, actual);

            assertTrue(originalBook.getBuyOrders().isEmpty());
            assertEquals(CareerCloseStatus.IN_DOUBT,
                    root.closeCareerTradingDay(generation, 1).status());
            assertEquals(CareerTradingPhase.CLOSE_PENDING,
                    model.getCareerTradingDaySnapshot().phase());
            expectFailure(IllegalStateException.class,
                    () -> root.advanceCareerDay(generation, 1));
        }
    }

    @Test
    public void reservationReconciliationFailureAndGenerationMismatchDoNotCloseOrders()
            throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(807L, CLOCK);
                GameSessionRuntime root = new GameSessionRuntime(model)) {
            assertTrue(root.openCareerMarket(root.currentGeneration(), 1));
            SessionGeneration generation = root.currentGeneration();
            assertTrue(root.executeLimitBuyResult(generation, 1, 9.99).accepted());
            OrderBook book = CareerModelTestAccess.orderBook(model);
            String orderId = book.getBuyOrders().get(0).getId();
            setClosePending(model);

            SessionPublishException stale = expectFailure(SessionPublishException.class,
                    () -> root.closeCareerTradingDay(
                            new SessionGeneration(generation.value() + 1), 1));
            assertEquals(SessionPublishException.Code.STALE_SESSION_GENERATION, stale.code());
            SessionPublishException staleNextDay = expectFailure(SessionPublishException.class,
                    () -> root.advanceCareerDay(
                            new SessionGeneration(generation.value() + 1), 1));
            assertEquals(SessionPublishException.Code.STALE_SESSION_GENERATION,
                    staleNextDay.code());
            assertEquals(1, book.getBuyOrders().size());

            var account = CareerModelTestAccess.userInvestor(model).getAccount();
            assertTrue(account.freezeFunds(1.0));
            CareerCloseResult failed = root.closeCareerTradingDay(generation, 1);
            assertEquals(CareerCloseStatus.RECONCILIATION_FAILED, failed.status());
            assertEquals(CareerTradingPhase.CLOSE_PENDING,
                    model.getCareerTradingDaySnapshot().phase());
            assertTrue(book.getBuyOrders().isEmpty());
            assertEquals(100L, account.snapshot().frozenCashCents());

            assertTrue(account.unfreezeFunds(1.0));
            CareerCloseResult retried = root.closeCareerTradingDay(generation, 1);
            assertEquals(CareerCloseStatus.COMPLETED, retried.status());
            assertTrue(book.getBuyOrders().isEmpty());
            assertFalse(orderId.isBlank());
        }
    }

    @Test
    public void closeRetainsJournalIncompleteSemanticsAfterActivityEviction() throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(808L, CLOCK);
                GameSessionRuntime root = new GameSessionRuntime(model)) {
            assertTrue(root.openCareerMarket(root.currentGeneration(), 1));
            var seller = CareerModelTestAccess.noiseTrader(model, 0);
            OrderBook book = CareerModelTestAccess.orderBook(model);
            double marketPrice = CareerModelTestAccess.stock(model).getPrice();
            withTickAdmission(model, () -> {
                for (int i = 0; i < 257; i++) {
                    double limitPrice = marketPrice + 1.0 + i * 0.01;
                    assertTrue(book.submitSellOrderResult(
                            Order.createLimitSellOrder(limitPrice, 1, seller),
                            marketPrice).accepted());
                }
                return null;
            });
            setClosePending(model);

            CareerCloseResult result = root.closeCareerTradingDay(
                    root.currentGeneration(), 1);

            assertEquals(CareerCloseStatus.COMPLETED, result.status());
            var frame = book.publicMarketActivityFrame();
            assertTrue(frame.droppedEventCount() > 0);
            assertFalse(frame.isCompleteFromTick(0));
            assertEquals(0, book.getSellOrders().size());
        }
    }

    @Test
    public void knownPublicActivityFailureAfterCancellationIsCommittedAuditFailure()
            throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(810L, CLOCK);
                GameSessionRuntime root = new GameSessionRuntime(model)) {
            assertTrue(root.openCareerMarket(root.currentGeneration(), 1));
            SessionGeneration generation = root.currentGeneration();
            assertTrue(root.executeLimitBuyResult(generation, 1, 9.99).accepted());
            OrderBook book = CareerModelTestAccess.orderBook(model);
            setField(model, "careerPlayerLimitOrderHistoryOwner", null);
            AtomicReference<CareerCloseCancellationOutcome> typedOutcome =
                    new AtomicReference<>();
            setCloseOutcomeTestObserver(book, typedOutcome::set);
            setClosePending(model);
            setField(model, "timeStep", -1);

            CareerCloseResult result = root.closeCareerTradingDay(generation, 1);

            assertEquals(CareerCloseStatus.IN_DOUBT, result.status());
            assertNotNull(typedOutcome.get());
            assertEquals(CareerCloseCancellationOutcome.Status.COMMITTED_WITH_AUDIT_FAILURE,
                    typedOutcome.get().status());
            assertEquals(CareerCloseCancellationOutcome.Scope.CONFIRMED_COMMITTED,
                    typedOutcome.get().accountRelease());
            assertEquals(CareerCloseCancellationOutcome.Scope.CONFIRMED_COMMITTED,
                    typedOutcome.get().orderBook());
            assertEquals(CareerCloseCancellationOutcome.Scope.CONFIRMED_NOT_COMMITTED,
                    typedOutcome.get().publicActivity());
            assertEquals(CareerCloseCancellationOutcome.Scope.NOT_PROVIDED,
                    typedOutcome.get().playerLimitHistory());
            assertEquals(CareerCloseCancellationOutcome.Scope.NOT_PROVIDED,
                    typedOutcome.get().historyReservation());
            assertTrue(book.getBuyOrders().isEmpty());
            assertTrue(book.publicMarketActivityFrame().droppedEventCount() > 0);
        }
    }

    @Test
    public void closeWithoutPlayerHistoryOwnerStillUsesTypedRouteAndDoesNotInventHistory()
            throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(811L, CLOCK);
                GameSessionRuntime root = new GameSessionRuntime(model)) {
            assertTrue(root.openCareerMarket(root.currentGeneration(), 1));
            SessionGeneration generation = root.currentGeneration();
            assertTrue(root.executeLimitBuyResult(generation, 1, 9.99).accepted());
            OrderBook book = CareerModelTestAccess.orderBook(model);
            setField(model, "careerPlayerLimitOrderHistoryOwner", null);
            AtomicReference<CareerCloseCancellationOutcome> typedOutcome =
                    new AtomicReference<>();
            setCloseOutcomeTestObserver(book, typedOutcome::set);
            setClosePending(model);

            CareerCloseResult result = root.closeCareerTradingDay(generation, 1);

            assertEquals(CareerCloseStatus.COMPLETED, result.status());
            assertEquals(CareerCloseCancellationOutcome.Status.SUCCESS,
                    typedOutcome.get().status());
            assertEquals(CareerCloseCancellationOutcome.Scope.CONFIRMED_COMMITTED,
                    typedOutcome.get().publicActivity());
            assertEquals(CareerCloseCancellationOutcome.Scope.NOT_PROVIDED,
                    typedOutcome.get().playerLimitHistory());
            assertEquals(CareerCloseCancellationOutcome.Scope.NOT_PROVIDED,
                    typedOutcome.get().historyReservation());
            assertTrue(book.getBuyOrders().isEmpty());
            assertEquals(1, cancelledActivities(book).size());
        }
    }

    @Test
    public void closeRejectsReplacementOrderBookBeforeTouchingTheBoundBookOrder()
            throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(812L, CLOCK);
                GameSessionRuntime root = new GameSessionRuntime(model)) {
            assertTrue(root.openCareerMarket(root.currentGeneration(), 1));
            SessionGeneration generation = root.currentGeneration();
            assertTrue(root.executeLimitBuyResult(generation, 1, 9.99).accepted());
            OrderBook boundBook = CareerModelTestAccess.orderBook(model);
            var account = CareerModelTestAccess.userInvestor(model).getAccount();
            var before = account.snapshot();
            OrderBook replacement = new OrderBook(null, CLOCK);
            try {
                setField(model, "orderBook", replacement);
                setClosePending(model);

                CareerCloseResult result = root.closeCareerTradingDay(generation, 1);

                assertEquals(CareerCloseStatus.IN_DOUBT, result.status());
                assertEquals(1, boundBook.getBuyOrders().size());
                assertEquals(before, account.snapshot());
                assertEquals(CareerTradingPhase.CLOSE_PENDING,
                        model.getCareerTradingDaySnapshot().phase());
            } finally {
                setField(model, "orderBook", boundBook);
                replacement.close();
            }
        }
    }

    @Test
    public void accountGateMismatchProducesUnknownAndFreezesWithoutReleasingTheOrder()
            throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(813L, CLOCK);
                GameSessionRuntime root = new GameSessionRuntime(model)) {
            assertTrue(root.openCareerMarket(root.currentGeneration(), 1));
            SessionGeneration generation = root.currentGeneration();
            assertTrue(root.executeLimitBuyResult(generation, 1, 9.99).accepted());
            OrderBook book = CareerModelTestAccess.orderBook(model);
            UserAccount account = CareerModelTestAccess.userInvestor(model).getAccount();
            var accountBefore = account.snapshot();
            AtomicReference<CareerCloseCancellationOutcome> typedOutcome =
                    new AtomicReference<>();
            setCloseOutcomeTestObserver(book, typedOutcome::set);
            Field accountGate = UserAccount.class.getDeclaredField("careerMutationGate");
            accountGate.setAccessible(true);
            Object originalGate = accountGate.get(account);
            try {
                accountGate.set(account, new CareerAccountMutationGate());
                setClosePending(model);

                CareerCloseResult result = root.closeCareerTradingDay(generation, 1);

                assertEquals(CareerCloseStatus.IN_DOUBT, result.status());
                assertNotNull(typedOutcome.get());
                assertEquals(CareerCloseCancellationOutcome.Status.UNKNOWN,
                        typedOutcome.get().status());
                assertEquals(CareerCloseCancellationOutcome.Scope.NOT_STARTED,
                        typedOutcome.get().accountRelease());
                assertEquals(CareerCloseCancellationOutcome.Scope.NOT_STARTED,
                        typedOutcome.get().orderBook());
                assertEquals(accountBefore, account.snapshot());
                assertEquals(1, book.getBuyOrders().size());
            } finally {
                accountGate.set(account, originalGate);
            }
        }
    }

    private static List<PublicMarketActivityEvent> cancelledActivities(OrderBook book) {
        return book.publicMarketActivityFrame().events().stream()
                .filter(event -> event.kind()
                        == PublicMarketActivityEvent.Kind.LIMIT_ORDER_CANCELLED)
                .toList();
    }

    private static void setClosePending(StockMarketModel model) throws Exception {
        setField(model, "careerTradingPhase", CareerTradingPhase.CLOSE_PENDING);
        setField(model, "careerTradingTicksCompleted", 1_200);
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

    private static void setField(Object target, String fieldName, Object value) throws Exception {
        field(fieldName).set(target, value);
    }

    private static void setClosePostCommitTestHook(OrderBook book, Runnable hook)
            throws Exception {
        Field testHook = OrderBook.class.getDeclaredField("careerClosePostCommitTestHook");
        testHook.setAccessible(true);
        testHook.set(book, hook);
    }

    private static void setCloseOutcomeTestObserver(
            OrderBook book, Consumer<CareerCloseCancellationOutcome> observer)
            throws Exception {
        Field testObserver = OrderBook.class.getDeclaredField("careerCloseOutcomeTestObserver");
        testObserver.setAccessible(true);
        testObserver.set(book, observer);
    }

    private static void setCloseBeforeNotCommittedReservationReleaseTestHook(
            OrderBook book, Runnable hook) throws Exception {
        Field testHook = OrderBook.class.getDeclaredField(
                "careerCloseBeforeNotCommittedReservationReleaseTestHook");
        testHook.setAccessible(true);
        testHook.set(book, hook);
    }

    private static void setOrderBookField(OrderBook book, String fieldName, Object value)
            throws Exception {
        Field field = OrderBook.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(book, value);
    }

    private static StockMarketModel careerModel(GameSessionRuntime root) throws Exception {
        Field current = GameSessionRuntime.class.getDeclaredField("current");
        current.setAccessible(true);
        AtomicReference<?> slotReference = (AtomicReference<?>) current.get(root);
        Object slot = slotReference.get();
        Method modelAccessor = slot.getClass().getDeclaredMethod("model");
        modelAccessor.setAccessible(true);
        return (StockMarketModel) modelAccessor.invoke(slot);
    }

    private static Field field(String name) throws ReflectiveOperationException {
        Field field = StockMarketModel.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static <T extends Throwable> T expectFailure(
            Class<T> expectedType, ThrowingRunnable action) {
        Throwable failure = null;
        try {
            action.run();
        } catch (Throwable thrown) {
            failure = thrown;
        }
        if (failure == null) fail("expected " + expectedType.getSimpleName());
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
