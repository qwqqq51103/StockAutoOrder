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

/** Exact control-pair proof that Lao Wang observe-only Belief is non-causal. */
public class LaoWangBeliefObserveOnlyParityTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-12T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void observeOnlyPreservesMarketAccountOrderAndInventoryEveryTick() {
        try (StockMarketModel control = new StockMarketModel(987654L, CLOCK);
                StockMarketModel observed = new StockMarketModel(987654L, CLOCK)) {
            observed.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.OBSERVE_ONLY);
            assertEquals(BeliefRuntimeMode.BELIEF_OFF, observed.getLaoWangBeliefRuntimeMode());
            for (int tick = 0; tick < 180; tick++) {
                control.runSimulationTick();
                observed.runSimulationTick();
                assertEquals("observe-only parity drift at tick " + tick,
                        fingerprint(control), fingerprint(observed));
            }
            assertEquals(BeliefRuntimeMode.OBSERVE_ONLY, observed.getLaoWangBeliefRuntimeMode());
            assertTrue(observed.getLaoWangBeliefDiagnostics().updateCount() > 0);
            assertEquals(0L, observed.getLaoWangBeliefDiagnostics().duplicateUpdateCount());
            assertTrue(!observed.getLaoWangBeliefDiagnostics().currentView().snapshots().isEmpty());
        }
    }

    @Test
    public void defaultOffHasNoBeliefUpdates() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            for (int tick = 0; tick < 20; tick++) model.runSimulationTick();
            assertEquals(BeliefRuntimeMode.BELIEF_OFF, model.getLaoWangBeliefRuntimeMode());
            assertEquals(0L, model.getLaoWangBeliefDiagnostics().updateCount());
        }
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
