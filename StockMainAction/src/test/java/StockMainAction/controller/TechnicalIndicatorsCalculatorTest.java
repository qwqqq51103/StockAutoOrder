package StockMainAction.controller;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public class TechnicalIndicatorsCalculatorTest {
    @Test
    public void macdReturnsNullBeforeEnoughPriceData() {
        TechnicalIndicatorsCalculator calculator = new TechnicalIndicatorsCalculator();

        for (int i = 0; i < 20; i++) {
            calculator.updatePriceData(10.0 + i * 0.01, 10.1 + i * 0.01, 9.9 + i * 0.01);
        }

        assertNull(calculator.calculateMACD());
    }

    @Test
    public void macdProducesFiniteValuesAfterEnoughPriceData() {
        TechnicalIndicatorsCalculator calculator = new TechnicalIndicatorsCalculator();

        for (int i = 0; i < 60; i++) {
            double price = 10.0 + Math.sin(i / 5.0) * 0.2 + i * 0.01;
            calculator.updatePriceData(price, price + 0.1, price - 0.1);
        }

        double[] macd = calculator.calculateMACD();

        assertNotNull(macd);
        assertEquals(3, macd.length);
        assertTrue(Double.isFinite(macd[0]));
        assertTrue(Double.isFinite(macd[1]));
        assertTrue(Double.isFinite(macd[2]));
    }

    @Test
    public void invalidPriceDataIsIgnoredAndDoesNotPoisonMacd() {
        TechnicalIndicatorsCalculator calculator = new TechnicalIndicatorsCalculator();
        calculator.updatePriceData(Double.NaN, Double.NaN, Double.NaN);
        calculator.updatePriceData(-1.0, -1.0, -1.0);

        for (int i = 0; i < 60; i++) {
            double price = 10.0 + i * 0.02;
            calculator.updatePriceData(price, Double.NaN, Double.NaN);
        }

        double[] macd = calculator.calculateMACD();

        assertNotNull(macd);
        assertTrue(Double.isFinite(macd[0]));
        assertTrue(Double.isFinite(macd[1]));
        assertTrue(Double.isFinite(macd[2]));
    }

    @Test
    public void incrementalMacdMatchesFullHistoryCalculation() {
        TechnicalIndicatorsCalculator calculator = new TechnicalIndicatorsCalculator();
        List<Double> prices = new ArrayList<>();

        for (int i = 0; i < 200; i++) {
            double price = 20.0 + Math.sin(i / 7.0) * 0.7 + i * 0.015;
            prices.add(price);
            calculator.updatePriceData(price, price + 0.2, price - 0.2);
            if (prices.size() >= 35) {
                assertArrayEquals(referenceMacd(prices), calculator.calculateMACD(), 0.0000001);
            }
        }
    }

    @Test
    public void ringBufferRemainsFiniteAfterCapacityWraps() {
        TechnicalIndicatorsCalculator calculator = new TechnicalIndicatorsCalculator();
        for (int i = 0; i < 2_500; i++) {
            double price = 30.0 + Math.sin(i / 11.0);
            calculator.updatePriceData(price, price + 0.3, price - 0.3);
        }

        assertFinite(calculator.calculateMACD());
        assertFinite(calculator.calculateBollingerBands());
        assertFinite(calculator.calculateKDJ());
    }

    private static void assertFinite(double[] values) {
        assertNotNull(values);
        for (double value : values) assertTrue(Double.isFinite(value));
    }

    private static double[] referenceMacd(List<Double> prices) {
        double macdLine = ema(prices, 12) - ema(prices, 26);
        List<Double> history = new ArrayList<>();
        for (int size = 26; size <= prices.size(); size++) {
            List<Double> prefix = prices.subList(0, size);
            history.add(ema(prefix, 12) - ema(prefix, 26));
        }
        double signal = ema(history, 9);
        return new double[]{macdLine, signal, macdLine - signal};
    }

    private static double ema(List<Double> values, int period) {
        double sum = 0;
        for (int i = 0; i < period; i++) {
            sum += values.get(i);
        }
        double result = sum / period;
        double multiplier = 2.0 / (period + 1);
        for (int i = period; i < values.size(); i++) {
            result += (values.get(i) - result) * multiplier;
        }
        return result;
    }
}
