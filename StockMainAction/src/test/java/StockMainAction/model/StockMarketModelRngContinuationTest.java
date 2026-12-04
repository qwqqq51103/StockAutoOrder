package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.core.Order;
import StockMainAction.model.core.Stock;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.random.RngSnapshot;
import StockMainAction.model.user.UserAccount;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import org.junit.Test;

/** Controlled paired-world harness for deterministic RNG continuation parity. */
public class StockMarketModelRngContinuationTest {
    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void formalSeedsPreserveFreshParityAndMidRunContinuation() {
        List<ContinuationCase> cases = List.of(
                new ContinuationCase(42L, 500, 1500),
                new ContinuationCase(1001L, 500, 1500),
                new ContinuationCase(20260911L, 500, 1500),
                new ContinuationCase(987654L, 500, 1500),
                new ContinuationCase(987654L, 2500, 5000));

        for (ContinuationCase testCase : cases) {
            assertContinuation(testCase);
        }
    }

    @Test
    public void longStabilityContinuationReplaysThroughTenThousandTicks() {
        assertContinuation(new ContinuationCase(987654L, 5000, 10000));
    }

    @Test
    public void defaultGameplayRegistryHasStableCompleteStreamInventory() {
        try (StockMarketModel model = new StockMarketModel(42L, FIXED_CLOCK)) {
            List<String> ids = model.getRngStreamIds();
            assertEquals(new ArrayList<>(new TreeSet<>(ids)), ids);
            assertEquals(70, ids.size());
            assertTrue(ids.contains("rng.market.master"));
            assertTrue(ids.contains("rng.event.scenario"));
            assertTrue(ids.contains("rng.actor.main_force"));
            assertTrue(ids.contains("rng.actor.market_maker.1"));
            assertTrue(ids.contains("rng.actor.retail_investor.1"));
            assertTrue(ids.contains("rng.actor.retail_investor.1.profile"));
            assertTrue(ids.contains("rng.actor.retail_investor.1.adaptive_bot"));
            assertTrue(ids.contains("rng.actor.institutional.foreign.1"));
            assertTrue(ids.contains("rng.actor.institutional.investment_trust.1"));
            assertTrue(ids.contains("rng.actor.institutional.dealer.1"));
            assertTrue(ids.contains("rng.actor.personal"));
            assertTrue(ids.contains("rng.actor.personal.profile"));
            assertTrue(ids.contains("rng.actor.noise.1"));
        }
    }

    @Test
    public void dynamicEliteFallbackStreamsAreRegisteredAndReplaced() {
        try (StockMarketModel model = new StockMarketModel(1001L, FIXED_CLOCK)) {
            model.configureEliteBots(false, 2);
            assertEquals(72, model.getRngStreamIds().size());
            assertTrue(model.getRngStreamIds().contains("rng.actor.elite_bot.1"));
            assertTrue(model.getRngStreamIds().contains("rng.actor.elite_bot.2"));

            model.configureEliteBots(false, 1);
            assertEquals(71, model.getRngStreamIds().size());
            assertTrue(model.getRngStreamIds().contains("rng.actor.elite_bot.1"));
            assertTrue(!model.getRngStreamIds().contains("rng.actor.elite_bot.2"));

            model.configureEliteBots(false, 0);
            assertEquals(70, model.getRngStreamIds().size());
        }
    }

    @Test(expected = IllegalStateException.class)
    public void legacyInjectedMasterCannotExposeIncompleteContinuation() {
        try (StockMarketModel model = new StockMarketModel(
                new java.util.Random(42L), FIXED_CLOCK)) {
            model.captureAllRngStates();
        }
    }

    private static void assertContinuation(ContinuationCase testCase) {
        try (StockMarketModel worldA = new StockMarketModel(testCase.seed(), FIXED_CLOCK);
                StockMarketModel worldB = new StockMarketModel(testCase.seed(), FIXED_CLOCK)) {
            runTicks(worldA, testCase.captureTick());
            runTicks(worldB, testCase.captureTick());

            RngSnapshot snapshotA = worldA.captureAllRngStates();
            RngSnapshot snapshotB = worldB.captureAllRngStates();
            assertEquals("prefix RNG state seed=" + testCase.seed(), snapshotA, snapshotB);
            assertEquals("prefix world seed=" + testCase.seed(),
                    worldFingerprint(worldA), worldFingerprint(worldB));

            runTicks(worldA, testCase.continueTo() - testCase.captureTick());
            RngSnapshot finalA = worldA.captureAllRngStates();
            String finalWorldA = worldFingerprint(worldA);

            runTicks(worldB, testCase.continueTo() - testCase.captureTick());
            RngSnapshot finalB = worldB.captureAllRngStates();
            assertEquals("suffix RNG state seed=" + testCase.seed()
                            + " capture=" + testCase.captureTick(), finalA, finalB);
            assertEquals("suffix world seed=" + testCase.seed()
                            + " capture=" + testCase.captureTick(),
                    finalWorldA, worldFingerprint(worldB));
        }
    }

    private static void runTicks(StockMarketModel model, int count) {
        for (int i = 0; i < count; i++) {
            model.runSimulationTick();
        }
    }

    private static String worldFingerprint(StockMarketModel model) {
        StringBuilder out = new StringBuilder();
        Stock stock = model.getStock();
        out.append(model.getTimeStep()).append('|')
                .append(bits(stock.getPrice())).append('|')
                .append(stock.getVolume()).append('|')
                .append(model.getTransactionHistory().size()).append('|');

        appendAccount(out, "main", model.getMainForce().getAccount());
        model.getMarketMakers().forEach(actor -> appendAccount(out, actor.getDisplayName(), actor.getAccount()));
        model.getRetailInvestors().forEach(actor -> appendAccount(out, actor.getDisplayName(), actor.getAccount()));
        model.getInstitutionalInvestors().forEach(actor -> appendAccount(out, actor.getDisplayName(), actor.getAccount()));
        appendAccount(out, "personal", model.getUserInvestor().getAccount());

        appendOrders(out, model.getOrderBook().getBuyOrders());
        appendOrders(out, model.getOrderBook().getSellOrders());
        for (Transaction transaction : model.getTransactionHistory()) {
            out.append("tx:").append(bits(transaction.getPrice())).append(',')
                    .append(transaction.getVolume()).append(',')
                    .append(transaction.getTimestamp()).append(',')
                    .append(transaction.getBuyerName()).append(',')
                    .append(transaction.getSellerName()).append(',')
                    .append(transaction.getMatchingMode()).append(';');
        }
        return out.toString();
    }

    private static void appendAccount(StringBuilder out, String name, UserAccount account) {
        out.append("account:").append(name).append(',')
                .append(bits(account.getAvailableFunds())).append(',')
                .append(bits(account.getFrozenFunds())).append(',')
                .append(account.getStockInventory()).append(',')
                .append(account.getFrozenStocks()).append(',')
                .append(account.getTotalStocks()).append(';');
    }

    private static void appendOrders(StringBuilder out, List<Order> orders) {
        for (Order order : orders) {
            out.append("order:").append(order.getSide()).append(',')
                    .append(order.getOrderType()).append(',')
                    .append(bits(order.getPrice())).append(',')
                    .append(order.getOriginalVolume()).append(',')
                    .append(order.getVolume()).append(',')
                    .append(order.getStatus()).append(',')
                    .append(order.getTrader().getDisplayName()).append(';');
        }
    }

    private static String bits(double value) {
        return Long.toHexString(Double.doubleToLongBits(value));
    }

    private record ContinuationCase(long seed, int captureTick, int continueTo) { }
}
