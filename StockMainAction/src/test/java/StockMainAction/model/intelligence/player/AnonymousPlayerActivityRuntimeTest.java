package StockMainAction.model.intelligence.player;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.RetailInvestorAI;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.belief.PublicMarketActivityAvailability;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.core.PublicMarketActivityEvent;
import StockMainAction.model.core.PublicMarketActivityFrame;
import StockMainAction.model.strategy.OrderIntent;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

public class AnonymousPlayerActivityRuntimeTest {
    @Test
    public void anonymousActivityFromDifferentSourcesBuildsOnlyAHypothesis() {
        AnonymousPlayerActivityRuntime runtime = new AnonymousPlayerActivityRuntime(
                AnonymousPlayerActivityConfig.defaults());
        List<FixtureActivity> fixture = List.of(
                new FixtureActivity("market-maker-fixture",
                        event(0, 1, PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED)),
                new FixtureActivity("noise-fixture",
                        event(1, 2, PublicMarketActivityEvent.Kind.LIMIT_ORDER_CANCELLED)),
                new FixtureActivity("retail-fixture",
                        event(2, 3, PublicMarketActivityEvent.Kind.TRADE_SETTLED)));
        for (int i = 0; i < fixture.size(); i++) {
            List<PublicMarketActivityEvent> publicEvents = fixture.subList(0, i + 1).stream()
                    .map(FixtureActivity::event).toList();
            runtime.observe(i, frame(publicEvents, i + 1L),
                    PublicMarketActivityAvailability.AVAILABLE, price -> 1.0);
        }

        assertEquals(Set.of("market-maker-fixture", "noise-fixture", "retail-fixture"),
                fixture.stream().map(FixtureActivity::source).collect(java.util.stream.Collectors.toSet()));
        assertEquals(1, runtime.snapshotForTesting().size());
        var candidate = runtime.snapshotForTesting().get(0);
        assertEquals(OrderSide.BUY, candidate.side());
        assertEquals(4, candidate.score());
        assertEquals(3, candidate.evidenceTicks());
        assertEquals(3, candidate.evidenceKinds());
        assertEquals(AnonymousPlayerActivityRuntime.ConfidenceBand.LOW, candidate.confidence());
        assertFalse(candidate.pendingEffect());
    }

    @Test
    public void duplicateFramesAndUnavailableOrIncompleteInputDoNotChangeCognition() {
        AnonymousPlayerActivityRuntime runtime = qualifiedRuntime();
        var before = runtime.snapshotForTesting();
        var duplicate = frame(qualificationEvents(), 3);
        runtime.observe(2, duplicate, PublicMarketActivityAvailability.AVAILABLE, price -> 1.0);
        runtime.observe(22, frame(List.of(), 3),
                PublicMarketActivityAvailability.UNAVAILABLE, price -> 1.0);
        runtime.observe(22, incompleteFrame(3, 23),
                PublicMarketActivityAvailability.AVAILABLE, price -> 1.0);

        assertEquals(before, runtime.snapshotForTesting());
        assertEquals(3, runtime.sequenceHighWaterForTesting());
    }

    @Test
    public void attentionCrossingQueuesOneEffectAndFirstDecayWaitsTwentyFourCompleteTicks() {
        AnonymousPlayerActivityRuntime runtime = qualifiedRuntime();
        List<PublicMarketActivityEvent> events = new ArrayList<>(qualificationEvents());
        long sequence = 3;
        for (long tick = 3; tick <= 21; tick++) {
            events.add(event(tick, ++sequence, PublicMarketActivityEvent.Kind.TRADE_SETTLED));
            runtime.observe(tick, frame(events, sequence),
                    PublicMarketActivityAvailability.AVAILABLE, price -> 1.0);
        }
        runtime.observe(22, frame(events, sequence),
                PublicMarketActivityAvailability.AVAILABLE, price -> 1.0);

        var candidate = runtime.snapshotForTesting().get(0);
        assertEquals(40, candidate.attention());
        assertTrue(candidate.pendingEffect());
        assertTrue(runtime.consumePendingEffect(OrderSide.BUY));
        assertFalse(runtime.consumePendingEffect(OrderSide.BUY));
        assertFalse(runtime.consumePendingEffect(OrderSide.SELL));

        for (long tick = 23; tick <= 45; tick++) {
            runtime.observe(tick, frame(events, sequence),
                    PublicMarketActivityAvailability.AVAILABLE, price -> 1.0);
        }
        assertEquals(40, runtime.snapshotForTesting().get(0).attention());
        runtime.observe(46, frame(events, sequence),
                PublicMarketActivityAvailability.AVAILABLE, price -> 1.0);
        assertEquals(39, runtime.snapshotForTesting().get(0).attention());
    }

