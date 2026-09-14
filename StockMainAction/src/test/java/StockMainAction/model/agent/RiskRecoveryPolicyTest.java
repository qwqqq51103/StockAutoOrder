package StockMainAction.model.agent;

import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.core.OrderType;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class RiskRecoveryPolicyTest {
    @Test
    public void recoveryRequiresStableSafeTicksAfterRiskEpisode() {
        RiskRecoveryPolicy policy = new RiskRecoveryPolicy(3, 20);
        RiskRecoveryPolicy.Evaluation breached = policy.evaluate(
                "actor.kevin.goal.1", snapshot(1, 80.0, 100.0, 100, 0), null, 0);
        RiskRecoveryPolicy.Evaluation safe1 = policy.evaluate(
                "actor.kevin.goal.1", snapshot(2, 80.0, 100.0, 1, 0), null, 1);
        RiskRecoveryPolicy.Evaluation safe2 = policy.evaluate(
                "actor.kevin.goal.1", snapshot(3, 80.0, 100.0, 1, 0), null, 2);
        RiskRecoveryPolicy.Evaluation safe3 = policy.evaluate(
                "actor.kevin.goal.1", snapshot(4, 80.0, 100.0, 1, 0), null, 3);

        assertTrue(breached.defensiveRequired());
        assertEquals(RiskRecoveryPolicy.Cause.STOP_DISTANCE, breached.cause());
        assertFalse(safe1.resolved());
        assertFalse(safe2.resolved());
        assertTrue(safe3.resolved());
        assertTrue(safe3.recoverySafe());
        assertEquals(RiskRecoveryPolicy.State.RESOLVED, safe3.state());
        assertEquals(3, safe3.stableTicks());
    }

    @Test
    public void openOrdersPreventRecoveryAndKeepPauseBounded() {
        RiskRecoveryPolicy policy = new RiskRecoveryPolicy(2, 10);
        RiskRecoveryPolicy.Evaluation evaluation = policy.evaluate(
                "actor.kevin.goal.2", snapshot(1, 100.0, 100.0, 20, 1), null, 4);

        assertFalse(evaluation.recoverySafe());
        assertFalse(evaluation.resolved());
        assertEquals(RiskRecoveryPolicy.Cause.OPEN_ORDER_OBSTRUCTION, evaluation.cause());
        assertEquals(0, evaluation.stableTicks());
    }

    @Test
    public void maxPauseFallbackKeepsBoundedDefensiveMaintenanceAvailable() {
        RiskRecoveryPolicy policy = new RiskRecoveryPolicy(2, 2);
        RiskRecoveryPolicy.Evaluation evaluation = policy.evaluate(
                "actor.kevin.goal.3", snapshot(1, 80.0, 100.0, 20, 0), null, 2);

        BotDecision defensive = policy.defensiveDecision(evaluation, null,
                snapshot(1, 80.0, 100.0, 20, 0));

        assertTrue(evaluation.fallbackActive());
        assertFalse(evaluation.resolved());
        assertEquals(RiskRecoveryPolicy.State.FALLBACK, evaluation.state());
        assertNotNull(defensive);
        assertEquals(BotDecision.Action.SELL, defensive.action());
        assertEquals(OrderType.MARKET, defensive.orderType());
        assertEquals(BotDecision.RiskDisposition.RISK_OVERRIDE,
                defensive.riskDisposition());
    }

    private static MarketSnapshot snapshot(
            int tick, double price, double averageCost, int stocks, int openOrders) {
        return new MarketSnapshot(tick, price, price, 50.0, 0.0, 0.0,
                99.0, 101.0, 1_000, 1_000, 100_000.0, stocks,
                100_000.0, stocks, averageCost, openOrders,
                0.0, 50.0, price, 1_000.0, 10);
    }
}
