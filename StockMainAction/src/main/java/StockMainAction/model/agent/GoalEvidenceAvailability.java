package StockMainAction.model.agent;

/** Typed availability of one Belief proposition at the Goal boundary. */
public enum GoalEvidenceAvailability {
    ABSENT,
    ACTIVE_SUPPORT,
    ACTIVE_OPPOSE,
    ACTIVE_UNKNOWN,
    UNKNOWN_LIFECYCLE,
    STALE,
    RETIRED;

    public boolean active() {
        return this == ACTIVE_SUPPORT || this == ACTIVE_OPPOSE || this == ACTIVE_UNKNOWN;
    }

    public boolean uncertain() {
        return this == ACTIVE_UNKNOWN || this == UNKNOWN_LIFECYCLE;
    }

    public boolean stale() {
        return this == STALE;
    }

    public boolean retired() {
        return this == RETIRED;
    }
}
