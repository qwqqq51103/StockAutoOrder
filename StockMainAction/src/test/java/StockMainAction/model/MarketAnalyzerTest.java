package StockMainAction.model;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class MarketAnalyzerTest {
    @Test
    public void trendHistoryDoesNotChangeConfiguredSmaWindow() {
        MarketAnalyzer analyzer = new MarketAnalyzer(2);
        for (int price = 1; price <= 20; price++) {
            analyzer.addPrice(price);
        }

        assertEquals(19.5, analyzer.calculateSMA(), 0.0001);
        assertEquals(0.5, analyzer.calculateVolatility(), 0.0001);
        assertTrue(analyzer.getTrendUsingMA() > 0);
    }

    @Test(expected = IllegalArgumentException.class)
    public void smaPeriodMustBePositive() {
        new MarketAnalyzer(0);
    }
}
