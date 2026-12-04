package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderSequenceState;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

/** Formal fixed-seed continuation checks for world-owned order sequences. */
public class OrderSequenceFormalRunTest {
    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-09-15T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void formalSeedRunsKeepSequenceStateMonotonicAndActiveSequencesUnique() {
        List<FormalRun> runs = List.of(
                new FormalRun(42L, 1500),
                new FormalRun(1001L, 1500),
                new FormalRun(20260911L, 1500),
                new FormalRun(987654L, 1500),
                new FormalRun(987654L, 5000),
                new FormalRun(987654L, 10000));

        for (FormalRun run : runs) {
            assertFormalRun(run);
        }
    }

    private static void assertFormalRun(FormalRun run) {
        try (StockMarketModel model = new StockMarketModel(run.seed(), FIXED_CLOCK)) {
            long previousState = OrderSequenceState.INITIAL_LAST_ALLOCATED_SEQUENCE;
            for (int tick = 0; tick < run.horizon(); tick++) {
                model.runSimulationTick();
                long currentState = model.getOrderBook().captureOrderSequenceState()
                        .lastAllocatedSequence();
                assertTrue("sequence state rewound seed=" + run.seed()
                                + " tick=" + tick,
                        currentState >= previousState);
                assertActiveSequences(model, currentState, run, tick);
                previousState = currentState;
            }
            System.out.printf("ORDER_SEQUENCE_FORMAL seed=%d horizon=%d last=%d active=%d%n",
                    run.seed(), run.horizon(), previousState,
                    activeOrders(model).size());
        }
    }

    private static void assertActiveSequences(StockMarketModel model, long currentState,
            FormalRun run, int tick) {
        Set<Long> sequences = new HashSet<>();
        for (Order order : activeOrders(model)) {
            assertTrue("active order has no sequence seed=" + run.seed()
                            + " tick=" + tick,
                    order.hasAssignedSequence());
            assertTrue("active order sequence is ahead of allocator seed=" + run.seed()
                            + " tick=" + tick,
                    order.getSequence() <= currentState);
            assertTrue("duplicate active sequence seed=" + run.seed()
                            + " tick=" + tick,
                    sequences.add(order.getSequence()));
        }
    }

    private static List<Order> activeOrders(StockMarketModel model) {
        List<Order> orders = new java.util.ArrayList<>(model.getOrderBook().getBuyOrders());
        orders.addAll(model.getOrderBook().getSellOrders());
        return orders;
    }

    private record FormalRun(long seed, int horizon) { }
}
