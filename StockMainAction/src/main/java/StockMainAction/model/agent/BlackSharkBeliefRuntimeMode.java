package StockMainAction.model.agent;

/** Black Shark's actor-scoped cognitive facade. */
public enum BlackSharkBeliefRuntimeMode {
    BELIEF_OFF,
    OBSERVE_ONLY,
    /** Phase2D.3 shadow-only Belief-to-Goal lifecycle characterization. */
    GOAL_SHADOW,
    /** Phase2D.4 opt-in production Belief-to-Goal lifecycle ownership. */
    GOAL_AWARE
}
