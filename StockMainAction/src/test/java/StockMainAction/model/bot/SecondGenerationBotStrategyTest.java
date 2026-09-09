package StockMainAction.model.bot;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

import StockMainAction.model.core.OrderType;

public class SecondGenerationBotStrategyTest {
    @Test
    public void detectsTrendFromBackwardLookingHistory() {
        BotSignalEngine engine = new BotSignalEngine();
        BotMarketFeatures features = null;
        for (int i = 0; i < 12; i++) features = engine.update(snapshot(i, 100.0 + i, 100_000, 500, 100.0));
        assertEquals(MarketRegime.TREND_UP, features.regime());
        assertTrue(features.shortMomentum() > 0.0);
        assertTrue(features.mediumMomentum() > 0.0);
        assertTrue(features.fastEmaGap() < 0.0);
        assertTrue(features.trueRangeRatio() > 0.0);
    }

    @Test
    public void learnsFromActualAccountEquityChange() {
        AdaptiveBotStrategy strategy = new AdaptiveBotStrategy(BotPersonality.BALANCED);
        strategy.decide(snapshot(1, 110.0, 100_000, 500, 100.0));
        strategy.decide(snapshot(2, 112.0, 99_000, 510, 100.0));
        boolean learned = false;
        for (MarketRegime regime : MarketRegime.values()) {
            for (StrategyArm arm : StrategyArm.values()) {
                learned |= Math.abs(strategy.learnedValue(regime, arm)) > 0.0;
            }
        }
        assertTrue(learned);
    }

    @Test
    public void riskManagerDefensivelyExitsLosingPosition() {
        MarketSnapshot snapshot = snapshot(5, 90.0, 100_000, 500, 100.0);
        BotMarketFeatures features = new BotMarketFeatures(MarketRegime.RANGE,
                0, 0, 0, 1, 0, 0, 0.01);
        BotRiskManager.RiskPlan plan = new BotRiskManager().plan(0.8, snapshot, features,
                BotPersonality.BALANCED, 0.0);
        assertEquals(BotDecision.Action.SELL, plan.action());
        assertTrue(plan.defensive());
    }

    @Test
    public void emptyRetailAccountBootstrapsWithExecutableSmallBuy() {
        MarketSnapshot empty = snapshot(20, 100.0, 100_000, 0, 0.0);
        BotMarketFeatures features = new BotMarketFeatures(MarketRegime.ILLIQUID,
                0, 0, 0, 0, 0, 0, 0.01);
        BotRiskManager.RiskPlan plan = new BotRiskManager().plan(0.0, empty, features,
                BotPersonality.BALANCED, 0.0, 20);
        BotDecision decision = new SmartOrderPlanner().build(plan, empty, features, StrategyArm.MEAN_REVERSION);

        assertEquals(BotDecision.Action.BUY, decision.action());
        assertEquals(OrderType.LIMIT, decision.orderType());
        assertTrue(decision.quantityRatio() >= 0.01 && decision.quantityRatio() <= 0.03);
    }

    @Test
    public void emptyBookStillProducesRestingBootstrapBid() {
        MarketSnapshot emptyBook = new MarketSnapshot(20, 100.0, 100.0, 50.0, 1.0, 0.0,
                99.9, 0.0, 1_500, 0, 100_000, 0, 100_000, 0,
                0.0, 0, 0.0, 50.0, 100.0, 1_000.0, 100);
        BotMarketFeatures features = new BotMarketFeatures(MarketRegime.ILLIQUID,
                0, 0, 0, 0, 0, 0, 0.01);
        BotRiskManager.RiskPlan plan = new BotRiskManager().plan(0.0, emptyBook, features,
                BotPersonality.BALANCED, 0.0, 20);
        BotDecision decision = new SmartOrderPlanner().build(plan, emptyBook, features, StrategyArm.LIQUIDITY);

        assertEquals(BotDecision.Action.BUY, decision.action());
        assertEquals(OrderType.LIMIT, decision.orderType());
    }

    @Test
    public void oldInventoryIsPartiallySoldThroughExecutableOrder() {
        MarketSnapshot held = snapshot(60, 101.0, 100_000, 500, 100.0);
        BotMarketFeatures features = new BotMarketFeatures(MarketRegime.RANGE,
                0, 0, 0, 0, 0, 0, 0.01);
        BotRiskManager.RiskPlan plan = new BotRiskManager().plan(0.4, held, features,
                BotPersonality.BALANCED, 0.0, 32);
        BotDecision decision = new SmartOrderPlanner().build(plan, held, features, StrategyArm.TREND);

        assertEquals(BotDecision.Action.SELL, decision.action());
        assertTrue(decision.quantityRatio() >= 0.05 && decision.quantityRatio() <= 0.30);
    }

