package StockMainAction.view.trading;

import StockMainAction.application.formal.FormalTradingViewSnapshot;
import StockMainAction.view.formal.FormalTradingUiFormatter;
import StockMainAction.view.ui.UiPresentationSupport;
import StockMainAction.view.ui.UiTokens;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.plot.CombinedDomainXYPlot;
import org.jfree.chart.plot.ValueMarker;
import org.jfree.chart.plot.XYPlot;
import org.jfree.chart.renderer.xy.CandlestickRenderer;
import org.jfree.chart.renderer.xy.XYBarRenderer;
import org.jfree.chart.ui.RectangleAnchor;
import org.jfree.chart.ui.TextAnchor;
import org.jfree.data.xy.DefaultOHLCDataset;
import org.jfree.data.xy.OHLCDataItem;
import org.jfree.data.xy.XYBarDataset;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;

/**
 * Detached OHLC/volume presentation. The panel never owns candle history;
 * every update builds complete replacement datasets from one immutable view.
 */
public final class MarketChartPanel extends JPanel {
    private static final int MAX_VISIBLE_CANDLES = 240;
    private static final double CANDLE_WIDTH_FACTOR = 0.45;
    private static final double CANDLE_WIDTH_GAP = 0.20;

    private final JFreeChart chart;
    private final ChartPanel chartPanel;
    private final NumberAxis domainAxis;
    private final XYPlot candlePlot;
    private final XYPlot volumePlot;
    private final JLabel heading = new JLabel("價格走勢", SwingConstants.LEFT);
    private ValueMarker currentPriceMarker;

    public MarketChartPanel() {
        setName("market-chart");
        setLayout(new BorderLayout(0, 4));
        setBorder(BorderFactory.createEmptyBorder());
        heading.setFont(UiTokens.SECTION_FONT);
        add(heading, BorderLayout.NORTH);

        domainAxis = new NumberAxis();
        domainAxis.setAutoRangeIncludesZero(false);
        domainAxis.setAutoRange(false);
        domainAxis.setTickLabelsVisible(false);
        domainAxis.setTickMarksVisible(false);
        domainAxis.setRange(0.0, 1.0);
        NumberAxis priceAxis = new NumberAxis("價格");
        priceAxis.setAutoRangeIncludesZero(false);
        CandlestickRenderer candleRenderer = new CandlestickRenderer();
        candleRenderer.setAutoWidthMethod(CandlestickRenderer.WIDTHMETHOD_AVERAGE);
        candleRenderer.setAutoWidthFactor(CANDLE_WIDTH_FACTOR);
        candleRenderer.setAutoWidthGap(CANDLE_WIDTH_GAP);
        candleRenderer.setUseOutlinePaint(false);
        candleRenderer.setDrawVolume(false);
        candlePlot = new XYPlot(emptyOhlc(), null, priceAxis, candleRenderer);
        candlePlot.setDomainGridlinesVisible(false);

        NumberAxis volumeAxis = new NumberAxis("成交量");
        volumeAxis.setAutoRangeIncludesZero(true);
        XYBarRenderer volumeRenderer = new XYBarRenderer();
        volumeRenderer.setShadowVisible(false);
        volumeRenderer.setDrawBarOutline(false);
        volumePlot = new XYPlot(emptyVolume(), null, volumeAxis, volumeRenderer);
        volumePlot.setDomainGridlinesVisible(false);

        CombinedDomainXYPlot combined = new CombinedDomainXYPlot(domainAxis);
        combined.setGap(6.0);
        combined.add(candlePlot, 4);
        combined.add(volumePlot, 1);
        chart = new JFreeChart(null, JFreeChart.DEFAULT_TITLE_FONT, combined, false);
        chartPanel = new ChartPanel(chart);
        chartPanel.setName("market-chart-canvas");
        chartPanel.setMouseWheelEnabled(true);
        chartPanel.setPreferredSize(new Dimension(760, 480));
        add(chartPanel, BorderLayout.CENTER);
        applyPalette();
    }

    /** Replaces datasets without a current-price marker. */
    public boolean apply(List<FormalTradingViewSnapshot.CandleView> candles) {
        return apply(candles, Double.NaN);
    }

    /** Replaces datasets and marks the public current price on the price plot. */
    public boolean apply(List<FormalTradingViewSnapshot.CandleView> candles,
            double currentPrice) {
        List<FormalTradingViewSnapshot.CandleView> visible = bounded(candles);
        DatasetPair replacement;
        try {
            replacement = buildDatasets(visible);
        } catch (IllegalArgumentException invalidProjection) {
            return false;
        }

        candlePlot.setNotify(false);
        volumePlot.setNotify(false);
        try {
            candlePlot.setDataset(replacement.ohlc());
            volumePlot.setDataset(replacement.volume());
            updateDomainRange(visible);
            updateCurrentPriceMarker(currentPrice);
        } finally {
            volumePlot.setNotify(true);
            candlePlot.setNotify(true);
        }
        chartPanel.repaint();
        return true;
    }

    public int visibleCandleCount() {
        if (candlePlot.getDataset() instanceof DefaultOHLCDataset dataset) {
            return dataset.getItemCount(0);
        }
        return 0;
    }

