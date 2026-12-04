package StockMainAction.application.intelligence;

/** Immutable generation-bound cursor for player-public transition history. */
public record PlayerPublicTransitionCursor(long generation, long lastSeenSequence) {
    public PlayerPublicTransitionCursor {
        if (generation < 1) throw new IllegalArgumentException("generation must be positive");
        if (lastSeenSequence < 0) {
            throw new IllegalArgumentException("lastSeenSequence must not be negative");
        }
    }

    public static PlayerPublicTransitionCursor atStart(long generation) {
        return new PlayerPublicTransitionCursor(generation, 0L);
    }
}
