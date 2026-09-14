package StockMainAction.model.agent;

/** Structured reason retained on a terminal Goal snapshot. */
public enum GoalTerminationReason {
    TARGET_REACHED,
    THESIS_INVALIDATED_OPPOSITE_EVIDENCE,
    GOAL_EXPIRED,
    REPLACED
}
