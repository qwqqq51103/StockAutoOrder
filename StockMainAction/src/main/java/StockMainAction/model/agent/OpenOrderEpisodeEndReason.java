package StockMainAction.model.agent;

/** Bounded reason vocabulary for an active-order obstruction episode. */
public enum OpenOrderEpisodeEndReason {
    FILLED,
    CANCELLED,
    REJECTED,
    REMOVED_FROM_ACTIVE_BOOK_UNOBSERVED,
    OPEN_AT_SNAPSHOT,
    UNKNOWN
}
