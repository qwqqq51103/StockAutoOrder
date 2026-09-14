package StockMainAction.model.bot;

import StockMainAction.model.core.OrderType;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class BotDecisionRiskDispositionTest {
    @Test
    public void legacySixArgumentConstructorDefaultsToNormalRisk() {
        BotDecision decision = new BotDecision(BotDecision.Action.SELL, OrderType.MARKET,
                0.10, 0, 0.90, "legacy");
        assertEquals(BotDecision.RiskDisposition.NORMAL, decision.riskDisposition());
    }

    @Test
    public void riskOverrideIsStructuredMetadata() {
        BotDecision decision = new BotDecision(BotDecision.Action.SELL, OrderType.MARKET,
                0.10, 0, 0.90, "stop",
                BotDecision.RiskDisposition.RISK_OVERRIDE);
        assertEquals(BotDecision.RiskDisposition.RISK_OVERRIDE, decision.riskDisposition());
    }

    @Test
    public void defensiveRiskPlanIsPropagatedAsStructuredMetadata() {
        MarketSnapshot snapshot = new MarketSnapshot(1, 100.0, 100.0, 50.0, 1.0, 0.0,
                99.0, 101.0, 1_000, 1_000, 100_000, 20);
        BotMarketFeatures features = new BotMarketFeatures(MarketRegime.RANGE,
                0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.01);
        BotRiskManager.RiskPlan plan = new BotRiskManager.RiskPlan(
                BotDecision.Action.SELL, 0.10, 0.90, true, false, "stop");

        BotDecision decision = new SmartOrderPlanner().build(
                plan, snapshot, features, StrategyArm.BREAKOUT);

        assertEquals(BotDecision.RiskDisposition.RISK_OVERRIDE, decision.riskDisposition());
    }
}
