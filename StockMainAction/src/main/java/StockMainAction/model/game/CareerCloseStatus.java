package StockMainAction.model.game;

/** Public, owner-free outcome of a same-session Career close command. */
public enum CareerCloseStatus {
    COMPLETED,
    RETRY_REQUIRED,
    RECONCILIATION_FAILED,
    IN_DOUBT
}
