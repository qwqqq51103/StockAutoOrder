package StockMainAction.model.bot;

import java.util.EnumMap;
import java.util.Map;
import java.util.Random;

/**
 * Regime-aware contextual bandit. Rewards are derived from observable account equity and
 * inventory changes, so rejected or unfilled orders cannot be mistaken for successful trades.
 */
public class AdaptiveBotStrategy implements BotStrategy {
    private static final double LEARNING_RATE = 0.18;
    private final BotSignalEngine signals = new BotSignalEngine();
    private final BotRiskManager riskManager = new BotRiskManager();
    private final SmartOrderPlanner orderPlanner = new SmartOrderPlanner();
    private final BotPersonality personality;
    private final boolean learningEnabled;
    private final Random activityRandom;
    private volatile RetailBotConfig config = RetailBotConfig.defaults();
    private final EnumMap<MarketRegime, EnumMap<StrategyArm, ArmStats>> bandit = new EnumMap<>(MarketRegime.class);
    private StrategyArm previousArm;
    private MarketRegime previousRegime;
    private BotDecision.Action previousAction = BotDecision.Action.HOLD;
    private double previousEquity = Double.NaN;
    private int previousStocks;
    private double peakEquity;
    private int cooldownUntilTick;
    private int lastInventoryChangeTick;
    private boolean inventoryObserved;
    private double referencePrice = Double.NaN;
    private String status = "尚未決策";

    public AdaptiveBotStrategy() { this(BotPersonality.BALANCED, true); }
    public AdaptiveBotStrategy(BotPersonality personality) { this(personality, true); }

    AdaptiveBotStrategy(BotPersonality personality, boolean learningEnabled) {
        this(personality, learningEnabled, seedFor(personality, 0));
    }

    AdaptiveBotStrategy(BotPersonality personality, boolean learningEnabled, long activitySeed) {
        this.personality = personality == null ? BotPersonality.BALANCED : personality;
        this.learningEnabled = learningEnabled;
        this.activityRandom = new Random(activitySeed);
        for (MarketRegime regime : MarketRegime.values()) {
            EnumMap<StrategyArm, ArmStats> arms = new EnumMap<>(StrategyArm.class);
            for (StrategyArm arm : StrategyArm.values()) arms.put(arm, new ArmStats());
            bandit.put(regime, arms);
        }
    }

    @Override
    public synchronized BotDecision decide(MarketSnapshot snapshot) {
        return decide(snapshot, false);
    }

    @Override
    public synchronized BotDecision decide(MarketSnapshot snapshot, boolean aggressiveOpportunity) {
        if (snapshot == null || snapshot.price() <= 0.0 || !Double.isFinite(snapshot.price())) {
            return BotDecision.hold("market price unavailable");
        }
        learnFromAccountOutcome(snapshot);
        peakEquity = Math.max(peakEquity, snapshot.equity());
        BotMarketFeatures features = signals.update(snapshot);
        Map<StrategyArm, Double> armScores = signals.score(snapshot, features);
        StrategyArm arm = chooseArm(features.regime(), armScores);
        updateReferencePrice(snapshot.price());

        if (snapshot.tick() < cooldownUntilTick) {
            remember(snapshot, arm, features.regime(), BotDecision.Action.HOLD);
            status = personality.name() + "/" + features.regime().displayName() + "/冷卻";
            return BotDecision.hold("風控冷卻中");
        }

        double drawdown = peakEquity > 0.0 ? Math.max(0.0, (peakEquity - snapshot.equity()) / peakEquity) : 0.0;
        int holdingTicks = inventoryObserved
                ? Math.max(0, snapshot.tick() - lastInventoryChangeTick) : 0;
        double valueAdjustment = clamp((referencePrice - snapshot.price()) / referencePrice * 1.5,
                -0.60, 0.60);
        RetailBotConfig settings = config;
        double adjustedScore = applyLogicSettings(
                clamp(armScores.get(arm) + valueAdjustment, -1.0, 1.0), snapshot, settings);
        BotRiskManager.RiskPlan risk = riskManager.plan(adjustedScore, snapshot, features,
                personality, drawdown, holdingTicks, settings);
        boolean opportunityOrder = false;
        if (aggressiveOpportunity && !risk.defensive() && drawdown < 0.08
                && snapshot.positionRatio() < BotRiskManager.SOFT_POSITION_LIMIT_RATIO) {
            BotRiskManager.RiskPlan opportunity = opportunityPlan(snapshot, features, adjustedScore);
            if (opportunity.action() != BotDecision.Action.HOLD) {
                risk = opportunity;
                opportunityOrder = true;
            }
        }
        BotDecision decision = orderPlanner.build(risk, snapshot, features, arm);
        if (decision.action() != BotDecision.Action.HOLD) {
            int baseCooldown = Math.max(settings.minTradeWaitTicks(),
                    features.regime() == MarketRegime.HIGH_VOLATILITY ? 4 : 2);
            int lossUnits = (int) Math.floor(drawdown / 0.01);
            cooldownUntilTick = snapshot.tick() + baseCooldown
                    + lossUnits * settings.lossCooldownPerLoss();
        }
        remember(snapshot, arm, features.regime(), decision.action());
        status = personality.name() + "/" + features.regime().displayName() + "/" + arm.displayName()
                + (opportunityOrder ? "/機會單" : "");
        return decision;
    }

