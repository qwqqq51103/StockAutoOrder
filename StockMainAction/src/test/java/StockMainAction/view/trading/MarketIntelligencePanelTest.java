package StockMainAction.view.trading;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.application.intelligence.PlayerPublicAttribution;
import StockMainAction.application.intelligence.PlayerPublicDirection;
import StockMainAction.application.intelligence.PlayerPublicTransitionCursor;
import StockMainAction.application.intelligence.PlayerPublicTransitionHistoryView;
import StockMainAction.application.intelligence.PlayerPublicTransitionKind;
import StockMainAction.application.intelligence.PlayerPublicTransitionLayer;
import StockMainAction.application.intelligence.PlayerPublicTransitionRecord;
import StockMainAction.model.intelligence.MarketSignal;
import StockMainAction.model.intelligence.MarketSignalBias;
import StockMainAction.model.intelligence.MarketSignalCondition;
import StockMainAction.model.intelligence.MarketSignalType;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.model.intelligence.SignalEvidence;
import StockMainAction.model.intelligence.SignalEvidenceQuality;
import StockMainAction.model.intelligence.SignalFreshness;
import StockMainAction.model.intelligence.SignalExplanationKey;
import StockMainAction.model.intelligence.SignalStrength;
import StockMainAction.model.intelligence.activity.ParticipantActivityView;
import java.util.List;
import javax.swing.SwingUtilities;
import org.junit.Test;

public class MarketIntelligencePanelTest {
    @Test
    public void panelSupportsLoadingEmptyAndBoundedPublicStates() throws Exception {
        MarketIntelligencePanel[] panel = new MarketIntelligencePanel[1];
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new MarketIntelligencePanel();
            assertTrue(panel[0].renderedText().isEmpty());
            panel[0].apply(
                    new PublicMarketIntelligenceView(
                            0, "台積電", List.of(signal()), List.of(), List.of(), List.of(), 1),
                    new ParticipantActivityView(0, List.of(), List.of(), List.of(), List.of(), 0));
            assertTrue(panel[0].renderedText().contains("近期趨勢"));
            assertTrue(panel[0].renderedText().contains("明顯向上"));
            assertFalse(panel[0].renderedText().contains("PRICE_TREND"));
            assertFalse(panel[0].renderedText().contains("Belief"));
            panel[0].clear();
            assertTrue(panel[0].renderedText().isEmpty());
        });
    }

    @Test
    public void productionTimelineKeepsUnreadBadgeStateSeparateFromCurrentProjection()
            throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MarketIntelligencePanel panel = new MarketIntelligencePanel();
            PlayerPublicTransitionRecord activated = transition(
                    1, PlayerPublicTransitionKind.ACTIVATED, 1, 1);
            PlayerPublicTransitionRecord expired = transition(
                    2, PlayerPublicTransitionKind.EXPIRED, 2, 1);
            panel.apply(
                    new PublicMarketIntelligenceView(
                            2, "台積電", List.of(), List.of(), List.of(), List.of(), 1),
                    new ParticipantActivityView(2, List.of(), List.of(), List.of(), List.of(), 0),
                    new PlayerPublicTransitionHistoryView(
                            1, List.of(activated, expired),
                            new PlayerPublicTransitionCursor(1, 2), true, 0, 2),
                    1, false);

            assertEquals(0, panel.timelineSnapshot().current().size());
            assertEquals(1, panel.recentChangeCount());
            assertEquals(1, panel.unreadCount());
            panel.acknowledge();
            assertEquals(0, panel.unreadCount());
            panel.dispose();
        });
    }

    private static PlayerPublicTransitionRecord transition(
            long sequence, PlayerPublicTransitionKind kind, long observedTick, long startTick) {
        return new PlayerPublicTransitionRecord(
                1, sequence, PlayerPublicTransitionLayer.L1_MARKET_SIGNAL, "PRICE_TREND",
                kind, observedTick, startTick,
                kind == PlayerPublicTransitionKind.EXPIRED ? observedTick : null,
                PlayerPublicDirection.UP, SignalStrength.STRONG,
                PlayerPublicAttribution.NOT_APPLICABLE,
                List.of(new PlayerPublicTransitionRecord.PlayerPublicEvidence(
                        "EVIDENCE", "PRICE_TREND")));
    }

    private static MarketSignal signal() {
        return new MarketSignal(
                MarketSignalType.PRICE_TREND, 0, 0, 0, 20, SignalFreshness.CURRENT,
                MarketSignalBias.UP, MarketSignalCondition.NORMAL, SignalStrength.STRONG,
                SignalEvidenceQuality.HIGH, SignalExplanationKey.PRICE_RECENT_TREND,
                new SignalEvidence(1, 1, 8));
    }
}
