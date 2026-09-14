package StockMainAction.model.belief;

import java.util.EnumMap;
import java.util.Map;

/** Deterministic bounded weighted update policy; no Bayesian probability claim is made. */
public record BeliefUpdatePolicy(
        double supportGain,
        double contradictionGain,
        double scoreCap,
        double maxUpDelta,
        double maxDownDelta,
        double unknownFloor,
        Map<EvidenceCategory, Double> categoryWeights) {
    public BeliefUpdatePolicy {
        range(supportGain, "supportGain");
        range(contradictionGain, "contradictionGain");
        if (!Double.isFinite(scoreCap) || scoreCap <= 0.0 || scoreCap > 1.0) {
            throw new IllegalArgumentException("scoreCap must be within (0,1]");
        }
        range(maxUpDelta, "maxUpDelta");
        range(maxDownDelta, "maxDownDelta");
        range(unknownFloor, "unknownFloor");
        if (maxUpDelta == 0.0 || maxDownDelta == 0.0) {
            throw new IllegalArgumentException("bounded deltas must be positive");
        }
        EnumMap<EvidenceCategory, Double> copy = new EnumMap<>(EvidenceCategory.class);
        for (EvidenceCategory category : EvidenceCategory.values()) {
            double weight = categoryWeights == null ? 1.0
                    : categoryWeights.getOrDefault(category, 1.0);
            range(weight, "category weight");
            copy.put(category, weight);
        }
        categoryWeights = Map.copyOf(copy);
    }

    public static BeliefUpdatePolicy defaults() {
        return new BeliefUpdatePolicy(0.26, 0.42, 1.0, 0.28, 0.42, 0.10, null);
    }

    public double weight(EvidenceCategory category) {
        return categoryWeights.getOrDefault(category, 1.0);
    }

    private static void range(double value, String field) {
        if (!Double.isFinite(value) || value < 0.0 || value > 1.0) {
            throw new IllegalArgumentException(field + " must be within [0,1]");
        }
    }
}
