package StockMainAction.view.trading;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.application.formal.FormalTradingViewSnapshot.CandleView;
import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingUtilities;
import org.junit.Test;

/** Presentation regression tests for complete OHLC dataset replacement. */
public class MarketChartPanelTest {
    @Test
    public void invalidSequenceDoesNotClearLastValidDataset() throws Exception {
        MarketChartPanel[] panel = new MarketChartPanel[1];
        SwingUtilities.invokeAndWait(() -> panel[0] = new MarketChartPanel());
        List<CandleView> valid = List.of(
                new CandleView(10, 100, 105, 99, 103, 20, true),
                new CandleView(11, 103, 108, 101, 106, 30, false));
        SwingUtilities.invokeAndWait(() -> assertTrue(panel[0].apply(valid)));
        assertEquals(2, panel[0].visibleCandleCount());

        List<CandleView> duplicate = List.of(
                valid.get(0), new CandleView(10, 103, 108, 101, 106, 30, false));
        SwingUtilities.invokeAndWait(() -> assertFalse(panel[0].apply(duplicate)));
        assertEquals(2, panel[0].visibleCandleCount());
    }

    @Test
    public void visibleWindowIsBoundedWithoutReconstructingHistory() throws Exception {
        List<CandleView> candles = new ArrayList<>();
        for (int bucket = 0; bucket < 300; bucket++) {
            candles.add(new CandleView(bucket, 100, 101, 99, 100.5, bucket, true));
        }
        MarketChartPanel[] panel = new MarketChartPanel[1];
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new MarketChartPanel();
            assertTrue(panel[0].apply(candles));
        });
        assertEquals(240, panel[0].visibleCandleCount());
    }

    @Test
    public void sparseSeriesUsesNonNegativeDisplayRangeAndKeepsCandleProjectionUntouched()
            throws Exception {
        List<CandleView> candles = new ArrayList<>(List.of(
                new CandleView(0, 100, 102, 99, 101, 12, true),
                new CandleView(1, 101, 103, 100, 102, 14, false)));
        List<Integer> originalBuckets = candles.stream().map(CandleView::bucket).toList();
        MarketChartPanel[] panel = new MarketChartPanel[1];
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new MarketChartPanel();
            assertTrue(panel[0].apply(candles, 102));
            assertTrue(panel[0].hasCurrentPriceMarker());
        });
        assertTrue(panel[0].domainLowerBoundForTest() >= 0.0);
        assertTrue(panel[0].domainUpperBoundForTest() > panel[0].domainLowerBoundForTest());
        assertEquals(0.45, panel[0].candleAutoWidthFactorForTest(), 0.0001);
        assertEquals(originalBuckets, candles.stream().map(CandleView::bucket).toList());
        assertEquals(100.0, candles.get(0).open(), 0.0);
        assertEquals(103.0, candles.get(1).high(), 0.0);
    }
}
