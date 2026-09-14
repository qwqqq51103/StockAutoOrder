package StockMainAction.model;

import java.time.Clock;
import org.junit.Test;
import static org.junit.Assert.*;

public class InstitutionalLegacyCadenceAdapterTest {
    @Test
    public void cadenceUsesActorCooldownAndOwnedMaintenanceOnly() {
        try (StockMarketModel model = new StockMarketModel(7L, Clock.systemUTC())) {
            InstitutionalTraderAI actor = model.getInstitutionalInvestors().get(0);
            InstitutionalLegacyCadenceAdapter cadence = actor.legacyCadence();

            InstitutionalLegacyCadenceAdapter.Gate first = cadence.beforeSourceEvaluation();
            assertTrue(first.sourceAllowed());
            assertEquals(actor.cooldownValue(), first.cooldownAfterEntry());
            assertEquals(0, first.ownedOrdersAfterMaintenance().orderCount());

            InstitutionalDecision decision = actor.assessDecision(
                    model.createInstitutionalMarketSnapshot(actor),
                    model.getEventEffect(
                            StockMainAction.model.game.MarketEventDefinition.Role.FOREIGN,
                            actor.getDisplayName()));
            actor.applyDecisionOutcome(decision);
            if (actor.cooldownValue() > 0) {
                InstitutionalLegacyCadenceAdapter.Gate blocked = cadence.beforeSourceEvaluation();
                assertFalse(blocked.sourceAllowed());
                assertEquals("LEGACY_COOLDOWN", blocked.reasonCode());
            }
        }
    }
}
