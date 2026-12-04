package StockMainAction.model.core;

import java.util.Objects;

/** Signals a committed Career trade failure or an attempted command while frozen. */
public final class CommittedTradePublicationException extends RuntimeException {
    public enum FailureKind {
        PUBLICATION_FAILURE,
        POST_COMMIT_ENGINE_FAILURE,
        COMMITTED_TRADE_FAILURE,
        FROZEN_RETRY
    }

    private final FailureKind failureKind;

    public CommittedTradePublicationException(String message, Throwable cause) {
        this(message, cause, FailureKind.PUBLICATION_FAILURE);
    }

    public CommittedTradePublicationException(
            String message, Throwable cause, FailureKind failureKind) {
        this(message, cause, failureKind, true);
    }

    private CommittedTradePublicationException(
            String message, Throwable cause, FailureKind failureKind, boolean includePrefix) {
        super((includePrefix ? prefix(Objects.requireNonNull(failureKind, "failureKind")) : "")
                + (message == null || message.isBlank() ? defaultMessage(failureKind) : message), cause);
        this.failureKind = failureKind;
    }

    /** Returns a cause-free Career player error with its approved fixed wording. */
    public static CommittedTradePublicationException forCareerPlayerBoundary(
            FailureKind failureKind) {
        Objects.requireNonNull(failureKind, "failureKind");
        FailureKind safeKind = CareerTradeFailureMessages.publicFailureKind(failureKind);
        return new CommittedTradePublicationException(
                CareerTradeFailureMessages.forCommittedFailure(failureKind), null,
                safeKind, false);
    }

    public FailureKind failureKind() {
        return failureKind;
    }

    private static String prefix(FailureKind failureKind) {
        return switch (failureKind) {
            case PUBLICATION_FAILURE -> "committed-but-publication-failed: ";
            case POST_COMMIT_ENGINE_FAILURE -> "committed-after-engine-failure: ";
            case COMMITTED_TRADE_FAILURE -> "committed-trade-processing-failed: ";
            case FROZEN_RETRY -> "career-session-frozen: ";
        };
    }

    private static String defaultMessage(FailureKind failureKind) {
        return switch (failureKind) {
            case PUBLICATION_FAILURE -> "authoritative publication failed";
            case POST_COMMIT_ENGINE_FAILURE -> "OrderBook failed after settlement";
            case COMMITTED_TRADE_FAILURE -> "post-settlement processing failed";
            case FROZEN_RETRY -> "trade command rejected while Career session is frozen";
        };
    }
}
