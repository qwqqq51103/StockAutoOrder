package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.agent.LaoWangRuntimeSupport;
import StockMainAction.model.agent.LaoWangRuntimeMode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.stream.Stream;
import org.junit.Test;

/** Controlled fixed-seed evidence for the second Retail named-agent route. */
public class LaoWangRuntimeParityTest {
    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-09-12T00:00:00Z"), ZoneOffset.UTC);
    private static final long[] SEEDS = {42L, 1001L, 20260911L, 987654L};
    private static final int TICKS = 500;

    @Test
    public void candidateReplayIsDeterministicAcrossRequiredSeeds() {
        for (long seed : SEEDS) {
            try (StockMarketModel first = candidate(seed);
                    StockMarketModel second = candidate(seed)) {
                assertLaoWangBinding(first);
                assertLaoWangBinding(second);
                for (int tick = 0; tick < TICKS; tick++) {
                    first.runSimulationTick();
                    second.runSimulationTick();
                    assertEquals("candidate replay drift at seed/tick " + seed + "/" + tick,
                            fingerprint(first), fingerprint(second));
                }

                assertEquals(TICKS, first.getLaoWangRuntime()
                        .tacticalPolicy().sourceEvaluationCount());
                assertEquals(0L, first.getLaoWangRuntime()
                        .tacticalPolicy().duplicateSourceEvaluationCount());
                assertEquals(first.getLaoWangRuntime().tacticalPolicy().sourceEvaluationCount(),
                        second.getLaoWangRuntime().tacticalPolicy().sourceEvaluationCount());
                assertFiniteAccount(first.getRetailInvestors().get(2));
                assertFiniteAccount(second.getRetailInvestors().get(2));
            }
        }
    }

    @Test
    public void candidateRecordsMeaningfulWaitSeparatelyFromHold() {
        try (StockMarketModel candidate = candidate(42L);
                StockMarketModel legacy = new StockMarketModel(42L, FIXED_CLOCK)) {
            for (int tick = 0; tick < 150; tick++) {
                candidate.runSimulationTick();
                legacy.runSimulationTick();
            }

            LaoWangRuntimeSupport.Snapshot evidence =
                    candidate.getLaoWangRuntimeDiagnostics();
            assertTrue(evidence.holdDecisions() > 0);
            assertTrue(evidence.waitDecisions() > 0);
            assertTrue(evidence.allowedDecisions() > 0);
            assertEquals(0L, evidence.riskOverrideDecisions());
            assertNotNull(evidence.lastDecision());
            assertTrue(evidence.lastDecision().goalAwarePath());
            assertEquals(LaoWangRuntimeMode.CANDIDATE,
                    candidate.getLaoWangRuntimeMode());
            assertFalse(legacy.isLaoWangCandidateEnabled());
            assertFiniteAccount(candidate.getRetailInvestors().get(2));
        }
    }

    private static StockMarketModel candidate(long seed) {
        StockMarketModel model = new StockMarketModel(seed, FIXED_CLOCK);
        model.setLaoWangCandidateEnabled(true);
        return model;
    }

    private static void assertLaoWangBinding(StockMarketModel model) {
        var actor = model.getNamedActor("actor.lao_wang").orElseThrow();
        assertEquals("actor.lao_wang", actor.getAgentId());
        assertEquals("RetailInvestor3", actor.getLegacyTraderId());
        assertSame(model.getRetailInvestors().get(2), actor.getDelegate());
        assertSame(model.getRetailInvestors().get(2).getAccount(),
                actor.getDelegate().getAccount());
        assertNotNull(model.getLaoWangRuntime());
        assertNotNull(model.getOrderBook());
    }

    private static void assertFiniteAccount(RetailInvestorAI actor) {
        assertTrue(actor.getAccount().getAvailableFunds() >= 0.0);
        assertTrue(actor.getAccount().getFrozenFunds() >= 0.0);
        assertTrue(actor.getAccount().getStockInventory() >= 0);
        assertTrue(actor.getAccount().getFrozenStocks() >= 0);
    }

    private static String fingerprint(StockMarketModel model) {
        StringBuilder value = new StringBuilder()
                .append(Double.doubleToLongBits(model.getStock().getPrice())).append('|')
                .append(model.getTransactionHistory().size()).append('|')
                .append(model.calculateMarketInventory()).append('|');
        model.getRetailInvestors().forEach(investor -> value.append(investor.getAccount().snapshot()).append(';'));
        model.getInstitutionalInvestors().forEach(investor -> value.append(investor.getAccount().snapshot()).append(';'));
        value.append(model.getMainForce().getAccount().snapshot()).append('|');
        Stream.concat(model.getOrderBook().getBuyOrders().stream(),
                        model.getOrderBook().getSellOrders().stream())
                .sorted(Comparator
                        .comparing((StockMainAction.model.core.Order order)
                                -> order.getTrader().getDisplayName())
                        .thenComparing(order -> order.getSide().name())
                        .thenComparingDouble(StockMainAction.model.core.Order::getPrice)
                        .thenComparingInt(StockMainAction.model.core.Order::getVolume)
                        .thenComparing(order -> order.getOrderType().name()))
                .forEach(order -> value.append(order.getTrader().getDisplayName())
                        .append(':').append(order.getSide()).append(':')
                        .append(order.getOrderType()).append(':').append(order.getPrice())
                        .append(':').append(order.getVolume()).append(';'));
        return value.toString();
    }
}
