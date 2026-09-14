package StockMainAction.model.agent;

import java.util.Objects;

/** Actor-private immutable shadow Goal; never submitted to the production runtime. */
public record ShadowGoal(
        String goalId,
        String ownerAgentId,
        String symbol,
        GoalThesis thesis,
        GoalType goalType,
        int baselineSettledShares,
        int targetDeltaShares,
        ShadowGoalState state,
        int createdTick,
        int updatedTick,
        int pausedSinceTick,
        int lastMeaningfulSettledProgressTick,
        long lastMeaningfulProgressShares) {

    public ShadowGoal {
        goalId = requireNonBlank(goalId, "goalId");
        ownerAgentId = requireNonBlank(ownerAgentId, "ownerAgentId");
        symbol = requireNonBlank(symbol, "symbol");
        thesis = Objects.requireNonNull(thesis, "thesis");
        goalType = Objects.requireNonNull(goalType, "goalType");
        if (goalType != thesis.goalType()) throw new IllegalArgumentException("thesis/goal mismatch");
        if (baselineSettledShares < 0 || targetDeltaShares <= 0) {
            throw new IllegalArgumentException("invalid shadow target");
        }
        state = Objects.requireNonNull(state, "state");
        if (createdTick < 0 || updatedTick < createdTick || pausedSinceTick < -1
                || lastMeaningfulSettledProgressTick < -1 || lastMeaningfulProgressShares < 0) {
            throw new IllegalArgumentException("invalid shadow lifecycle ticks");
        }
    }

    public static ShadowGoal create(
            String goalId, String ownerAgentId, String symbol,
            GoalType goalType, int baselineSettledShares, int targetDeltaShares, int tick) {
        GoalThesis thesis = GoalThesis.laoWang(ownerAgentId, goalType, tick);
        return new ShadowGoal(goalId, ownerAgentId, symbol, thesis, goalType,
                baselineSettledShares, targetDeltaShares, ShadowGoalState.ACTIVE,
                tick, tick, -1, tick, 0L);
    }

    /**
     * Rehydrates the coordinator's private decision state from an already
     * existing actual Goal at an actor mode boundary.  This is a handoff
     * operation, not a new Goal proposal and it does not retain Belief
     * evidence clocks.
     */
    static ShadowGoal adopt(AgentGoal goal, GoalProgress progress) {
        Objects.requireNonNull(goal, "goal");
        Objects.requireNonNull(progress, "progress");
        if (goal.state() != GoalState.ACTIVE && goal.state() != GoalState.PAUSED) {
            throw new IllegalArgumentException("only active or paused Goals can be adopted");
        }
        ShadowGoalState state = goal.state() == GoalState.PAUSED
                ? ShadowGoalState.PAUSED : ShadowGoalState.ACTIVE;
        int meaningfulTick = progress.progressShares() > 0
                ? goal.updatedTick() : goal.activatedTick();
        return new ShadowGoal(
                goal.goalId(), goal.ownerAgentId(), goal.symbol(),
                GoalThesis.laoWang(goal.ownerAgentId(), goal.goalType(), goal.createdTick()),
                goal.goalType(), goal.baselineSettledShares(), goal.targetDeltaShares(), state,
                goal.createdTick(), goal.updatedTick(),
                state == ShadowGoalState.PAUSED ? goal.updatedTick() : -1,
                meaningfulTick, progress.progressShares());
    }

    public long progressShares(long settledHoldings) {
        if (settledHoldings < 0) return 0L;
        long raw = goalType == GoalType.BUILD_POSITION
                ? settledHoldings - baselineSettledShares
                : (long) baselineSettledShares - settledHoldings;
        return Math.max(0L, raw);
    }

    /** CREATE decision tick under the frozen one-tick shadow contract. */
    public int proposalTick() {
        return Math.max(0, createdTick - 1);
    }

    /** The existing createdTick is the first execution-eligible tick. */
    public int activationTick() {
        return createdTick;
    }

    /** Exclusive active lifetime from activation through terminal application. */
    public int activeLifetimeTicks(int terminalTick) {
        if (terminalTick < activationTick()) {
            throw new IllegalArgumentException("terminal tick precedes shadow activation");
        }
        return terminalTick - activationTick();
    }

    public boolean completed(long settledHoldings) {
        return progressShares(settledHoldings) >= targetDeltaShares;
    }

    public int meaningfulProgressDelta() {
        long relative = ((long) targetDeltaShares + 99L) / 100L;
        return (int) Math.max(1L, relative);
    }

    public ShadowGoal advanceSettledProgress(long settledHoldings, int tick, boolean clockFrozen) {
        if (tick < updatedTick) throw new IllegalArgumentException("shadow ticks must be monotonic");
        long progress = progressShares(settledHoldings);
        int meaningfulTick = lastMeaningfulSettledProgressTick;
        if (!clockFrozen && progress - lastMeaningfulProgressShares >= meaningfulProgressDelta()) {
            meaningfulTick = tick;
        }
        return new ShadowGoal(goalId, ownerAgentId, symbol, thesis, goalType,
                baselineSettledShares, targetDeltaShares, state, createdTick, tick,
                pausedSinceTick, meaningfulTick, Math.max(lastMeaningfulProgressShares, progress));
    }

    public ShadowGoal pause(int tick) {
        if (state != ShadowGoalState.ACTIVE) return touch(tick);
        return new ShadowGoal(goalId, ownerAgentId, symbol, thesis, goalType,
                baselineSettledShares, targetDeltaShares, ShadowGoalState.PAUSED,
                createdTick, tick, tick, lastMeaningfulSettledProgressTick,
                lastMeaningfulProgressShares);
    }

    public ShadowGoal resume(int tick) {
        if (state != ShadowGoalState.PAUSED) return touch(tick);
        return new ShadowGoal(goalId, ownerAgentId, symbol, thesis, goalType,
                baselineSettledShares, targetDeltaShares, ShadowGoalState.ACTIVE,
                createdTick, tick, -1, lastMeaningfulSettledProgressTick,
                lastMeaningfulProgressShares);
    }

    public ShadowGoal complete(int tick) {
        return terminal(ShadowGoalState.COMPLETED, tick);
    }

    public ShadowGoal invalidate(int tick) {
        return terminal(ShadowGoalState.INVALIDATED, tick);
    }

    private ShadowGoal terminal(ShadowGoalState terminalState, int tick) {
        return new ShadowGoal(goalId, ownerAgentId, symbol, thesis, goalType,
                baselineSettledShares, targetDeltaShares, terminalState,
                createdTick, tick, -1, lastMeaningfulSettledProgressTick,
                lastMeaningfulProgressShares);
    }

    private ShadowGoal touch(int tick) {
        return new ShadowGoal(goalId, ownerAgentId, symbol, thesis, goalType,
                baselineSettledShares, targetDeltaShares, state,
                createdTick, Math.max(updatedTick, tick), pausedSinceTick,
                lastMeaningfulSettledProgressTick, lastMeaningfulProgressShares);
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
