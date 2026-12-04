package StockMainAction.persistence.session;

/** Application-level ownership generation; it is not gameplay state. */
public record SessionGeneration(long value) {
    public SessionGeneration {
        if (value <= 0) {
            throw new IllegalArgumentException("session generation must be positive");
        }
    }

    public SessionGeneration next() {
        if (value == Long.MAX_VALUE) {
            throw new IllegalStateException("session generation exhausted");
        }
        return new SessionGeneration(value + 1);
    }
}
