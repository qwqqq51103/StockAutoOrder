package StockMainAction.model.belief;

/** Actor-local rollback modes for the Lao Wang Belief runtime. */
public enum BeliefRuntimeMode {
    BELIEF_OFF,
    OBSERVE_ONLY,
    GOAL_SHADOW,
    GOAL_AWARE,
    /** Lao Wang-only opt-in: anonymous five-level depth pressure policy V2. */
    GOAL_AWARE_DEPTH_V2
}
