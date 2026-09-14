package StockMainAction.model.agent;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.policy.KevinTacticalPolicyAdapter;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.BotPersonality;
import StockMainAction.model.bot.BotStrategy;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.bot.RetailBotConfig;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.model.strategy.ExecutionContext;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.GoalAwareRetailExecutionStrategy;
import StockMainAction.model.strategy.LegacyBotDecisionTacticalAdapter;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class NamedAgentRuntimeContractTest {
    @Test
    public void canonicalTacticalAssessmentDoesNotReevaluateLegacySource() {
        AtomicInteger calls = new AtomicInteger();
        BotStrategy source = snapshot -> {
            calls.incrementAndGet();
            return new BotDecision(BotDecision.Action.BUY, OrderType.LIMIT,
                    0.01, 0, 0.90, "canonical buy");
        };
        KevinTacticalPolicyAdapter policy = new KevinTacticalPolicyAdapter(source);
        AccountSnapshot account = new AccountSnapshot(1_000_000, 0, 0, 0);
        MarketSnapshot snapshot = snapshot(1, account, 0);
        AgentRuntimeContext runtimeContext = AgentRuntimeContext.observation(
                identity(), snapshot, account, MarketEventDefinition.Effect.none(),
                0, 0);

        TacticalAssessment tactical = policy.assess(runtimeContext);
        ExecutionContext executionContext = executionContext(
                GoalType.BUILD_POSITION, account, snapshot, GoalState.ACTIVE);
        ExecutionProposal proposal = new GoalAwareRetailExecutionStrategy(source)
                .propose(executionContext, tactical, normalRisk());

        assertEquals(1, calls.get());
        assertEquals(ExecutionProposal.Disposition.ALLOWED, proposal.disposition());
        assertEquals(OrderSide.BUY, proposal.intents().get(0).side());
    }

    @Test
    public void canonicalWaitAndHoldBothProduceZeroIntent() {
        AccountSnapshot account = new AccountSnapshot(1_000_000, 0, 20, 0);
        MarketSnapshot snapshot = snapshot(1, account, 0);
        ExecutionContext build = executionContext(
                GoalType.BUILD_POSITION, account, snapshot, GoalState.ACTIVE);

        TacticalAssessment opposite = new LegacyBotDecisionTacticalAdapter().assess(
                new BotDecision(BotDecision.Action.SELL, OrderType.LIMIT,
                        0.10, 0, 0.90, "opposite"), 1);
        LegacyBotDecisionTacticalAdapter adapter = new LegacyBotDecisionTacticalAdapter();
        ExecutionProposal wait = new GoalAwareRetailExecutionStrategy(
                s -> adapter.toLegacyDecision(opposite))
                .propose(build, opposite, normalRisk());

        TacticalAssessment holdAssessment = adapter.assess(BotDecision.hold("no signal"), 1);
        ExecutionProposal hold = new GoalAwareRetailExecutionStrategy(
                s -> adapter.toLegacyDecision(holdAssessment))
                .propose(build, holdAssessment, normalRisk());

        assertEquals(ExecutionProposal.Disposition.WAIT, wait.disposition());
        assertTrue(wait.intents().isEmpty());
        assertEquals(ExecutionProposal.Disposition.HOLD, hold.disposition());
        assertTrue(hold.intents().isEmpty());
    }

    @Test
    public void executionProposalRetainsZeroToManyCardinality() {
        OrderIntent bid = OrderIntent.limit(OrderSide.BUY, 2, 99.0, "bid");
        OrderIntent ask = OrderIntent.limit(OrderSide.SELL, 3, 101.0, "ask");
        ExecutionProposal proposal = new ExecutionProposal(
                List.of(bid, ask), ExecutionProposal.Disposition.ALLOWED, "two intents");

        assertEquals(2, proposal.intents().size());
        assertEquals(OrderSide.BUY, proposal.intents().get(0).side());
        assertEquals(OrderSide.SELL, proposal.intents().get(1).side());
    }

    private static RiskAssessment normalRisk() {
        return new RiskAssessment(
                RiskAssessment.State.NORMAL, RiskAssessment.Cause.NONE,
                false, false, false, false, false, 0, 0, 0.0, "NONE", null);
    }

    private static ExecutionContext executionContext(
            GoalType type, AccountSnapshot account, MarketSnapshot snapshot, GoalState state) {
        AgentGoal goal = AgentGoal.created(
                "actor.test.goal.1", "actor.test", "TEST", type,
                account.totalStocks(), 5, 1, "test").activate(1);
        if (state == GoalState.PAUSED) goal = goal.pause(snapshot.tick());
        return new ExecutionContext(
                "actor.test", snapshot, account, goal,
                new GoalProgressEvaluator().evaluate(goal, account),
                BotPersonality.BREAKOUT_SCOUT, MarketEventDefinition.Effect.none(),
                RetailBotConfig.defaults(), snapshot.tick(), false, 0, 0.05,
                price -> 0.01, price -> price);
    }

    private static AgentIdentity identity() {
        return new AgentIdentity(
                "actor.test", "Test actor", "TEST", "trader.test", "RETAIL", false,
                "test identity");
    }

    private static MarketSnapshot snapshot(int tick, AccountSnapshot account, int openOrders) {
        return new MarketSnapshot(
                tick, 100.0, 100.0, 50.0, 0.0, 0.0,
                99.0, 101.0, 1_000, 1_000,
                account.availableCashCents() / 100.0, account.availableStocks(),
                account.totalCashCents() / 100.0, account.totalStocks(),
                account.totalStocks() > 0 ? 100.0 : 0.0, openOrders,
                0.0, 50.0, 100.0, 1_000.0, 10);
    }
}
