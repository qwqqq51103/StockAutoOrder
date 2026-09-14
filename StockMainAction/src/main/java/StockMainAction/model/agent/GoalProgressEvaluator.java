package StockMainAction.model.agent;

import StockMainAction.model.account.AccountSnapshot;
import java.util.Objects;

/**
 * Computes Goal progress from the existing settled account snapshot.
 *
 * <p>An accepted order, frozen asset, open order, cancellation or rejection
 * does not change {@code AccountSnapshot.totalStocks()}, so none of those
 * states can complete a goal.</p>
 */
public final class GoalProgressEvaluator {
    public GoalProgress evaluate(AgentGoal goal, AccountSnapshot account) {
        Objects.requireNonNull(goal, "goal");
        Objects.requireNonNull(account, "account");
        long current = account.totalStocks();
        if (current < 0) {
            throw new IllegalArgumentException("account total stocks must not be negative");
        }
        long rawProgress = goal.goalType() == GoalType.BUILD_POSITION
                ? current - goal.baselineSettledShares()
                : (long) goal.baselineSettledShares() - current;
        long progress = Math.max(0L, rawProgress);
        long target = goal.targetDeltaShares();
        return new GoalProgress(current, progress,
                Math.max(0L, target - progress), target, progress >= target);
    }
}
