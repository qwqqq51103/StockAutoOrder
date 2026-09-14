package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.agent.LaoWangRuntimeMode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

/** Actor-scoped rollback and isolation checks for Lao Wang V1. */
public class LaoWangRollbackTest {
    @Test
    public void candidateCanRollbackWithoutReplacingLegacyTruth() {
        Clock clock = Clock.fixed(Instant.parse("2026-09-12T00:00:00Z"), ZoneOffset.UTC);
        try (StockMarketModel model = new StockMarketModel(987654L, clock)) {
            RetailInvestorAI lao = model.getRetailInvestors().get(2);
            var account = lao.getAccount();
            var orderBook = model.getOrderBook();
            var actor = model.getNamedActor("actor.lao_wang").orElseThrow();

            assertEquals(LaoWangRuntimeMode.LEGACY, model.getLaoWangRuntimeMode());
            assertFalse(model.isLaoWangCandidateEnabled());
            assertEquals(6, model.getNamedActors().size());

            for (int tick = 0; tick < 30; tick++) model.runSimulationTick();

            model.setLaoWangCandidateEnabled(true);
            assertEquals(LaoWangRuntimeMode.CANDIDATE, model.getLaoWangRuntimeMode());
            assertTrue(model.isLaoWangCandidateEnabled());
            for (int tick = 0; tick < 120; tick++) model.runSimulationTick();
            assertTrue(model.getLaoWangRuntimeDiagnostics().sourceEvaluations() >= 1);

            model.setLaoWangCandidateEnabled(false);
            assertEquals(LaoWangRuntimeMode.LEGACY, model.getLaoWangRuntimeMode());
            assertFalse(model.isLaoWangCandidateEnabled());
            for (int tick = 0; tick < 30; tick++) model.runSimulationTick();

            assertSame(account, lao.getAccount());
            assertSame(orderBook, model.getOrderBook());
            assertSame(lao, actor.getDelegate());
            assertSame(account, actor.getAccount());
            assertFalse(model.isKevinGoalStrategyMigrationEnabled());
            assertEquals(BlackSharkRuntimeMode.LEGACY, model.getBlackSharkRuntimeMode());
            assertTrue(lao.getAccount().getAvailableFunds() >= 0.0);
            assertTrue(lao.getAccount().getStockInventory() >= 0);
        }
    }
}
