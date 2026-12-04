package StockMainAction.model.bot;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable, logical-tick state needed to continue an adaptive bot without
 * replaying the prefix.  It contains no live model, clock, executor or order
 * reference; the owning snapshot adapter may safely detach it.
 */
public record BotStrategyContinuationState(
        BotSignalEngine.State signal,
        Map<MarketRegime, Map<StrategyArm, ArmState>> bandit,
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
        double referencePrice) {

    public BotStrategyContinuationState {
        signal = Objects.requireNonNull(signal, "signal");
        bandit = copyBandit(bandit);
        previousAction = previousAction == null ? BotDecision.Action.HOLD : previousAction;
        if (!validNaN(previousEquity) || previousStocks < 0 || !validNaN(peakEquity)
                || cooldownUntilTick < 0 || cooldownCommitMode == null
                || lastSuggestedTradeCooldownTicks < 0 || riskPauseStarted < -1
                || lastInventoryChangeTick < 0 || !validNaN(referencePrice)) {
            throw new IllegalArgumentException("invalid bot strategy continuation state");
        }
    }

    private static Map<MarketRegime, Map<StrategyArm, ArmState>> copyBandit(
            Map<MarketRegime, Map<StrategyArm, ArmState>> source) {
        EnumMap<MarketRegime, Map<StrategyArm, ArmState>> copy =
                new EnumMap<>(MarketRegime.class);
        if (source != null) {
            for (Map.Entry<MarketRegime, Map<StrategyArm, ArmState>> entry : source.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    throw new IllegalArgumentException("invalid bot bandit state");
                }
                EnumMap<StrategyArm, ArmState> arms = new EnumMap<>(StrategyArm.class);
                for (Map.Entry<StrategyArm, ArmState> arm : entry.getValue().entrySet()) {
                    if (arm.getKey() == null || arm.getValue() == null) {
                        throw new IllegalArgumentException("invalid bot arm state");
                    }
                    arms.put(arm.getKey(), arm.getValue());
                }
                copy.put(entry.getKey(), Map.copyOf(arms));
            }
        }
        return Map.copyOf(copy);
    }

    private static boolean validNaN(double value) {
        return Double.isNaN(value) || Double.isFinite(value);
    }

    public record ArmState(double value, int count) {
        public ArmState {
            if (!Double.isFinite(value) || count < 0) {
                throw new IllegalArgumentException("invalid bot arm continuation state");
            }
        }
    }
}
