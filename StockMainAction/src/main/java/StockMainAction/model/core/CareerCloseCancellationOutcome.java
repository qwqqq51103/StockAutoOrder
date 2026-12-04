package StockMainAction.model.core;

import java.util.Objects;

/** Immutable evidence for one Career close cancellation across its commit scopes. */
public final class CareerCloseCancellationOutcome {
    public enum Status {
        SUCCESS,
        NOT_COMMITTED,
        COMMITTED_WITH_AUDIT_FAILURE,
        UNKNOWN
    }

    public enum Scope {
        NOT_REQUIRED,
        NOT_PROVIDED,
        NOT_STARTED,
        PREPARED,
        CONFIRMED_COMMITTED,
        CONFIRMED_NOT_COMMITTED,
        CONFIRMED_RELEASED,
        CONFIRMED_PUBLISHED,
        IN_DOUBT
    }

    private final Status status;
    private final Scope accountRelease;
    private final Scope orderBook;
    private final Scope publicActivity;
    private final Scope playerLimitHistory;
    private final Scope historyReservation;
    private final Throwable failure;

    CareerCloseCancellationOutcome(Status status, Scope accountRelease, Scope orderBook,
            Scope publicActivity, Scope playerLimitHistory, Scope historyReservation,
            Throwable failure) {
        this.status = Objects.requireNonNull(status, "status");
        this.accountRelease = Objects.requireNonNull(accountRelease, "accountRelease");
        this.orderBook = Objects.requireNonNull(orderBook, "orderBook");
        this.publicActivity = Objects.requireNonNull(publicActivity, "publicActivity");
        this.playerLimitHistory = Objects.requireNonNull(
                playerLimitHistory, "playerLimitHistory");
        this.historyReservation = Objects.requireNonNull(
                historyReservation, "historyReservation");
        this.failure = failure;
    }

    public Status status() { return status; }
    public Scope accountRelease() { return accountRelease; }
    public Scope orderBook() { return orderBook; }
    public Scope publicActivity() { return publicActivity; }
    public Scope playerLimitHistory() { return playerLimitHistory; }
    public Scope historyReservation() { return historyReservation; }
    public Throwable failure() { return failure; }
}
