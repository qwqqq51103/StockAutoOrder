package StockMainAction.model.strategy;

import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.core.OrderType;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TacticalAssessmentTest {
    @Test
    public void adaptsLegacyDecisionIntoCanonicalTacticalBias() {
        TacticalAssessment buy = new LegacyBotDecisionTacticalAdapter().assess(
                new BotDecision(BotDecision.Action.BUY, OrderType.LIMIT,
                        0.10, 0, 0.90, "buy"), 7);
        TacticalAssessment sell = new LegacyBotDecisionTacticalAdapter().assess(
                new BotDecision(BotDecision.Action.SELL, OrderType.LIMIT,
                        0.10, 0, 0.90, "sell"), 7);
        TacticalAssessment hold = new LegacyBotDecisionTacticalAdapter().assess(
                BotDecision.hold("hold"), 7);

        assertEquals(TacticalBias.BULLISH, buy.bias());
        assertTrue(buy.actionable());
        assertEquals(TacticalBias.BEARISH, sell.bias());
        assertTrue(sell.actionable());
        assertEquals(TacticalBias.NEUTRAL, hold.bias());
        assertFalse(hold.actionable());
        assertEquals(7, buy.observedTick());
    }

    @Test
    public void lowConfidenceDirectionalDecisionIsHoldSemantics() {
        TacticalAssessment assessment = new LegacyBotDecisionTacticalAdapter().assess(
                new BotDecision(BotDecision.Action.BUY, OrderType.LIMIT,
                        0.10, 0, 0.19, "weak"), 3);

        assertEquals(TacticalBias.BULLISH, assessment.bias());
        assertFalse(assessment.actionable());
    }

    @Test
    public void zeroQuantityDirectionalDecisionIsNotActionable() {
        TacticalAssessment assessment = new LegacyBotDecisionTacticalAdapter().assess(
                new BotDecision(BotDecision.Action.SELL, OrderType.LIMIT,
                        0.0, 0, 0.90, "no quantity"), 4);

        assertEquals(TacticalBias.BEARISH, assessment.bias());
        assertFalse(assessment.actionable());
    }
}
