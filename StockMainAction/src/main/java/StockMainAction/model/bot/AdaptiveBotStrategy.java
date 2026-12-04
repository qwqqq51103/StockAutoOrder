package StockMainAction.model.bot;

import java.util.EnumMap;
import java.util.Map;
import StockMainAction.model.RestoreMutationGuard;
import StockMainAction.model.random.DeterministicRandom;
import StockMainAction.model.random.StatefulRandom;

/**
 * Regime-aware contextual bandit. Rewards are derived from observable account equity and
 * inventory changes, so rejected or unfilled orders cannot be mistaken for successful trades.
 */
public class AdaptiveBotStrategy implements BotStrategy {
    private final RestoreMutationGuard restoreMutationGuard = new RestoreMutationGuard();
    private static final double LEARNING_RATE = 0.18;
    private final BotSignalEngine signals = new BotSignalEngine();
    private final BotRiskManager riskManager = new BotRiskManager();
    private final SmartOrderPlanner orderPlanner = new SmartOrderPlanner();
    private final BotPersonality personality;
    private final boolean learningEnabled;
    private final DeterministicRandom activityRandom;
    private volatile RetailBotConfig config = RetailBotConfig.defaults();
    private final EnumMap<MarketRegime, EnumMap<StrategyArm, ArmStats>> bandit = new EnumMap<>(MarketRegime.class);
    private StrategyArm previousArm;
    private MarketRegime previousRegime;
    private BotDecision.Action previousAction = BotDecision.Action.HOLD;
    private double previousEquity = Double.NaN;
    private int previousStocks;
    private double peakEquity;
    private int cooldownUntilTick;
    private CooldownCommitMode cooldownCommitMode = CooldownCommitMode.LEGACY_SOURCE_DECISION;
    private int lastSuggestedTradeCooldownTicks;
    private int riskPauseStarted = -1;
    private int lastInventoryChangeTick;
    private boolean inventoryObserved;
    private double referencePrice = Double.NaN;
    private String status = "尚未決策";
    private volatile StockMainAction.model.game.MarketEventDefinition.Effect eventEffect = StockMainAction.model.game.MarketEventDefinition.Effect.none();
    @Override public void configureEvent(StockMainAction.model.game.MarketEventDefinition.Effect effect) {
        eventEffect = effect == null ? StockMainAction.model.game.MarketEventDefinition.Effect.none() : effect;
    }

    public AdaptiveBotStrategy() { this(BotPersonality.BALANCED, true); }
    public AdaptiveBotStrategy(BotPersonality personality) { this(personality, true); }

    AdaptiveBotStrategy(BotPersonality personality, boolean learningEnabled) {
        this(personality, learningEnabled, seedFor(personality, 0));
    }

