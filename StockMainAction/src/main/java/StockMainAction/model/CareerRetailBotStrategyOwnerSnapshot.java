package StockMainAction.model;

import StockMainAction.model.bot.AdaptiveBotStrategyOwnerState;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.BotSignalEngine;
import StockMainAction.model.bot.BotStrategyContinuationState;
import StockMainAction.model.bot.BotPersonality;
import StockMainAction.model.bot.CooldownCommitMode;
import StockMainAction.model.bot.MarketRegime;
import StockMainAction.model.bot.RetailActivityConfig;
import StockMainAction.model.bot.RetailBotConfig;
import StockMainAction.model.bot.StrategyArm;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.game.MarketEventDefinition;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Detached revisioned continuation values for the fixed Career retail bot strategies. */
public final class CareerRetailBotStrategyOwnerSnapshot {
    public static final int REVISION = 1;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";
    public static final int STRATEGY_SLOT_COUNT = 15;

    public enum OwnerKind { CAREER_RETAIL_BOT_STRATEGY }
    public enum Capability { PRESENT }
    public enum ProductionContinuity { UNKNOWN_UNPROVEN }
    public enum StateCoverage { INCOMPLETE }
    public enum Origin { TRUSTED_FACTORY }

    public record CaptureIdentity(CareerId careerId, long generation, Origin origin,
            int day, CareerTradingPhase phase, int tradingTicksCompleted, long phaseEpoch,
            int simulationTick, String symbol) {
        public CaptureIdentity {
            Objects.requireNonNull(careerId, "careerId");
            Objects.requireNonNull(origin, "origin");
            Objects.requireNonNull(phase, "phase");
            symbol = Objects.requireNonNull(symbol, "symbol");
            if (generation <= 0 || day <= 0 || tradingTicksCompleted < 0
                    || tradingTicksCompleted > 1_200 || phaseEpoch < 0
                    || simulationTick < 0 || symbol.isBlank()) {
                throw new IllegalArgumentException("Career retail bot capture stamp is invalid");
            }
            validatePhaseTick(phase, tradingTicksCompleted);
        }
    }

    public record ActivityConfigState(double signalScale, int maxCooldownTicks,
            int recoveryTicks, int orderLifetimeTicks, double largeOrderProbability,
            double largeBuyMin, double largeBuyMax) { }

    public record ConfigState(String logicMode, double riskPerTrade,
            double spreadLimitRatio, double rsiBuy, double rsiSell, double trendEntry,
            double macdHistogramEntry, int minTradeWaitTicks, int lossCooldownPerLoss,
            ActivityConfigState activity) {
        public ConfigState {
            logicMode = Objects.requireNonNull(logicMode, "logicMode");
            Objects.requireNonNull(activity, "activity");
        }
    }

    public record SignalState(List<Double> prices, double previousImbalance,
            double previousClose, double fastEma, double slowEma,
            double averageTrueRange) {
        public SignalState {
            prices = List.copyOf(Objects.requireNonNull(prices, "prices"));
            if (prices.size() > 32 || prices.stream().anyMatch(value ->
                    value == null || !Double.isFinite(value) || value <= 0.0)
                    || !Double.isFinite(previousImbalance)
                    || !validNaN(previousClose) || !validNaN(fastEma)
                    || !validNaN(slowEma) || !Double.isFinite(averageTrueRange)
                    || averageTrueRange < 0.0) {
                throw new IllegalArgumentException("invalid Career retail bot signal state");
            }
        }
    }

    public record BanditCell(String regime, String arm, double value, int count) {
        public BanditCell {
            regime = Objects.requireNonNull(regime, "regime");
            arm = Objects.requireNonNull(arm, "arm");
            if (!Double.isFinite(value) || count < 0) {
                throw new IllegalArgumentException("invalid Career retail bot bandit value");
            }
        }
    }

    public record StrategyState(String personality, boolean learningEnabled,
            ConfigState config, SignalState signal, List<BanditCell> bandit,
            String previousArm, String previousRegime, String previousAction,
            double previousEquity, int previousStocks, double peakEquity,
            int cooldownUntilTick, String cooldownCommitMode,
            int lastSuggestedTradeCooldownTicks, int riskPauseStarted,
            int lastInventoryChangeTick, boolean inventoryObserved,
            double referencePrice) {
        public StrategyState {
            personality = Objects.requireNonNull(personality, "personality");
            Objects.requireNonNull(config, "config");
            Objects.requireNonNull(signal, "signal");
            bandit = List.copyOf(Objects.requireNonNull(bandit, "bandit"));
            previousAction = Objects.requireNonNull(previousAction, "previousAction");
            cooldownCommitMode = Objects.requireNonNull(
                    cooldownCommitMode, "cooldownCommitMode");
            if (bandit.size() != MarketRegime.values().length * StrategyArm.values().length
                    || previousStocks < 0 || !validNaN(previousEquity)
                    || !validNaN(peakEquity) || cooldownUntilTick < 0
                    || lastSuggestedTradeCooldownTicks < 0 || riskPauseStarted < -1
                    || lastInventoryChangeTick < 0 || !validNaN(referencePrice)) {
                throw new IllegalArgumentException("invalid Career retail bot strategy state");
            }
            int index = 0;
            for (MarketRegime regime : MarketRegime.values()) {
                for (StrategyArm arm : StrategyArm.values()) {
                    BanditCell cell = bandit.get(index++);
                    if (!regime.name().equals(cell.regime())
                            || !arm.name().equals(cell.arm())) {
                        throw new IllegalArgumentException(
                                "Career retail bot bandit order differs from revision 1");
                    }
                }
            }
        }
    }

