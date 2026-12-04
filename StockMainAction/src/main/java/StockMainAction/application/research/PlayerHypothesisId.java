package StockMainAction.application.research;

/** Local hypothesis identity bound to one session generation. */
public record PlayerHypothesisId(long generation, long value) {
    public PlayerHypothesisId {
        if (generation < 1 || value < 1) {
            throw new IllegalArgumentException("invalid player hypothesis identity");
        }
    }
}
