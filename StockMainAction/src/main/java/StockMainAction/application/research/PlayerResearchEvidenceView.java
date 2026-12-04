package StockMainAction.application.research;

import java.util.Objects;

/** Detached evidence attached to a player's hypothesis. */
public record PlayerResearchEvidenceView(
        PlayerResearchEvidenceSnapshot source,
        PlayerEvidenceRole role,
        String note,
        boolean sourceCurrentlyRetained) {
    public PlayerResearchEvidenceView {
        source = Objects.requireNonNull(source, "source");
        role = Objects.requireNonNull(role, "role");
        note = note == null ? "" : note;
    }
}