    public record StrategySlot(int ordinal, String participantInstanceId,
            String strategyInstanceId, StrategyState state) {
        public StrategySlot {
            participantInstanceId = Objects.requireNonNull(
                    participantInstanceId, "participantInstanceId");
            strategyInstanceId = Objects.requireNonNull(strategyInstanceId, "strategyInstanceId");
            Objects.requireNonNull(state, "state");
            String expectedParticipant =
                    CareerParticipantAccountOwnerSnapshot.ParticipantRole.RETAIL_INVESTOR
                            .participantId(ordinal);
            if (ordinal < 1 || ordinal > STRATEGY_SLOT_COUNT
                    || !expectedParticipant.equals(participantInstanceId)
                    || !CareerRetailBotStrategyOwnerSnapshot.strategyInstanceId(ordinal)
                            .equals(strategyInstanceId)
                    || state.learningEnabled()) {
                throw new IllegalArgumentException("Career retail bot strategy slot is invalid");
            }
        }
    }

    private final CaptureIdentity captureIdentity;
    private final OwnerKind ownerKind = OwnerKind.CAREER_RETAIL_BOT_STRATEGY;
    private final String stableInstanceId = STABLE_INSTANCE_ID;
    private final int revision = REVISION;
    private final Capability capability = Capability.PRESENT;
    private final ProductionContinuity productionContinuity =
            ProductionContinuity.UNKNOWN_UNPROVEN;
    private final StateCoverage stateCoverage = StateCoverage.INCOMPLETE;
    private final List<StrategySlot> strategySlots;

