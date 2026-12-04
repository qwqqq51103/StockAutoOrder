package StockMainAction.model.core;

/** Cause-free Career boundary error for a settlement whose commit outcome is unknown. */
public final class CareerSettlementOutcomeUnknownException extends RuntimeException {
    private CareerSettlementOutcomeUnknownException() {
        super(CareerTradeFailureMessages.INTERNAL_FAILURE);
    }

    /** Returns the approved fixed message without exposing internal settlement details. */
    public static CareerSettlementOutcomeUnknownException forCareerPlayerBoundary() {
        return new CareerSettlementOutcomeUnknownException();
    }
}
