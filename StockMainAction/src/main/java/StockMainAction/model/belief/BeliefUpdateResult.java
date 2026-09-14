package StockMainAction.model.belief;

/** Small immutable update result used by tests and actor diagnostics. */
public record BeliefUpdateResult(long tick, int acceptedEvidence, boolean duplicate,
        BeliefView view) {
    public BeliefUpdateResult {
        if (tick < 0 || acceptedEvidence < 0 || view == null) {
            throw new IllegalArgumentException("invalid belief update result");
        }
    }
}
