package StockMainAction.application.intelligence;

import static org.junit.Assert.assertEquals;

import StockMainAction.model.intelligence.MarketSignal;
import StockMainAction.model.intelligence.MarketSignalBias;
import StockMainAction.model.intelligence.MarketSignalCondition;
import StockMainAction.model.intelligence.MarketSignalType;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.model.intelligence.SignalStrength;
import StockMainAction.model.intelligence.activity.BoundedParticipantActivityState;
import StockMainAction.model.intelligence.activity.ParticipantActivityEngine;
import StockMainAction.model.intelligence.activity.ParticipantActivityTestSupport;
import StockMainAction.model.intelligence.activity.ParticipantActivityView;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** Proves that the bounded L2 interpreter has exact replay for a fixed public sequence. */
public class ParticipantActivityDeterminismTest {

    @Test
    public void fixedEvidenceSequenceReplaysExactlyOneHundredTimes() {
        List<PublicMarketIntelligenceView> sequence = fixedEvidenceSequence();
        List<ParticipantActivityView> expected = replay(sequence);

        for (int replay = 0; replay < 100; replay++) {
            assertEquals("replay " + replay, expected, replay(sequence));
        }
    }

    private static List<ParticipantActivityView> replay(
            List<PublicMarketIntelligenceView> sequence) {
        ParticipantActivityEngine engine = new ParticipantActivityEngine();
        BoundedParticipantActivityState state = new BoundedParticipantActivityState();
        List<ParticipantActivityView> result = new ArrayList<>();
        for (PublicMarketIntelligenceView input : sequence) {
            ParticipantActivityEngine.Evaluation evaluation = engine.evaluate(input);
            state.apply(evaluation);
            result.add(state.view(input.sourceTick(), evaluation.insufficientEvidence(), evaluation.deferredTypes()));
        }
        return result;
    }

    private static List<PublicMarketIntelligenceView> fixedEvidenceSequence() {
        List<PublicMarketIntelligenceView> sequence = new ArrayList<>();
        for (int tick = 0; tick < 30; tick++) {
            sequence.add(frame(tick, signalsFor(tick)));
        }
        return sequence;
    }

    private static MarketSignal[] signalsFor(int tick) {
        if (tick < 3) {
            return new MarketSignal[] {
                signal(MarketSignalType.LARGE_TRADE_ACTIVITY, tick,
                        MarketSignalBias.NEUTRAL, MarketSignalCondition.ELEVATED),
                signal(MarketSignalType.VOLUME_SURGE, tick,
                        MarketSignalBias.NEUTRAL, MarketSignalCondition.ELEVATED),
                signal(MarketSignalType.TRADE_FLOW_PRESSURE, tick,
                        MarketSignalBias.BUY_PRESSURE, MarketSignalCondition.ELEVATED)
            };
        }
        if (tick < 6) {
            return new MarketSignal[] {
                signal(MarketSignalType.PRICE_TREND, tick,
                        MarketSignalBias.UP, MarketSignalCondition.ELEVATED),
                signal(MarketSignalType.VOLUME_SURGE, tick,
                        MarketSignalBias.NEUTRAL, MarketSignalCondition.ELEVATED),
                signal(MarketSignalType.TRADE_FLOW_PRESSURE, tick,
                        MarketSignalBias.BUY_PRESSURE, MarketSignalCondition.ELEVATED)
            };
        }
        if (tick < 9) {
            return new MarketSignal[] {
                signal(MarketSignalType.PRICE_TREND, tick,
                        MarketSignalBias.DOWN, MarketSignalCondition.ELEVATED),
                signal(MarketSignalType.LARGE_TRADE_ACTIVITY, tick,
                        MarketSignalBias.NEUTRAL, MarketSignalCondition.ELEVATED),
                signal(MarketSignalType.TRADE_FLOW_PRESSURE, tick,
                        MarketSignalBias.SELL_PRESSURE, MarketSignalCondition.ELEVATED),
                signal(MarketSignalType.ORDER_BOOK_IMBALANCE, tick,
                        MarketSignalBias.SELL_PRESSURE, MarketSignalCondition.ELEVATED)
            };
        }
        if (tick < 12) {
            return new MarketSignal[] {
                signal(MarketSignalType.SPREAD_CONDITION, tick,
                        MarketSignalBias.BALANCED, MarketSignalCondition.TIGHT)
            };
        }
        if (tick < 15) {
            return new MarketSignal[] {
                signal(MarketSignalType.SPREAD_CONDITION, tick,
                        MarketSignalBias.NEUTRAL, MarketSignalCondition.WIDE),
                signal(MarketSignalType.LIQUIDITY_THINNESS, tick,
                        MarketSignalBias.NEUTRAL, MarketSignalCondition.THIN)
            };
        }
        if (tick < 18) {
            return new MarketSignal[] {
                signal(MarketSignalType.PRICE_TREND, tick,
                        MarketSignalBias.UP, MarketSignalCondition.ELEVATED),
                signal(MarketSignalType.VOLUME_SURGE, tick,
                        MarketSignalBias.NEUTRAL, MarketSignalCondition.ELEVATED),
                signal(MarketSignalType.TRADE_FLOW_PRESSURE, tick,
                        MarketSignalBias.SELL_PRESSURE, MarketSignalCondition.ELEVATED)
            };
        }
        if (tick < 21) {
            return new MarketSignal[] {
                signal(MarketSignalType.SPREAD_CONDITION, tick,
                        MarketSignalBias.NEUTRAL, MarketSignalCondition.WIDE),
                signal(MarketSignalType.LIQUIDITY_THINNESS, tick,
                        MarketSignalBias.NEUTRAL, MarketSignalCondition.THIN),
                signal(MarketSignalType.ORDER_BOOK_IMBALANCE, tick,
                        MarketSignalBias.BALANCED, MarketSignalCondition.UNKNOWN)
            };
        }
        return new MarketSignal[0];
    }

    private static PublicMarketIntelligenceView frame(
            long tick, MarketSignal[] signals) {
        return ParticipantActivityTestSupport.view(tick, signals);
    }

    private static MarketSignal signal(
            MarketSignalType type,
            long tick,
            MarketSignalBias bias,
            MarketSignalCondition condition) {
        return ParticipantActivityTestSupport.signal(
                type, tick, bias, condition, SignalStrength.MODERATE);
    }
}
