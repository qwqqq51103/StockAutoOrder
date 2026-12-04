package StockMainAction.persistence.restore;

/**
 * Fail-closed error for detached snapshot reconstruction.
 *
 * <p>The exception intentionally carries a bounded code rather than exposing
 * implementation-specific stack details as part of the persistence contract.
 * A restore caller can therefore reject the snapshot without falling back to
 * a partially reconstructed world.</p>
 */
public final class SnapshotRestoreException extends RuntimeException {
    public enum Code {
        INVALID_SNAPSHOT,
        UNSUPPORTED_SCHEMA,
        RULESET_MISMATCH,
        UNSUPPORTED_CONTINUATION,
        UNKNOWN_ACTOR,
        UNKNOWN_ACCOUNT,
        INVALID_ORDER,
        INVALID_GOAL,
        INVALID_BELIEF,
        INVALID_RISK,
        INVALID_EVENT,
        RNG_MISMATCH,
        CROSS_DOMAIN_MISMATCH,
        RESTORE_FAILED
    }

    private final Code code;

    public SnapshotRestoreException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public SnapshotRestoreException(Code code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
