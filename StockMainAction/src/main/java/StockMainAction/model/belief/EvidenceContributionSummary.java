package StockMainAction.model.belief;

import java.util.Objects;

/** Bounded provenance summary retained in a belief snapshot. */
public record EvidenceContributionSummary(
        EvidenceCategory category,
        EvidenceSource source,
        String provenanceKey,
        long observedTick,
        double signedContribution) {
    public EvidenceContributionSummary {
        category = Objects.requireNonNull(category, "category");
        source = Objects.requireNonNull(source, "source");
        provenanceKey = Objects.requireNonNull(provenanceKey, "provenanceKey");
        if (observedTick < 0 || !Double.isFinite(signedContribution)) {
            throw new IllegalArgumentException("invalid contribution summary");
        }
    }
}
