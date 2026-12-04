package StockMainAction.application.research;

import java.util.List;
import java.util.Objects;

/** Immutable player-owned hypothesis projection. */
public record PlayerResearchHypothesisView(
        PlayerHypothesisId id,
        String target,
        String thesis,
        String notes,
        int confidence,
        PlayerHypothesisStatus status,
        String invalidationReason,
        long createdTick,
        long updatedTick,
        List<PlayerResearchEvidenceView> evidence,
        List<PlayerResearchTradeEvidenceView> playerTradeEvidence,
        List<PlayerResearchOrderEvidenceView> playerOrderEvidence) {
    /** Compatibility constructor for hypotheses without order evidence. */
    public PlayerResearchHypothesisView(PlayerHypothesisId id, String target, String thesis,
            String notes, int confidence, PlayerHypothesisStatus status, String invalidationReason,
            long createdTick, long updatedTick, List<PlayerResearchEvidenceView> evidence,
            List<PlayerResearchTradeEvidenceView> playerTradeEvidence) {
        this(id, target, thesis, notes, confidence, status, invalidationReason,
                createdTick, updatedTick, evidence, playerTradeEvidence, List.of());
    }

    /** Compatibility constructor for hypotheses without private trade evidence. */
    public PlayerResearchHypothesisView(PlayerHypothesisId id, String target, String thesis,
            String notes, int confidence, PlayerHypothesisStatus status, String invalidationReason,
            long createdTick, long updatedTick, List<PlayerResearchEvidenceView> evidence) {
        this(id, target, thesis, notes, confidence, status, invalidationReason,
                createdTick, updatedTick, evidence, List.of());
    }

    public PlayerResearchHypothesisView {
        id = Objects.requireNonNull(id, "id");
        target = Objects.requireNonNull(target, "target");
        thesis = Objects.requireNonNull(thesis, "thesis");
        notes = Objects.requireNonNull(notes, "notes");
        if (confidence < 0 || confidence > 100 || createdTick < 0 || updatedTick < createdTick) {
            throw new IllegalArgumentException("invalid hypothesis values");
        }
        status = Objects.requireNonNull(status, "status");
        invalidationReason = invalidationReason == null ? "" : invalidationReason;
        evidence = evidence == null ? List.of() : List.copyOf(evidence);
        playerTradeEvidence = playerTradeEvidence == null ? List.of() : List.copyOf(playerTradeEvidence);
        playerOrderEvidence = playerOrderEvidence == null
                ? List.of() : List.copyOf(playerOrderEvidence);
        if (evidence.size() + playerTradeEvidence.size() + playerOrderEvidence.size()
                > PlayerResearchNotebook.MAX_EVIDENCE_PER_HYPOTHESIS) {
            throw new IllegalArgumentException("hypothesis evidence exceeds bounded capacity");
        }
    }
}
