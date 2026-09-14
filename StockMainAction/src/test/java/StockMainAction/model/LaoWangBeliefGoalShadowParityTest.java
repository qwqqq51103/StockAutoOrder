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

/**
 * Phase2C.5 control-pair evidence: GOAL_SHADOW is observational and cannot
 * change actual market/account/order/price/RNG behavior.
 */
public class LaoWangBeliefGoalShadowParityTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-12T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void shadowPreservesActualBehaviorAndUpdatesBeliefOncePerTick() {
        long[] seeds = {42L, 1001L, 20260911L, 987654L};
        int[] horizons = {1_500, 1_500, 1_500, 5_000};
        for (int i = 0; i < seeds.length; i++) runPair(seeds[i], horizons[i]);
    }

    @Test
    public void shadowRollbackAndGoalAwareActivationAreExplicit() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_SHADOW);
            assertEquals(BeliefRuntimeMode.BELIEF_OFF, model.getLaoWangBeliefRuntimeMode());
            assertEquals(BeliefRuntimeMode.GOAL_SHADOW, model.getLaoWangBeliefRequestedMode());
            for (int i = 0; i < 20; i++) model.runSimulationTick();
            assertEquals(BeliefRuntimeMode.GOAL_SHADOW, model.getLaoWangBeliefRuntimeMode());
            assertTrue(model.getLaoWangBeliefDiagnostics().updateCount() >= 20);
            assertTrue(model.getLaoWangGoalShadowDiagnostics().evaluationCount() >= 20);

            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.OBSERVE_ONLY);
            assertEquals(BeliefRuntimeMode.GOAL_SHADOW, model.getLaoWangBeliefRuntimeMode());
            model.runSimulationTick();
            assertEquals(BeliefRuntimeMode.OBSERVE_ONLY, model.getLaoWangBeliefRuntimeMode());
            assertTrue(!model.getLaoWangGoalShadowDiagnostics().active());

            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE);
            assertEquals(BeliefRuntimeMode.OBSERVE_ONLY, model.getLaoWangBeliefRuntimeMode());
            assertEquals(BeliefRuntimeMode.GOAL_AWARE, model.getLaoWangBeliefRequestedMode());
            model.runSimulationTick();
            assertEquals(BeliefRuntimeMode.GOAL_AWARE, model.getLaoWangBeliefRuntimeMode());
            assertTrue(model.getLaoWangGoalAwareDiagnostics().evaluationCount() >= 1);
        }
    }

    private static void runPair(long seed, int ticks) {
        try (StockMarketModel control = new StockMarketModel(seed, CLOCK);
                StockMarketModel shadow = new StockMarketModel(seed, CLOCK)) {
            shadow.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_SHADOW);
            int initialInventory = control.calculateMarketInventory();
            for (int tick = 0; tick < ticks; tick++) {
                control.runSimulationTick();
                shadow.runSimulationTick();
                assertEquals("actual state drift under GOAL_SHADOW at " + seed + "/" + tick,
                        fingerprint(control), fingerprint(shadow));
                assertEquals(initialInventory, shadow.calculateMarketInventory());
            }
            assertEquals(ticks, shadow.getLaoWangBeliefDiagnostics().updateCount());
            assertEquals(0L, shadow.getLaoWangBeliefDiagnostics().duplicateUpdateCount());
            assertEquals(0L, shadow.getLaoWangGoalShadowDiagnostics().duplicateGoalEvaluationCount());
            assertTrue(shadow.getLaoWangBeliefDiagnostics().trace().size() <= 64);
            assertTrue(shadow.getLaoWangGoalShadowDiagnostics().trace().size() <= 128);
            assertTrue(shadow.getLaoWangGoalShadowDiagnostics().saturatedBuyingPressureSoleGoalDecision() == 0);
            assertTrue(shadow.getLaoWangGoalShadowDiagnostics().sameTickOppositeGoal() == 0);
            assertTrue(shadow.getLaoWangGoalShadowDiagnostics().retiredContribution() == 0);
            var belief = shadow.getLaoWangBeliefDiagnostics();
            var goal = shadow.getLaoWangGoalShadowDiagnostics();
            System.out.println("PHASE2C5_RUN|seed=" + seed + "|ticks=" + ticks
                    + "|actualParity=PASS|beliefUpdates=" + belief.updateCount()
                    + "|beliefDuplicates=" + belief.duplicateUpdateCount()
                    + "|goalEvaluations=" + goal.evaluationCount()
                    + "|goalDuplicates=" + goal.duplicateGoalEvaluationCount()
                    + "|ops=" + goal.operationCounts()
                    + "|create=" + goal.createDecisions()
                    + "|invalidate=" + goal.invalidateDecisions()
                    + "|pause=" + goal.pauseDecisions()
                    + "|resume=" + goal.resumeDecisions()
                    + "|conflict=" + goal.conflictCount()
                    + "|uncertainty=" + goal.uncertaintyCount()
                    + "|noGoal=" + goal.noGoalDecisions()
                    + "|zeroSaturatedSole=" + goal.saturatedBuyingPressureSoleGoalDecision()
                    + "|zeroLiquiditySafe=" + goal.liquidityUnknownTreatedSafe()
                    + "|zeroStaleSole=" + goal.staleSoleCreate() + "/" + goal.staleSoleInvalidate()
                    + "|zeroRetired=" + goal.retiredContribution()
                    + "|zeroSameTickOpposite=" + goal.sameTickOppositeGoal()
                    + "|trace=" + goal.trace().size());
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
