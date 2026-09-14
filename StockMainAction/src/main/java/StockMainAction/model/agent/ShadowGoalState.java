package StockMainAction.model.agent;

/** Private lifecycle state; it is never the production AgentGoal state. */
public enum ShadowGoalState {
    ACTIVE,
    PAUSED,
    COMPLETED,
    INVALIDATED;

    public boolean terminal() {
        return this == COMPLETED || this == INVALIDATED;
    }
}
