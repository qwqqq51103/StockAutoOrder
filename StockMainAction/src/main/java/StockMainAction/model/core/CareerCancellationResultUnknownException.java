package StockMainAction.model.core;

/** Indicates that a Career cancellation result could not be confirmed safely. */
public final class CareerCancellationResultUnknownException extends RuntimeException {
    public CareerCancellationResultUnknownException() {
        super(CareerTradeFailureMessages.CANCELLATION_RESULT_UNKNOWN);
    }
}