    public boolean hasCurrentPriceMarker() {
        return currentPriceMarker != null;
    }

    double domainLowerBoundForTest() {
        return domainAxis.getLowerBound();
    }

    double domainUpperBoundForTest() {
        return domainAxis.getUpperBound();
    }

    double candleAutoWidthFactorForTest() {
        return candlePlot.getRenderer() instanceof CandlestickRenderer renderer
                ? renderer.getAutoWidthFactor() : Double.NaN;
    }

    public void clear() {
        apply(List.of(), Double.NaN);
    }

    public void applyPalette() {
        UiTokens.Palette palette = UiTokens.currentPalette();
        UiPresentationSupport.applyTree(this, palette);
        setBackground(palette.panel());
        heading.setForeground(palette.text());
        chart.setBackgroundPaint(palette.surface());
        chartPanel.setBackground(palette.panel());
        candlePlot.setBackgroundPaint(palette.panel());
        volumePlot.setBackgroundPaint(palette.panel());
        candlePlot.setDomainGridlinePaint(palette.border());
        candlePlot.setRangeGridlinePaint(palette.border());
        volumePlot.setDomainGridlinePaint(palette.border());
        volumePlot.setRangeGridlinePaint(palette.border());
        if (candlePlot.getRenderer() instanceof CandlestickRenderer renderer) {
            renderer.setUpPaint(UiTokens.MARKET_UP);
            renderer.setDownPaint(UiTokens.MARKET_DOWN);
        }
        if (volumePlot.getRenderer() instanceof XYBarRenderer renderer) {
            renderer.setSeriesPaint(0, UiTokens.INFO);
        }
    }

    private void updateDomainRange(List<FormalTradingViewSnapshot.CandleView> candles) {
        if (candles.isEmpty()) {
            domainAxis.setRange(0.0, 1.0);
            return;
        }
        double first = candles.get(0).bucket();
        double last = candles.get(candles.size() - 1).bucket();
        double padding = candles.size() == 1 ? 0.75 : 0.5;
        domainAxis.setRange(Math.max(0.0, first - padding), Math.max(1.0, last + padding));
    }

    private void updateCurrentPriceMarker(double currentPrice) {
        candlePlot.clearRangeMarkers();
        currentPriceMarker = null;
        if (!Double.isFinite(currentPrice) || currentPrice <= 0) return;
        ValueMarker marker = new ValueMarker(currentPrice, UiTokens.INFO,
                new BasicStroke(1.2f));
        marker.setLabel("現價 " + FormalTradingUiFormatter.price(currentPrice));
        marker.setLabelAnchor(RectangleAnchor.TOP_RIGHT);
        marker.setLabelTextAnchor(TextAnchor.BOTTOM_RIGHT);
        candlePlot.addRangeMarker(marker);
        currentPriceMarker = marker;
    }

    private static List<FormalTradingViewSnapshot.CandleView> bounded(
            List<FormalTradingViewSnapshot.CandleView> candles) {
        if (candles == null || candles.isEmpty()) return List.of();
        int start = Math.max(0, candles.size() - MAX_VISIBLE_CANDLES);
        return List.copyOf(candles.subList(start, candles.size()));
    }

    private static DatasetPair buildDatasets(List<FormalTradingViewSnapshot.CandleView> candles) {
        List<OHLCDataItem> items = new ArrayList<>(candles.size());
        XYSeries volume = new XYSeries("成交量");
        int previousBucket = -1;
        for (FormalTradingViewSnapshot.CandleView candle : candles) {
            if (candle.bucket() <= previousBucket
                    || !validOhlc(candle) || candle.volume() < 0) {
                throw new IllegalArgumentException("invalid candle presentation sequence");
            }
            previousBucket = candle.bucket();
            items.add(new OHLCDataItem(new Date(candle.bucket()), candle.open(), candle.high(),
                    candle.low(), candle.close(), candle.volume()));
            volume.add(candle.bucket(), candle.volume());
        }
        return new DatasetPair(new DefaultOHLCDataset("OHLC", items.toArray(OHLCDataItem[]::new)),
                new XYBarDataset(new XYSeriesCollection(volume), 0.8));
    }

    private static boolean validOhlc(FormalTradingViewSnapshot.CandleView candle) {
        return Double.isFinite(candle.open()) && candle.open() > 0
                && Double.isFinite(candle.high()) && candle.high() >= candle.open()
                && candle.high() >= candle.close()
                && Double.isFinite(candle.low()) && candle.low() > 0
                && candle.low() <= candle.open() && candle.low() <= candle.close()
                && Double.isFinite(candle.close()) && candle.close() > 0;
    }

    private static DefaultOHLCDataset emptyOhlc() {
        return new DefaultOHLCDataset("OHLC", new OHLCDataItem[0]);
    }

    private static XYBarDataset emptyVolume() {
        return new XYBarDataset(new XYSeriesCollection(new XYSeries("成交量")), 0.8);
    }

    private record DatasetPair(DefaultOHLCDataset ohlc, XYBarDataset volume) { }
}
