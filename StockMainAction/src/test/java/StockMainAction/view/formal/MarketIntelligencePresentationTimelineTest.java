package StockMainAction.view.formal;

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
import StockMainAction.model.intelligence.SignalExplanationKey;
import StockMainAction.model.intelligence.SignalFreshness;
import StockMainAction.model.intelligence.SignalStrength;
import StockMainAction.model.intelligence.activity.ParticipantActivityView;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MarketIntelligencePresentationTimelineTest {
    @Test
    public void ingestsJournalOnceAndSeparatesCurrentFromRecentHistory() {
        List<PlayerPublicTransitionRecord> records = List.of(
                transition(1, "VOLUME_SURGE", PlayerPublicTransitionKind.ACTIVATED,
                        100, 100, PlayerPublicDirection.UP),
                transition(2, "VOLUME_SURGE", PlayerPublicTransitionKind.EXPIRED,
                        120, 100, PlayerPublicDirection.UP),
                transition(3, "LARGE_CAPITAL_ACTIVITY", PlayerPublicTransitionKind.ACTIVATED,
                        125, 125, PlayerPublicDirection.BUY_SIDE),
                transition(4, "LARGE_CAPITAL_ACTIVITY", PlayerPublicTransitionKind.EXPIRED,
                        130, 125, PlayerPublicDirection.BUY_SIDE),
                transition(5, "PRICE_TREND", PlayerPublicTransitionKind.ACTIVATED,
                        131, 131, PlayerPublicDirection.UP));
        PublicMarketIntelligenceView current = market(131, signal(
                MarketSignalType.PRICE_TREND, 131, MarketSignalBias.UP,
                MarketSignalCondition.NORMAL, SignalExplanationKey.PRICE_RECENT_TREND));
        PlayerPublicTransitionHistoryView history = history(131, records, 5, true, 0);

        MarketIntelligencePresentationTimeline timeline =
                new MarketIntelligencePresentationTimeline();
        var first = timeline.ingest(1, current, activities(131), history, false);
        var duplicate = timeline.ingest(1, current, activities(131), history, false);

        assertEquals(1, first.current().size());
        assertEquals(2, first.recent().size());
        assertEquals(0, first.history().size());
        assertEquals(3, first.unreadCount());
        assertEquals(3, first.occurrenceCount());
        assertEquals(first, duplicate);
        assertEquals(new PlayerPublicTransitionCursor(1, 5), first.cursor());
    }

    @Test
    public void coalescesRepeatedOccurrencesWithoutHidingIntermittentHistory() {
        List<PlayerPublicTransitionRecord> records = List.of(
                transition(1, "PRICE_TREND", PlayerPublicTransitionKind.ACTIVATED,
                        100, 100, PlayerPublicDirection.UP),
                transition(2, "PRICE_TREND", PlayerPublicTransitionKind.EXPIRED,
                        110, 100, PlayerPublicDirection.UP),
                transition(3, "PRICE_TREND", PlayerPublicTransitionKind.REACTIVATED,
                        130, 100, PlayerPublicDirection.UP),
                transition(4, "PRICE_TREND", PlayerPublicTransitionKind.EXPIRED,
                        140, 100, PlayerPublicDirection.UP),
                transition(5, "PRICE_TREND", PlayerPublicTransitionKind.REACTIVATED,
                        170, 100, PlayerPublicDirection.UP),
                transition(6, "PRICE_TREND", PlayerPublicTransitionKind.EXPIRED,
                        180, 100, PlayerPublicDirection.UP));
        MarketIntelligencePresentationTimeline timeline =
                new MarketIntelligencePresentationTimeline();
        var snapshot = timeline.ingest(1, market(180, null), activities(180),
                history(180, records, 6, true, 0), false);

        assertTrue(snapshot.current().isEmpty());
        assertEquals(1, snapshot.recent().size());
        assertEquals(3, snapshot.recent().get(0).occurrenceCount());
        assertTrue(snapshot.recent().get(0).intermittent());
        assertEquals(100, snapshot.recent().get(0).firstTick());
        assertEquals(Long.valueOf(180), snapshot.recent().get(0).endedTick());
    }

    @Test
    public void changedEndsPreviousOccurrenceAndStartsNewCurrentState() {
        List<PlayerPublicTransitionRecord> records = List.of(
                transition(1, "PRICE_TREND", PlayerPublicTransitionKind.ACTIVATED,
                        100, 100, PlayerPublicDirection.UP),
                transition(2, "PRICE_TREND", PlayerPublicTransitionKind.CHANGED,
                        110, 110, PlayerPublicDirection.DOWN));
        MarketIntelligencePresentationTimeline timeline =
                new MarketIntelligencePresentationTimeline();

        var snapshot = timeline.ingest(1, market(110, signal(
                        MarketSignalType.PRICE_TREND, 110, MarketSignalBias.DOWN,
                        MarketSignalCondition.NORMAL, SignalExplanationKey.PRICE_RECENT_TREND)),
                activities(110), history(110, records, 2, true, 0), false);

        assertEquals(1, snapshot.current().size());
        assertEquals(PlayerPublicDirection.DOWN, snapshot.current().get(0).direction());
        assertEquals(110, snapshot.current().get(0).firstTick());
        assertEquals(1, snapshot.recent().size());
        assertEquals(PlayerPublicDirection.UP, snapshot.recent().get(0).direction());
        assertEquals(Long.valueOf(110), snapshot.recent().get(0).endedTick());
    }

    @Test
    public void acknowledgementOnlyChangesPresentationUnreadState() {
        PlayerPublicTransitionRecord firstRecord = transition(
                1, "PRICE_TREND", PlayerPublicTransitionKind.ACTIVATED,
                100, 100, PlayerPublicDirection.UP);
        PlayerPublicTransitionRecord secondRecord = transition(
                2, "VOLUME_SURGE", PlayerPublicTransitionKind.ACTIVATED,
                101, 101, PlayerPublicDirection.BUY_PRESSURE);
        MarketIntelligencePresentationTimeline timeline =
                new MarketIntelligencePresentationTimeline();

        var first = timeline.ingest(1, market(100, signal(
                MarketSignalType.PRICE_TREND, 100, MarketSignalBias.UP,
                MarketSignalCondition.NORMAL, SignalExplanationKey.PRICE_RECENT_TREND)),
                activities(100), history(100, List.of(firstRecord), 1, true, 0), false);
        assertEquals(1, first.unreadCount());
        var acknowledged = timeline.acknowledge();
        assertEquals(0, acknowledged.unreadCount());
        assertEquals(1, acknowledged.acknowledgedCount());

        var second = timeline.ingest(1, market(101, signal(
                MarketSignalType.VOLUME_SURGE, 101, MarketSignalBias.BUY_PRESSURE,
                MarketSignalCondition.ELEVATED, SignalExplanationKey.VOLUME_RELATIVE_BASELINE)),
                activities(101), history(101, List.of(secondRecord), 2, true, 0), false);
        assertEquals(1, second.unreadCount());
        assertFalse(second.recent().isEmpty());
    }

    @Test
    public void currentProjectionDoesNotFabricateUnknownJournalStart() {
        MarketIntelligencePresentationTimeline timeline =
                new MarketIntelligencePresentationTimeline();
        var snapshot = timeline.ingest(1, market(500, signal(
                MarketSignalType.PRICE_TREND, 500, MarketSignalBias.UP,
                MarketSignalCondition.NORMAL, SignalExplanationKey.PRICE_RECENT_TREND)),
                activities(500), history(500, List.of(), 0, false, 12), false);

        assertEquals(1, snapshot.current().size());
        assertFalse(snapshot.current().get(0).startTickKnown());
        assertEquals(-1, snapshot.current().get(0).firstTick());
        assertFalse(snapshot.historyComplete());
        assertEquals(12, snapshot.droppedCount());

        var nextGeneration = timeline.resetForGeneration(2);
        assertEquals(2, nextGeneration.generation());
        assertTrue(nextGeneration.current().isEmpty());
        assertEquals(0, nextGeneration.unreadCount());
    }

    @Test
    public void normalAndFastJournalDeliveryHaveTheSamePresentationFingerprint() {
        List<PlayerPublicTransitionRecord> records = List.of(
                transition(1, "PRICE_TREND", PlayerPublicTransitionKind.ACTIVATED,
                        100, 100, PlayerPublicDirection.UP),
                transition(2, "PRICE_TREND", PlayerPublicTransitionKind.EXPIRED,
                        110, 100, PlayerPublicDirection.UP),
                transition(3, "PRICE_TREND", PlayerPublicTransitionKind.REACTIVATED,
                        130, 100, PlayerPublicDirection.UP),
                transition(4, "PRICE_TREND", PlayerPublicTransitionKind.EXPIRED,
                        140, 100, PlayerPublicDirection.UP),
                transition(5, "PRICE_TREND", PlayerPublicTransitionKind.REACTIVATED,
                        170, 100, PlayerPublicDirection.UP),
                transition(6, "PRICE_TREND", PlayerPublicTransitionKind.EXPIRED,
                        180, 100, PlayerPublicDirection.UP));
        MarketIntelligencePresentationTimeline fast =
                new MarketIntelligencePresentationTimeline();
        var fastResult = fast.ingest(1, market(180, null), activities(180),
                history(180, records, 6, true, 0), false);

        MarketIntelligencePresentationTimeline normal =
                new MarketIntelligencePresentationTimeline();
        var normalResult = normal.snapshot();
        for (int index = 0; index < records.size(); index++) {
            PlayerPublicTransitionRecord record = records.get(index);
            boolean active = record.transitionKind() == PlayerPublicTransitionKind.ACTIVATED
                    || record.transitionKind() == PlayerPublicTransitionKind.REACTIVATED;
            MarketSignal currentSignal = active ? signal(
                    MarketSignalType.PRICE_TREND, 100, MarketSignalBias.UP,
                    MarketSignalCondition.NORMAL, SignalExplanationKey.PRICE_RECENT_TREND) : null;
            normalResult = normal.ingest(1, market(record.observedTick(), currentSignal),
                    activities(record.observedTick()),
                    history(record.observedTick(), List.of(record), record.sequence(), true, 0), false);
        }

        assertEquals(fastResult, normalResult);
    }

    private static PlayerPublicTransitionRecord transition(
            long sequence,
            String type,
            PlayerPublicTransitionKind kind,
            long observedTick,
            long startTick,
            PlayerPublicDirection direction) {
        return new PlayerPublicTransitionRecord(
                1, sequence, type.startsWith("LARGE")
                        ? PlayerPublicTransitionLayer.L2_PARTICIPANT_ACTIVITY
                        : PlayerPublicTransitionLayer.L1_MARKET_SIGNAL,
                type, kind, observedTick, startTick,
                kind == PlayerPublicTransitionKind.EXPIRED ? observedTick : null,
                direction, SignalStrength.MODERATE,
                type.startsWith("LARGE")
                        ? PlayerPublicAttribution.UNKNOWN : PlayerPublicAttribution.NOT_APPLICABLE,
                List.of(new PlayerPublicTransitionRecord.PlayerPublicEvidence(
                        "EVIDENCE", type)));
    }

    private static PlayerPublicTransitionHistoryView history(
            long sourceTick,
            List<PlayerPublicTransitionRecord> records,
            long sequence,
            boolean complete,
            long dropped) {
        return new PlayerPublicTransitionHistoryView(
                1, records, new PlayerPublicTransitionCursor(1, sequence),
                complete, dropped, sourceTick);
    }

    private static PublicMarketIntelligenceView market(long sourceTick, MarketSignal signal) {
        return new PublicMarketIntelligenceView(
                sourceTick, "台積電", signal == null ? List.of() : List.of(signal),
                List.of(), List.of(), List.of(), signal == null ? 0 : 1);
    }

    private static ParticipantActivityView activities(long sourceTick) {
        return new ParticipantActivityView(
                sourceTick, List.of(), List.of(), List.of(), List.of(), 0);
    }

    private static MarketSignal signal(
            MarketSignalType type,
            long observedTick,
            MarketSignalBias bias,
            MarketSignalCondition condition,
            SignalExplanationKey explanationKey) {
        return new MarketSignal(
                type, observedTick, observedTick, observedTick, observedTick + 100,
                SignalFreshness.CURRENT, bias, condition, SignalStrength.MODERATE,
                SignalEvidenceQuality.HIGH, explanationKey,
                new SignalEvidence(2.0, 1.0, 4));
    }
}
