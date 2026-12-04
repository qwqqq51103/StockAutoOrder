package StockMainAction.model.agent;

/** Bounded actor-specific reasons for a Black Shark shadow NO_GOAL result. */
public enum BlackSharkNoGoalReason {
    PRIMARY_NOT_ACTIVE,
    CORROBORATION_NOT_MET,
    ACCOUNT_CANDIDATE_UNAVAILABLE,
    COOLDOWN,
    CROSS_DIRECTION_STABILIZATION,
    RISK_CONTEXT,
    CONFLICT,
    INSUFFICIENT_EVIDENCE,
    INVALID_MARKET,
    NO_CASH_CAPACITY,
    NO_SETTLED_SHARES,
    NO_AVAILABLE_SHARES,
    STALE_ONLY,
    RETIRED_ONLY,
    MODE_INACTIVE
}