    public synchronized String status() { return status; }

    public synchronized double learnedValue(MarketRegime regime, StrategyArm arm) {
        return bandit.get(regime).get(arm).value;
    }

    @Override
    public void configure(RetailBotConfig config) {
        this.config = config == null ? RetailBotConfig.defaults() : config;
    }

    private StrategyArm chooseArm(MarketRegime regime, Map<StrategyArm, Double> scores) {
        if (!learningEnabled) {
            if (regime == MarketRegime.ILLIQUID) return StrategyArm.LIQUIDITY;
            if (regime == MarketRegime.HIGH_VOLATILITY) return StrategyArm.BREAKOUT;
            return personality.preferredArm();
        }
        EnumMap<StrategyArm, ArmStats> stats = bandit.get(regime);
        int total = stats.values().stream().mapToInt(s -> s.count).sum();
        StrategyArm best = StrategyArm.TREND;
        double bestValue = -Double.MAX_VALUE;
        for (StrategyArm arm : StrategyArm.values()) {
            ArmStats state = stats.get(arm);
            double exploration = 0.10 * Math.sqrt(Math.log(total + 2.0) / (state.count + 1.0));
            double personalityBonus = arm == personality.preferredArm() ? 0.035 : 0.0;
            double regimeBonus = arm == preferredFor(regime) ? 0.05 : 0.0;
            double signalQuality = Math.abs(scores.getOrDefault(arm, 0.0)) * 0.08;
            double candidate = state.value + exploration + personalityBonus + regimeBonus + signalQuality;
            if (candidate > bestValue) {
                bestValue = candidate;
                best = arm;
            }
        }
        return best;
    }

    private void learnFromAccountOutcome(MarketSnapshot current) {
        if (!inventoryObserved) {
            lastInventoryChangeTick = current.tick();
            inventoryObserved = true;
        } else if (current.totalStocks() != previousStocks) {
            lastInventoryChangeTick = current.tick();
        }
        if (!learningEnabled || previousArm == null || previousRegime == null
                || previousAction == BotDecision.Action.HOLD
                || !Double.isFinite(previousEquity) || previousEquity <= 0.0) return;
        double equityReturn = (current.equity() - previousEquity) / previousEquity;
        boolean filled = current.totalStocks() != previousStocks;
        double currentDrawdown = peakEquity > 0.0 ? Math.max(0.0, (peakEquity - current.equity()) / peakEquity) : 0.0;
        double reward = filled
                ? clamp(equityReturn * 25.0 - 0.00015 - currentDrawdown * 0.02, -0.10, 0.10)
                : -0.002;
        ArmStats stats = bandit.get(previousRegime).get(previousArm);
        stats.value += LEARNING_RATE * (reward - stats.value);
        stats.count++;
    }

