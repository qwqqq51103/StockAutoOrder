package StockMainAction.model.core;

import StockMainAction.model.game.CareerTradingPhase;
import java.util.Objects;

/** Exact Career model-lifecycle boundary transferred into an OrderBook operation. */
public record CareerPublicActivityLifecycleStamp(
        int day, CareerTradingPhase phase, int tradingTicksCompleted,
        long phaseEpoch, int simulationTick) {
    public CareerPublicActivityLifecycleStamp {
        Objects.requireNonNull(phase, "phase");
        if (day <= 0 || tradingTicksCompleted < 0 || tradingTicksCompleted > 1_200
                || phaseEpoch < 0 || simulationTick < 0) {
            throw new IllegalArgumentException("Career activity lifecycle stamp is invalid");
        }
    }
}
