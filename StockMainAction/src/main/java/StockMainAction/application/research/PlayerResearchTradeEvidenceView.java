package StockMainAction.application.research;

import java.util.Objects;

/** Player-assigned review of a detached personal trade source. */
public record PlayerResearchTradeEvidenceView(
        PlayerResearchTradeEvidenceSnapshot source,
        PlayerEvidenceRole role,
        String note,
        boolean sourceCurrentlyRetained) {
    public PlayerResearchTradeEvidenceView {
        source = Objects.requireNonNull(source, "source");
        role = Objects.requireNonNull(role, "role");
        note = note == null ? "" : note;
    }
}
