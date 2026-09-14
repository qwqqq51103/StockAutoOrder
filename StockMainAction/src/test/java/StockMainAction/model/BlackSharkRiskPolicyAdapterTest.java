package StockMainAction.model;

import StockMainAction.model.agent.AgentIdentity;
import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.AgentRuntimeContext;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.game.MarketEventDefinition;
import java.time.Clock;
import org.junit.Test;
import static org.junit.Assert.*;

public class BlackSharkRiskPolicyAdapterTest {
    @Test
    public void invalidMarketIsDefensiveWithoutKevinRecoveryState() {
        try (StockMarketModel model = new StockMarketModel(42L, Clock.systemUTC())) {
            InstitutionalTraderAI actor = model.getInstitutionalInvestors().get(0);
            AgentIdentity identity = model.getImportantActorRegistry().findByAgentId(
                    "actor.black_shark_capital").orElseThrow().identity();
            MarketSnapshot invalid = new MarketSnapshot(
                    0, 0.0, 0.0, 0.0, 0.0, 0.0,
                    0.0, 0.0, 0, 0, actor.getAccount().getAvailableFunds(),
                    actor.getAccount().getStockInventory());
            AgentRuntimeContext context = AgentRuntimeContext.observation(
                    identity, invalid, actor.getAccount().snapshot(),
                    MarketEventDefinition.Effect.none(), 0, 0);
            AgentGoal goal = AgentGoal.created(
                    "actor.black_shark_capital.goal.test", identity.agentId(),
                    model.getStock().getName(), GoalType.BUILD_POSITION,
                    actor.getAccount().getTotalStocks(), 1, 0, "test").activate(0);

            RiskAssessment risk = new BlackSharkRiskPolicyAdapter(
                    new BlackSharkTacticalPolicyAdapter(actor)).assess(context, goal, null);

            assertEquals(RiskAssessment.State.DEFENSIVE, risk.state());
            assertEquals(RiskAssessment.Cause.INVALID_MARKET, risk.cause());
            assertTrue(risk.defensiveRequired());
        }
    }
}
