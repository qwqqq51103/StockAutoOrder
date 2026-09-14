package StockMainAction.model;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/** Verifies actor-scoped LEGACY/CANDIDATE rollback for Yongsheng. */
public class YongshengRollbackTest {
    @Test
    public void startupIsLegacyAndCandidateCanBeRevertedWithoutReplacingActor() {
        Clock clock = Clock.fixed(Instant.parse("2026-09-12T00:00:00Z"), ZoneOffset.UTC);
        try (StockMarketModel model = new StockMarketModel(20260912L, clock)) {
            InstitutionalTraderAI actor = yongshengActor(model);
            Object account = actor.getAccount();
            assertEquals(YongshengRuntimeMode.LEGACY, model.getYongshengRuntimeMode());
            assertFalse(model.isYongshengCandidateEnabled());

            model.setYongshengRuntimeMode(YongshengRuntimeMode.CANDIDATE);
            assertTrue(model.isYongshengCandidateEnabled());
            model.runSimulationTick();
            model.runSimulationTick();
            assertEquals("actor.yongsheng_investment",
                    model.getNamedActor("actor.yongsheng_investment").orElseThrow().getAgentId());
            assertSame(account, actor.getAccount());

            model.setYongshengRuntimeMode(YongshengRuntimeMode.LEGACY);
            assertFalse(model.isYongshengCandidateEnabled());
            model.runSimulationTick();
            assertSame(account, yongshengActor(model).getAccount());
            System.out.println("YONGSHENG_ROLLBACK result=PASS startup=LEGACY final=LEGACY");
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
