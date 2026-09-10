package StockMainAction.model;

import java.time.Clock;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.Test;
import static org.junit.Assert.*;

public class InstitutionalTraderIntegrationTest {
    @Test public void initializesUniqueNamedThreeInstitutionTypesAndPreservesInventory() {
        try (StockMarketModel model = new StockMarketModel(20260910L, Clock.systemUTC())) {
            assertEquals(7, model.getInstitutionalInvestors().size());
            Set<String> names = model.getInstitutionalInvestors().stream()
                    .map(InstitutionalTraderAI::getDisplayName).collect(Collectors.toSet());
            assertEquals(7, names.size());
            assertTrue(names.stream().anyMatch(n -> n.startsWith("外資")));
            assertTrue(names.stream().anyMatch(n -> n.startsWith("投信")));
            assertTrue(names.stream().anyMatch(n -> n.startsWith("自營商")));
            int initialInventory = model.calculateMarketInventory();
            for (int i = 0; i < 1000; i++) model.runSimulationTick();
            assertEquals(initialInventory, model.calculateMarketInventory());
            model.getInstitutionalInvestors().forEach(investor -> {
                assertTrue(investor.getAccount().getAvailableFunds() >= 0);
                assertTrue(investor.getAccount().getStockInventory() >= 0);
            });
        }
    }
}
