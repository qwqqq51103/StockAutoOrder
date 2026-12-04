package StockMainAction.persistence.codec;

/** Typed failure for the versioned durable save format. */
public final class SaveCodecException extends RuntimeException {
    public enum Code {
        INVALID_FORMAT,
        INVALID_MAGIC,
        UNSUPPORTED_ENVELOPE_VERSION,
        UNSUPPORTED_SNAPSHOT_VERSION,
        MISSING_REQUIRED_FIELD,
        INVALID_FIELD,
        INVALID_ENUM,
        INVALID_NUMBER,
        INTEGRITY_CHECK_FAILED,
        SAVE_TOO_LARGE,
        INVALID_SNAPSHOT
    }

    private final Code code;

    public SaveCodecException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public SaveCodecException(Code code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
