package StockMainAction.model.agent;

import StockMainAction.model.RetailInvestorAI;
import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.BotPersonality;
import StockMainAction.model.bot.BotStrategy;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.bot.RetailBotConfig;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.StrategyExecutionResult;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class KevinGoalCoordinatorCadenceTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void waitUsesCadenceHoldBeforeCallingSourceAgain() {
        RetailInvestorAI owner = new RetailInvestorAI(100_000, "Kevin-cadence", null,
                new java.util.Random(11), CLOCK);
        AtomicInteger calls = new AtomicInteger();
        BotStrategy alwaysOpposite = snapshot -> {
            calls.incrementAndGet();
            return new BotDecision(BotDecision.Action.SELL, OrderType.LIMIT,
                    0.10, 0, 0.90, "normal bearish");
        };
        KevinGoalCoordinator coordinator = new KevinGoalCoordinator(
                "actor.kevin", "台積電", owner, alwaysOpposite,
                BotPersonality.BREAKOUT_SCOUT);
        coordinator.setStrategyMode(KevinGoalStrategyMode.PHASE2B2_GOAL_AWARE);
        coordinator.setCadenceProfile(new KevinCadenceProfile(true, 3, 8, 2));

        KevinGoalCoordinator.DecisionCycle first = coordinator.prepare(
                snapshot(1, owner.getAccount().snapshot()), RetailBotConfig.defaults(),
                MarketEventDefinition.Effect.none(), false, true, 0, 0.05,
                price -> 0.01, price -> price);
        assertEquals(ExecutionProposal.Disposition.WAIT, first.proposal().disposition());
        assertTrue(first.proposal().intents().isEmpty());

        KevinGoalCoordinator.DecisionCycle beforeDue = coordinator.prepare(
                snapshot(2, owner.getAccount().snapshot()), RetailBotConfig.defaults(),
                MarketEventDefinition.Effect.none(), false, true, 0, 0.05,
                price -> 0.01, price -> price);
        assertEquals(ExecutionProposal.Disposition.HOLD, beforeDue.proposal().disposition());
        assertEquals("CADENCE_RECHECK_DELAY", beforeDue.proposal().reasonCode());
        assertEquals(1, calls.get());

        coordinator.prepare(snapshot(3, owner.getAccount().snapshot()), RetailBotConfig.defaults(),
                MarketEventDefinition.Effect.none(), false, true, 0, 0.05,
                price -> 0.01, price -> price);
        KevinGoalCoordinator.DecisionCycle due = coordinator.prepare(
                snapshot(4, owner.getAccount().snapshot()), RetailBotConfig.defaults(),
                MarketEventDefinition.Effect.none(), false, true, 0, 0.05,
                price -> 0.01, price -> price);

        assertEquals(ExecutionProposal.Disposition.WAIT, due.proposal().disposition());
        assertEquals(2, calls.get());
        var diagnostics = coordinator.diagnosticsSnapshot();
        assertEquals(0, diagnostics.cadenceTrace().get(diagnostics.cadenceTrace().size() - 1)
                .tradeCooldownUntilTick());
        assertEquals(2L, diagnostics.sourceEvaluations());
        assertEquals(2L, diagnostics.sourceSkippedByCadence());
        assertFalse(diagnostics.cadenceTrace().isEmpty());
    }

    @Test
    public void cadenceCandidateDoesNotUseLegacySourceCooldownForOpportunityGate() {
        RetailInvestorAI owner = new RetailInvestorAI(100_000, "Kevin-source-seam", null,
                new java.util.Random(12), CLOCK);
        BotStrategy source = snapshot -> new BotDecision(BotDecision.Action.SELL,
                OrderType.LIMIT, 0.10, 0, 0.90, "normal bearish");
        KevinGoalCoordinator coordinator = new KevinGoalCoordinator(
                "actor.kevin", "台積電", owner, source, BotPersonality.BREAKOUT_SCOUT);
        coordinator.setStrategyMode(KevinGoalStrategyMode.PHASE2B2_GOAL_AWARE);
        coordinator.setCadenceProfile(new KevinCadenceProfile(true, 3, 8, 2));
        coordinator.ensureGoalBeforeStrategy(snapshot(20, owner.getAccount().snapshot()));

        // A plain lambda has no legacy deadline, but this verifies the
        // coordinator gate is read-only and candidate-scoped.
        assertTrue(coordinator.canTakeOpportunity(snapshot(20, owner.getAccount().snapshot())));
        assertTrue(coordinator.isCadenceCandidateEnabled());
    }

    @Test
    public void acceptedIntentStartsFullTradeCooldownAfterExecutionCallback() {
        RetailInvestorAI owner = new RetailInvestorAI(100_000, "Kevin-trade-cadence", null,
                new java.util.Random(13), CLOCK);
        AtomicInteger calls = new AtomicInteger();
        BotStrategy compatible = snapshot -> {
            calls.incrementAndGet();
            return new BotDecision(BotDecision.Action.BUY, OrderType.LIMIT,
                    0.10, 0, 0.90, "normal bullish");
        };
        KevinGoalCoordinator coordinator = new KevinGoalCoordinator(
                "actor.kevin", "台積電", owner, compatible,
                BotPersonality.BREAKOUT_SCOUT);
        coordinator.setStrategyMode(KevinGoalStrategyMode.PHASE2B2_GOAL_AWARE);
        coordinator.setCadenceProfile(new KevinCadenceProfile(true, 3, 8, 2));

        KevinGoalCoordinator.DecisionCycle first = coordinator.prepare(
                snapshot(1, owner.getAccount().snapshot()), RetailBotConfig.defaults(),
                MarketEventDefinition.Effect.none(), false, true, 0, 0.05,
                price -> 0.01, price -> price);
        assertEquals(ExecutionProposal.Disposition.ALLOWED, first.proposal().disposition());
        assertTrue(first.proposal().intents().size() == 1);
        coordinator.recordPreparedIntentExecution(first.proposal().intents().get(0),
                new StrategyExecutionResult(true, null, null, ""), 1);

        KevinGoalCoordinator.DecisionCycle blocked = coordinator.prepare(
                snapshot(2, owner.getAccount().snapshot()), RetailBotConfig.defaults(),
                MarketEventDefinition.Effect.none(), false, true, 0, 0.05,
                price -> 0.01, price -> price);
        assertEquals(ExecutionProposal.Disposition.HOLD, blocked.proposal().disposition());
        assertEquals("TRADE_COOLDOWN", blocked.proposal().reasonCode());
        assertEquals(1, calls.get());
        assertTrue(coordinator.diagnosticsSnapshot().sourceSkippedByTradeCooldown() > 0);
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
