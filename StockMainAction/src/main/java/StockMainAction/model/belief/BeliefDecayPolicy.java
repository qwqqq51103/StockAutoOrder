package StockMainAction.model.belief;

import java.util.EnumMap;
import java.util.Map;

/** Tick-based deterministic decay and lifecycle thresholds. */
public record BeliefDecayPolicy(
        Map<EvidenceCategory, Double> retentionByCategory,
        int staleAfterTicks,
        int retireAfterTicks) {
    public BeliefDecayPolicy {
        if (staleAfterTicks < 1 || retireAfterTicks <= staleAfterTicks) {
            throw new IllegalArgumentException("invalid decay thresholds");
        }
        EnumMap<EvidenceCategory, Double> copy = new EnumMap<>(EvidenceCategory.class);
        for (EvidenceCategory category : EvidenceCategory.values()) {
            double retention = retentionByCategory == null ? 0.985
                    : retentionByCategory.getOrDefault(category, 0.985);
            if (!Double.isFinite(retention) || retention < 0.0 || retention > 1.0) {
                throw new IllegalArgumentException("retention must be within [0,1]");
            }
            copy.put(category, retention);
        }
        retentionByCategory = Map.copyOf(copy);
    }

    public static BeliefDecayPolicy defaults() {
        EnumMap<EvidenceCategory, Double> values = new EnumMap<>(EvidenceCategory.class);
        for (EvidenceCategory category : EvidenceCategory.values()) values.put(category, 0.985);
        values.put(EvidenceCategory.PUBLIC_EVENT, 0.94);
        values.put(EvidenceCategory.PUBLIC_NEWS, 0.97);
        values.put(EvidenceCategory.OWN_EXECUTION, 0.99);
        return new BeliefDecayPolicy(values, 12, 48);
    }

    public double retentionFor(EvidenceCategory category) {
        return retentionByCategory.getOrDefault(category, 0.985);
    }
}
