package StockMainAction.model.bot;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import StockMainAction.model.core.OrderType;
import org.junit.Test;

public class AdaptiveBotStrategyTest {
    @Test
    public void decisionIsBoundedAndUsesPublicSnapshot() {
        AdaptiveBotStrategy strategy = new AdaptiveBotStrategy();
        MarketSnapshot snapshot = new MarketSnapshot(10, 100.0, 98.0, 65.0, 1.2,
                0.8, 99.9, 100.1, 8000, 1000, 1_000_000.0, 500);
        BotDecision decision = strategy.decide(snapshot);

        assertTrue(decision.quantityRatio() >= 0.0 && decision.quantityRatio() <= 0.25);
        assertTrue(decision.confidence() >= 0.0 && decision.confidence() <= 1.0);
    }

    @Test
    public void decisionConstructorClampsUntrustedApiValues() {
        BotDecision decision = new BotDecision(BotDecision.Action.BUY, OrderType.LIMIT,
                9.0, 99, 3.0, "ok");
        assertEquals(0.25, decision.quantityRatio(), 0.0);
        assertEquals(5, decision.priceOffsetTicks());
        assertEquals(1.0, decision.confidence(), 0.0);
    }
}
