package StockMainAction.persistence.session;

/** Fail-closed error for the Phase 2F.2C atomic publish boundary. */
public final class SessionPublishException extends IllegalStateException {
    public enum Code {
        NOT_QUIESCENT,
        STALE_SESSION_GENERATION,
        STALE_RESEARCH_REVISION,
        INVALID_DETACHED_SESSION,
        ACTIVATION_FAILED,
        PRE_COMMIT_FAILED,
        POST_COMMIT_CLEANUP_FAILED,
        SESSION_ALREADY_RETIRED,
        RUNTIME_CLOSED
    }

    private final Code code;

    public SessionPublishException(Code code, String message) {
        super(message);
        this.code = java.util.Objects.requireNonNull(code, "code");
    }

    public SessionPublishException(Code code, String message, Throwable cause) {
        super(message, cause);
        this.code = java.util.Objects.requireNonNull(code, "code");
    }

    public Code code() {
        return code;
    }
}
