package StockMainAction.model;

import StockMainAction.model.core.Transaction;
import StockMainAction.model.core.ExecutionResult;
import StockMainAction.model.game.GameMode;
import StockMainAction.model.intelligence.PublicMarketTradeFacts;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class StockMarketModelCareerListenerBoundaryTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void careerBlocksAccountAndFreeformTradeCallbacksEvenThroughPublicListenerList()
            throws Exception {
        try (StockMarketModel model = StockMarketModel.createCareerSession(1301L, CLOCK)) {
            List<Callback> callbacks = new CopyOnWriteArrayList<>();
            List<PublicMarketTradeFacts.TradeSample> publicTrades = new CopyOnWriteArrayList<>();
            AtomicReference<Transaction> rawTransaction = new AtomicReference<>();
            AtomicReference<Transaction> preexistingRawTransaction = new AtomicReference<>();
            model.listeners.add(recordingListener(callbacks));
            model.addPublicMarketTradeListener(publicTrades::add);

            var rawListenersField = StockMarketModel.class.getDeclaredField("transactionListeners");
            rawListenersField.setAccessible(true);
            @SuppressWarnings("unchecked")
            List<StockMarketModel.TransactionListener> rawListeners =
                    (List<StockMarketModel.TransactionListener>) rawListenersField.get(model);
            int listenerCountBefore = rawListeners.size();
            StockMarketModel.TransactionListener rejectedListener = rawTransaction::set;
            assertCareerRawAccessRejected("addTransactionListener",
                    () -> model.addTransactionListener(rejectedListener));
            assertFalse("Rejected Career listener must not be stored",
                    rawListeners.contains(rejectedListener));
            assertEquals("Rejected Career listener must not change the listener count",
                    listenerCountBefore, rawListeners.size());
            assertCareerRawAccessRejected("getTransactionHistory", model::getTransactionHistory);
            assertCareerRawAccessRejected("getRecentTransactions",
                    () -> model.getRecentTransactions(1));
            assertCareerRawAccessRejected("getTransactionAttribution",
                    () -> model.getTransactionAttribution("career-raw-access-sentinel"));
            assertCareerRawAccessRejected("getTransactionAttributions",
                    model::getTransactionAttributions);
            // Simulate a preexisting listener only to exercise the Career dispatch boundary.
            rawListeners.add(preexistingRawTransaction::set);

            model.sendInfoMessage("private NPC diagnostic sentinel");
            model.updateLabels();
            model.updateVolumeChart(17);
            model.updateOrderBookDisplay();
            model.swingUpdateOrderBookDisplay();
            assertTrue(model.openCareerMarket());
            model.runSimulationTick();
            flushEventQueue();
            int publicTradesBeforePlayerFill = publicTrades.size();
            var trade = model.executeMarketBuyResult(Integer.MAX_VALUE);
            assertTrue(trade.isPartiallyFilled());
            flushEventQueue();
            List<PublicMarketTradeFacts.TradeSample> publicTradesAfterPlayerFill =
                    List.copyOf(publicTrades);
            List<PublicMarketTradeFacts.TradeSample> playerTradeSamples =
                    publicTradesAfterPlayerFill.subList(
                            publicTradesBeforePlayerFill, publicTradesAfterPlayerFill.size());

            assertFalse(hasCallback(callbacks, "onMarketStateChanged"));
            assertFalse(hasCallback(callbacks, "onUserAccountUpdated"));
            assertFalse(hasCallback(callbacks, "onInfoMessage"));
            assertFalse(hasCallback(callbacks, "onPriceChanged"));
            assertFalse(hasCallback(callbacks, "onTechnicalIndicatorsUpdated"));
            assertFalse(hasCallback(callbacks, "onMACDUpdated"));
            assertFalse(hasCallback(callbacks, "onBollingerBandsUpdated"));
            assertFalse(hasCallback(callbacks, "onKDJUpdated"));
            assertFalse(hasCallback(callbacks, "onVolumeUpdated"));
            assertFalse(hasCallback(callbacks, "onOrderBookChanged"));
            assertNull("Career raw transaction listener must not receive a fill",
                    rawTransaction.get());
            assertNull("Career must not dispatch raw transactions to a preexisting listener",
                    preexistingRawTransaction.get());
            assertFalse(playerTradeSamples.isEmpty());
            assertTrue(playerTradeSamples.stream().allMatch(sample -> sample.price() > 0
                    && sample.volume() > 0 && sample.actualVolume() > 0
                    && sample.buyerInitiated()));
            assertEquals(trade.filledVolume(), playerTradeSamples.stream()
                    .mapToInt(PublicMarketTradeFacts.TradeSample::actualVolume).sum());
        }
    }

    @Test
    public void legacyAndNewsSandboxRetainTheirExistingAccountAndTradeCallbacks()
            throws Exception {
        try (StockMarketModel legacy = new StockMarketModel(1302L, CLOCK)) {
            assertLegacyCallbacks(legacy, "legacy");
        }
        try (StockMarketModel sandbox = StockMarketModel.createNewsSandboxSession(
                1303L, CLOCK, GameMode.SANDBOX)) {
            assertLegacyCallbacks(sandbox, "sandbox");
        }
    }

    @Test
    public void orderBookFillRetainsLegacySingleArgumentTransactionOverride() {
        try (SingleArgumentTrackingModel model = new SingleArgumentTrackingModel(1304L, CLOCK)) {
            model.runSimulationTick();
            int priorDispatchCount = model.singleArgumentDispatchCount.get();
            int priorTransactionCount = model.getTransactionHistory().size();

            ExecutionResult result = model.executeMarketBuyResult(Integer.MAX_VALUE);

            int committedFills = model.getTransactionHistory().size() - priorTransactionCount;
            assertTrue("fixture should produce an actual OrderBook fill", result.filledVolume() > 0);
            assertTrue("fixture should record at least one committed fill", committedFills > 0);
            assertEquals("each committed fill should use the overridable one-argument route",
                    committedFills,
                    model.singleArgumentDispatchCount.get() - priorDispatchCount);
        }
    }

    private static void assertLegacyCallbacks(StockMarketModel model, String label)
            throws Exception {
        List<Callback> callbacks = new CopyOnWriteArrayList<>();
        AtomicReference<Transaction> rawTransaction = new AtomicReference<>();
        List<String> tradeCallbackOrder = new CopyOnWriteArrayList<>();
        model.listeners.add(recordingListener(callbacks, () -> tradeCallbackOrder.add("info")));
        model.addPublicMarketTradeListener(trade -> tradeCallbackOrder.add("typed"));
        model.addTransactionListener(transaction -> {
            rawTransaction.set(transaction);
            tradeCallbackOrder.add("raw");
        });

        model.updateLabels();
        model.sendInfoMessage(label + " listener sentinel");
        Transaction transaction = new Transaction(
                label + "-listener-sentinel", null, null, 12.5, 2, CLOCK.millis(), CLOCK);
        model.addTransaction(transaction);
        model.updateVolumeChart(23);
        flushEventQueue();

        assertTrue(hasCallback(callbacks, "onMarketStateChanged"));
        assertTrue(hasCallback(callbacks, "onUserAccountUpdated"));
        assertTrue(hasCallbackWithText(callbacks, "onInfoMessage",
                label + " listener sentinel"));
        assertTrue(hasCallbackWithText(callbacks, "onInfoMessage", "新成交"));
        assertTrue(hasCallback(callbacks, "onVolumeUpdated"));
        assertSame(transaction, rawTransaction.get());
        assertEquals(List.of("typed", "raw", "info"), tradeCallbackOrder);
        assertEquals(List.of(transaction), model.getTransactionHistory());
        assertEquals(List.of(transaction), model.getRecentTransactions(1));
        var attribution = model.getTransactionAttribution(transaction.getId())
                .orElseThrow(() -> new AssertionError("missing attribution: " + label));
        assertEquals(transaction.getId(), attribution.getTransactionId());
        assertTrue(attribution.getBuyerAgentId().isEmpty());
        assertTrue(attribution.getSellerAgentId().isEmpty());
        assertEquals(List.of(transaction.getId()), model.getTransactionAttributions().stream()
                .map(item -> item.getTransactionId()).toList());

        List<String> callbackOrder = callbacks.stream().map(Callback::method).toList();
        assertEquals(List.of("onMarketStateChanged", "onUserAccountUpdated",
                "onInfoMessage", "onInfoMessage", "onVolumeUpdated"), callbackOrder);
        assertArrayEquals(new Object[] {
            model.getAverageRetailCash(),
            model.getAverageRetailStocks(),
            model.getMainForce().getAccount().getAvailableFunds(),
            model.getMainForce().getAccount().getStockInventory(),
            model.getMainForce().getTargetPrice(),
            model.getMainForce().getAverageCostPrice(),
            marketMakerFunds(model),
            marketMakerStocks(model)
        }, callback(callbacks, "onMarketStateChanged").arguments());
        assertArrayEquals(new Object[] {
            model.getUserInvestor().getAccount().getStockInventory(),
            model.getUserInvestor().getAccount().getAvailableFunds(),
            model.getUserInvestor().getAverageCostPrice(),
            model.getUserInvestor().getTakeProfitPrice()
        }, callback(callbacks, "onUserAccountUpdated").arguments());
        assertArrayEquals(new Object[] {23}, callback(callbacks, "onVolumeUpdated").arguments());
    }

    private static final class SingleArgumentTrackingModel extends StockMarketModel {
        private final AtomicInteger singleArgumentDispatchCount = new AtomicInteger();

        private SingleArgumentTrackingModel(long seed, Clock clock) {
            super(seed, clock);
        }

        @Override
        public void addTransaction(Transaction transaction) {
            singleArgumentDispatchCount.incrementAndGet();
            super.addTransaction(transaction);
        }
    }

    private static void assertCareerRawAccessRejected(String operation, Runnable access) {
        try {
            access.run();
            fail("Career raw transaction access should be denied: " + operation);
        } catch (IllegalStateException expected) {
            assertEquals("Career raw transaction and attribution access is unavailable",
                    expected.getMessage());
        }
    }

    private static StockMarketModel.ModelListener recordingListener(List<Callback> callbacks) {
        return recordingListener(callbacks, () -> { });
    }

    private static StockMarketModel.ModelListener recordingListener(
            List<Callback> callbacks, Runnable onTradeSummary) {
        return (StockMarketModel.ModelListener) Proxy.newProxyInstance(
                StockMarketModel.ModelListener.class.getClassLoader(),
                new Class<?>[] {StockMarketModel.ModelListener.class},
                (proxy, method, arguments) -> {
                    Object[] detachedArguments = arguments == null
                            ? new Object[0] : arguments.clone();
                    callbacks.add(new Callback(method.getName(), detachedArguments));
                    if ("onInfoMessage".equals(method.getName())
                            && detachedArguments.length == 1
                            && detachedArguments[0] instanceof String message
                            && message.startsWith("新成交：")) {
                        onTradeSummary.run();
                    }
                    return null;
                });
    }

    private static boolean hasCallback(List<Callback> callbacks, String method) {
        return callbacks.stream().anyMatch(callback -> callback.method().equals(method));
    }

    private static Callback callback(List<Callback> callbacks, String method) {
        return callbacks.stream().filter(item -> item.method().equals(method))
                .findFirst().orElseThrow(() -> new AssertionError("missing callback: " + method));
    }

    private static boolean hasCallbackWithText(
            List<Callback> callbacks, String method, String text) {
        return callbacks.stream().anyMatch(callback -> callback.method().equals(method)
                && callback.arguments().length == 1
                && callback.arguments()[0] instanceof String message
                && message.contains(text));
    }

    private static void flushEventQueue() throws Exception {
        if (!SwingUtilities.isEventDispatchThread()) {
            SwingUtilities.invokeAndWait(() -> { });
        }
    }

    private static double marketMakerFunds(StockMarketModel model) {
        return model.getMarketMakers().stream()
                .filter(maker -> maker != null && maker.getAccount() != null)
                .mapToDouble(maker -> maker.getAccount().getAvailableFunds())
                .sum();
    }

    private static int marketMakerStocks(StockMarketModel model) {
        return model.getMarketMakers().stream()
                .filter(maker -> maker != null && maker.getAccount() != null)
                .mapToInt(maker -> maker.getAccount().getStockInventory()
                        + maker.getAccount().getFrozenStocks())
                .sum();
    }

    private record Callback(String method, Object[] arguments) { }
}
