package StockMainAction.model.intelligence;

import java.util.Objects;
import java.util.OptionalDouble;
import java.util.OptionalLong;

/** Detached value and provenance for one current-tick public indicator sample. */
public record TechnicalIndicatorSampleFacts(
        FactAvailability availability,
        OptionalDouble value,
        OptionalLong sourceTick) {

    public TechnicalIndicatorSampleFacts {
        availability = Objects.requireNonNull(availability, "availability");
        value = Objects.requireNonNull(value, "value");
        sourceTick = Objects.requireNonNull(sourceTick, "sourceTick");
        if (availability == FactAvailability.AVAILABLE) {
            if (value.isEmpty() || !Double.isFinite(value.getAsDouble())
                    || sourceTick.isEmpty() || sourceTick.getAsLong() < 0) {
                throw new IllegalArgumentException("available indicator sample requires value and source tick");
            }
        } else if (value.isPresent() || sourceTick.isPresent()) {
            throw new IllegalArgumentException("unavailable indicator sample cannot carry stale data");
        }
    }

    public static TechnicalIndicatorSampleFacts unavailable() {
        return new TechnicalIndicatorSampleFacts(
                FactAvailability.UNAVAILABLE, OptionalDouble.empty(), OptionalLong.empty());
    }

    public static TechnicalIndicatorSampleFacts available(double value, long sourceTick) {
        return new TechnicalIndicatorSampleFacts(
                FactAvailability.AVAILABLE,
                OptionalDouble.of(value),
                OptionalLong.of(sourceTick));
    }
}
