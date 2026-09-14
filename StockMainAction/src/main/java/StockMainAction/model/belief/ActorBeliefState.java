package StockMainAction.model.belief;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Mutable state owned only by ActorBeliefEngine. No market or account truth is
 * stored here; the class is intentionally not a public state-transfer object.
 */
public final class ActorBeliefState {
    final String actorId;
    final Map<BeliefKey, MutableBelief> beliefs = new HashMap<>();
    long lastUpdateTick = -1;
    long updateCount;
    long duplicateUpdateCount;

    ActorBeliefState(String actorId) {
        this.actorId = Objects.requireNonNull(actorId, "actorId");
    }

    static final class MutableBelief {
        final BeliefKey key;
        double score;
        long firstObservedTick = -1;
        long lastEvidenceTick = -1;
        long lastContradictedTick = -1;
        EvidenceCategory lastEvidenceCategory;
        java.util.List<EvidenceContributionSummary> contributors = new java.util.ArrayList<>();

        MutableBelief(BeliefKey key) { this.key = key; }
    }
}
