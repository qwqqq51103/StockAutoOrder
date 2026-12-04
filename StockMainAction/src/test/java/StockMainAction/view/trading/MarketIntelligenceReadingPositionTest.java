package StockMainAction.view.trading;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.intelligence.MarketSignal;
import StockMainAction.model.intelligence.MarketSignalBias;
import StockMainAction.model.intelligence.MarketSignalCondition;
import StockMainAction.model.intelligence.MarketSignalType;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.model.intelligence.SignalEvidence;
import StockMainAction.model.intelligence.SignalEvidenceQuality;
import StockMainAction.model.intelligence.SignalFreshness;
import StockMainAction.model.intelligence.SignalStrength;
import StockMainAction.model.intelligence.activity.ParticipantActivityBias;
import StockMainAction.model.intelligence.activity.ParticipantActivityEvidenceRef;
import StockMainAction.model.intelligence.activity.ParticipantActivityExplanationKey;
import StockMainAction.model.intelligence.activity.ParticipantActivitySignal;
import StockMainAction.model.intelligence.activity.ParticipantActivityType;
import StockMainAction.model.intelligence.activity.ParticipantActivityView;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Point;
import java.util.List;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import org.junit.Test;

/** Reading-position contract for ordinary Market Intelligence refreshes. */
public class MarketIntelligenceReadingPositionTest {
    @Test
    public void smallViewportTopRemainsAtTopWhenActivityAppears() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MarketIntelligencePanel panel = realizedPanel(new Dimension(420, 280));
            try {
                panel.apply(market(10), activities(10, 0));
                layoutAll(panel.getParent());
                JScrollPane scroll = panel.scrollPane();
                JViewport viewport = scroll.getViewport();
                assertTrue("small viewport must expose a scrollable view",
                        maxY(viewport) >= 261);
                viewport.setViewPosition(new Point(0, 0));

                panel.apply(market(11), activities(11, 1));
                layoutAll(panel.getParent());

                assertEquals(0, viewport.getViewPosition().y);
                assertEquals(scroll.getVerticalScrollBar().getMinimum(),
                        scroll.getVerticalScrollBar().getValue());
                assertEquals("refresh must not fabricate adjusting state",
                        false, scroll.getVerticalScrollBar().getValueIsAdjusting());
            } finally {
                panel.disposeTraceListeners();
            }
        });
    }

    @Test
    public void midPositionSurvivesActivityChurnAndContinuousRefresh() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MarketIntelligencePanel panel = realizedPanel(new Dimension(420, 280));
            try {
                JScrollPane scroll = panel.scrollPane();
                JViewport viewport = scroll.getViewport();
                panel.apply(market(20), activities(20, 1));
                layoutAll(panel.getParent());
                int selectedY = Math.min(261, maxY(viewport));
                viewport.setViewPosition(new Point(0, selectedY));
                Point expected = new Point(viewport.getViewPosition());
                Component view = viewport.getView();
                int componentCount = countComponents(view);
                int listenerCount = viewport.getChangeListeners().length;

                for (int refresh = 0; refresh < 1000; refresh++) {
                    int count = refresh % 4 == 0 ? 0 : refresh % 3 + 1;
                    long tick = 21L + refresh;
                    panel.apply(market(tick), activities(tick, count));
                    layoutAll(panel.getParent());
                    assertEquals("ordinary refresh must preserve reading position", expected,
                            viewport.getViewPosition());
                    assertEquals("component tree must remain bounded", componentCount,
                            countComponents(view));
                    assertEquals("viewport listeners must remain bounded", listenerCount,
                            viewport.getChangeListeners().length);
                }
            } finally {
                panel.disposeTraceListeners();
            }
        });
    }

    @Test
    public void contentShrinkClampsToNewLegalMaximumWithoutRestoringOldPosition()
            throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MarketIntelligencePanel panel = realizedPanel(new Dimension(420, 280));
            try {
                JScrollPane scroll = panel.scrollPane();
                JViewport viewport = scroll.getViewport();
                Component view = viewport.getView();
                panel.apply(market(30), activities(30, 1));
                layoutAll(panel.getParent());
                int oldMax = maxY(viewport);
                assertTrue(oldMax > 300);
                viewport.setViewPosition(new Point(0, oldMax));

                view.setPreferredSize(new Dimension(view.getWidth(),
                        viewport.getExtentSize().height + 80));
                view.revalidate();
                layoutAll(panel.getParent());
                int newMax = maxY(viewport);
                assertEquals(newMax, viewport.getViewPosition().y);
                assertTrue("shrunk content must reduce legal maximum", newMax < oldMax);

                view.setPreferredSize(new Dimension(view.getWidth(), oldMax
                        + viewport.getExtentSize().height + 1));
                view.revalidate();
                layoutAll(panel.getParent());
                assertEquals("growth must not restore old larger position", newMax,
                        viewport.getViewPosition().y);
            } finally {
                panel.disposeTraceListeners();
            }
        });
    }

    @Test
    public void largeViewportDoesNotMoveDuringRefresh() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MarketIntelligencePanel panel = realizedPanel(new Dimension(2440, 1440));
            try {
                JScrollPane scroll = panel.scrollPane();
                JViewport viewport = scroll.getViewport();
                panel.apply(market(40), activities(40, 1));
                layoutAll(panel.getParent());
                Point initial = new Point(viewport.getViewPosition());
                panel.apply(market(41), activities(41, 2));
                layoutAll(panel.getParent());
                assertEquals(initial, viewport.getViewPosition());
            } finally {
                panel.disposeTraceListeners();
            }
        });
    }

    @Test
    public void explicitScrollbarMovementWinsOverTheNextRefresh() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MarketIntelligencePanel panel = realizedPanel(new Dimension(420, 280));
            try {
                JScrollPane scroll = panel.scrollPane();
                JViewport viewport = scroll.getViewport();
                panel.apply(market(50), activities(50, 1));
                layoutAll(panel.getParent());
                int selectedY = Math.min(180, maxY(viewport));
                scroll.getVerticalScrollBar().setValueIsAdjusting(true);
                scroll.getVerticalScrollBar().setValue(selectedY);
                scroll.getVerticalScrollBar().setValueIsAdjusting(false);
                Point expected = new Point(viewport.getViewPosition());

                panel.apply(market(51), activities(51, 0));
                layoutAll(panel.getParent());

                assertEquals(expected, viewport.getViewPosition());
            } finally {
                panel.disposeTraceListeners();
            }
        });
    }

    private static MarketIntelligencePanel realizedPanel(Dimension size) {
        MarketIntelligencePanel panel = new MarketIntelligencePanel();
        panel.setResponsiveMode(TradingDesktopLayoutPolicy.Mode.MINIMUM);
        JPanel host = new JPanel(new BorderLayout());
        host.add(panel, BorderLayout.CENTER);
        host.setSize(size);
        layoutAll(host);
        return panel;
    }

    private static int maxY(JViewport viewport) {
        return Math.max(0, viewport.getViewSize().height - viewport.getExtentSize().height);
    }

    private static void layoutAll(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container childContainer) layoutAll(childContainer);
        }
    }

    private static int countComponents(Component component) {
        int result = 1;
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) result += countComponents(child);
        }
        return result;
    }

    private static PublicMarketIntelligenceView market(long tick) {
        MarketSignal signal = new MarketSignal(
                MarketSignalType.PRICE_TREND, tick, tick, tick, tick + 30,
                SignalFreshness.CURRENT, MarketSignalBias.UP,
                MarketSignalCondition.NORMAL, SignalStrength.MODERATE,
                SignalEvidenceQuality.HIGH,
                StockMainAction.model.intelligence.SignalExplanationKey.PRICE_RECENT_TREND,
                new SignalEvidence(tick, tick, 1));
        return new PublicMarketIntelligenceView(tick, "台積電", List.of(signal),
                List.of(signal), List.of(), List.of(), 1);
    }

    private static ParticipantActivityView activities(long tick, int count) {
        return new ParticipantActivityView(tick,
                count == 0 ? List.of() : List.of(activity(tick)),
                count == 0 ? List.of() : List.of(activity(tick)),
                List.of(), List.of(), count);
    }

    private static ParticipantActivitySignal activity(long tick) {
        return new ParticipantActivitySignal(
                ParticipantActivityType.LARGE_CAPITAL_ACTIVITY,
                ParticipantActivityBias.BUY_SIDE, SignalStrength.STRONG,
                SignalEvidenceQuality.HIGH,
                StockMainAction.model.intelligence.activity.ParticipantAttributionLevel.UNKNOWN,
                tick, tick, tick + 30, SignalFreshness.CURRENT,
                List.of(new ParticipantActivityEvidenceRef(
                        MarketSignalType.PRICE_TREND, tick, MarketSignalBias.UP,
                        MarketSignalCondition.NORMAL, SignalStrength.STRONG,
                        SignalEvidenceQuality.HIGH)),
                ParticipantActivityExplanationKey.LARGE_CAPITAL_PUBLIC_PRESSURE);
    }
}