    AdaptiveBotStrategy(BotPersonality personality, boolean learningEnabled, long activitySeed) {
        this.personality = personality == null ? BotPersonality.BALANCED : personality;
        this.learningEnabled = learningEnabled;
        this.activityRandom = new DeterministicRandom(activitySeed);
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
        lastSuggestedTradeCooldownTicks = 0;
        if (snapshot == null || snapshot.price() <= 0.0 || !Double.isFinite(snapshot.price())) {
            return BotDecision.hold("market price unavailable");
        }
        learnFromAccountOutcome(snapshot);
        peakEquity = Math.max(peakEquity, snapshot.equity());
        BotMarketFeatures features = signals.update(snapshot);
        Map<StrategyArm, Double> armScores = signals.score(snapshot, features);
        StrategyArm arm = chooseArm(features.regime(), armScores);
        updateReferencePrice(snapshot.price());

        RetailActivityConfig activity = config.activity();
        double observedDrawdown = peakEquity > 0 ? 1 - snapshot.equity() / peakEquity : 0;
        if (observedDrawdown >= 0.12 && riskPauseStarted < 0) riskPauseStarted = snapshot.tick();
        if (riskPauseStarted >= 0 && snapshot.totalStocks() == 0 && snapshot.openOrderCount() == 0) {
            int remaining = activity.recoveryTicks() - (snapshot.tick() - riskPauseStarted);
            if (remaining > 0) {
                remember(snapshot, arm, features.regime(), BotDecision.Action.HOLD);
                status = "回撤休息，剩餘 " + remaining + " ticks";
                return BotDecision.hold(status);
            }
            // Start a new risk episode only after liquidation and a bounded pause.
            // Account cash, realized losses and competition performance are not reset.
            peakEquity = snapshot.equity();
            riskPauseStarted = -1;
            cooldownUntilTick = snapshot.tick();
        }

        if (cooldownCommitMode == CooldownCommitMode.LEGACY_SOURCE_DECISION
                && snapshot.tick() < cooldownUntilTick) {
            remember(snapshot, arm, features.regime(), BotDecision.Action.HOLD);
            status = "風控冷卻，剩餘 " + (cooldownUntilTick - snapshot.tick()) + " ticks";
            return BotDecision.hold(status);
        }

        double drawdown = peakEquity > 0.0 ? Math.max(0.0, (peakEquity - snapshot.equity()) / peakEquity) : 0.0;
        int holdingTicks = inventoryObserved
                ? Math.max(0, snapshot.tick() - lastInventoryChangeTick) : 0;
        double valueAdjustment = clamp((referencePrice - snapshot.price()) / referencePrice * 1.5,
                -0.60, 0.60);
        RetailBotConfig settings = config;
        double adjustedScore = applyLogicSettings(
                clamp(armScores.get(arm) + valueAdjustment, -1.0, 1.0), snapshot, settings);
        if (eventEffect.active()) adjustedScore = clamp(adjustedScore + eventEffect.impact().direction() * 0.8, -1, 1);
        BotRiskManager.RiskPlan risk = riskManager.plan(adjustedScore, snapshot, features,
                personality, drawdown, holdingTicks, settings);
        boolean opportunityOrder = false;
        if (aggressiveOpportunity && !eventEffect.active() && !risk.defensive() && drawdown < 0.08
                && snapshot.positionRatio() < BotRiskManager.SOFT_POSITION_LIMIT_RATIO) {
            BotRiskManager.RiskPlan opportunity = opportunityPlan(snapshot, features, adjustedScore);
            if (opportunity.action() != BotDecision.Action.HOLD) {
                risk = opportunity;
                opportunityOrder = true;
            }
        }
        risk = applyEventRisk(risk, snapshot, drawdown);
        BotDecision decision = orderPlanner.build(risk, snapshot, features, arm);
        if (decision.action() != BotDecision.Action.HOLD) {
            int baseCooldown = Math.max(settings.minTradeWaitTicks(),
                    features.regime() == MarketRegime.HIGH_VOLATILITY ? 4 : 2);
            int lossUnits = (int) Math.floor(drawdown / 0.01);
            int cooldownTicks = Math.max(settings.minTradeWaitTicks(),
                    Math.min(activity.maxCooldownTicks(),
                            baseCooldown + lossUnits * settings.lossCooldownPerLoss()));
            if (eventEffect.active() && eventEffect.impact().activity() > 0) {
                cooldownTicks = Math.max(settings.minTradeWaitTicks(),
                        (int)Math.ceil(cooldownTicks / eventEffect.impact().activity()));
            }
            lastSuggestedTradeCooldownTicks = cooldownTicks;
            if (cooldownCommitMode == CooldownCommitMode.LEGACY_SOURCE_DECISION) {
                cooldownUntilTick = snapshot.tick() + cooldownTicks;
            }
        }
        remember(snapshot, arm, features.regime(), decision.action());
        status = personality.name() + "/" + features.regime().displayName() + "/" + arm.displayName()
                + "/" + decision.reason();
        return decision;
    }

    public synchronized String status() { return status; }

    /** Exposes only the stateful gameplay stream to the owning runtime registry. */
    public StatefulRandom gameplayRandom() { return activityRandom; }

