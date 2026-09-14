package StockMainAction.model.strategy;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalProgressEvaluator;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.BotStrategy;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.bot.BotPersonality;
import StockMainAction.model.bot.RetailBotConfig;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.game.MarketEventDefinition;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class GoalExecutionStrategyTest {
    @Test
    public void buildAllowsOnlyBuyAndCallsLegacyStrategyOnce() {
        AtomicInteger calls = new AtomicInteger();
        BotStrategy legacy = snapshot -> {
            calls.incrementAndGet();
            return new BotDecision(BotDecision.Action.BUY, OrderType.LIMIT,
                    0.01, 0, 0.80, "build");
        };
        ExecutionProposal proposal = new LegacyRetailExecutionStrategy(legacy)
                .propose(context(GoalType.BUILD_POSITION, new AccountSnapshot(10_000_000, 0, 0, 0), legacy));

        assertEquals(ExecutionProposal.Disposition.ALLOWED, proposal.disposition());
        assertEquals(OrderSide.BUY, proposal.intents().get(0).side());
        assertEquals(1, calls.get());
    }

    @Test
    public void normalOppositeDirectionIsBlockedBeforeIntentCreation() {
        BotStrategy legacy = snapshot -> new BotDecision(BotDecision.Action.SELL,
                OrderType.LIMIT, 0.10, 0, 0.90, "normal sell");
        ExecutionProposal proposal = new LegacyRetailExecutionStrategy(legacy)
                .propose(context(GoalType.BUILD_POSITION, new AccountSnapshot(10_000_000, 0, 20, 0), legacy));

        assertEquals(ExecutionProposal.Disposition.BLOCKED_BY_GOAL, proposal.disposition());
        assertTrue(proposal.intents().isEmpty());
    }

    @Test
    public void structuredRiskOverrideCanOpposeGoalAndIsMarked() {
        BotStrategy legacy = snapshot -> new BotDecision(BotDecision.Action.SELL,
                OrderType.LIMIT, 0.10, 0, 0.95, "stop loss",
                BotDecision.RiskDisposition.RISK_OVERRIDE);
        ExecutionProposal proposal = new LegacyRetailExecutionStrategy(legacy)
                .propose(context(GoalType.BUILD_POSITION,
                        new AccountSnapshot(10_000_000, 0, 20, 0), legacy));

        assertEquals(ExecutionProposal.Disposition.RISK_OVERRIDE, proposal.disposition());
        assertEquals(OrderSide.SELL, proposal.intents().get(0).side());
        assertTrue(proposal.reason().contains("risk override"));
    }

    @Test
    public void reduceAllowsSellAndBlocksNormalBuy() {
        BotStrategy sell = snapshot -> new BotDecision(BotDecision.Action.SELL,
                OrderType.LIMIT, 0.10, 0, 0.90, "reduce");
        ExecutionProposal allowed = new LegacyRetailExecutionStrategy(sell)
                .propose(context(GoalType.REDUCE_POSITION,
                        new AccountSnapshot(10_000_000, 0, 20, 0), sell));
        assertEquals(ExecutionProposal.Disposition.ALLOWED, allowed.disposition());
        assertEquals(OrderSide.SELL, allowed.intents().get(0).side());

        BotStrategy buy = snapshot -> new BotDecision(BotDecision.Action.BUY,
                OrderType.LIMIT, 0.01, 0, 0.90, "normal buy");
        ExecutionProposal blocked = new LegacyRetailExecutionStrategy(buy)
                .propose(context(GoalType.REDUCE_POSITION,
                        new AccountSnapshot(10_000_000, 0, 20, 0), buy));
        assertEquals(ExecutionProposal.Disposition.BLOCKED_BY_GOAL, blocked.disposition());
        assertTrue(blocked.intents().isEmpty());
    }

    private static ExecutionContext context(
            GoalType type, AccountSnapshot account, BotStrategy ignored) {
        AgentGoal goal = AgentGoal.created("actor.kevin.goal.test", "actor.kevin", "台積電",
                type, account.totalStocks(), 5, 1, "test").activate(1);
        double cash = account.availableCashCents() / 100.0;
        int stocks = account.availableStocks();
        MarketSnapshot snapshot = new MarketSnapshot(1, 100.0, 100.0, 50.0, 0.0, 0.0,
                99.0, 101.0, 1_000, 1_000, cash, stocks,
                account.totalCashCents() / 100.0, account.totalStocks(),
                stocks > 0 ? 100.0 : 0.0, 0, 0.0, 50.0, 100.0, 1_000.0, 10);
        return new ExecutionContext("actor.kevin", snapshot, account, goal,
                new GoalProgressEvaluator().evaluate(goal, account),
                BotPersonality.BREAKOUT_SCOUT, MarketEventDefinition.Effect.none(),
                RetailBotConfig.defaults(), 1, false, 0, 0.05,
                price -> 0.01, price -> Math.round(price * 100.0) / 100.0);
    }
}
