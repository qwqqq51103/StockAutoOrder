package StockMainAction.application.formal;

import StockMainAction.model.intelligence.CareerPublicTechnicalIndicatorSamplesFacts;
import StockMainAction.model.intelligence.FactAvailability;
import StockMainAction.model.intelligence.TechnicalIndicatorSampleFacts;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.OptionalLong;

/** Generation-bound detached view of current-tick public Career indicator samples. */
public record CareerPublicTechnicalIndicatorSamplesSnapshot(
        long generation,
        long currentTick,
        Sample macdHistogram,
        Sample kValue) {

    public CareerPublicTechnicalIndicatorSamplesSnapshot {
        if (generation <= 0) throw new IllegalArgumentException("generation must be positive");
        if (currentTick < 0) throw new IllegalArgumentException("currentTick must be non-negative");
        macdHistogram = Objects.requireNonNull(macdHistogram, "macdHistogram");
        kValue = Objects.requireNonNull(kValue, "kValue");
        requireCurrentTick(macdHistogram, currentTick);
        requireCurrentTick(kValue, currentTick);
    }

    public static CareerPublicTechnicalIndicatorSamplesSnapshot fromFacts(
            long generation, CareerPublicTechnicalIndicatorSamplesFacts facts) {
        Objects.requireNonNull(facts, "facts");
        return new CareerPublicTechnicalIndicatorSamplesSnapshot(
                generation,
                facts.currentTick(),
                Sample.fromFacts(facts.macdHistogram()),
                Sample.fromFacts(facts.kValue()));
    }

    private static void requireCurrentTick(Sample sample, long currentTick) {
        if (sample.availability() == FactAvailability.AVAILABLE
                && sample.sourceTick().getAsLong() != currentTick) {
            throw new IllegalArgumentException("available indicator sample must belong to currentTick");
        }
    }

    public record Sample(
            FactAvailability availability,
            OptionalDouble value,
            OptionalLong sourceTick) {

        public Sample {
            availability = Objects.requireNonNull(availability, "availability");
            value = Objects.requireNonNull(value, "value");
            sourceTick = Objects.requireNonNull(sourceTick, "sourceTick");
            if (availability == FactAvailability.AVAILABLE) {
                if (value.isEmpty() || !Double.isFinite(value.getAsDouble())
                        || sourceTick.isEmpty() || sourceTick.getAsLong() < 0) {
                    throw new IllegalArgumentException("available sample requires value and source tick");
                }
            } else if (value.isPresent() || sourceTick.isPresent()) {
                throw new IllegalArgumentException("unavailable sample cannot carry stale data");
            }
        }

        private static Sample fromFacts(TechnicalIndicatorSampleFacts facts) {
            Objects.requireNonNull(facts, "facts");
            return new Sample(facts.availability(), facts.value(), facts.sourceTick());
        }
    }
}