    /** Captures adaptive signal memory and cooldown state without live references. */
    public synchronized BotStrategyContinuationState captureContinuationState() {
        EnumMap<MarketRegime, Map<StrategyArm, BotStrategyContinuationState.ArmState>> arms =
                new EnumMap<>(MarketRegime.class);
        for (Map.Entry<MarketRegime, EnumMap<StrategyArm, ArmStats>> entry : bandit.entrySet()) {
            EnumMap<StrategyArm, BotStrategyContinuationState.ArmState> values =
                    new EnumMap<>(StrategyArm.class);
            for (Map.Entry<StrategyArm, ArmStats> arm : entry.getValue().entrySet()) {
                values.put(arm.getKey(), new BotStrategyContinuationState.ArmState(
                        arm.getValue().value, arm.getValue().count));
            }
            arms.put(entry.getKey(), values);
        }
        return new BotStrategyContinuationState(signals.captureContinuationState(), arms,
                previousArm, previousRegime, previousAction, previousEquity, previousStocks,
                peakEquity, cooldownUntilTick, cooldownCommitMode,
                lastSuggestedTradeCooldownTicks, riskPauseStarted, lastInventoryChangeTick,
                inventoryObserved, referencePrice);
    }

    /** Copies the complete raw owner state without continuation DTO normalization. */
    public synchronized AdaptiveBotStrategyOwnerState captureOwnerState() {
        EnumMap<MarketRegime, Map<StrategyArm, BotStrategyContinuationState.ArmState>> arms =
                new EnumMap<>(MarketRegime.class);
        for (Map.Entry<MarketRegime, EnumMap<StrategyArm, ArmStats>> entry : bandit.entrySet()) {
            EnumMap<StrategyArm, BotStrategyContinuationState.ArmState> values =
                    new EnumMap<>(StrategyArm.class);
            for (Map.Entry<StrategyArm, ArmStats> arm : entry.getValue().entrySet()) {
                values.put(arm.getKey(), new BotStrategyContinuationState.ArmState(
                        arm.getValue().value, arm.getValue().count));
            }
            arms.put(entry.getKey(), Map.copyOf(values));
        }
        RetailBotConfig currentConfig = config;
        StockMainAction.model.game.MarketEventDefinition.Effect currentEventEffect = eventEffect;
        return new AdaptiveBotStrategyOwnerState(personality, learningEnabled,
                currentConfig, signals.captureContinuationState(), arms,
                previousArm, previousRegime, previousAction, previousEquity, previousStocks,
                peakEquity, cooldownUntilTick, cooldownCommitMode,
                lastSuggestedTradeCooldownTicks, riskPauseStarted, lastInventoryChangeTick,
                inventoryObserved, referencePrice, currentEventEffect);
    }

    /** Restores the complete exact Career owner state without deciding or normalizing it. */
    synchronized void restoreCareerOwnerState(AdaptiveBotStrategyOwnerState state) {
        restoreMutationGuard.assertAllowed();
        if (state == null || state.personality() != personality
                || state.learningEnabled() != learningEnabled
                || !StockMainAction.model.game.MarketEventDefinition.Effect.none()
                        .equals(state.eventEffect())) {
            throw new IllegalArgumentException(
                    "Career adaptive bot owner is incompatible with this strategy");
        }
        signals.restoreContinuationState(state.signal());
        for (MarketRegime regime : MarketRegime.values()) {
            EnumMap<StrategyArm, ArmStats> targetArms = bandit.get(regime);
            Map<StrategyArm, BotStrategyContinuationState.ArmState> restoredArms =
                    state.bandit().get(regime);
            for (StrategyArm arm : StrategyArm.values()) {
                BotStrategyContinuationState.ArmState restored = restoredArms.get(arm);
                ArmStats target = targetArms.get(arm);
                target.value = restored.value();
                target.count = restored.count();
            }
        }
        config = state.config();
        eventEffect = state.eventEffect();
        previousArm = state.previousArm();
        previousRegime = state.previousRegime();
        previousAction = state.previousAction();
        previousEquity = state.previousEquity();
        previousStocks = state.previousStocks();
        peakEquity = state.peakEquity();
        cooldownUntilTick = state.cooldownUntilTick();
        cooldownCommitMode = state.cooldownCommitMode();
        lastSuggestedTradeCooldownTicks = state.lastSuggestedTradeCooldownTicks();
        riskPauseStarted = state.riskPauseStarted();
        lastInventoryChangeTick = state.lastInventoryChangeTick();
        inventoryObserved = state.inventoryObserved();
        referencePrice = state.referencePrice();
    }

