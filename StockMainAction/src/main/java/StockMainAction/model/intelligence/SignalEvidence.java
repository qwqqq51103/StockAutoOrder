package StockMainAction.model.intelligence;

/** Detached numeric evidence for one public signal. */
public record SignalEvidence(double observedValue, double baselineValue, int sampleCount) {
    public SignalEvidence {
        if (!Double.isFinite(observedValue) || !Double.isFinite(baselineValue)) {
            throw new IllegalArgumentException("signal evidence must be finite");
        }
        if (sampleCount < 0) {
            throw new IllegalArgumentException("sampleCount must not be negative");
        }
    }
}

