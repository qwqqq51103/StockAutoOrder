package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.belief.BeliefRuntimeMode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.stream.Stream;
import org.junit.Test;

/** Phase2C.2 support run; activation decisions remain outside this test. */
public class LaoWangBeliefObserveOnlyLongRunTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-12T00:00:00Z"), ZoneOffset.UTC);
    private static final long[] REQUIRED_SEEDS = {42L, 1001L, 20260911L, 987654L};

    @Test
    public void fourBy1500AndOneBy5000RemainNonCausalAndInvariantSafe() {
        for (long seed : REQUIRED_SEEDS) runPair(seed, 1500);
        runPair(987654L, 5000);
    }

    private static void runPair(long seed, int ticks) {
        try (StockMarketModel control = new StockMarketModel(seed, CLOCK);
                StockMarketModel observed = new StockMarketModel(seed, CLOCK)) {
            observed.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.OBSERVE_ONLY);
            int initialInventory = control.calculateMarketInventory();
            for (int tick = 0; tick < ticks; tick++) {
                control.runSimulationTick();
                observed.runSimulationTick();
                assertEquals("control inventory drift seed/tick " + seed + "/" + tick,
                        initialInventory, control.calculateMarketInventory());
                assertEquals("observe-only inventory drift seed/tick " + seed + "/" + tick,
                        initialInventory, observed.calculateMarketInventory());
                if (tick == ticks - 1 || tick % 500 == 499) {
                    assertEquals("long-run parity seed/tick " + seed + "/" + tick,
                            fingerprint(control), fingerprint(observed));
                }
            }
            assertEquals(ticks, observed.getLaoWangBeliefDiagnostics().updateCount());
            assertEquals(0L, observed.getLaoWangBeliefDiagnostics().duplicateUpdateCount());
            assertTrue(observed.getLaoWangBeliefDiagnostics().currentView().snapshots().size() <= 50);
            assertFiniteAccounts(observed);
        }
    }

    private static void assertFiniteAccounts(StockMarketModel model) {
        model.getRetailInvestors().forEach(investor -> {
            assertTrue(investor.getAccount().getAvailableFunds() >= 0.0);
            assertTrue(investor.getAccount().getFrozenFunds() >= 0.0);
            assertTrue(investor.getAccount().getStockInventory() >= 0);
            assertTrue(investor.getAccount().getFrozenStocks() >= 0);
        });
    }

    private static String fingerprint(StockMarketModel model) {
        StringBuilder value = new StringBuilder()
                .append(Double.doubleToLongBits(model.getStock().getPrice())).append('|')
                .append(model.getTransactionHistory().size()).append('|')
                .append(model.calculateMarketInventory()).append('|');
        model.getRetailInvestors().forEach(investor -> value.append(investor.getAccount().snapshot()).append(';'));
        model.getInstitutionalInvestors().forEach(investor -> value.append(investor.getAccount().snapshot()).append(';'));
        value.append(model.getMainForce().getAccount().snapshot()).append('|');
        Stream.concat(model.getOrderBook().getBuyOrders().stream(), model.getOrderBook().getSellOrders().stream())
                .sorted(Comparator
                        .comparing((StockMainAction.model.core.Order order)
                                -> order.getTrader().getDisplayName())
                        .thenComparing(order -> order.getSide().name())
                        .thenComparing(order -> order.getOrderType().name())
                        .thenComparingDouble(StockMainAction.model.core.Order::getPrice)
                        .thenComparingInt(StockMainAction.model.core.Order::getVolume))
                .forEach(order -> value.append(order.getTrader().getDisplayName())
                        .append(':').append(order.getSide()).append(':')
                        .append(order.getOrderType()).append(':').append(order.getPrice())
                        .append(':').append(order.getVolume()).append(';'));
        return value.toString();
    }
}