    /** Restores adaptive state at a detached session boundary without a decision. */
    public synchronized void restoreContinuationState(BotStrategyContinuationState state) {
        restoreMutationGuard.assertAllowed();
        if (state == null) return;
        signals.restoreContinuationState(state.signal());
        for (MarketRegime regime : MarketRegime.values()) {
            EnumMap<StrategyArm, ArmStats> values = bandit.get(regime);
            Map<StrategyArm, BotStrategyContinuationState.ArmState> restored =
                    state.bandit().getOrDefault(regime, Map.of());
            for (StrategyArm arm : StrategyArm.values()) {
                BotStrategyContinuationState.ArmState armState = restored.get(arm);
                ArmStats target = values.get(arm);
                target.value = armState == null ? 0.0 : armState.value();
                target.count = armState == null ? 0 : armState.count();
            }
        }
        previousArm = state.previousArm();
        previousRegime = state.previousRegime();
        previousAction = state.previousAction();
        previousEquity = state.previousEquity();
        previousStocks = state.previousStocks();
        peakEquity = state.peakEquity();
        cooldownUntilTick = state.cooldownUntilTick();
        cooldownCommitMode = state.cooldownCommitMode();
        lastSuggestedTradeCooldownTicks = state.lastSuggestedTradeCooldownTicks();
        riskPauseStarted = state.riskPauseStarted();
        lastInventoryChangeTick = state.lastInventoryChangeTick();
        inventoryObserved = state.inventoryObserved();
        referencePrice = state.referencePrice();
    }

    @Override
    public void bindRestoreMutationGuard(Runnable guard) {
        restoreMutationGuard.bind(guard);
    }

    /** Kevin-only opt-in seam; the default source cadence remains unchanged. */
    @Override
    public synchronized void configureCooldownCommitMode(CooldownCommitMode mode) {
        CooldownCommitMode selected = mode == null
                ? CooldownCommitMode.LEGACY_SOURCE_DECISION : mode;
        if (selected != cooldownCommitMode) {
            cooldownCommitMode = selected;
            // A mode switch is an explicit runtime reset. Do not carry a
            // legacy source deadline into the external candidate, or vice versa.
            cooldownUntilTick = 0;
            lastSuggestedTradeCooldownTicks = 0;
        }
    }

    @Override
    public synchronized int suggestedTradeCooldownTicks() {
        return lastSuggestedTradeCooldownTicks;
    }

    @Override
    public synchronized int committedCooldownUntilTick() {
        return Math.max(0, cooldownUntilTick);
    }

