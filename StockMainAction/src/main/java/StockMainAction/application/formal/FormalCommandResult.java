package StockMainAction.application.formal;

import StockMainAction.persistence.session.SessionGeneration;
import java.util.Objects;

/** Detached result returned by the formal command gateway. */
public record FormalCommandResult<T>(
        FormalCommandStatus status,
        SessionGeneration generation,
        T value,
        String message) {
    public FormalCommandResult {
        status = Objects.requireNonNull(status, "status");
        generation = Objects.requireNonNull(generation, "generation");
        message = message == null ? "" : message;
    }

    public boolean successful() {
        return status == FormalCommandStatus.ACCEPTED
                || status == FormalCommandStatus.FILLED
                || status == FormalCommandStatus.PARTIALLY_FILLED
                || status == FormalCommandStatus.CANCELLED
                || status == FormalCommandStatus.SAVED
                || status == FormalCommandStatus.LOADED;
    }
}
