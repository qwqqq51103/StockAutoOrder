package StockMainAction.persistence.session;

/** Lifecycle of the one authoritative in-memory game session. */
public enum SessionLifecycleState {
    ACTIVE,
    QUIESCING,
    PUBLISHING,
    RETIRED,
    CLOSED
}
