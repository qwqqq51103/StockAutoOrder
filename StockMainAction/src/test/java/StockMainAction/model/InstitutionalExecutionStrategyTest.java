package StockMainAction.model;

import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.AgentIdentity;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.agent.GoalProgressEvaluator;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.TacticalAssessment;
import StockMainAction.model.strategy.TacticalAction;
import StockMainAction.model.strategy.TacticalBias;
import java.time.Clock;
import org.junit.Test;
import static org.junit.Assert.*;

public class InstitutionalExecutionStrategyTest {
    @Test
    public void waitAndHoldRemainDifferentInstitutionalSemantics() {
        try (StockMarketModel model = new StockMarketModel(10L, Clock.systemUTC())) {
            InstitutionalTraderAI actor = model.getInstitutionalInvestors().get(0);
            AgentIdentity identity = model.getImportantActorRegistry().findByAgentId(
                    "actor.black_shark_capital").orElseThrow().identity();
            InstitutionalOpenOrderSnapshot openOrders =
                    InstitutionalOpenOrderSnapshot.ownedBy(model.getOrderBook(), actor);
            var market = model.createInstitutionalMarketSnapshot(actor);
            AgentGoal goal = AgentGoal.created(
                    "actor.black_shark_capital.goal.strategy-test", identity.agentId(),
                    model.getStock().getName(), GoalType.REDUCE_POSITION,
                    actor.getAccount().getTotalStocks(), 1, market.tick(), "test").activate(market.tick());
            GoalProgress progress = new GoalProgressEvaluator().evaluate(goal, actor.getAccount().snapshot());
            InstitutionalExecutionContext context = new InstitutionalExecutionContext(
                    identity.agentId(), market, actor.getAccount().snapshot(), goal, progress,
                    null, market.tick(), openOrders,
                    model.getOrderBook()::getTickSize, model.getOrderBook()::adjustPriceToUnit);
            RiskAssessment normal = new RiskAssessment(
                    RiskAssessment.State.NORMAL, RiskAssessment.Cause.NONE,
                    false, false, false, false, false, 0, 0, 0.0,
                    "NORMAL", null);
            InstitutionalExecutionStrategy strategy = new InstitutionalExecutionStrategy(
                    new BlackSharkTacticalPolicyAdapter(actor));
            TacticalAssessment meaningfulOpposite = new TacticalAssessment(
                    TacticalBias.BULLISH, true, 0.8, TacticalAction.BUY,
                    "bullish", OrderType.LIMIT,
                    0.01, 0, market.tick());
            TacticalAssessment noOp = new TacticalAssessment(
                    TacticalBias.NEUTRAL, false, 0.0, TacticalAction.HOLD,
                    "no-op", OrderType.LIMIT,
                    0.0, 0, market.tick());

            ExecutionProposal wait = strategy.propose(context, meaningfulOpposite, normal);
            ExecutionProposal hold = strategy.propose(context, noOp, normal);

            assertEquals(ExecutionProposal.Disposition.WAIT, wait.disposition());
            assertEquals(ExecutionProposal.Disposition.HOLD, hold.disposition());
            assertTrue(wait.intents().isEmpty());
            assertTrue(hold.intents().isEmpty());
        }
    }
}
