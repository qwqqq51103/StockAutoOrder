package StockMainAction.model.bot;

import StockMainAction.model.game.MarketEventDefinition;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/** Detached raw state used by the owning model's exact-continuation capture. */
public record AdaptiveBotStrategyOwnerState(
        BotPersonality personality,
        boolean learningEnabled,
        RetailBotConfig config,
        BotSignalEngine.State signal,
        Map<MarketRegime, Map<StrategyArm, BotStrategyContinuationState.ArmState>> bandit,
        StrategyArm previousArm,
        MarketRegime previousRegime,
        BotDecision.Action previousAction,
        double previousEquity,
        int previousStocks,
        double peakEquity,
        int cooldownUntilTick,
        CooldownCommitMode cooldownCommitMode,
        int lastSuggestedTradeCooldownTicks,
        int riskPauseStarted,
        int lastInventoryChangeTick,
        boolean inventoryObserved,
        double referencePrice,
        MarketEventDefinition.Effect eventEffect) {

    public AdaptiveBotStrategyOwnerState {
        Objects.requireNonNull(personality, "personality");
        Objects.requireNonNull(config, "config");
        Objects.requireNonNull(signal, "signal");
        Objects.requireNonNull(previousAction, "previousAction");
        Objects.requireNonNull(cooldownCommitMode, "cooldownCommitMode");
        Objects.requireNonNull(eventEffect, "eventEffect");
        bandit = copyCompleteBandit(bandit);
        if (config.logicMode() == null || config.activity() == null
                || previousStocks < 0 || !validNaN(previousEquity)
                || !validNaN(peakEquity) || cooldownUntilTick < 0
                || lastSuggestedTradeCooldownTicks < 0 || riskPauseStarted < -1
                || lastInventoryChangeTick < 0 || !validNaN(referencePrice)) {
            throw new IllegalArgumentException("invalid adaptive bot owner state");
        }
    }

    private static Map<MarketRegime, Map<StrategyArm, BotStrategyContinuationState.ArmState>>
            copyCompleteBandit(
                    Map<MarketRegime,
                            Map<StrategyArm, BotStrategyContinuationState.ArmState>> source) {
        Objects.requireNonNull(source, "bandit");
        if (source.size() != MarketRegime.values().length) {
            throw new IllegalArgumentException("adaptive bot bandit regime set is incomplete");
        }
        EnumMap<MarketRegime,
                Map<StrategyArm, BotStrategyContinuationState.ArmState>> regimes =
                new EnumMap<>(MarketRegime.class);
        for (MarketRegime regime : MarketRegime.values()) {
            Map<StrategyArm, BotStrategyContinuationState.ArmState> sourceArms =
                    Objects.requireNonNull(source.get(regime), "bandit regime");
            if (sourceArms.size() != StrategyArm.values().length) {
                throw new IllegalArgumentException("adaptive bot bandit arm set is incomplete");
            }
            EnumMap<StrategyArm, BotStrategyContinuationState.ArmState> arms =
                    new EnumMap<>(StrategyArm.class);
            for (StrategyArm arm : StrategyArm.values()) {
                arms.put(arm, Objects.requireNonNull(sourceArms.get(arm), "bandit arm"));
            }
            regimes.put(regime, Map.copyOf(arms));
        }
        return Map.copyOf(regimes);
    }

    private static boolean validNaN(double value) {
        return Double.isNaN(value) || Double.isFinite(value);
    }
}
