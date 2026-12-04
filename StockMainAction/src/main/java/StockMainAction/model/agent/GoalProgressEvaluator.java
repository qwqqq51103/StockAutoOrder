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

    /**
     * Checks the arithmetic carried by a continuation cache against its Goal
     * and its own settled-share sample, without assuming that sample is current.
     */
    public boolean matchesGoal(AgentGoal goal, GoalProgress progress) {
        if (goal == null || progress == null
                || progress.targetDeltaShares() != goal.targetDeltaShares()) {
            return false;
        }
        long rawProgress = goal.goalType() == GoalType.BUILD_POSITION
                ? progress.currentSettledShares() - goal.baselineSettledShares()
                : (long) goal.baselineSettledShares() - progress.currentSettledShares();
        long expectedProgress = Math.max(0L, rawProgress);
        return progress.progressShares() == expectedProgress
                && progress.remainingShares() == Math.max(0L,
                        goal.targetDeltaShares() - expectedProgress)
                && progress.completed() == (expectedProgress >= goal.targetDeltaShares());
    }

    /**
     * Validates an exact runtime cache. Only a currently nonterminal Goal is
     * required to match the account at the captured post-settlement boundary;
     * terminal and unowned historical progress keeps its original sample.
     */
    public boolean isValidContinuation(
            AgentGoal goal, GoalProgress progress, AccountSnapshot settledAccount) {
        if (goal == null) return true;
        if (progress == null) return goal.isTerminal();
        if (!matchesGoal(goal, progress)) return false;
        return goal.isTerminal()
                || evaluate(goal, Objects.requireNonNull(settledAccount, "settledAccount"))
                        .equals(progress);
    }
}
