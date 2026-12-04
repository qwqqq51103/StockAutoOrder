package StockMainAction.persistence.repository;

/** Typed failure at the durable save repository boundary. */
public final class SaveRepositoryException extends RuntimeException {
    public enum Code {
        INVALID_SAVE_ID,
        SAVE_NOT_FOUND,
        SAVE_TOO_LARGE,
        DIRECTORY_FAILED,
        READ_FAILED,
        WRITE_FAILED,
        ATOMIC_REPLACE_FAILED,
        PATH_ESCAPE
    }

    private final Code code;

    public SaveRepositoryException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public SaveRepositoryException(Code code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