    @Test
    public void lateEvidenceCannotExceedTheWeightCapForItsLogicalTick() {
        AnonymousPlayerActivityRuntime runtime = qualifiedRuntime();
        List<PublicMarketActivityEvent> events = new ArrayList<>(qualificationEvents());
        runtime.observe(3, frame(events, 3),
                PublicMarketActivityAvailability.AVAILABLE, price -> 1.0);
        assertEquals(2, runtime.snapshotForTesting().get(0).attention());

        events.add(event(2, 4, PublicMarketActivityEvent.Kind.TRADE_SETTLED));
        runtime.observe(4, frame(events, 4),
                PublicMarketActivityAvailability.AVAILABLE, price -> 1.0);
        assertEquals(4, runtime.snapshotForTesting().get(0).attention());

        events.add(event(2, 5, PublicMarketActivityEvent.Kind.TRADE_SETTLED));
        runtime.observe(5, frame(events, 5),
                PublicMarketActivityAvailability.AVAILABLE, price -> 1.0);
        assertEquals(4, runtime.snapshotForTesting().get(0).attention());
    }

    @Test
    public void lateEventKeepsItsLogicalTickForCandidateEvictionRecency() {
        AnonymousPlayerActivityConfig defaults = AnonymousPlayerActivityConfig.defaults();
        AnonymousPlayerActivityRuntime runtime = new AnonymousPlayerActivityRuntime(
                new AnonymousPlayerActivityConfig(defaults.windowTicks(),
                        defaults.acceptedLimitWeight(), defaults.cancelledLimitWeight(),
                        defaults.settledTradeWeight(), defaults.maximumEvidenceWeightPerTick(),
                        defaults.hypothesisScoreThreshold(), defaults.hypothesisMinimumTicks(),
                        defaults.hypothesisMinimumKinds(), 2, defaults.maximumAttention(),
                        defaults.maximumAttentionIncreasePerTick(), defaults.idleGraceTicks(),
                        defaults.decayEveryIdleTicks(), defaults.attentionEffectThreshold()));
        List<PublicMarketActivityEvent> events = new ArrayList<>();
        events.add(event(0, 1, PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED, 100, 100));
        runtime.observe(0, frame(events, 1), PublicMarketActivityAvailability.AVAILABLE, price -> 1.0);
        events.add(event(5, 2, PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED, 200, 100));
        runtime.observe(5, frame(events, 2), PublicMarketActivityAvailability.AVAILABLE, price -> 1.0);

        events.add(event(1, 3, PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED, 300, 100));
        runtime.observe(8, frame(events, 3), PublicMarketActivityAvailability.AVAILABLE, price -> 1.0);
        events.add(event(7, 4, PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED, 400, 100));
        runtime.observe(9, frame(events, 4), PublicMarketActivityAvailability.AVAILABLE, price -> 1.0);

        var candidates = runtime.snapshotForTesting();
        assertEquals(2, candidates.size());
        assertTrue(candidates.stream().anyMatch(candidate -> candidate.createdSequence() == 2));
        assertFalse(candidates.stream().anyMatch(candidate -> candidate.createdSequence() == 3));
        assertTrue(candidates.stream().anyMatch(candidate -> candidate.createdSequence() == 4));
    }

    @Test
    public void effectHalvesAnySameSideIntentAndConsumesWhenIntegerFloorIsZero() {
        AnonymousPlayerActivityRuntime runtime = attentiveRuntime();
        OrderIntent riskOverride = new OrderIntent(OrderSide.BUY, OrderType.LIMIT,
                5, 101.0, "risk override: preserve reason");
        OrderIntent adjusted = runtime.applyPendingEffect(riskOverride).orElseThrow();
        assertEquals(OrderSide.BUY, adjusted.side());
        assertEquals(OrderType.LIMIT, adjusted.type());
        assertEquals(2, adjusted.quantity());
        assertEquals(101.0, adjusted.price(), 0.0);
        assertEquals("risk override: preserve reason", adjusted.reason());
        assertEquals(riskOverride, runtime.applyPendingEffect(riskOverride).orElseThrow());

        runtime = attentiveRuntime();
        assertFalse(runtime.applyPendingEffect(OrderIntent.market(
                OrderSide.BUY, 1, "risk override: zero after floor")).isPresent());
        assertFalse(runtime.applyPendingEffect(OrderIntent.market(
                OrderSide.BUY, 1, "second intent has no pending effect")).isEmpty());
    }

