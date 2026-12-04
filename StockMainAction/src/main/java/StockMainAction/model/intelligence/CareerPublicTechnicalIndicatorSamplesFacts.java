package StockMainAction.model.intelligence;

import java.util.Objects;

/** Current-tick MACD histogram and simplified K samples owned by a Career model. */
public record CareerPublicTechnicalIndicatorSamplesFacts(
        long currentTick,
        TechnicalIndicatorSampleFacts macdHistogram,
        TechnicalIndicatorSampleFacts kValue) {

    public CareerPublicTechnicalIndicatorSamplesFacts {
        if (currentTick < 0) throw new IllegalArgumentException("currentTick must be non-negative");
        macdHistogram = Objects.requireNonNull(macdHistogram, "macdHistogram");
        kValue = Objects.requireNonNull(kValue, "kValue");
        requireCurrentTick(macdHistogram, currentTick);
        requireCurrentTick(kValue, currentTick);
    }

    private static void requireCurrentTick(TechnicalIndicatorSampleFacts sample, long currentTick) {
        if (sample.availability() == FactAvailability.AVAILABLE
                && sample.sourceTick().getAsLong() != currentTick) {
            throw new IllegalArgumentException("available indicator sample must belong to currentTick");
        }
    }
}
