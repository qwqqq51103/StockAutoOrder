package StockMainAction.application.formal;

/** Typed outcome classification for formal UI commands. */
public enum FormalCommandStatus {
    ACCEPTED,
    FILLED,
    PARTIALLY_FILLED,
    CANCELLED,
    SAVED,
    LOADED,
    REJECTED,
    STALE_SESSION,
    FAILED
}
