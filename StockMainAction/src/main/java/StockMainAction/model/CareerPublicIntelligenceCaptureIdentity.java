package StockMainAction.model;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.Objects;

/** Immutable root/model stamp for one bounded Career public-intelligence owner copy. */
public record CareerPublicIntelligenceCaptureIdentity(
        CareerId careerId,
        long generation,
        int day,
        CareerTradingPhase phase,
        int tradingTicksCompleted,
        long phaseEpoch,
        long simulationTick,
        String symbol,
        long journalGeneration) {

    public CareerPublicIntelligenceCaptureIdentity {
        Objects.requireNonNull(careerId, "careerId");
        Objects.requireNonNull(phase, "phase");
        symbol = Objects.requireNonNull(symbol, "symbol").strip();
        if (generation <= 0 || day <= 0 || tradingTicksCompleted < 0
                || tradingTicksCompleted > 1_200 || phaseEpoch < 0
                || simulationTick < 0 || symbol.isEmpty() || journalGeneration <= 0) {
            throw new IllegalArgumentException(
                    "Career public-intelligence capture identity is invalid");
        }
    }
}
