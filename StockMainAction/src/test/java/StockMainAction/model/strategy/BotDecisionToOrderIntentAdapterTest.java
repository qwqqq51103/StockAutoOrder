package StockMainAction.model.strategy;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalProgressEvaluator;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.BotPersonality;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.bot.RetailBotConfig;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.game.MarketEventDefinition;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class BotDecisionToOrderIntentAdapterTest {
    @Test
    public void convertsDecisionUsingReadOnlyAccountSnapshot() {
        AccountSnapshot account = new AccountSnapshot(10_000_000, 0, 0, 0);
        ExecutionContext context = context(GoalType.BUILD_POSITION, account);
        BotDecision decision = new BotDecision(BotDecision.Action.BUY, OrderType.LIMIT,
                0.01, 0, 0.80, "adapter");

        var intent = new BotDecisionToOrderIntentAdapter().adapt(decision, context).orElseThrow();

        assertEquals(OrderSide.BUY, intent.side());
        assertEquals(OrderType.LIMIT, intent.type());
        assertEquals(10, intent.quantity());
        assertEquals(99.0, intent.price(), 0.000001);
        assertEquals(0, account.totalStocks());
        assertEquals(10_000_000L, account.totalCashCents());
    }

    @Test
    public void holdAndUnexecutableDecisionProduceNoIntent() {
        AccountSnapshot account = new AccountSnapshot(10_000_000, 0, 0, 0);
        ExecutionContext context = context(GoalType.BUILD_POSITION, account);
        BotDecision hold = BotDecision.hold("wait");
        BotDecision noQuantity = new BotDecision(BotDecision.Action.BUY, OrderType.LIMIT,
                0.0, 0, 0.80, "zero");

        assertTrue(new BotDecisionToOrderIntentAdapter().adapt(hold, context).isEmpty());
        assertTrue(new BotDecisionToOrderIntentAdapter().adapt(noQuantity, context).isEmpty());
    }

    private static ExecutionContext context(GoalType type, AccountSnapshot account) {
        AgentGoal goal = AgentGoal.created("g", "actor.kevin", "台積電", type,
                account.totalStocks(), 5, 1, "test").activate(1);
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
