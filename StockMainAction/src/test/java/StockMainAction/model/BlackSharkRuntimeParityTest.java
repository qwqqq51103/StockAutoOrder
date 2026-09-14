package StockMainAction.model;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;
import static org.junit.Assert.*;

public class BlackSharkRuntimeParityTest {
    @Test
    public void candidateUsesTheSameWorldAndAccountTruthForAControlledSlice() {
        Clock clock = Clock.fixed(Instant.parse("2026-09-12T00:00:00Z"), ZoneOffset.UTC);
        try (StockMarketModel legacy = new StockMarketModel(20260912L, clock);
                StockMarketModel candidate = new StockMarketModel(20260912L, clock)) {
            candidate.setBlackSharkRuntimeMode(BlackSharkRuntimeMode.CANDIDATE);
            for (int tick = 0; tick < 120; tick++) {
                legacy.runSimulationTick();
                candidate.runSimulationTick();
                assertEquals(legacy.getStock().getPrice(), candidate.getStock().getPrice(), 0.0);
                assertEquals(legacy.getTransactionHistory().size(),
                        candidate.getTransactionHistory().size());
                assertEquals(legacy.getInstitutionalInvestors().get(0).getAccount().snapshot(),
                        candidate.getInstitutionalInvestors().get(0).getAccount().snapshot());
            }
            assertTrue(candidate.getBlackSharkRuntimeDiagnostics().sourceEvaluations() > 0);
            assertEquals(legacy.calculateMarketInventory(), candidate.calculateMarketInventory());
        }
    }
}
