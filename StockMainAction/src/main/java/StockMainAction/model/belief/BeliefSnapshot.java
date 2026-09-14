package StockMainAction.model.belief;

import java.util.List;
import java.util.Objects;

/** Read-only public shape of one private belief. Signed conviction is never exposed. */
public record BeliefSnapshot(
        BeliefKey key,
        BeliefStance stance,
        double confidence,
        BeliefLifecycle lifecycle,
        long firstObservedTick,
        long lastEvidenceTick,
        long lastContradictedTick,
        EvidenceCategory lastEvidenceCategory,
        List<EvidenceContributionSummary> contributors) {
    public BeliefSnapshot {
        key = Objects.requireNonNull(key, "key");
        stance = Objects.requireNonNull(stance, "stance");
        lifecycle = Objects.requireNonNull(lifecycle, "lifecycle");
        if (!Double.isFinite(confidence) || confidence < 0.0 || confidence > 1.0) {
            throw new IllegalArgumentException("confidence must be within [0,1]");
        }
        if (firstObservedTick < -1 || lastEvidenceTick < -1 || lastContradictedTick < -1) {
            throw new IllegalArgumentException("belief ticks must be >= -1");
        }
        contributors = contributors == null ? List.of() : List.copyOf(contributors);
    }

    public boolean isUnknown() {
        return stance == BeliefStance.UNKNOWN || lifecycle == BeliefLifecycle.UNKNOWN;
    }
}
