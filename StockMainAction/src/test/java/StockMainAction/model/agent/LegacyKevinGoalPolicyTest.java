package StockMainAction.model.agent;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.bot.BotPersonality;
import StockMainAction.model.bot.MarketSnapshot;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class LegacyKevinGoalPolicyTest {
    private final LegacyKevinGoalPolicy policy = new LegacyKevinGoalPolicy();

    @Test
    public void selectsBuildFromCurrentAccountBeforeAnyBotDecision() {
        var proposal = policy.propose(snapshot(1, 100.0, 0),
                new AccountSnapshot(10_000_000, 0, 0, 0), BotPersonality.BREAKOUT_SCOUT)
                .orElseThrow();

        assertEquals(GoalType.BUILD_POSITION, proposal.goalType());
        assertEquals(42, proposal.targetDeltaShares());
        assertEquals("legacy-target-exposure", proposal.reasonCategory());
    }

    @Test
    public void selectsReduceWhenSettledHoldingExceedsLegacyTarget() {
        var proposal = policy.propose(snapshot(1, 100.0, 1_000),
                new AccountSnapshot(0, 0, 1_000, 0), BotPersonality.BREAKOUT_SCOUT)
                .orElseThrow();

        assertEquals(GoalType.REDUCE_POSITION, proposal.goalType());
        assertTrue(proposal.targetDeltaShares() > 0);
    }

    private static MarketSnapshot snapshot(int tick, double price, int stocks) {
        return new MarketSnapshot(tick, price, price, 50.0, 0.0, 0.0,
                price - 0.1, price + 0.1, 1_000, 1_000,
                100_000, stocks, 100_000, stocks, stocks == 0 ? 0.0 : price,
                0, 0.0, 50.0, price, 1_000.0, 10);
    }
}
