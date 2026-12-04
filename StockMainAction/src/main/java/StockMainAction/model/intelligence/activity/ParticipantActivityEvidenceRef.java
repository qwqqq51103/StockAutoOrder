package StockMainAction.model.intelligence.activity;

import StockMainAction.model.intelligence.MarketSignalBias;
import StockMainAction.model.intelligence.MarketSignalCondition;
import StockMainAction.model.intelligence.MarketSignalType;
import StockMainAction.model.intelligence.SignalEvidenceQuality;
import StockMainAction.model.intelligence.SignalStrength;
import java.util.Objects;

/** Immutable public reference to one L1 signal supporting an activity. */
public record ParticipantActivityEvidenceRef(
        MarketSignalType signalType,
        long observedTick,
        MarketSignalBias signalBias,
        MarketSignalCondition condition,
        SignalStrength strength,
        SignalEvidenceQuality quality) {

    public ParticipantActivityEvidenceRef {
        signalType = Objects.requireNonNull(signalType, "signalType");
        signalBias = Objects.requireNonNull(signalBias, "signalBias");
        condition = Objects.requireNonNull(condition, "condition");
        strength = Objects.requireNonNull(strength, "strength");
        quality = Objects.requireNonNull(quality, "quality");
        if (observedTick < 0) throw new IllegalArgumentException("observedTick must not be negative");
    }
}
