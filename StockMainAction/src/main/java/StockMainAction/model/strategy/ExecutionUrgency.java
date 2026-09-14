package StockMainAction.model.strategy;

/** How costly it is to defer an otherwise valid execution proposal. */
public enum ExecutionUrgency {
    DEFERRED,
    NORMAL,
    URGENT,
    EMERGENCY
}
