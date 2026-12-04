package StockMainAction.application.research;

import java.util.Objects;

/** Player-assigned review of an immutable personal order-lifecycle fact. */
public record PlayerResearchOrderEvidenceView(
        PlayerResearchOrderEvidenceId evidenceId,
        PlayerResearchOrderEvidenceSnapshot source,
        PlayerEvidenceRole role,
        String note) {
    public PlayerResearchOrderEvidenceView {
        evidenceId = Objects.requireNonNull(evidenceId, "evidenceId");
        source = Objects.requireNonNull(source, "source");
        role = Objects.requireNonNull(role, "role");
        note = note == null ? "" : note;
    }
}
