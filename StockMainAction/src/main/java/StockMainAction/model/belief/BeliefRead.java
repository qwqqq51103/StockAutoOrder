package StockMainAction.model.belief;

/** Minimal read projection for a future Goal policy; UNKNOWN is explicit. */
public record BeliefRead(BeliefStance stance, double confidence, BeliefLifecycle lifecycle) {
    public BeliefRead {
        if (stance == null || lifecycle == null || !Double.isFinite(confidence)
                || confidence < 0.0 || confidence > 1.0) {
            throw new IllegalArgumentException("invalid belief read");
        }
    }

    public static BeliefRead unknown() {
        return new BeliefRead(BeliefStance.UNKNOWN, 0.0, BeliefLifecycle.UNKNOWN);
    }
}