    private void remember(MarketSnapshot snapshot, StrategyArm arm, MarketRegime regime,
            BotDecision.Action action) {
        previousEquity = snapshot.equity();
        previousStocks = snapshot.totalStocks();
        previousArm = arm;
        previousRegime = regime;
        previousAction = action;
    }

    private void updateReferencePrice(double price) {
        if (!Double.isFinite(referencePrice)) {
            referencePrice = price;
        } else {
            referencePrice += (price - referencePrice) * 0.002;
        }
    }

    private BotRiskManager.RiskPlan opportunityPlan(MarketSnapshot snapshot,
            BotMarketFeatures features, double score) {
        if (snapshot.tick() < 20 || snapshot.openOrderCount() > 0
                || features.regime() == MarketRegime.ILLIQUID) {
            return BotRiskManager.RiskPlan.hold();
        }
        double inventoryPressure = clamp(
                snapshot.positionRatio() / BotRiskManager.MAX_TARGET_POSITION_RATIO, 0.0, 3.0);
        double buyProbability = clamp(0.50 + score * 0.18 - (inventoryPressure - 1.0) * 0.18,
                0.15, 0.75);
        boolean buy = snapshot.totalStocks() <= 0 || activityRandom.nextDouble() < buyProbability;
        boolean large = activityRandom.nextDouble() < 0.22;
        double ratio;
        if (buy) {
            ratio = large
                    ? 0.005 + activityRandom.nextDouble() * 0.010
                    : 0.00025 + activityRandom.nextDouble() * 0.00075;
        } else {
            ratio = large
                    ? 0.18 + activityRandom.nextDouble() * 0.07
                    : 0.08 + activityRandom.nextDouble() * 0.08;
        }
        double confidence = large ? 0.88 : 0.72;
        return new BotRiskManager.RiskPlan(
                buy ? BotDecision.Action.BUY : BotDecision.Action.SELL,
                ratio, confidence, false, true,
                large ? "大額非確定性機會單" : "非確定性機會單");
    }

    private static double applyLogicSettings(double score, MarketSnapshot snapshot,
            RetailBotConfig settings) {
        return switch (settings.logicMode()) {
            case TREND_FOLLOW -> {
                boolean confirmed = Math.abs(snapshot.trend()) >= settings.trendEntry()
                        || (Double.isFinite(snapshot.macdHistogram())
                                && Math.abs(snapshot.macdHistogram()) >= settings.macdHistogramEntry());
                double direction = Math.signum(snapshot.trend());
                yield clamp(confirmed ? score * 0.60 + direction * 0.40 : score * 0.40, -1.0, 1.0);
            }
            case MEAN_REVERT -> {
                double rsiBias = snapshot.rsi() <= settings.rsiBuy() ? 0.35
                        : snapshot.rsi() >= settings.rsiSell() ? -0.35 : 0.0;
                yield clamp(score * 0.65 + rsiBias, -1.0, 1.0);
            }
            case CONSERVATIVE -> score * 0.65;
            case MIXED -> score;
        };
    }

    private static long seedFor(BotPersonality personality, int botIndex) {
        BotPersonality value = personality == null ? BotPersonality.BALANCED : personality;
        return 0x9E3779B97F4A7C15L ^ ((long) value.ordinal() << 32) ^ botIndex * 0x632BE59BD9B4E019L;
    }

    private static StrategyArm preferredFor(MarketRegime regime) {
        return switch (regime) {
            case TREND_UP, TREND_DOWN -> StrategyArm.TREND;
            case RANGE -> StrategyArm.MEAN_REVERSION;
            case HIGH_VOLATILITY -> StrategyArm.BREAKOUT;
            case ILLIQUID -> StrategyArm.LIQUIDITY;
        };
    }

    private static double clamp(double value, double min, double max) {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : 0.0;
    }

    private static final class ArmStats {
        private double value;
        private int count;
    }
}