    @Test
    public void oldProfitableInventoryUsesControlledMarketReduction() {
        MarketSnapshot held = snapshot(60, 102.0, 100_000, 500, 100.0);
        BotMarketFeatures features = new BotMarketFeatures(MarketRegime.RANGE,
                0, 0, 0, 0, 0, 0, 0.01);
        BotRiskManager.RiskPlan plan = new BotRiskManager().plan(0.4, held, features,
                BotPersonality.BALANCED, 0.0, 48);
        BotDecision decision = new SmartOrderPlanner().build(plan, held, features, StrategyArm.TREND);

        assertEquals(BotDecision.Action.SELL, decision.action());
        assertEquals(OrderType.LIMIT, decision.orderType());
        assertTrue(decision.quantityRatio() >= 0.10 && decision.quantityRatio() <= 0.25);
    }

    @Test
    public void localBotsOccasionallyCreateDeterministicOpportunityOrders() {
        AdaptiveBotStrategy strategy = new AdaptiveBotStrategy(
                BotPersonality.BREAKOUT_SCOUT, false, 123_456L);
        boolean foundOpportunity = false;
        for (int tick = 20; tick < 3_000; tick++) {
            MarketSnapshot market = snapshot(tick, 100.0, 5_000_000,
                    tick % 2 == 0 ? 50 : 51, 100.0);
            BotDecision decision = strategy.decide(market, true);
            if (decision.reason().contains("非確定性機會單")) {
                foundOpportunity = true;
                assertTrue(decision.orderType() == OrderType.MARKET
                        || decision.orderType() == OrderType.LIMIT);
                assertTrue(decision.confidence() >= 0.72);
                break;
            }
        }
        assertTrue(foundOpportunity);
    }

    @Test
    public void softLimitAllowsOnlyReduction() {
        MarketSnapshot overSoftLimit = snapshot(30, 100.0, 850_000, 1_500, 100.0);
        BotMarketFeatures features = new BotMarketFeatures(MarketRegime.RANGE,
                0, 0, 0, 1, 0, 0, 0.01);

        BotRiskManager.RiskPlan plan = new BotRiskManager().plan(1.0, overSoftLimit, features,
                BotPersonality.TREND_HUNTER, 0.0, 1, RetailBotConfig.defaults());

        assertEquals(BotDecision.Action.SELL, plan.action());
        assertTrue(plan.reason().contains("軟上限"));
    }

    @Test
    public void allocatedOpportunityUsesIndependentAggressiveFlag() {
        AdaptiveBotStrategy strategy = new AdaptiveBotStrategy(
                BotPersonality.BALANCED, false, 7L);
        BotDecision decision = strategy.decide(snapshot(20, 100.0, 5_000_000, 0, 0.0), true);

        assertTrue(decision.reason().contains("非確定性機會單"));
        assertFalse(decision.reason().contains("防禦"));
    }

    @Test
    public void uiRiskSettingDirectlyChangesNewStrategyOrderSize() {
        AdaptiveBotStrategy lowRisk = new AdaptiveBotStrategy(BotPersonality.BALANCED, false, 11L);
        AdaptiveBotStrategy highRisk = new AdaptiveBotStrategy(BotPersonality.BALANCED, false, 11L);
        lowRisk.configure(new RetailBotConfig(RetailBotConfig.LogicMode.MIXED,
                0.01, 0.008, 30, 70, 0.20, 0.02, 3, 20));
        highRisk.configure(new RetailBotConfig(RetailBotConfig.LogicMode.MIXED,
                0.05, 0.008, 30, 70, 0.20, 0.02, 3, 20));
        MarketSnapshot empty = snapshot(20, 100.0, 5_000_000, 0, 0.0);

        BotDecision low = lowRisk.decide(empty);
        BotDecision high = highRisk.decide(empty);

        assertEquals(BotDecision.Action.BUY, low.action());
        assertEquals(BotDecision.Action.BUY, high.action());
        assertTrue(low.quantityRatio() < high.quantityRatio());
    }

    @Test
    public void fixedSeedTournamentIsReproducibleAndBounded() {
        BotStrategyEvaluator evaluator = new BotStrategyEvaluator();
        List<MarketSnapshot> scenario = evaluator.generateScenario(42L, 180);
        BotStrategyEvaluator.EvaluationResult first = evaluator.evaluate(
                new AdaptiveBotStrategy(BotPersonality.TREND_HUNTER), scenario);
        BotStrategyEvaluator.EvaluationResult second = evaluator.evaluate(
                new AdaptiveBotStrategy(BotPersonality.TREND_HUNTER), scenario);
        assertEquals(first, second);
        assertTrue(Double.isFinite(first.sharpe()));
        assertTrue(first.maxDrawdown() >= 0.0 && first.maxDrawdown() <= 1.0);
        assertTrue(first.buyTrades() > 0);
        assertTrue(first.sellTrades() > 0);
        assertFalse(first.ruined());
    }

    private static MarketSnapshot snapshot(int tick, double price, double cash, int stocks, double cost) {
        return new MarketSnapshot(tick, price, 100.0, 50.0, 1.0, (price - 100.0) / 10.0,
                price - 0.1, price + 0.1, 1_500, 1_000, cash, stocks, cash, stocks,
                cost, 0, 0.1, 55.0, 100.0, 1_000.0, 1_200);
    }
}