    CareerRetailBotStrategyOwnerSnapshot(CaptureIdentity captureIdentity,
            List<StrategySlot> strategySlots) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.strategySlots = List.copyOf(
                Objects.requireNonNull(strategySlots, "strategySlots"));
        if (this.strategySlots.size() != STRATEGY_SLOT_COUNT) {
            throw new IllegalArgumentException("Career retail bot owner requires fifteen slots");
        }
        for (int index = 0; index < this.strategySlots.size(); index++) {
            StrategySlot slot = this.strategySlots.get(index);
            int ordinal = index + 1;
            if (slot == null || slot.ordinal() != ordinal) {
                throw new IllegalArgumentException(
                        "Career retail bot strategy roster differs from revision 1");
            }
        }
    }

    static StrategyState copyState(AdaptiveBotStrategyOwnerState state) {
        Objects.requireNonNull(state, "state");
        var config = Objects.requireNonNull(state.config(), "config");
        var activity = Objects.requireNonNull(config.activity(), "activity");
        ConfigState configState = new ConfigState(config.logicMode().name(),
                config.riskPerTrade(), config.spreadLimitRatio(), config.rsiBuy(),
                config.rsiSell(), config.trendEntry(), config.macdHistogramEntry(),
                config.minTradeWaitTicks(), config.lossCooldownPerLoss(),
                new ActivityConfigState(activity.signalScale(), activity.maxCooldownTicks(),
                        activity.recoveryTicks(), activity.orderLifetimeTicks(),
                        activity.largeOrderProbability(), activity.largeBuyMin(),
                        activity.largeBuyMax()));
        var signal = Objects.requireNonNull(state.signal(), "signal");
        SignalState signalState = new SignalState(signal.prices(), signal.previousImbalance(),
                signal.previousClose(), signal.fastEma(), signal.slowEma(),
                signal.averageTrueRange());
        List<BanditCell> bandit = new ArrayList<>(
                MarketRegime.values().length * StrategyArm.values().length);
        Map<MarketRegime, Map<StrategyArm, BotStrategyContinuationState.ArmState>> values =
                Objects.requireNonNull(state.bandit(), "bandit");
        for (MarketRegime regime : MarketRegime.values()) {
            Map<StrategyArm, BotStrategyContinuationState.ArmState> arms =
                    Objects.requireNonNull(values.get(regime), "bandit regime");
            for (StrategyArm arm : StrategyArm.values()) {
                BotStrategyContinuationState.ArmState armState =
                        Objects.requireNonNull(arms.get(arm), "bandit arm");
                bandit.add(new BanditCell(regime.name(), arm.name(),
                        armState.value(), armState.count()));
            }
        }
        return new StrategyState(state.personality().name(), state.learningEnabled(),
                configState, signalState, bandit,
                state.previousArm() == null ? null : state.previousArm().name(),
                state.previousRegime() == null ? null : state.previousRegime().name(),
                Objects.requireNonNull(state.previousAction(), "previousAction").name(),
                state.previousEquity(), state.previousStocks(), state.peakEquity(),
                state.cooldownUntilTick(), state.cooldownCommitMode().name(),
                state.lastSuggestedTradeCooldownTicks(), state.riskPauseStarted(),
                state.lastInventoryChangeTick(), state.inventoryObserved(),
                state.referencePrice());
    }

    /** Rehydrates one exact typed strategy state from the detached fixed-revision slot. */
    static AdaptiveBotStrategyOwnerState toOwnerState(StrategyState state) {
        Objects.requireNonNull(state, "state");
        ActivityConfigState activity = state.config().activity();
        RetailBotConfig config = new RetailBotConfig(
                RetailBotConfig.LogicMode.valueOf(state.config().logicMode()),
                state.config().riskPerTrade(), state.config().spreadLimitRatio(),
                state.config().rsiBuy(), state.config().rsiSell(),
                state.config().trendEntry(), state.config().macdHistogramEntry(),
                state.config().minTradeWaitTicks(), state.config().lossCooldownPerLoss(),
                new RetailActivityConfig(activity.signalScale(), activity.maxCooldownTicks(),
                        activity.recoveryTicks(), activity.orderLifetimeTicks(),
                        activity.largeOrderProbability(), activity.largeBuyMin(),
                        activity.largeBuyMax()));
        SignalState signal = state.signal();
        BotSignalEngine.State signalState = new BotSignalEngine.State(signal.prices(),
                signal.previousImbalance(), signal.previousClose(), signal.fastEma(),
                signal.slowEma(), signal.averageTrueRange());
        EnumMap<MarketRegime,
                Map<StrategyArm, BotStrategyContinuationState.ArmState>> bandit =
                new EnumMap<>(MarketRegime.class);
        int index = 0;
        for (MarketRegime regime : MarketRegime.values()) {
            EnumMap<StrategyArm, BotStrategyContinuationState.ArmState> arms =
                    new EnumMap<>(StrategyArm.class);
            for (StrategyArm arm : StrategyArm.values()) {
                BanditCell cell = state.bandit().get(index++);
                arms.put(arm, new BotStrategyContinuationState.ArmState(
                        cell.value(), cell.count()));
            }
            bandit.put(regime, Map.copyOf(arms));
        }
        return new AdaptiveBotStrategyOwnerState(
                BotPersonality.valueOf(state.personality()), state.learningEnabled(), config,
                signalState, Map.copyOf(bandit),
                state.previousArm() == null ? null : StrategyArm.valueOf(state.previousArm()),
                state.previousRegime() == null ? null
                        : MarketRegime.valueOf(state.previousRegime()),
                BotDecision.Action.valueOf(state.previousAction()),
                state.previousEquity(), state.previousStocks(), state.peakEquity(),
                state.cooldownUntilTick(), CooldownCommitMode.valueOf(state.cooldownCommitMode()),
                state.lastSuggestedTradeCooldownTicks(), state.riskPauseStarted(),
                state.lastInventoryChangeTick(), state.inventoryObserved(),
                state.referencePrice(), MarketEventDefinition.Effect.none());
    }

    private static String strategyInstanceId(int ordinal) {
        return "RETAIL_BOT_STRATEGY:" + ordinal;
    }

    private static void validatePhaseTick(CareerTradingPhase phase, int ticks) {
        boolean valid = switch (phase) {
            case PRE_MARKET -> ticks == 0;
            case OPEN -> ticks <= 179;
            case INTRADAY -> ticks >= 180 && ticks <= 959;
            case LATE -> ticks >= 960 && ticks <= 1_199;
            case CLOSE_PENDING, AFTER_MARKET -> ticks == 1_200;
        };
        if (!valid || phase == CareerTradingPhase.CLOSE_PENDING) {
            throw new IllegalArgumentException(
                    "Career retail bot phase/tick state is not capturable");
        }
    }

    private static boolean validNaN(double value) {
        return Double.isNaN(value) || Double.isFinite(value);
    }

    public CaptureIdentity captureIdentity() { return captureIdentity; }
    public OwnerKind ownerKind() { return ownerKind; }
    public String stableInstanceId() { return stableInstanceId; }
    public int revision() { return revision; }
    public Capability capability() { return capability; }
    public ProductionContinuity productionContinuity() { return productionContinuity; }
    public StateCoverage stateCoverage() { return stateCoverage; }
    public List<StrategySlot> strategySlots() { return strategySlots; }
}
