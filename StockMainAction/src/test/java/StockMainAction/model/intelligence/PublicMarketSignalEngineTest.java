package StockMainAction.model.intelligence;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

/** Pure signal vocabulary, determinism, retention, and startup semantics. */
public class PublicMarketSignalEngineTest {
    private final PublicMarketSignalEngine engine = new PublicMarketSignalEngine();

    @Test
    public void samePublicFactsProduceExactSameEvaluation() {
        PublicMarketFactFrame frame = matureFrame(10L);
        PublicMarketSignalEngine.Evaluation first = engine.evaluate(frame);
        for (int index = 0; index < 100; index++) {
            assertEquals(first, engine.evaluate(frame));
        }

        PublicMarketFactFrame sameAggregateWithDifferentUnrepresentedOwners = matureFrame(10L);
        assertEquals(first, engine.evaluate(sameAggregateWithDifferentUnrepresentedOwners));
    }

    @Test
    public void stateHasOneCurrentSignalPerTypeAndCoalescesSameSemanticSignal() {
        PublicMarketFactFrame frame = matureFrame(10L);
        PublicMarketSignalEngine.Evaluation evaluation = engine.evaluate(frame);
        BoundedMarketSignalState state = new BoundedMarketSignalState();
        state.apply(evaluation);
        int historyAfterFirst = state.historySize();
        assertTrue(historyAfterFirst > 0);

        state.apply(evaluation);
        assertEquals(historyAfterFirst, state.historySize());
        PublicMarketIntelligenceView view = state.view(
                10L, frame.symbol(), evaluation.insufficientDataSignals(),
                evaluation.deferredSignals());
        Set<MarketSignalType> types = new HashSet<>();
        for (MarketSignal signal : view.currentSignals()) {
            assertTrue("duplicate current signal: " + signal.type(), types.add(signal.type()));
        }
        assertTrue(view.currentSignals().size() <= MarketSignalType.values().length);
    }

    @Test
    public void signalsExpireBySimulationTickAndNotWallClock() {
        PublicMarketSignalEngine.Evaluation evaluation = engine.evaluate(matureFrame(10L));
        BoundedMarketSignalState state = new BoundedMarketSignalState();
        state.apply(evaluation);
        PublicMarketIntelligenceView atObservation =
                state.view(10L, "台積電", List.of(), List.of());
        assertFalse(atObservation.currentSignals().isEmpty());

        PublicMarketIntelligenceView atExpiry =
                state.view(12L, "台積電", List.of(), List.of());
        assertEquals(atObservation.currentSignals().size(), atExpiry.currentSignals().size());
        assertTrue(atExpiry.currentSignals().stream()
                .allMatch(signal -> signal.freshness() == SignalFreshness.AGING));

        PublicMarketSignalEngine.Evaluation emptyAtTick13 =
                new PublicMarketSignalEngine.Evaluation(13L, List.of(), List.of(), List.of());
        state.apply(emptyAtTick13);
        assertTrue(state.view(13L, "台積電", List.of(), List.of()).currentSignals().isEmpty());
        assertTrue(state.historySize() <= BoundedMarketSignalState.MAX_TRANSITION_HISTORY);
    }

    @Test
    public void startupFactsReportTypedInsufficientDataWithoutInventingSignals() {
        PublicMarketFactFrame startup = new PublicMarketFactFrame(
                0L, "台積電",
                new PublicMarketFactFrame.PriceFacts(10.0, 10.0, List.of(10.0)),
                new PublicMarketFactFrame.VolumeFacts(0, List.of()),
                new PublicMarketFactFrame.OrderBookFacts(
                        0.0, 0.0, 0.01, 0, 0, List.of(), List.of()),
                new PublicMarketFactFrame.TradeFlowFacts(List.of()),
                List.of(),
                new PublicMarketFactFrame.PublicEventFacts("", "", "", List.of()));

        PublicMarketSignalEngine.Evaluation evaluation = engine.evaluate(startup);
        assertTrue(evaluation.observations().isEmpty());
        assertTrue(evaluation.insufficientDataSignals()
                .contains(MarketSignalType.PRICE_TREND));
        assertTrue(evaluation.insufficientDataSignals()
                .contains(MarketSignalType.TRADE_FLOW_PRESSURE));
        assertTrue(evaluation.insufficientDataSignals()
                .contains(MarketSignalType.SPREAD_CONDITION));
        assertTrue(evaluation.deferredSignals().isEmpty());
    }

    @Test
    public void changingOnlyUnrepresentedPrivateStateCannotChangePublicEvaluation() {
        PublicMarketFactFrame frame = matureFrame(20L);
        PublicMarketSignalEngine.Evaluation baseline = engine.evaluate(frame);
        // Private cognition is intentionally not a field of PublicMarketFactFrame.
        // A second object with identical public aggregate is the only legal input.
        PublicMarketFactFrame detachedCopy = new PublicMarketFactFrame(
                frame.tick(), frame.symbol(), frame.price(), frame.volume(),
                frame.orderBook(), frame.tradeFlow(), frame.candles(), frame.events());
        assertEquals(baseline, engine.evaluate(detachedCopy));
        assertNotEquals(null, baseline);
    }

    private static PublicMarketFactFrame matureFrame(long tick) {
        List<Double> prices = List.of(
                10.00, 10.02, 10.04, 10.08, 10.06, 10.10,
                10.14, 10.18, 10.20, 10.24);
        List<Integer> volumes = List.of(10, 12, 11, 13, 12, 40);
        List<PublicMarketFactFrame.DepthSample> depthHistory = List.of(
                new PublicMarketFactFrame.DepthSample(80, 70),
                new PublicMarketFactFrame.DepthSample(82, 68),
                new PublicMarketFactFrame.DepthSample(79, 71),
                new PublicMarketFactFrame.DepthSample(81, 69),
                new PublicMarketFactFrame.DepthSample(80, 70));
        List<PublicMarketFactFrame.TradeFlowSample> flow = new ArrayList<>();
        flow.add(new PublicMarketFactFrame.TradeFlowSample(true, 30));
        flow.add(new PublicMarketFactFrame.TradeFlowSample(true, 25));
        flow.add(new PublicMarketFactFrame.TradeFlowSample(false, 10));
        flow.add(new PublicMarketFactFrame.TradeFlowSample(true, 20));
        flow.add(new PublicMarketFactFrame.TradeFlowSample(false, 8));

        return new PublicMarketFactFrame(
                tick, "台積電",
                new PublicMarketFactFrame.PriceFacts(10.24, 10.20, prices),
                new PublicMarketFactFrame.VolumeFacts(40, volumes),
                new PublicMarketFactFrame.OrderBookFacts(
                        10.20, 10.30, 0.05, 80, 40,
                        List.of(
                                new PublicMarketFactFrame.DepthLevel(
                                        PublicMarketFactFrame.DepthSide.BID, 10.20, 80),
                                new PublicMarketFactFrame.DepthLevel(
                                        PublicMarketFactFrame.DepthSide.ASK, 10.30, 40)),
                        depthHistory),
                new PublicMarketFactFrame.TradeFlowFacts(flow),
                List.of(),
                new PublicMarketFactFrame.PublicEventFacts("", "", "", List.of()));
    }
}

