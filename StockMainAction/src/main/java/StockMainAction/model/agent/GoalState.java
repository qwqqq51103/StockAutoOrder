package StockMainAction.model.agent;

/** Lifecycle of a named-agent goal. */
public enum GoalState {
    CREATED,
    ACTIVE,
    PAUSED,
    COMPLETED,
    ABORTED,
    FAILED;

    public boolean terminal() {
        return this == COMPLETED || this == ABORTED || this == FAILED;
    }
}
