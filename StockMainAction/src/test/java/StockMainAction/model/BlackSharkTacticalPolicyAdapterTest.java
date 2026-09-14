package StockMainAction.model;

import StockMainAction.model.core.OrderType;
import StockMainAction.model.strategy.TacticalAssessment;
import StockMainAction.model.strategy.TacticalAction;
import StockMainAction.model.strategy.TacticalBias;
import org.junit.Test;
import static org.junit.Assert.*;

public class BlackSharkTacticalPolicyAdapterTest {
    @Test
    public void mapsInstitutionalDecisionWithoutCreatingBotDecisionObject() {
        InstitutionalDecision decision = new InstitutionalDecision(
                InstitutionalDecision.Action.BUY, InstitutionalDecision.Action.BUY,
                true, 0.72, 0.6, 0.72, 0.01, 1.0, 1.0, 0.0,
                100, 0.01, OrderType.LIMIT, 10.01, 1,
                "foreign limit", "偏多買進", 11, true, false, 3);

        TacticalAssessment assessment = BlackSharkTacticalPolicyAdapter.adapt(decision, 4);

        assertEquals(TacticalBias.BULLISH, assessment.bias());
        assertTrue(assessment.actionable());
        assertEquals(TacticalAction.BUY, assessment.sourceAction());
        assertEquals(OrderType.LIMIT, assessment.orderType());
        assertEquals(0.01, assessment.quantityRatio(), 0.0);
        assertEquals(1, assessment.priceOffsetTicks());
        assertEquals(4, assessment.observedTick());
    }
}
