package StockMainAction.view.trading;

/** Tracks the newest successful research command not yet present in the UI projection. */
final class ResearchProjectionRevisionGate {
    private long pendingRevision = -1L;

    void commandSucceeded(long committedRevision, long displayedRevision) {
        if (committedRevision < 0L || displayedRevision < 0L) {
            throw new IllegalArgumentException("research revisions must be non-negative");
        }
        if (displayedRevision >= committedRevision) {
            if (pendingRevision <= displayedRevision) pendingRevision = -1L;
            return;
        }
        pendingRevision = Math.max(pendingRevision, committedRevision);
    }

    void projectionArrived(long revision) {
        if (revision < 0L) throw new IllegalArgumentException("revision must be non-negative");
        if (pendingRevision >= 0L && revision >= pendingRevision) pendingRevision = -1L;
    }

    boolean isPending() {
        return pendingRevision >= 0L;
    }

    long pendingRevision() {
        return pendingRevision;
    }

    void reset() {
        pendingRevision = -1L;
    }
}
