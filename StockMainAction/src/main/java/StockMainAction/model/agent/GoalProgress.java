package StockMainAction.model.agent;

/** Read-only progress derived from settled account state. */
public record GoalProgress(
        long currentSettledShares,
        long progressShares,
        long remainingShares,
        long targetDeltaShares,
        boolean completed) {

    public GoalProgress {
        if (currentSettledShares < 0 || progressShares < 0
                || remainingShares < 0 || targetDeltaShares <= 0) {
            throw new IllegalArgumentException("goal progress values are invalid");
        }
        if (remainingShares != Math.max(0L, targetDeltaShares - progressShares)) {
            throw new IllegalArgumentException("remainingShares does not match progress");
        }
        if (completed != (progressShares >= targetDeltaShares)) {
            throw new IllegalArgumentException("completed does not match progress");
        }
    }
}
