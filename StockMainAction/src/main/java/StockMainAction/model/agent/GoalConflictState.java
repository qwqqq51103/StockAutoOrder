package StockMainAction.model.agent;

/** Explicit conflict/uncertainty state for the shadow Goal evaluator. */
public enum GoalConflictState {
    NONE,
    GENUINE_AND_EXHAUSTED,
    CONTRADICTORY,
    UNCERTAIN
}
