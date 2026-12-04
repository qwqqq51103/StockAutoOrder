package StockMainAction.view.trading;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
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
import StockMainAction.view.formal.MarketIntelligencePresentationModel;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import org.junit.Test;

/** Geometry and disclosure regression for the responsive intelligence surface. */
public class MarketIntelligenceResponsivePanelTest {
    @Test
    public void responsiveModesKeepMeaningBoundedAndUsable() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MarketIntelligencePanel panel = new MarketIntelligencePanel();
            panel.apply(market(), activities());
            String headline = null;
            for (TradingDesktopLayoutPolicy.Mode mode : TradingDesktopLayoutPolicy.Mode.values()) {
                panel.setResponsiveMode(mode);
                panel.setSize(mode == TradingDesktopLayoutPolicy.Mode.MINIMUM
                        ? new Dimension(420, 280) : new Dimension(820, 420));
                layoutAll(panel);

                MarketIntelligencePresentationModel presentation = panel.presentation();
                assertEquals(mode, panel.responsiveMode());
                assertEquals(8, panel.statusTileCount());
                assertTrue(panel.primaryActivityCount() > 0);
                assertTrue(panel.recentChangeCount() > 0);
                if (headline == null) headline = presentation.overview().headline();
                assertEquals("same public input must keep the same market meaning",
                        headline, presentation.overview().headline());

                JComponent overview = find(panel, "market-intelligence-overview");
                JComponent activity = find(panel, "market-activity-card");
                JScrollPane scroll = (JScrollPane) find(panel, "market-intelligence-scroll");
                assertTrue("overview must remain visible in " + mode,
                        overview != null && overview.getWidth() > 0 && overview.getHeight() > 0);
                assertTrue("activity card must remain visible in " + mode,
                        activity != null && activity.getWidth() > 0 && activity.getHeight() > 0);
                assertTrue("activity card must contain its fixed evidence row in " + mode
                        + ", actual=" + activity.getHeight()
                        + ", preferred=" + activity.getPreferredSize().height,
                        activity.getHeight() >= activity.getPreferredSize().height);
                assertEquals(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER,
                        scroll.getHorizontalScrollBarPolicy());
                int expectedEvidence = switch (mode) {
                    case FULL -> 4;
                    case COMPACT -> 3;
                    case MINIMUM -> 2;
                };
                assertTrue("evidence disclosure must be bounded in " + mode,
                        count(panel, "market-evidence-chip") <= expectedEvidence);
                assertFalse("private actor names must not reach the panel",
                        panel.renderedText().contains("Kevin")
                                || panel.renderedText().contains("Black Shark")
                                || panel.renderedText().contains("老王"));
            }
            panel.clear();
            assertTrue(panel.renderedText().isEmpty());
        });
    }

    private static PublicMarketIntelligenceView market() {
        List<MarketSignal> signals = List.of(
                signal(MarketSignalType.PRICE_TREND, MarketSignalBias.UP),
                signal(MarketSignalType.VOLATILITY_CONDITION, MarketSignalBias.NEUTRAL),
                signal(MarketSignalType.VOLUME_SURGE, MarketSignalBias.UP),
                signal(MarketSignalType.TRADE_FLOW_PRESSURE, MarketSignalBias.BUY_PRESSURE),
                signal(MarketSignalType.ORDER_BOOK_IMBALANCE, MarketSignalBias.BUY_PRESSURE),
                signal(MarketSignalType.SPREAD_CONDITION, MarketSignalBias.NEUTRAL),
                signal(MarketSignalType.LIQUIDITY_THINNESS, MarketSignalBias.SELL_PRESSURE),
                signal(MarketSignalType.LARGE_TRADE_ACTIVITY, MarketSignalBias.UP));
        return new PublicMarketIntelligenceView(10, "台積電", signals,
                signals, List.of(), List.of(), signals.size());
    }

    private static ParticipantActivityView activities() {
        ParticipantActivitySignal signal = new ParticipantActivitySignal(
                ParticipantActivityType.LARGE_CAPITAL_ACTIVITY,
                ParticipantActivityBias.BUY_SIDE,
                SignalStrength.STRONG,
                SignalEvidenceQuality.HIGH,
                StockMainAction.model.intelligence.activity.ParticipantAttributionLevel.UNKNOWN,
                10, 10, 30, SignalFreshness.CURRENT,
                List.of(
                        evidence(MarketSignalType.PRICE_TREND, MarketSignalBias.UP),
                        evidence(MarketSignalType.VOLUME_SURGE, MarketSignalBias.UP),
                        evidence(MarketSignalType.TRADE_FLOW_PRESSURE, MarketSignalBias.BUY_PRESSURE),
                        evidence(MarketSignalType.ORDER_BOOK_IMBALANCE, MarketSignalBias.BUY_PRESSURE),
                        evidence(MarketSignalType.LARGE_TRADE_ACTIVITY, MarketSignalBias.UP)),
                ParticipantActivityExplanationKey.LARGE_CAPITAL_PUBLIC_PRESSURE);
        return new ParticipantActivityView(10, List.of(signal), List.of(signal),
                List.of(), List.of(), 5);
    }

    private static ParticipantActivityEvidenceRef evidence(
            MarketSignalType type, MarketSignalBias bias) {
        return new ParticipantActivityEvidenceRef(type, 10, bias,
                MarketSignalCondition.NORMAL, SignalStrength.STRONG,
                SignalEvidenceQuality.HIGH);
    }

    private static MarketSignal signal(MarketSignalType type, MarketSignalBias bias) {
        return new MarketSignal(type, 10, 10, 10, 30, SignalFreshness.CURRENT, bias,
                MarketSignalCondition.NORMAL, SignalStrength.MODERATE,
                SignalEvidenceQuality.HIGH,
                switch (type) {
                    case PRICE_TREND -> StockMainAction.model.intelligence.SignalExplanationKey.PRICE_RECENT_TREND;
                    case VOLATILITY_CONDITION -> StockMainAction.model.intelligence.SignalExplanationKey.VOLATILITY_RELATIVE_BASELINE;
                    case VOLUME_SURGE -> StockMainAction.model.intelligence.SignalExplanationKey.VOLUME_RELATIVE_BASELINE;
                    case TRADE_FLOW_PRESSURE -> StockMainAction.model.intelligence.SignalExplanationKey.TRADE_FLOW_AGGREGATE;
                    case ORDER_BOOK_IMBALANCE -> StockMainAction.model.intelligence.SignalExplanationKey.ORDER_BOOK_VISIBLE_DEPTH;
                    case SPREAD_CONDITION -> StockMainAction.model.intelligence.SignalExplanationKey.SPREAD_IN_TICKS;
                    case LIQUIDITY_THINNESS -> StockMainAction.model.intelligence.SignalExplanationKey.LIQUIDITY_RELATIVE_BASELINE;
                    case LARGE_TRADE_ACTIVITY -> StockMainAction.model.intelligence.SignalExplanationKey.LARGE_TRADE_RELATIVE_BASELINE;
                }, new SignalEvidence(10, 10, 20));
    }

    private static JComponent find(Component root, String name) {
        if (root instanceof JComponent component && name.equals(component.getName())) return component;
        if (root instanceof Container container) {
            for (Component child : container.getComponents()) {
                JComponent result = find(child, name);
                if (result != null) return result;
            }
        }
        return null;
    }

    private static int count(Component root, String name) {
        int result = name.equals(root.getName()) ? 1 : 0;
        if (root instanceof Container container) {
            for (Component child : container.getComponents()) result += count(child, name);
        }
        return result;
    }

    private static void layoutAll(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container childContainer) layoutAll(childContainer);
        }
    }
}