    private BotRiskManager.RiskPlan applyEventRisk(BotRiskManager.RiskPlan base, MarketSnapshot s, double drawdown) {
        var effect = eventEffect;
        if (!effect.active() || base.defensive()) return base;
        var impact = effect.impact();
        if (impact.activity() == 0 || impact.volumeMultiplier() == 0)
            return BotRiskManager.RiskPlan.hold(effect.label() + "：暫緩新交易（停損仍有效）");
        double direction = impact.direction();
        boolean liquid = s.bestBid() > 0 && s.bestAsk() > 0 && s.spreadRatio() <= 0.02;
        if (s.openOrderCount() == 0 && liquid && activityRandom.nextDouble() < Math.min(1, Math.abs(direction) * impact.activity())) {
            if (direction < -0.1 && s.availableStocks() > 0)
                return new BotRiskManager.RiskPlan(BotDecision.Action.SELL,
                        clamp((0.04 + Math.abs(direction)*0.08)*impact.volumeMultiplier(), 0.01, 0.25),
                        0.8, false, activityRandom.nextDouble() < impact.aggression(), effect.label() + "：事件減碼");
            if (direction > 0.1 && drawdown < 0.08 && s.positionRatio() < BotRiskManager.MAX_TARGET_POSITION_RATIO
                    && (config.spreadLimitRatio() == 0 || s.spreadRatio() <= config.spreadLimitRatio())) {
                double gap = (BotRiskManager.MAX_TARGET_POSITION_RATIO - s.positionRatio()) / Math.max(0.05, 1-s.positionRatio());
                double amount = Math.min(config.riskPerTrade(), Math.min(gap, 0.004*impact.volumeMultiplier()*(1+direction)));
                return new BotRiskManager.RiskPlan(BotDecision.Action.BUY, amount, 0.8, false,
                        activityRandom.nextDouble() < impact.aggression(), effect.label() + "：事件建倉");
            }
        }
        if (direction < -0.1 && base.action() == BotDecision.Action.BUY)
            return BotRiskManager.RiskPlan.hold(effect.label() + "：利空抑制加碼");
        if (base.action() == BotDecision.Action.HOLD) return base;
        double size = Math.min(base.action() == BotDecision.Action.BUY ? config.riskPerTrade() : 0.25,
                base.quantityRatio() * impact.volumeMultiplier());
        return new BotRiskManager.RiskPlan(base.action(), size, base.confidence(), false,
                base.aggressive() || activityRandom.nextDouble() < impact.aggression(), effect.label() + "：" + base.reason());
    }

    @Override
    public synchronized boolean canTakeOpportunity(MarketSnapshot s) {
        if (eventEffect.active() || s == null || !Double.isFinite(s.price()) || s.price() <= 0 || s.equity() <= 0
                || s.tick() < 20
                || (cooldownCommitMode == CooldownCommitMode.LEGACY_SOURCE_DECISION
                        && s.tick() < cooldownUntilTick)
                || riskPauseStarted >= 0
                || s.openOrderCount() != 0 || s.bestBid() <= 0 || s.bestAsk() <= 0
                || (long) s.bidVolume() + s.askVolume() < 20
                || s.spreadRatio() > 0.02
                || (config.spreadLimitRatio() > 0 && s.spreadRatio() > config.spreadLimitRatio())
                || s.positionRatio() >= BotRiskManager.SOFT_POSITION_LIMIT_RATIO) return false;
        double drawdown = peakEquity > 0 ? 1 - s.equity() / peakEquity : 0;
        // Leave a stopped-out account to its defensive decision, never an extra random order.
        double stopDistance = clamp(0.018 + s.volatility() / s.price() * 1.8, 0.018, 0.065);
        return drawdown < 0.08 && (s.totalStocks() == 0 || s.unrealizedReturn() >= -stopDistance)
                && (s.availableStocks() > 0 || s.availableFunds() >= s.bestAsk());
    }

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
                || features.regime() == MarketRegime.ILLIQUID
                || (config.spreadLimitRatio() > 0 && snapshot.spreadRatio() > config.spreadLimitRatio())) {
            return BotRiskManager.RiskPlan.hold();
        }
        double inventoryPressure = clamp(
                snapshot.positionRatio() / BotRiskManager.MAX_TARGET_POSITION_RATIO, 0.0, 3.0);
        double buyProbability = clamp(0.50 + score * 0.18 - (inventoryPressure - 1.0) * 0.18,
                0.15, 0.75);
        boolean buy = snapshot.totalStocks() <= 0 || activityRandom.nextDouble() < buyProbability;
        RetailActivityConfig activity = config.activity();
        boolean large = activityRandom.nextDouble() < activity.largeOrderProbability();
        double ratio;
        if (buy) {
            ratio = large
                    ? activity.largeBuyMin() + activityRandom.nextDouble()
                            * (activity.largeBuyMax() - activity.largeBuyMin())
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
