package StockMainAction.model.random;

/** Raised when a continuation snapshot cannot be applied to the current registry. */
public final class RngSnapshotValidationException extends IllegalArgumentException {
    public RngSnapshotValidationException(String message) {
        super(message);
    }
}
