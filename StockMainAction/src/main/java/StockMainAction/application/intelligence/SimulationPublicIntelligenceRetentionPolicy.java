package StockMainAction.application.intelligence;

/** Named bounded-retention policy for the simulation-owned journal. */
public record SimulationPublicIntelligenceRetentionPolicy(
        int maxRecords,
        long retentionTicks) {

    public SimulationPublicIntelligenceRetentionPolicy {
        if (maxRecords <= 0) throw new IllegalArgumentException("maxRecords must be positive");
        if (retentionTicks <= 0) throw new IllegalArgumentException("retentionTicks must be positive");
    }

    public static SimulationPublicIntelligenceRetentionPolicy defaults() {
        return new SimulationPublicIntelligenceRetentionPolicy(512, 600L);
    }
}
