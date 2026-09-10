package StockMainAction.model.bot;

import org.junit.Test;
import static org.junit.Assert.*;

public class RetailLateSessionTest {
    @Test public void opportunitiesSkipCooldownWithoutConsumingDecision() {
        AdaptiveBotStrategy bot = new AdaptiveBotStrategy(BotPersonality.BALANCED);
        assertTrue(bot.canTakeOpportunity(snapshot(20, 5_000_000)));
        assertTrue(bot.canTakeOpportunity(snapshot(20, 5_000_000)));
        assertEquals(BotDecision.Action.BUY, bot.decide(snapshot(20, 5_000_000), true).action());
        assertFalse(bot.canTakeOpportunity(snapshot(21, 5_000_000)));
        assertTrue(bot.canTakeOpportunity(snapshot(23, 5_000_000)));
        assertFalse(bot.canTakeOpportunity(snapshot(24, 4_000_000)));
    }

    @Test public void opportunitiesRespectExistingOrdersSpreadAndExposure() {
        AdaptiveBotStrategy bot = new AdaptiveBotStrategy(BotPersonality.BALANCED);
        MarketSnapshot base = snapshot(20, 5_000_000);
        assertFalse(bot.canTakeOpportunity(new MarketSnapshot(20, 100, 100, 50, 0, 0,
                99.9, 100.1, 10000, 10000, 5_000_000, 0, 5_000_000, 0, 0, 1,
                0, 50, 100, 100, 100)));
        assertFalse(bot.canTakeOpportunity(new MarketSnapshot(20, 100, 100, 50, 0, 0,
                99, 101, 10000, 10000, 5_000_000, 0)));
        assertFalse(bot.canTakeOpportunity(new MarketSnapshot(20, 100, 100, 50, 0, 0,
                99.9, 100.1, 10000, 10000, 4_000_000, 10000)));
        assertTrue(bot.canTakeOpportunity(base));
    }
    private MarketSnapshot snapshot(int tick, double cash) {
        return new MarketSnapshot(tick, 100, 100, 50, 0, 0,
                99.9, 100.1, 10000, 10000, cash, 0);
    }

    @Test public void flatBotEventuallyRecoversAfterDrawdownPause() {
        AdaptiveBotStrategy bot = new AdaptiveBotStrategy(BotPersonality.BALANCED);
        bot.decide(snapshot(0, 5_000_000));
        boolean resumed = false;
        for (int tick = 1; tick <= 1000; tick++) {
            boolean buy = bot.decide(snapshot(tick, 4_000_000), true).action() == BotDecision.Action.BUY;
            if (tick < 181) assertFalse("Must respect the full recovery interval", buy);
            resumed |= buy;
        }
        assertTrue("Flat bot with cash must resume after a bounded risk pause", resumed);
    }

    @Test public void smallUiBudgetCapsBootstrapSize() {
        AdaptiveBotStrategy bot = new AdaptiveBotStrategy(BotPersonality.BALANCED);
        bot.configure(new RetailBotConfig(RetailBotConfig.LogicMode.MIXED,
                0.001, 0.008, 30, 70, 0.2, 0.02, 3, 20));
        BotDecision decision = bot.decide(snapshot(20, 5_000_000));
        assertEquals(BotDecision.Action.BUY, decision.action());
        assertTrue(decision.quantityRatio() <= 0.001);
    }
}