    @Test
    public void riskOverrideQuantityEffectStillUsesRetailIntentAndOrderBookPipeline() {
        AnonymousPlayerActivityRuntime runtime = attentiveRuntime();
        AtomicInteger originalQuantity = new AtomicInteger();
        AtomicInteger adjustedQuantity = new AtomicInteger();
        try (StockMarketModel model = new StockMarketModel(19L,
                Clock.fixed(Instant.parse("2026-11-05T00:00:00Z"), ZoneOffset.UTC))) {
            RetailInvestorAI laoWang = model.getRetailInvestors().get(2);
            MarketSnapshot snapshot = new MarketSnapshot(0, model.getStock().getPrice(),
                    9.8, 72.0, 0.05, 0.30, 9.9, 10.1, 100, 50,
                    1000.0, 10, 1000.0, 10, 8.0, 1, 0.2, 70.0,
                    10.0, 100.0, 6);
            boolean accepted = laoWang.executeBotDecision(
                    new BotDecision(BotDecision.Action.BUY, OrderType.LIMIT,
                            0.001, 0, 0.95, "G-06 risk override",
                            BotDecision.RiskDisposition.RISK_OVERRIDE),
                    snapshot,
                    intent -> {
                        originalQuantity.set(intent.quantity());
                        OrderIntent adjusted = runtime.applyPendingEffect(intent).orElse(null);
                        if (adjusted != null) adjustedQuantity.set(adjusted.quantity());
                        return adjusted;
                    });

            assertTrue(accepted);
            assertTrue(originalQuantity.get() >= 2);
            assertEquals(originalQuantity.get() / 2, adjustedQuantity.get());
            assertEquals(adjustedQuantity.get(), model.getOrderBook().getBuyOrders().stream()
                    .filter(order -> order.getTrader() == laoWang)
                    .mapToInt(order -> order.getVolume()).sum());
        }
    }

    @Test
    public void sameSideSimilarityTieBreakUsesOldestCandidate() {
        AnonymousPlayerActivityRuntime runtime = new AnonymousPlayerActivityRuntime(
                AnonymousPlayerActivityConfig.defaults());
        List<PublicMarketActivityEvent> events = List.of(
                event(0, 1, PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED, 100, 100),
                event(0, 2, PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED, 102, 100),
                event(1, 3, PublicMarketActivityEvent.Kind.LIMIT_ORDER_CANCELLED, 101, 100));
        runtime.observe(0, frame(events.subList(0, 2), 2),
                PublicMarketActivityAvailability.AVAILABLE, price -> 1.0);
        runtime.observe(1, frame(events, 3),
                PublicMarketActivityAvailability.AVAILABLE, price -> 1.0);

        var candidates = runtime.snapshotForTesting();
        assertEquals(2, candidates.size());
        assertEquals(2, candidates.stream().filter(candidate -> candidate.createdSequence() == 1)
                .findFirst().orElseThrow().score());
        assertEquals(1, candidates.stream().filter(candidate -> candidate.createdSequence() == 2)
                .findFirst().orElseThrow().score());
    }

    @Test
    public void confidenceBandsAdvanceWithRecentWeightedEvidence() {
        AnonymousPlayerActivityRuntime runtime = new AnonymousPlayerActivityRuntime(
                AnonymousPlayerActivityConfig.defaults());
        List<PublicMarketActivityEvent> events = new ArrayList<>();
        long sequence = 0;
        events.add(event(0, ++sequence, PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED));
        observeThrough(runtime, 0, events, sequence);
        events.add(event(1, ++sequence, PublicMarketActivityEvent.Kind.LIMIT_ORDER_CANCELLED));
        observeThrough(runtime, 1, events, sequence);
        events.add(event(2, ++sequence, PublicMarketActivityEvent.Kind.TRADE_SETTLED));
        observeThrough(runtime, 2, events, sequence);
        assertEquals(AnonymousPlayerActivityRuntime.ConfidenceBand.LOW,
                runtime.snapshotForTesting().get(0).confidence());

        addSettlements(events, 3, 2, sequence);
        sequence += 2;
        observeThrough(runtime, 3, events, sequence);
        assertEquals(AnonymousPlayerActivityRuntime.ConfidenceBand.MEDIUM,
                runtime.snapshotForTesting().get(0).confidence());

        addSettlements(events, 4, 4, sequence);
        sequence += 4;
        observeThrough(runtime, 4, events, sequence);
        addSettlements(events, 5, 4, sequence);
        sequence += 4;
        observeThrough(runtime, 5, events, sequence);
        assertEquals(16, runtime.snapshotForTesting().get(0).score());
        assertEquals(AnonymousPlayerActivityRuntime.ConfidenceBand.HIGH,
                runtime.snapshotForTesting().get(0).confidence());
    }

