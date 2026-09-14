package StockMainAction;

import org.junit.Test;

import static org.junit.Assert.assertNull;

public class StockMarketSimulationProjectRootTest {
    @Test
    public void invalidExplicitProjectRootFallsBackToUnavailable() {
        String previous = System.getProperty("pdcc.project.root");
        try {
            System.setProperty("pdcc.project.root", "invalid\u0000path");
            assertNull(StockMarketSimulation.resolveProjectRoot());
        } finally {
            if (previous == null) System.clearProperty("pdcc.project.root");
            else System.setProperty("pdcc.project.root", previous);
        }
    }
}
