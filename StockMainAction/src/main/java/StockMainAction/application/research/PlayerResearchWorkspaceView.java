package StockMainAction.application.research;

import java.util.List;

/** One detached read of the session-bound player research notebook. */
public record PlayerResearchWorkspaceView(
        long generation,
        long revision,
        long sourceTick,
        List<PlayerResearchHypothesisView> hypotheses,
        List<PlayerResearchEvidenceOption> availableEvidence,
        List<PlayerResearchTradeEvidenceOption> availablePlayerTradeEvidence) {
    /** Compatibility constructor for workspaces without private trade sources. */
    public PlayerResearchWorkspaceView(long generation, long revision, long sourceTick,
            List<PlayerResearchHypothesisView> hypotheses,
            List<PlayerResearchEvidenceOption> availableEvidence) {
        this(generation, revision, sourceTick, hypotheses, availableEvidence, List.of());
    }

    public PlayerResearchWorkspaceView {
        if (generation < 1 || revision < 0 || sourceTick < 0) {
            throw new IllegalArgumentException("invalid research workspace metadata");
        }
        hypotheses = hypotheses == null ? List.of() : List.copyOf(hypotheses);
        availableEvidence = availableEvidence == null ? List.of() : List.copyOf(availableEvidence);
        availablePlayerTradeEvidence = availablePlayerTradeEvidence == null
                ? List.of() : List.copyOf(availablePlayerTradeEvidence);
        if (hypotheses.size() > PlayerResearchNotebook.MAX_HYPOTHESES
                || availableEvidence.size() > PlayerResearchNotebook.MAX_SOURCE_OPTIONS
                || availablePlayerTradeEvidence.size()
                        > PlayerResearchNotebook.MAX_PLAYER_TRADE_SOURCE_OPTIONS) {
            throw new IllegalArgumentException("research workspace exceeds bounded capacity");
        }
    }

    public boolean hasResearch() {
        return !hypotheses.isEmpty();
    }
}