    @Test
    public void candidateBoundEvictsTheOldestLeastAttendedGroupDeterministically() {
        AnonymousPlayerActivityRuntime runtime = new AnonymousPlayerActivityRuntime(
                AnonymousPlayerActivityConfig.defaults());
        List<PublicMarketActivityEvent> events = new ArrayList<>();
        long sequence = 0;
        for (int tick = 0; tick < 5; tick++) {
            events.add(event(tick, ++sequence,
                    PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED,
                    100.0 + tick * 10.0, 100));
            runtime.observe(tick, frame(events, sequence),
                    PublicMarketActivityAvailability.AVAILABLE, price -> 1.0);
        }

        var candidates = runtime.snapshotForTesting();
        assertEquals(4, candidates.size());
        assertFalse(candidates.stream().anyMatch(candidate -> candidate.createdSequence() == 1));
        for (long createdSequence = 2; createdSequence <= 5; createdSequence++) {
            long expectedSequence = createdSequence;
            assertTrue(candidates.stream().anyMatch(
                    candidate -> candidate.createdSequence() == expectedSequence));
        }
    }

    private static AnonymousPlayerActivityRuntime qualifiedRuntime() {
        AnonymousPlayerActivityRuntime runtime = new AnonymousPlayerActivityRuntime(
                AnonymousPlayerActivityConfig.defaults());
        List<PublicMarketActivityEvent> events = qualificationEvents();
        for (int i = 0; i < events.size(); i++) {
            runtime.observe(events.get(i).logicalTick(), frame(events.subList(0, i + 1), i + 1),
                    PublicMarketActivityAvailability.AVAILABLE, price -> 1.0);
        }
        return runtime;
    }

    private static AnonymousPlayerActivityRuntime attentiveRuntime() {
        AnonymousPlayerActivityRuntime runtime = qualifiedRuntime();
        List<PublicMarketActivityEvent> events = new ArrayList<>(qualificationEvents());
        long sequence = 3;
        for (long tick = 3; tick <= 21; tick++) {
            events.add(event(tick, ++sequence, PublicMarketActivityEvent.Kind.TRADE_SETTLED));
            runtime.observe(tick, frame(events, sequence),
                    PublicMarketActivityAvailability.AVAILABLE, price -> 1.0);
        }
        runtime.observe(22, frame(events, sequence),
                PublicMarketActivityAvailability.AVAILABLE, price -> 1.0);
        return runtime;
    }

    private static List<PublicMarketActivityEvent> qualificationEvents() {
        return List.of(
                event(0, 1, PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED),
                event(1, 2, PublicMarketActivityEvent.Kind.LIMIT_ORDER_CANCELLED),
                event(2, 3, PublicMarketActivityEvent.Kind.TRADE_SETTLED));
    }

    private static void addSettlements(List<PublicMarketActivityEvent> events,
            long tick, int count, long previousSequence) {
        for (int i = 1; i <= count; i++) {
            events.add(event(tick, previousSequence + i,
                    PublicMarketActivityEvent.Kind.TRADE_SETTLED));
        }
    }

    private static void observeThrough(AnonymousPlayerActivityRuntime runtime, long tick,
            List<PublicMarketActivityEvent> events, long latestSequence) {
        runtime.observe(tick, frame(events, latestSequence),
                PublicMarketActivityAvailability.AVAILABLE, price -> 1.0);
    }

    private static PublicMarketActivityEvent event(long tick, long sequence,
            PublicMarketActivityEvent.Kind kind) {
        return event(tick, sequence, kind, 100.0, 100);
    }

    private static PublicMarketActivityEvent event(long tick, long sequence,
            PublicMarketActivityEvent.Kind kind, double price, long quantity) {
        return new PublicMarketActivityEvent(tick, sequence, kind, OrderSide.BUY, price, quantity);
    }

    private static PublicMarketActivityFrame frame(List<PublicMarketActivityEvent> events,
            long latestSequence) {
        return new PublicMarketActivityFrame(events, latestSequence, 0, -1, 0);
    }

    private static PublicMarketActivityFrame incompleteFrame(long latestSequence,
            long earliestCompleteTick) {
        return new PublicMarketActivityFrame(List.of(), latestSequence, 0, -1,
                earliestCompleteTick);
    }

    private record FixtureActivity(String source, PublicMarketActivityEvent event) { }
}
