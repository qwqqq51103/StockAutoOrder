package StockMainAction.model;

import java.time.Clock;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class StockMarketModelKevinGoalIntegrationTest {
    @Test
    public void featureIsOffAndKevinReusesThePhaseOneActor() {
        try (StockMarketModel model = new StockMarketModel(42L, Clock.systemUTC())) {
            assertFalse(model.isKevinGoalStrategyMigrationEnabled());
            assertNotNull(model.getKevinGoalCoordinator().orElse(null));
            assertSame(model.getRetailInvestors().get(3),
                    model.getNamedActor("actor.kevin").orElseThrow().getDelegate());
            assertEquals(0L, model.getKevinGoalCoordinator().orElseThrow().decisionCycleCount());
        }
    }

    @Test
    public void enabledFeatureRunsExactlyOneKevinStrategyCyclePerTick() {
        try (StockMarketModel model = new StockMarketModel(43L, Clock.systemUTC())) {
            model.setKevinGoalStrategyMigrationEnabled(true);
            model.runSimulationTick();

            var coordinator = model.getKevinGoalCoordinator().orElseThrow();
            assertEquals(1L, coordinator.decisionCycleCount());
            assertTrue(coordinator.currentGoal().isPresent());
        }
    }

    @Test
    public void enabledFeatureShortSoakPreservesAccountInvariants() {
        try (StockMarketModel model = new StockMarketModel(44L, Clock.systemUTC())) {
            model.setKevinGoalStrategyMigrationEnabled(true);
            for (int tick = 0; tick < 200; tick++) model.runSimulationTick();

            model.getRetailInvestors().forEach(investor -> {
                var account = investor.getAccount().snapshot();
                assertTrue(account.availableCashCents() >= 0);
                assertTrue(account.frozenCashCents() >= 0);
                assertTrue(account.availableStocks() >= 0);
                assertTrue(account.frozenStocks() >= 0);
            });
            assertTrue(model.getKevinGoalCoordinator().orElseThrow().decisionCycleCount() <= 200L);
        }
    }
}
