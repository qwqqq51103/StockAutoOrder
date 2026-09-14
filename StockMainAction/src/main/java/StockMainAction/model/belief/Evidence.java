package StockMainAction.model.belief;

import java.util.Objects;
import java.util.OptionalLong;

/** Immutable, bounded evidence input. It carries no market/account object reference. */
public record Evidence(
        BeliefKey target,
        long observedTick,
        EvidenceCategory category,
        EvidenceSource source,
        EvidenceDirection direction,
        double strength,
        double reliability,
        double freshness,
        String provenanceKey,
        OptionalLong validUntilTick) {

    public Evidence {
        target = Objects.requireNonNull(target, "target");
        if (observedTick < 0) throw new IllegalArgumentException("observedTick must not be negative");
        category = Objects.requireNonNull(category, "category");
        source = Objects.requireNonNull(source, "source");
        direction = Objects.requireNonNull(direction, "direction");
        range(strength, "strength");
        range(reliability, "reliability");
        range(freshness, "freshness");
        provenanceKey = requireNonBlank(provenanceKey, "provenanceKey");
        validUntilTick = validUntilTick == null ? OptionalLong.empty() : validUntilTick;
        if (validUntilTick.isPresent() && validUntilTick.getAsLong() < observedTick) {
            throw new IllegalArgumentException("validUntilTick must not precede observedTick");
        }
    }

    public Evidence(BeliefKey target, long observedTick, EvidenceCategory category,
            EvidenceSource source, EvidenceDirection direction, double strength,
            double reliability, double freshness, String provenanceKey) {
        this(target, observedTick, category, source, direction, strength, reliability,
                freshness, provenanceKey, OptionalLong.empty());
    }

    public boolean validAt(long tick) {
        return tick >= observedTick
                && (validUntilTick.isEmpty() || tick <= validUntilTick.getAsLong());
    }

    private static void range(double value, String field) {
        if (!Double.isFinite(value) || value < 0.0 || value > 1.0) {
            throw new IllegalArgumentException(field + " must be within [0,1]");
        }
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
