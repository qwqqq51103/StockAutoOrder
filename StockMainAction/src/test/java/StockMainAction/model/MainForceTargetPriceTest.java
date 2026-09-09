package StockMainAction.model;

import static org.junit.Assert.assertEquals;

import java.lang.reflect.Field;
import org.junit.Test;

public class MainForceTargetPriceTest {

    @Test
    public void targetPriceUsesCurrentRelativeMarketVolatility() throws Exception {
        StockMarketModel model = new StockMarketModel();
        MainForceStrategyWithOrderBook mainForce = model.getMainForce();
        setAverageCostPrice(mainForce, 100.0);

        model.getMarketAnalyzer().addPrice(10.0);
        model.getMarketAnalyzer().addPrice(14.0);
        model.getStock().setPrice(14.0);

        assertEquals(100.0 * (1.5 + 0.5 * (2.0 / 14.0)),
                mainForce.calculateTargetPrice(), 0.0001);

        model.getMarketAnalyzer().addPrice(14.0);
        assertEquals(150.0, mainForce.calculateTargetPrice(), 0.0001);
    }

    private static void setAverageCostPrice(MainForceStrategyWithOrderBook mainForce, double value)
            throws Exception {
        Field field = MainForceStrategyWithOrderBook.class.getDeclaredField("averageCostPrice");
        field.setAccessible(true);
        field.setDouble(mainForce, value);
    }
}
