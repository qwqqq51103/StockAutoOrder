package StockMainAction.model.belief;

public record BeliefDiagnosticEntry(long tick, int evidenceCount, int ownExecutionCount,
        String beliefFingerprint) {
    public BeliefDiagnosticEntry {
        if (tick < 0 || evidenceCount < 0 || ownExecutionCount < 0
                || beliefFingerprint == null || beliefFingerprint.isBlank()) {
            throw new IllegalArgumentException("invalid belief diagnostic entry");
        }
    }
}
