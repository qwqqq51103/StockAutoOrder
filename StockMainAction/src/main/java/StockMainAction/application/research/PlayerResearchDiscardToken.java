package StockMainAction.application.research;

/** Revision captured before asking the player to discard session research. */
public record PlayerResearchDiscardToken(
        long generation,
        long revision,
        boolean hasResearch) {
    public PlayerResearchDiscardToken {
        if (generation < 1 || revision < 0) {
            throw new IllegalArgumentException("invalid research discard token");
        }
    }
}
