package StockMainAction.model.intelligence.activity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.intelligence.MarketSignal;
import StockMainAction.model.intelligence.MarketSignalBias;
import StockMainAction.model.intelligence.MarketSignalCondition;
import StockMainAction.model.intelligence.MarketSignalType;
import StockMainAction.model.intelligence.SignalStrength;
import java.util.List;
import org.junit.Test;

public class ParticipantActivityEngineTest {
    private final ParticipantActivityEngine engine = new ParticipantActivityEngine();

    @Test
    public void largeCapitalRequiresCombinationAndRemainsAnonymous() {
        MarketSignal large = ParticipantActivityTestSupport.signal(
                MarketSignalType.LARGE_TRADE_ACTIVITY, 10,
                MarketSignalBias.NEUTRAL, MarketSignalCondition.ELEVATED, SignalStrength.STRONG);
        MarketSignal volume = ParticipantActivityTestSupport.signal(
                MarketSignalType.VOLUME_SURGE, 10,
                MarketSignalBias.NEUTRAL, MarketSignalCondition.ELEVATED, SignalStrength.MODERATE);
        MarketSignal flow = ParticipantActivityTestSupport.signal(
                MarketSignalType.TRADE_FLOW_PRESSURE, 10,
                MarketSignalBias.BUY_PRESSURE, MarketSignalCondition.ELEVATED, SignalStrength.MODERATE);

        ParticipantActivityEngine.Evaluation single = engine.evaluate(
                ParticipantActivityTestSupport.view(10, large));
        assertFalse(single.observations().stream().anyMatch(
                observation -> observation.activityType() == ParticipantActivityType.LARGE_CAPITAL_ACTIVITY));

        ParticipantActivityEngine.Evaluation combined = engine.evaluate(
                ParticipantActivityTestSupport.view(10, large, volume, flow));
        ParticipantActivityEngine.ActivityObservation observation = combined.observations().stream()
                .filter(value -> value.activityType() == ParticipantActivityType.LARGE_CAPITAL_ACTIVITY)
                .findFirst().orElseThrow();
        assertEquals(ParticipantActivityBias.BUY_SIDE, observation.bias());
        assertEquals(ParticipantAttributionLevel.UNKNOWN, observation.attributionLevel());
        assertFalse(observation.toString().contains("Black Shark"));
        assertFalse(observation.toString().contains("Kevin"));
    }

    @Test
    public void momentumRequiresTrendVolumeAndMatchingFlow() {
        MarketSignal trend = ParticipantActivityTestSupport.signal(
                MarketSignalType.PRICE_TREND, 5,
                MarketSignalBias.UP, MarketSignalCondition.NORMAL, SignalStrength.MODERATE);
        MarketSignal volume = ParticipantActivityTestSupport.signal(
                MarketSignalType.VOLUME_SURGE, 5,
                MarketSignalBias.NEUTRAL, MarketSignalCondition.ELEVATED, SignalStrength.MODERATE);
        MarketSignal buyFlow = ParticipantActivityTestSupport.signal(
                MarketSignalType.TRADE_FLOW_PRESSURE, 5,
                MarketSignalBias.BUY_PRESSURE, MarketSignalCondition.ELEVATED, SignalStrength.MODERATE);
        assertTrue(engine.evaluate(ParticipantActivityTestSupport.view(5, trend, volume, buyFlow))
                .observations().stream()
                .anyMatch(value -> value.activityType() == ParticipantActivityType.MOMENTUM_CHASING_ACTIVITY));

        MarketSignal sellFlow = ParticipantActivityTestSupport.signal(
                MarketSignalType.TRADE_FLOW_PRESSURE, 5,
                MarketSignalBias.SELL_PRESSURE, MarketSignalCondition.ELEVATED, SignalStrength.MODERATE);
        ParticipantActivityEngine.Evaluation conflict = engine.evaluate(
                ParticipantActivityTestSupport.view(5, trend, volume, sellFlow));
        assertTrue(conflict.conflictedTypes().contains(ParticipantActivityType.MOMENTUM_CHASING_ACTIVITY));
        assertFalse(conflict.observations().stream().anyMatch(
                value -> value.activityType() == ParticipantActivityType.MOMENTUM_CHASING_ACTIVITY));
    }

    @Test
    public void absorptionDistinguishesStablePriceFromStrongPriceMove() {
        MarketSignal sellFlow = ParticipantActivityTestSupport.signal(
                MarketSignalType.TRADE_FLOW_PRESSURE, 20,
                MarketSignalBias.SELL_PRESSURE, MarketSignalCondition.ELEVATED, SignalStrength.STRONG);
        MarketSignal large = ParticipantActivityTestSupport.signal(
                MarketSignalType.LARGE_TRADE_ACTIVITY, 20,
                MarketSignalBias.NEUTRAL, MarketSignalCondition.ELEVATED, SignalStrength.MODERATE);
        ParticipantActivityEngine.Evaluation stable = engine.evaluate(
                ParticipantActivityTestSupport.view(20, sellFlow, large));
        assertTrue(stable.observations().stream()
                .anyMatch(value -> value.activityType() == ParticipantActivityType.ABSORPTION_ACTIVITY));

        MarketSignal downTrend = ParticipantActivityTestSupport.signal(
                MarketSignalType.PRICE_TREND, 20,
                MarketSignalBias.DOWN, MarketSignalCondition.NORMAL, SignalStrength.STRONG);
        ParticipantActivityEngine.Evaluation falling = engine.evaluate(
                ParticipantActivityTestSupport.view(20, sellFlow, large, downTrend));
        assertFalse(falling.observations().stream()
                .anyMatch(value -> value.activityType() == ParticipantActivityType.ABSORPTION_ACTIVITY));
        assertTrue(falling.observations().stream()
                .anyMatch(value -> value.activityType() == ParticipantActivityType.CONCENTRATED_SELLING_ACTIVITY));
    }

