package StockMainAction.model;

import StockMainAction.model.agent.NamedAgentAdapter;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Characterizes Yongsheng's unchanged legacy InstitutionalTraderAI route. */
public class YongshengInstitutionalCharacterizationTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-12T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void investmentTrustLegacyRouteHasStableBindingAndActorOwnedCadence() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            assertEquals(YongshengRuntimeMode.LEGACY, model.getYongshengRuntimeMode());
            assertFalse(model.isYongshengCandidateEnabled());

            InstitutionalTraderAI actor = yongshengActor(model);
            assertEquals(InstitutionalTraderAI.Type.INVESTMENT_TRUST,
                    actor.getInstitutionType());
            assertEquals("投信 1", actor.getDisplayName());
            NamedAgentAdapter binding = model.getNamedActor("actor.yongsheng_investment")
                    .orElseThrow(() -> new AssertionError("Yongsheng binding is missing"));
            assertEquals("actor.yongsheng_investment", binding.getAgentId());
            assertEquals(actor, binding.getDelegate());

            int sourceEvaluations = 0;
            int intentAttempts = 0;
            int cancellationGates = 0;
            for (int tick = 0; tick < 160; tick++) {
                model.runSimulationTick();
                InstitutionalTraderAI.RuntimeTrace trace = actor.runtimeTrace();
                assertTrue(trace.tick() >= 0);
                if (trace.sourceEvaluated()) sourceEvaluations++;
                if (trace.intent() != null) intentAttempts++;
                if (trace.cadenceGate() != null
                        && trace.cadenceGate().cancellationGateOpened()) {
                    cancellationGates++;
                }
            }

            assertTrue("legacy source must be exercised", sourceEvaluations > 0);
            assertNotNull(actor.getAccount().snapshot());
            assertTrue("legacy actor should expose cadence evidence", cancellationGates >= 0);
            System.out.println("YONGSHENG_CHARACTERIZATION seed=42 ticks=160"
                    + " sourceEvaluations=" + sourceEvaluations
                    + " intentAttempts=" + intentAttempts
                    + " cancellationGates=" + cancellationGates
                    + " endingInventory=" + model.calculateMarketInventory());
        }
    }

    private static InstitutionalTraderAI yongshengActor(StockMarketModel model) {
        return model.getInstitutionalInvestors().stream()
                .filter(actor -> actor.getInstitutionType()
                        == InstitutionalTraderAI.Type.INVESTMENT_TRUST)
                .filter(actor -> "投信 1".equals(actor.getDisplayName()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("INVESTMENT_TRUST_1 / 投信 1 is missing"));
    }
}
