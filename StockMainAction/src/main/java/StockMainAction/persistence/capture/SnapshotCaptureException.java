package StockMainAction.persistence.capture;

/** Typed failure for the Phase 2F.2A capture boundary. */
public final class SnapshotCaptureException extends IllegalStateException {
    public enum Code {
        NOT_QUIESCENT,
        UNKNOWN_ACTOR,
        UNKNOWN_ACCOUNT,
        DUPLICATE_IDENTITY,
        INVALID_LIVE_STATE,
        VALIDATION_FAILED,
        UNSUPPORTED_CONTINUATION
    }

    private final Code code;

    public SnapshotCaptureException(Code code, String message) {
        super(message);
        this.code = java.util.Objects.requireNonNull(code, "code");
    }

    public SnapshotCaptureException(Code code, String message, Throwable cause) {
        super(message, cause);
        this.code = java.util.Objects.requireNonNull(code, "code");
    }

    public Code code() {
        return code;
    }
}
