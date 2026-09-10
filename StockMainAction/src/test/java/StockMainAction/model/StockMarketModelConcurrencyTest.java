package StockMainAction.model;

import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.core.Trader;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.user.UserAccount;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static org.junit.Assert.*;

public class StockMarketModelConcurrencyTest {
    @Test public void opportunityAllocationUsesStableBotListsDuringReconfiguration() throws Exception {
        try (StockMarketModel model = new StockMarketModel(42L, Clock.systemUTC())) {
            StockMarketModel.RetailStrategyConfig c = StockMarketModel.RetailStrategyConfig.defaults();
            model.setRetailStrategyConfig(new StockMarketModel.RetailStrategyConfig(c.model,
                    c.riskPerTrade, 60, c.spreadLimitRatio, c.rsiBuy, c.rsiSell,
                    c.trendEntry, c.macdHistEntry, c.minTradeWaitTicks, c.lossCooldownPerLoss, c.activity));
            java.lang.reflect.Method decide = StockMarketModel.class.getDeclaredMethod("executeRetailInvestorDecisions");
            decide.setAccessible(true); // Invoke directly so a swallowed tick exception cannot hide this race.
            ExecutorService workers = Executors.newFixedThreadPool(2);
            try {
                CountDownLatch start = new CountDownLatch(1);
                Future<?> configure = workers.submit(() -> {
                    start.await();
                    for (int i = 0; i < 2000; i++) model.configureEliteBots(false, i % 4);
                    return null;
                });
                Future<?> decisions = workers.submit(() -> {
                    start.await();
                    for (int i = 0; i < 1000; i++) decide.invoke(model);
                    return null;
                });
                start.countDown();
                configure.get(15, TimeUnit.SECONDS);
                decisions.get(15, TimeUnit.SECONDS);
            } finally { workers.shutdownNow(); }
        }
    }

    @Test public void botOrderLifetimeReleasesReservedCash() {
        try (StockMarketModel model = new StockMarketModel(42L, Clock.systemUTC())) {
            RetailInvestorAI retail = model.getRetailInvestors().get(0);
            MarketSnapshot s = new MarketSnapshot(20, 10, 10, 50, 0, 0,
                    9.9, 10.1, 1000, 1000, 5_000_000, 0);
            retail.executeBotDecision(new BotDecision(BotDecision.Action.BUY,
                    OrderType.LIMIT, 0.01, -1, 0.8, "lifetime test"), s);
            assertTrue(retail.getAccount().getFrozenFunds() > 0);
            retail.maintainBotOrders(49, 30);
            assertTrue(retail.getAccount().getFrozenFunds() > 0);
            retail.maintainBotOrders(50, 30);
            assertEquals(0, retail.getAccount().getFrozenFunds(), 0.001);
        }
    }

    @Test public void singleRemainingShareCanBeLiquidated() {
        try (StockMarketModel model = new StockMarketModel(42L, Clock.systemUTC())) {
            RetailInvestorAI retail = model.getRetailInvestors().get(0);
            TestTrader seller = new TestTrader("seller");
            model.getOrderBook().submitSellOrder(Order.createLimitSellOrder(10, 1, seller), 10);
            model.getOrderBook().marketBuy(retail, 1);
            assertEquals(1, retail.getAccount().getTotalStocks());
            model.getOrderBook().submitBuyOrder(Order.createLimitBuyOrder(10, 1, seller), 10);
            MarketSnapshot s = new MarketSnapshot(20, 10, 10, 50, 0, 0,
                    10, 10.1, 1, 1, retail.getAccount().getAvailableFunds(), 1);
            retail.executeBotDecision(new BotDecision(BotDecision.Action.SELL,
                    OrderType.MARKET, 0.25, 0, 0.9, "dust exit"), s);
            assertEquals(0, retail.getAccount().getTotalStocks());
        }
    }

    @Test
    public void marketWideOpportunityRateScalesWithTickDuration() {
        assertEquals(5.0 / 60.0,
                StockMarketModel.expectedRetailEventsPerTick(5.0, 1_000), 0.000001);
        assertEquals(5.0 / 600.0,
                StockMarketModel.expectedRetailEventsPerTick(5.0, 100), 0.000001);
    }

