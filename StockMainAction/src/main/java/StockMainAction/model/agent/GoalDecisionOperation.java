package StockMainAction.model.agent;

/** Lifecycle operations that can be proposed for the shadow Goal only. */
public enum GoalDecisionOperation {
    CREATE,
    KEEP,
    PAUSE,
    RESUME,
    INVALIDATE,
    REPLACE,
    NO_GOAL
}
