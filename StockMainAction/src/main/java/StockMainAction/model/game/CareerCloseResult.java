package StockMainAction.model.game;

import java.util.Objects;

/** Immutable owner-free result returned by a Career close command. */
public record CareerCloseResult(
        int day,
        CareerCloseStatus status,
        CareerCloseSummary summary) {

    public CareerCloseResult {
        if (day < 1) throw new IllegalArgumentException("day must be positive");
        Objects.requireNonNull(status, "status");
        if (status == CareerCloseStatus.COMPLETED) {
            Objects.requireNonNull(summary, "completed close requires summary");
            if (summary.day() != day) {
                throw new IllegalArgumentException("summary day must match result day");
            }
        } else if (summary != null) {
            throw new IllegalArgumentException("incomplete close cannot expose summary");
        }
    }

    public static CareerCloseResult incomplete(int day, CareerCloseStatus status) {
        if (status == CareerCloseStatus.COMPLETED) {
            throw new IllegalArgumentException("completed close requires a summary");
        }
        return new CareerCloseResult(day, status, null);
    }
}
