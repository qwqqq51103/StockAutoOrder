package StockMainAction.model.bot;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Verifies that the Kevin-only external cadence seam preserves source semantics. */
public class AdaptiveBotCooldownCommitModeTest {
    @Test
    public void externalOutcomeModeDoesNotCommitLegacySourceCooldown() {
        AdaptiveBotStrategy bot = new AdaptiveBotStrategy(BotPersonality.BALANCED);
        bot.configureCooldownCommitMode(CooldownCommitMode.EXTERNAL_EXECUTION_OUTCOME);

        BotDecision first = bot.decide(snapshot(20, 5_000_000), true);

        assertEquals(BotDecision.Action.BUY, first.action());
        assertTrue("source must expose its computed wait to the external policy",
                bot.suggestedTradeCooldownTicks() > 0);
        assertTrue("external mode must leave the source opportunity gate readable",
                bot.canTakeOpportunity(snapshot(21, 5_000_000)));

        BotDecision second = bot.decide(snapshot(21, 5_000_000), true);
        assertTrue("external mode must not return the legacy source cooldown reason",
                !second.reason().contains("風控冷卻"));
    }

    @Test
    public void switchingBackToLegacyRestoresSourceOwnedCooldown() {
        AdaptiveBotStrategy bot = new AdaptiveBotStrategy(BotPersonality.BALANCED);
        bot.configureCooldownCommitMode(CooldownCommitMode.EXTERNAL_EXECUTION_OUTCOME);
        assertEquals(BotDecision.Action.BUY,
                bot.decide(snapshot(20, 5_000_000), true).action());

        bot.configureCooldownCommitMode(CooldownCommitMode.LEGACY_SOURCE_DECISION);
        assertEquals(BotDecision.Action.BUY,
                bot.decide(snapshot(21, 5_000_000), true).action());
        assertTrue("legacy mode must expose a newly committed source deadline",
                !bot.canTakeOpportunity(snapshot(22, 5_000_000)));
    }

    private static MarketSnapshot snapshot(int tick, double cash) {
        return new MarketSnapshot(tick, 100, 100, 50, 0, 0,
                99.9, 100.1, 10_000, 10_000, cash, 0);
    }
}
