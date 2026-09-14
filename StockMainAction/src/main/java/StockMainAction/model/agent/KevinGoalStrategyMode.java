package StockMainAction.model.agent;

/** Explicit rollback-safe modes for the Kevin-only migration path. */
public enum KevinGoalStrategyMode {
    LEGACY,
    PHASE2B_COMPATIBILITY,
    PHASE2B2_GOAL_AWARE
}