    @Test
    public void initializedRetailBotCanSubmitDecisionToSharedOrderBook() {
        StockMarketModel model = new StockMarketModel(42L,
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
        RetailInvestorAI retail = model.getRetailInvestors().get(0);
        double price = model.getStock().getPrice();
        MarketSnapshot snapshot = new MarketSnapshot(20, price, price, 50.0, 0.0, 0.0,
                price, price + 0.01, 1_000, 1_000, retail.getAccount().getAvailableFunds(), 0);
        BotDecision decision = new BotDecision(BotDecision.Action.BUY, OrderType.LIMIT,
                0.004, 0, 0.62, "bootstrap test");

        assertTrue(retail.executeBotDecision(decision, snapshot));
        assertTrue(model.getOrderBook().getBuyOrders().stream()
                .anyMatch(order -> order.getTrader() == retail));
        model.close();
    }

    @Test
    public void retailBotBuyOrdersReserveAndRespectFifteenPercentHardLimit() {
        StockMarketModel model = new StockMarketModel(42L,
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
        RetailInvestorAI retail = model.getRetailInvestors().get(0);
        double price = model.getStock().getPrice();
        MarketSnapshot snapshot = new MarketSnapshot(20, price, price, 50.0, 0.0, 0.0,
                price, price + 0.01, 1_000, 1_000,
                retail.getAccount().getAvailableFunds(), 0);
        BotDecision oversized = new BotDecision(BotDecision.Action.BUY, OrderType.LIMIT,
                0.25, -1, 0.90, "hard-limit test");

        assertTrue(retail.executeBotDecision(oversized, snapshot));
        long firstReserved = model.getOrderBook().getBuyOrders().stream()
                .filter(order -> order.getTrader() == retail)
                .mapToLong(Order::getVolume)
                .sum();
        assertTrue(firstReserved > 0);
        assertTrue(firstReserved <= 75_000);

        assertTrue(retail.executeBotDecision(oversized, snapshot));
        long afterSecondAttempt = model.getOrderBook().getBuyOrders().stream()
                .filter(order -> order.getTrader() == retail)
                .mapToLong(Order::getVolume)
                .sum();
        assertEquals(firstReserved, afterSecondAttempt);
        model.close();
    }

    @Test
    public void labelRefreshDoesNotResamplePriceOrIndicators() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        StockMarketModel model = new StockMarketModel(42L, clock);
        CountingModelListener listener = new CountingModelListener();
        model.addModelListener(listener);

        model.updateLabels();
        SwingUtilities.invokeAndWait(() -> { });

        assertEquals(0, listener.priceUpdates.get());
        assertEquals(0, listener.indicatorUpdates.get());
        assertEquals(1, listener.marketStateUpdates.get());
        assertEquals(1, listener.userAccountUpdates.get());
        assertEquals(0, listener.orderBookUpdates.get());
        assertTrue(Double.isNaN(model.getLastMacdHist()));
        model.close();
    }

    @Test
    public void orderBookRefreshUpdatesAccountsAndBookWithoutResamplingIndicators() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        StockMarketModel model = new StockMarketModel(42L, clock);
        CountingModelListener listener = new CountingModelListener();
        model.addModelListener(listener);

        assertTrue(model.executeLimitBuyResult(1, model.getStock().getPrice()).accepted());
        SwingUtilities.invokeAndWait(() -> { });

        assertEquals(0, listener.priceUpdates.get());
        assertEquals(0, listener.indicatorUpdates.get());
        assertEquals(1, listener.marketStateUpdates.get());
        assertEquals(1, listener.userAccountUpdates.get());
        assertEquals(1, listener.orderBookUpdates.get());
        assertTrue(Double.isNaN(model.getLastMacdHist()));
        model.close();
    }

    @Test
    public void initialInventoryIncludesNoiseTraders() {
        Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        StockMarketModel model = new StockMarketModel(42L, clock);

        assertEquals(650_000, model.calculateMarketInventory());
        model.close();
    }

