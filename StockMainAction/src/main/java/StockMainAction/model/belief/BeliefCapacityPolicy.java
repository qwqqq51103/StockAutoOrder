package StockMainAction.model.belief;

/** Explicit bounded private-state policy. */
public record BeliefCapacityPolicy(int maxEntries, int maxContributorsPerKey, int maxDiagnosticEntries) {
    public BeliefCapacityPolicy {
        if (maxEntries < 1 || maxEntries > 50) throw new IllegalArgumentException("maxEntries must be 1..50");
        if (maxContributorsPerKey < 1 || maxContributorsPerKey > 3) {
            throw new IllegalArgumentException("maxContributorsPerKey must be 1..3");
        }
        if (maxDiagnosticEntries < 1 || maxDiagnosticEntries > 128) {
            throw new IllegalArgumentException("maxDiagnosticEntries must be 1..128");
        }
    }

    public static BeliefCapacityPolicy defaults() {
        return new BeliefCapacityPolicy(50, 3, 64);
    }
}
