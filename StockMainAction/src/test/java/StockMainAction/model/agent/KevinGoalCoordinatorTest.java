package StockMainAction.model.agent;

import StockMainAction.model.RetailInvestorAI;
import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.BotPersonality;
import StockMainAction.model.bot.BotStrategy;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.bot.RetailBotConfig;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.user.UserAccount;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class KevinGoalCoordinatorTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void createsGoalBeforeAllowingLegacyBuildDecision() {
        RetailInvestorAI owner = new RetailInvestorAI(100_000, "Kevin-test", null,
                new java.util.Random(1), CLOCK);
        AtomicInteger calls = new AtomicInteger();
        BotStrategy legacy = snapshot -> {
            calls.incrementAndGet();
            return new BotDecision(BotDecision.Action.BUY, OrderType.LIMIT,
                    0.01, 0, 0.80, "build");
        };
        KevinGoalCoordinator coordinator = new KevinGoalCoordinator(
                "actor.kevin", "台積電", owner, legacy, BotPersonality.BREAKOUT_SCOUT);

        KevinGoalCoordinator.DecisionCycle cycle = coordinator.prepare(
                snapshot(1, owner.getAccount().snapshot()), RetailBotConfig.defaults(),
                MarketEventDefinition.Effect.none(), false, true, 0, 0.05,
                price -> 0.01, price -> Math.round(price * 100.0) / 100.0);

        AgentGoal goal = coordinator.currentGoal().orElseThrow();
        assertEquals(GoalType.BUILD_POSITION, goal.goalType());
        assertEquals(GoalState.ACTIVE, goal.state());
        assertEquals("actor.kevin.goal.1", goal.goalId());
        assertEquals(1, calls.get());
        assertEquals(ExecutionProposal.Disposition.ALLOWED, cycle.proposal().disposition());
        assertEquals(OrderSide.BUY, cycle.proposal().intents().get(0).side());
        assertEquals(2, coordinator.goalHistory().size()); // CREATED then ACTIVE
    }

    @Test
    public void onlyActualSettlementCompletesTheExistingGoal() {
        RetailInvestorAI owner = new RetailInvestorAI(100_000, "Kevin-settle", null,
                new java.util.Random(2), CLOCK);
        BotStrategy legacy = snapshot -> new BotDecision(BotDecision.Action.BUY,
                OrderType.LIMIT, 0.01, 0, 0.80, "build");
        KevinGoalCoordinator coordinator = new KevinGoalCoordinator(
                "actor.kevin", "台積電", owner, legacy, BotPersonality.BREAKOUT_SCOUT);
        coordinator.prepare(snapshot(1, owner.getAccount().snapshot()), RetailBotConfig.defaults(),
                MarketEventDefinition.Effect.none(), false, true, 0, 0.05,
                price -> 0.01, price -> price);

        AgentGoal goal = coordinator.currentGoal().orElseThrow();
        int target = goal.targetDeltaShares();
        assertFalse(coordinator.lastProgress().orElseThrow().completed());

        UserAccount seller = new UserAccount(100_000, target);
        assertTrue(seller.freezeStocks(target));
        UserAccount.settleTrade(owner.getAccount(), seller, 0, target * 100.0,
                target, false, true);
        assertEquals(target, owner.getAccount().getTotalStocks());

        GoalProgress progress = coordinator.onAfterSettlement(2).orElseThrow();
        assertTrue(progress.completed());
        assertEquals(GoalState.COMPLETED, coordinator.currentGoal().orElseThrow().state());

        // A terminal Goal is not replaced again within the same tick.
        KevinGoalCoordinator.DecisionCycle sameTick = coordinator.prepare(
                snapshot(2, owner.getAccount().snapshot()), RetailBotConfig.defaults(),
                MarketEventDefinition.Effect.none(), false, true, 0, 0.05,
                price -> 0.01, price -> price);
        assertEquals(ExecutionProposal.Disposition.HOLD, sameTick.proposal().disposition());
    }

    @Test
    public void riskOverridePausesGoalAndCanProduceOppositeIntent() {
        RetailInvestorAI owner = new RetailInvestorAI(100_000, "Kevin-risk", null,
                new java.util.Random(3), CLOCK);
        UserAccount source = new UserAccount(100_000, 20);
        assertTrue(source.freezeStocks(20));
        UserAccount.settleTrade(owner.getAccount(), source, 0, 2_000, 20, false, true);
        BotStrategy legacy = snapshot -> new BotDecision(BotDecision.Action.SELL,
                OrderType.LIMIT, 0.10, 0, 0.95, "stop loss",
                BotDecision.RiskDisposition.RISK_OVERRIDE);
        KevinGoalCoordinator coordinator = new KevinGoalCoordinator(
                "actor.kevin", "台積電", owner, legacy, BotPersonality.BREAKOUT_SCOUT);

        KevinGoalCoordinator.DecisionCycle cycle = coordinator.prepare(
                snapshot(1, owner.getAccount().snapshot()), RetailBotConfig.defaults(),
                MarketEventDefinition.Effect.none(), false, true, 0, 0.05,
                price -> 0.01, price -> Math.round(price * 100.0) / 100.0);

        assertEquals(GoalType.BUILD_POSITION, coordinator.currentGoal().orElseThrow().goalType());
        assertEquals(GoalState.PAUSED, coordinator.currentGoal().orElseThrow().state());
        assertEquals(ExecutionProposal.Disposition.RISK_OVERRIDE, cycle.proposal().disposition());
        assertEquals(OrderSide.SELL, cycle.proposal().intents().get(0).side());
    }

    private static MarketSnapshot snapshot(int tick, AccountSnapshot account) {
        double cash = account.availableCashCents() / 100.0;
        int stocks = account.availableStocks();
        return new MarketSnapshot(tick, 100.0, 100.0, 50.0, 0.0, 0.0,
                99.0, 101.0, 1_000, 1_000, cash, stocks,
                account.totalCashCents() / 100.0, account.totalStocks(),
                stocks > 0 ? 100.0 : 0.0, 0, 0.0, 50.0, 100.0, 1_000.0, 10);
    }
}