    @Test
    public void concurrentStartAndStopLeaveSimulationStopped() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        StockMarketModel model = new StockMarketModel(42L, clock);
        SwingUtilities.invokeAndWait(() -> { });
        ExecutorService pool = Executors.newFixedThreadPool(8);
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < 200; i++) {
            futures.add(pool.submit(i % 2 == 0
                    ? model::startAutoPriceFluctuation
                    : model::stopAutoPriceFluctuation));
        }
        for (Future<?> future : futures) future.get(10, TimeUnit.SECONDS);
        pool.shutdown();
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));

        model.stopAutoPriceFluctuation();
        assertFalse(model.isRunning());
        model.close();
    }

    @Test
    public void concurrentTransactionRecordingIsBoundedAndCallbacksUseEdt() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        StockMarketModel model = new StockMarketModel(42L, clock);
        TestTrader buyer = new TestTrader("buyer");
        TestTrader seller = new TestTrader("seller");
        Order buy = Order.createLimitBuyOrder(100, 1, buyer);
        Order sell = Order.createLimitSellOrder(100, 1, seller);
        CountDownLatch callbacks = new CountDownLatch(100);
        AtomicBoolean allOnEdt = new AtomicBoolean(true);
        model.addTransactionListener(transaction -> {
            allOnEdt.compareAndSet(true, SwingUtilities.isEventDispatchThread());
            callbacks.countDown();
        });

        ExecutorService pool = Executors.newFixedThreadPool(4);
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            final int id = i;
            futures.add(pool.submit(() -> model.addTransaction(new Transaction(
                    "T" + id, buy, sell, 100, 1, clock.millis()))));
        }
        for (Future<?> future : futures) future.get(10, TimeUnit.SECONDS);
        pool.shutdown();
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
        assertTrue(callbacks.await(10, TimeUnit.SECONDS));

        assertEquals(100, model.getTransactionHistory().size());
        assertTrue(allOnEdt.get());
        model.close();
    }

    @Test
    public void closedModelCannotRestart() {
        StockMarketModel model = new StockMarketModel(42L,
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
        model.close();

        try {
            model.startAutoPriceFluctuation();
            fail("Expected IllegalStateException");
        } catch (IllegalStateException expected) {
            assertEquals("StockMarketModel is closed", expected.getMessage());
        }
        model.close();
    }

    private static final class TestTrader implements Trader {
        private final String type;
        private final UserAccount account = new UserAccount(1_000, 10);
        private TestTrader(String type) { this.type = type; }
        @Override public UserAccount getAccount() { return account; }
        @Override public String getTraderType() { return type; }
        @Override public void updateAfterTransaction(String side, int volume, double price) { }
        @Override public void updateAverageCostPrice(String side, int volume, double price) { }
    }

    private static final class CountingModelListener implements StockMarketModel.ModelListener {
        private final AtomicInteger priceUpdates = new AtomicInteger();
        private final AtomicInteger indicatorUpdates = new AtomicInteger();
        private final AtomicInteger marketStateUpdates = new AtomicInteger();
        private final AtomicInteger userAccountUpdates = new AtomicInteger();
        private final AtomicInteger orderBookUpdates = new AtomicInteger();

        @Override public void onPriceChanged(double price, double sma) { priceUpdates.incrementAndGet(); }
        @Override public void onTechnicalIndicatorsUpdated(double volatility, double rsi, double wap) {
            indicatorUpdates.incrementAndGet();
        }
        @Override public void onMACDUpdated(double macdLine, double signalLine, double histogram) { }
        @Override public void onBollingerBandsUpdated(double upperBand, double middleBand, double lowerBand) { }
        @Override public void onKDJUpdated(double kValue, double dValue, double jValue) { }
        @Override public void onVolumeUpdated(int volume) { }
        @Override public void onMarketStateChanged(double retailCash, int retailStocks,
                double mainForceCash, int mainForceStocks, double targetPrice,
                double avgCostPrice, double funds, int inventory) {
            marketStateUpdates.incrementAndGet();
        }
        @Override public void onUserAccountUpdated(int stockQuantity, double cash,
                double avgPrice, double targetPrice) {
            userAccountUpdates.incrementAndGet();
        }
        @Override public void onInfoMessage(String message) { }
        @Override public void onOrderBookChanged() { orderBookUpdates.incrementAndGet(); }
    }
}
