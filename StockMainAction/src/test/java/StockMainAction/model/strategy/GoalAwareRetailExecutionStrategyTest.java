package StockMainAction.model.strategy;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalProgressEvaluator;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.RiskRecoveryPolicy;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.BotPersonality;
import StockMainAction.model.bot.BotStrategy;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.bot.RetailBotConfig;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.game.MarketEventDefinition;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GoalAwareRetailExecutionStrategyTest {
    @Test
    public void normalOppositeDirectionIsWaitForBuildAndReduce() {
        BotStrategy sell = snapshot -> new BotDecision(BotDecision.Action.SELL,
                OrderType.LIMIT, 0.10, 0, 0.90, "normal sell");
        ExecutionProposal buildWait = new GoalAwareRetailExecutionStrategy(sell)
                .propose(context(GoalType.BUILD_POSITION, new AccountSnapshot(10_000_000, 0, 20, 0),
                        snapshot(1, 100.0, 99.0, 101.0, 0.0, 1_000, 1_000), GoalState.ACTIVE));

        BotStrategy buy = snapshot -> new BotDecision(BotDecision.Action.BUY,
                OrderType.LIMIT, 0.01, 0, 0.90, "normal buy");
        ExecutionProposal reduceWait = new GoalAwareRetailExecutionStrategy(buy)
                .propose(context(GoalType.REDUCE_POSITION, new AccountSnapshot(10_000_000, 0, 20, 0),
                        snapshot(1, 100.0, 99.0, 101.0, 0.0, 1_000, 1_000), GoalState.ACTIVE));

        assertEquals(ExecutionProposal.Disposition.WAIT, buildWait.disposition());
        assertEquals(ExecutionProposal.Disposition.WAIT, reduceWait.disposition());
        assertEquals("TACTICAL_OPPOSITE", buildWait.reasonCode());
        assertEquals("TACTICAL_OPPOSITE", reduceWait.reasonCode());
        assertEquals(ExecutionUrgency.DEFERRED, buildWait.urgency());
        assertEquals(ExecutionStyle.PASSIVE, buildWait.style());
        assertTrue(buildWait.intents().isEmpty());
        assertTrue(reduceWait.intents().isEmpty());
    }

    @Test
    public void holdRemainsSeparateWhenTacticalEvidenceIsNotExecutable() {
        BotStrategy hold = snapshot -> BotDecision.hold("no signal");
        ExecutionProposal proposal = new GoalAwareRetailExecutionStrategy(hold)
                .propose(context(GoalType.BUILD_POSITION, new AccountSnapshot(10_000_000, 0, 0, 0),
                        snapshot(1, 100.0, 99.0, 101.0, 0.0, 1_000, 1_000), GoalState.ACTIVE));

        assertEquals(ExecutionProposal.Disposition.HOLD, proposal.disposition());
        assertEquals("NO_ACTIONABLE_TACTICAL", proposal.reasonCode());
        assertTrue(proposal.intents().isEmpty());
    }

    @Test
    public void passiveStyleChangesMarketDecisionToPatientLimitIntent() {
        BotStrategy buy = snapshot -> new BotDecision(BotDecision.Action.BUY,
                OrderType.MARKET, 0.01, 0, 0.90, "buy in wide market");
        ExecutionProposal proposal = new GoalAwareRetailExecutionStrategy(buy)
                .propose(context(GoalType.BUILD_POSITION, new AccountSnapshot(10_000_000, 0, 0, 0),
                        snapshot(1, 100.0, 98.0, 102.0, 0.0, 1_000, 1_000), GoalState.ACTIVE));

        assertEquals(ExecutionProposal.Disposition.ALLOWED, proposal.disposition());
        assertEquals(ExecutionStyle.PASSIVE, proposal.style());
        assertEquals(OrderType.LIMIT, proposal.intents().get(0).type());
        assertEquals(OrderSide.BUY, proposal.intents().get(0).side());
    }

    @Test
    public void aggressiveStyleChangesUrgentLiquidDecisionToMarketIntent() {
        BotStrategy buy = snapshot -> new BotDecision(BotDecision.Action.BUY,
                OrderType.LIMIT, 0.01, 0, 0.90, "buy with liquidity");
        ExecutionProposal proposal = new GoalAwareRetailExecutionStrategy(buy)
                .propose(context(GoalType.BUILD_POSITION, new AccountSnapshot(10_000_000, 0, 0, 0),
                        snapshot(1, 100.0, 99.9, 100.1, 0.0, 100, 100), GoalState.ACTIVE));

        assertEquals(ExecutionUrgency.URGENT, proposal.urgency());
        assertEquals(ExecutionStyle.AGGRESSIVE, proposal.style());
        assertEquals(OrderType.MARKET, proposal.intents().get(0).type());
        assertEquals(10, proposal.intents().get(0).quantity());
    }

    @Test
    public void riskOverrideProducesBoundedDefensiveSellWithoutChangingGoal() {
        BotStrategy stop = snapshot -> new BotDecision(BotDecision.Action.SELL,
                OrderType.LIMIT, 0.10, 0, 0.95, "stop loss",
                BotDecision.RiskDisposition.RISK_OVERRIDE);
        AccountSnapshot account = new AccountSnapshot(10_000_000, 0, 20, 0);
        ExecutionContext context = context(GoalType.BUILD_POSITION, account,
                snapshot(1, 80.0, 79.0, 81.0, 0.0, 1_000, 1_000), GoalState.ACTIVE);

        ExecutionProposal proposal = new GoalAwareRetailExecutionStrategy(stop).propose(context);

        assertEquals(ExecutionProposal.Disposition.RISK_OVERRIDE, proposal.disposition());
        assertEquals(ExecutionStyle.DEFENSIVE, proposal.style());
        assertEquals(OrderSide.SELL, proposal.intents().get(0).side());
        assertEquals(OrderType.MARKET, proposal.intents().get(0).type());
        assertEquals(GoalState.ACTIVE, context.goal().state());
    }

    @Test
    public void pausedGoalDoesNotResumeOrCreateNormalIntentInsideStrategy() {
        BotStrategy buy = snapshot -> new BotDecision(BotDecision.Action.BUY,
                OrderType.LIMIT, 0.01, 0, 0.90, "buy while paused");
        ExecutionProposal proposal = new GoalAwareRetailExecutionStrategy(
                buy, new BotDecisionToOrderIntentAdapter(),
                new LegacyBotDecisionTacticalAdapter(), new RiskRecoveryPolicy(3, 4))
                .propose(context(GoalType.BUILD_POSITION, new AccountSnapshot(10_000_000, 0, 20, 0),
                        snapshot(2, 100.0, 99.0, 101.0, 0.0, 1_000, 1_000), GoalState.PAUSED));

        assertEquals(ExecutionProposal.Disposition.RISK_OVERRIDE, proposal.disposition());
        assertEquals("RISK_PAUSE_RECOVERING", proposal.reasonCode());
        assertTrue(proposal.intents().isEmpty());
        assertFalse(proposal.reason().isEmpty());
    }

    private static ExecutionContext context(
            GoalType type,
            AccountSnapshot account,
            MarketSnapshot snapshot,
            GoalState state) {
        AgentGoal goal = AgentGoal.created("actor.kevin.goal.test", "actor.kevin", "台積電",
                type, account.totalStocks(), 5, 1, "test").activate(1);
        if (state == GoalState.PAUSED) goal = goal.pause(snapshot.tick());
        return new ExecutionContext("actor.kevin", snapshot, account, goal,
                new GoalProgressEvaluator().evaluate(goal, account),
                BotPersonality.BREAKOUT_SCOUT, MarketEventDefinition.Effect.none(),
                RetailBotConfig.defaults(), snapshot.tick(), false, 0, 0.05,
                price -> 0.01, price -> Math.round(price * 100.0) / 100.0);
    }

    private static MarketSnapshot snapshot(
            int tick, double price, double bestBid, double bestAsk, double volatility,
            int bidVolume, int askVolume) {
        return new MarketSnapshot(tick, price, price, 50.0, volatility, 0.0,
                bestBid, bestAsk, bidVolume, askVolume, 100_000.0, 20,
                100_000.0, 20, 100.0, 0, 0.0, 50.0, price, 1_000.0, 10);
    }
}
