package StockMainAction.model;

import StockMainAction.model.agent.KevinGoalStrategyMode;
import StockMainAction.model.core.Order;
import java.time.Clock;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class StockMarketModelKevinGoalModeTest {
    @Test
    public void exposesThreeRollbackSafeKevinModesWithoutChangingActorIdentity() {
        try (StockMarketModel model = new StockMarketModel(45L, Clock.systemUTC())) {
            assertEquals(KevinGoalStrategyMode.LEGACY, model.getKevinGoalStrategyMode());
            assertFalse(model.isKevinGoalStrategyMigrationEnabled());

            model.setKevinGoalStrategyMode(KevinGoalStrategyMode.PHASE2B_COMPATIBILITY);
            assertEquals(KevinGoalStrategyMode.PHASE2B_COMPATIBILITY,
                    model.getKevinGoalStrategyMode());
            assertTrue(model.isKevinGoalStrategyMigrationEnabled());
            model.runSimulationTick();
            assertEquals(KevinGoalStrategyMode.PHASE2B_COMPATIBILITY,
                    model.getKevinGoalCoordinator().orElseThrow().strategyMode());

            model.setKevinGoalStrategyMode(KevinGoalStrategyMode.PHASE2B2_GOAL_AWARE);
            assertEquals(KevinGoalStrategyMode.PHASE2B2_GOAL_AWARE,
                    model.getKevinGoalStrategyMode());
            model.runSimulationTick();
            assertEquals(KevinGoalStrategyMode.PHASE2B2_GOAL_AWARE,
                    model.getKevinGoalCoordinator().orElseThrow().strategyMode());
            assertTrue(model.getNamedActor("actor.kevin").orElseThrow().getDelegate()
                    == model.getRetailInvestors().get(3));

            model.setKevinGoalStrategyMode(KevinGoalStrategyMode.LEGACY);
            assertFalse(model.isKevinGoalStrategyMigrationEnabled());
        }
    }

    @Test
    public void goalAwareShortSoakPreservesInventoryAccountAndOrderBoundaries() {
        try (StockMarketModel model = new StockMarketModel(46L, Clock.systemUTC())) {
            model.setKevinGoalStrategyMode(KevinGoalStrategyMode.PHASE2B2_GOAL_AWARE);
            int initialInventory = model.calculateMarketInventory();
            for (int tick = 0; tick < 200; tick++) model.runSimulationTick();

            assertEquals(initialInventory, model.calculateMarketInventory());
            model.getRetailInvestors().forEach(investor -> {
                var account = investor.getAccount().snapshot();
                assertTrue(account.availableCashCents() >= 0);
                assertTrue(account.frozenCashCents() >= 0);
                assertTrue(account.availableStocks() >= 0);
                assertTrue(account.frozenStocks() >= 0);
            });
            for (Order order : model.getOrderBook().getBuyOrders()) assertValidOpenOrder(order);
            for (Order order : model.getOrderBook().getSellOrders()) assertValidOpenOrder(order);

            var diagnostics = model.getKevinGoalDiagnostics();
            assertTrue(diagnostics.strategyCycles() <= 200);
            assertTrue(diagnostics.waitDecisions() >= 0);
            assertTrue(diagnostics.allowedIntents() <= diagnostics.allowedProposals());
        }
    }

    @Test
    public void careerKevinDiagnosticsRejectsBeforeReadingOrMutatingOwnerState() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(
                4_720L, Clock.systemUTC())) {
            try {
                model.getKevinGoalDiagnostics();
                fail("Career must not expose Kevin runtime diagnostics");
            } catch (IllegalStateException expected) {
                // Career rejects the diagnostic seam before its runtime mutation.
            }
        }
    }

    private static void assertValidOpenOrder(Order order) {
        assertNotNull(order);
        assertTrue(order.getVolume() > 0);
        if (order.getOrderType() == StockMainAction.model.core.OrderType.LIMIT
                || order.getOrderType() == StockMainAction.model.core.OrderType.FOK) {
            assertTrue(Double.isFinite(order.getPrice()));
            assertTrue(order.getPrice() > 0.0);
        }
    }
}
