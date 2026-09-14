package StockMainAction.model.belief;

/** Actor-local rollback modes for the Lao Wang Belief runtime. */
public enum BeliefRuntimeMode {
    BELIEF_OFF,
    OBSERVE_ONLY,
    GOAL_SHADOW,
    GOAL_AWARE
}