    @Test
    public void liquidityPatternsRequireTheirEvidenceCombination() {
        MarketSignal thin = ParticipantActivityTestSupport.signal(
                MarketSignalType.LIQUIDITY_THINNESS, 30,
                MarketSignalBias.NEUTRAL, MarketSignalCondition.THIN, SignalStrength.MODERATE);
        MarketSignal wide = ParticipantActivityTestSupport.signal(
                MarketSignalType.SPREAD_CONDITION, 30,
                MarketSignalBias.NEUTRAL, MarketSignalCondition.WIDE, SignalStrength.MODERATE);
        MarketSignal tight = ParticipantActivityTestSupport.signal(
                MarketSignalType.SPREAD_CONDITION, 30,
                MarketSignalBias.NEUTRAL, MarketSignalCondition.TIGHT, SignalStrength.WEAK);

        ParticipantActivityEngine.Evaluation withdrawal = engine.evaluate(
                ParticipantActivityTestSupport.view(30, thin, wide));
        assertTrue(withdrawal.observations().stream().anyMatch(value ->
                value.activityType() == ParticipantActivityType.LIQUIDITY_WITHDRAWAL_ACTIVITY));

        ParticipantActivityEngine.Evaluation provision = engine.evaluate(
                ParticipantActivityTestSupport.view(30, tight));
        assertTrue(provision.observations().stream().anyMatch(value ->
                value.activityType() == ParticipantActivityType.LIQUIDITY_PROVISION_ACTIVITY));

        ParticipantActivityEngine.Evaluation singleThin = engine.evaluate(
                ParticipantActivityTestSupport.view(30, thin));
        assertFalse(singleThin.observations().stream().anyMatch(value ->
                value.activityType() == ParticipantActivityType.LIQUIDITY_WITHDRAWAL_ACTIVITY));
    }

    @Test
    public void conflictingPressureIsNotCollapsedIntoNamedTruth() {
        MarketSignal large = ParticipantActivityTestSupport.signal(
                MarketSignalType.LARGE_TRADE_ACTIVITY, 40,
                MarketSignalBias.NEUTRAL, MarketSignalCondition.ELEVATED, SignalStrength.STRONG);
        MarketSignal volume = ParticipantActivityTestSupport.signal(
                MarketSignalType.VOLUME_SURGE, 40,
                MarketSignalBias.NEUTRAL, MarketSignalCondition.ELEVATED, SignalStrength.MODERATE);
        MarketSignal buyFlow = ParticipantActivityTestSupport.signal(
                MarketSignalType.TRADE_FLOW_PRESSURE, 40,
                MarketSignalBias.BUY_PRESSURE, MarketSignalCondition.ELEVATED, SignalStrength.MODERATE);
        MarketSignal sellBook = ParticipantActivityTestSupport.signal(
                MarketSignalType.ORDER_BOOK_IMBALANCE, 40,
                MarketSignalBias.SELL_PRESSURE, MarketSignalCondition.ELEVATED, SignalStrength.MODERATE);
        ParticipantActivityEngine.Evaluation evaluation = engine.evaluate(
                ParticipantActivityTestSupport.view(40, large, volume, buyFlow, sellBook));
        ParticipantActivityEngine.ActivityObservation observation = evaluation.observations().stream()
                .filter(value -> value.activityType() == ParticipantActivityType.LARGE_CAPITAL_ACTIVITY)
                .findFirst().orElseThrow();
        assertEquals(ParticipantActivityBias.MIXED, observation.bias());
        assertEquals(SignalStrength.WEAK, observation.strength());
        assertTrue(evaluation.conflictedTypes().contains(ParticipantActivityType.LARGE_CAPITAL_ACTIVITY));
    }

    @Test
    public void temporalConfirmationAndExpiryPreventSingleTickFlicker() {
        MarketSignal large = ParticipantActivityTestSupport.signal(
                MarketSignalType.LARGE_TRADE_ACTIVITY, 50,
                MarketSignalBias.NEUTRAL, MarketSignalCondition.ELEVATED, SignalStrength.MODERATE);
        MarketSignal volume = ParticipantActivityTestSupport.signal(
                MarketSignalType.VOLUME_SURGE, 50,
                MarketSignalBias.NEUTRAL, MarketSignalCondition.ELEVATED, SignalStrength.MODERATE);
        BoundedParticipantActivityState state = new BoundedParticipantActivityState();
        ParticipantActivityEngine.Evaluation first = engine.evaluate(
                ParticipantActivityTestSupport.view(50, large, volume));
        state.apply(first);
        assertTrue(state.view(50, List.of(), List.of()).currentActivities().isEmpty());

        MarketSignal large51 = ParticipantActivityTestSupport.signal(
                MarketSignalType.LARGE_TRADE_ACTIVITY, 51,
                MarketSignalBias.NEUTRAL, MarketSignalCondition.ELEVATED, SignalStrength.MODERATE);
        MarketSignal volume51 = ParticipantActivityTestSupport.signal(
                MarketSignalType.VOLUME_SURGE, 51,
                MarketSignalBias.NEUTRAL, MarketSignalCondition.ELEVATED, SignalStrength.MODERATE);
        state.apply(engine.evaluate(ParticipantActivityTestSupport.view(51, large51, volume51)));
        assertEquals(1, state.currentSize());
        state.apply(new ParticipantActivityEngine.Evaluation(54, List.of(), List.of(), List.of(), List.of()));
        assertEquals(0, state.currentSize());
        assertTrue(state.expiryCount() >= 1);
    }
}
