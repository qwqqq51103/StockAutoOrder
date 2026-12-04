package StockMainAction.model.agent;

import java.util.Objects;

/** Actor-private Black Shark shadow Goal; never enters the production runtime. */
public record BlackSharkShadowGoal(
        String goalId,
        String ownerAgentId,
        String symbol,
        BlackSharkGoalThesis thesis,
        GoalType goalType,
        int baselineSettledShares,
        int targetDeltaShares,
        ShadowGoalState state,
        int proposalTick,
        int activationTick,
        int updatedTick,
        int pausedSinceTick,
        int terminalTick,
        int lastMeaningfulSettledProgressTick,
        long lastMeaningfulProgressShares) {

    public BlackSharkShadowGoal {
        goalId = requireNonBlank(goalId, "goalId");
        ownerAgentId = requireNonBlank(ownerAgentId, "ownerAgentId");
        symbol = requireNonBlank(symbol, "symbol");
        thesis = Objects.requireNonNull(thesis, "thesis");
        goalType = Objects.requireNonNull(goalType, "goalType");
        state = Objects.requireNonNull(state, "state");
        if (!ownerAgentId.equals(thesis.actorId()) || !goalId.equals(thesis.shadowGoalId())
                || goalType != thesis.goalType()
                || proposalTick != thesis.proposalTick()
                || activationTick != thesis.activationTick()) {
            throw new IllegalArgumentException("Black Shark shadow thesis/Goal identity mismatch");
        }
        if (baselineSettledShares < 0 || targetDeltaShares <= 0) {
            throw new IllegalArgumentException("invalid shadow Goal target");
        }
        if (proposalTick < 0 || activationTick != proposalTick + 1
                || updatedTick < activationTick || pausedSinceTick < -1
                || terminalTick < -1 || lastMeaningfulSettledProgressTick < -1
                || lastMeaningfulProgressShares < 0) {
            throw new IllegalArgumentException("invalid shadow Goal lifecycle metadata");
        }
        if (state == ShadowGoalState.PAUSED && pausedSinceTick < activationTick) {
            throw new IllegalArgumentException("paused shadow Goal must have a pause tick");
        }
        if (state != ShadowGoalState.PAUSED && pausedSinceTick != -1) {
            throw new IllegalArgumentException("non-paused shadow Goal must not retain pause tick");
        }
        if (!state.terminal() && terminalTick != -1) {
            throw new IllegalArgumentException("live shadow Goal must not have a terminal tick");
        }
        if (state.terminal() && (terminalTick < activationTick || terminalTick < updatedTick)) {
            throw new IllegalArgumentException("terminal shadow Goal tick is invalid");
        }
    }

    public static BlackSharkShadowGoal active(
            String goalId, String ownerAgentId, String symbol, GoalType goalType,
            int baselineSettledShares, int targetDeltaShares,
            int proposalTick, int activationTick) {
        if (activationTick != proposalTick + 1) {
            throw new IllegalArgumentException("shadow Goal activation must be T+1");
        }
        return new BlackSharkShadowGoal(
                goalId, ownerAgentId, symbol,
                BlackSharkGoalThesis.forGoal(ownerAgentId, goalId, goalType, proposalTick),
                goalType, baselineSettledShares, targetDeltaShares, ShadowGoalState.ACTIVE,
                proposalTick, activationTick, activationTick, -1, -1,
                activationTick, 0L);
    }

    public long targetSettledShares() {
        return goalType == GoalType.BUILD_POSITION
                ? (long) baselineSettledShares + targetDeltaShares
                : Math.max(0L, (long) baselineSettledShares - targetDeltaShares);
    }

    public long progressShares(long settledHoldings) {
        if (settledHoldings < 0) return 0L;
        long raw = goalType == GoalType.BUILD_POSITION
                ? settledHoldings - baselineSettledShares
                : (long) baselineSettledShares - settledHoldings;
        return Math.max(0L, raw);
    }

    public boolean completed(long settledHoldings) {
        return progressShares(settledHoldings) >= targetDeltaShares;
    }

    public int meaningfulProgressDelta() {
        return (int) Math.max(1L, ((long) targetDeltaShares + 99L) / 100L);
    }

    public int activeLifetimeTicks() {
        if (!state.terminal() || terminalTick < 0) return -1;
        return terminalTick - activationTick;
    }

    public BlackSharkShadowGoal advanceSettledProgress(
            long settledHoldings, int tick, boolean clockFrozen) {
        if (tick < updatedTick) throw new IllegalArgumentException("shadow ticks must be monotonic");
        long progress = progressShares(settledHoldings);
        int meaningfulTick = lastMeaningfulSettledProgressTick;
        if (!clockFrozen && progress - lastMeaningfulProgressShares >= meaningfulProgressDelta()) {
            meaningfulTick = tick;
        }
        return new BlackSharkShadowGoal(
                goalId, ownerAgentId, symbol, thesis, goalType, baselineSettledShares,
                targetDeltaShares, state, proposalTick, activationTick, tick, pausedSinceTick,
                terminalTick, meaningfulTick, Math.max(lastMeaningfulProgressShares, progress));
    }

    public BlackSharkShadowGoal pause(int tick) {
        if (state != ShadowGoalState.ACTIVE) return touch(tick);
        return new BlackSharkShadowGoal(
                goalId, ownerAgentId, symbol, thesis, goalType, baselineSettledShares,
                targetDeltaShares, ShadowGoalState.PAUSED, proposalTick, activationTick,
                tick, tick, -1, lastMeaningfulSettledProgressTick,
                lastMeaningfulProgressShares);
    }

    public BlackSharkShadowGoal resume(int tick) {
        if (state != ShadowGoalState.PAUSED) return touch(tick);
        return new BlackSharkShadowGoal(
                goalId, ownerAgentId, symbol, thesis, goalType, baselineSettledShares,
                targetDeltaShares, ShadowGoalState.ACTIVE, proposalTick, activationTick,
                tick, -1, -1, lastMeaningfulSettledProgressTick,
                lastMeaningfulProgressShares);
    }

    public BlackSharkShadowGoal complete(int tick) {
        return terminal(ShadowGoalState.COMPLETED, tick);
    }

    public BlackSharkShadowGoal invalidate(int tick) {
        return terminal(ShadowGoalState.INVALIDATED, tick);
    }

    private BlackSharkShadowGoal terminal(ShadowGoalState terminalState, int tick) {
        return new BlackSharkShadowGoal(
                goalId, ownerAgentId, symbol, thesis, goalType, baselineSettledShares,
                targetDeltaShares, terminalState, proposalTick, activationTick, tick, -1, tick,
                lastMeaningfulSettledProgressTick, lastMeaningfulProgressShares);
    }

    private BlackSharkShadowGoal touch(int tick) {
        return new BlackSharkShadowGoal(
                goalId, ownerAgentId, symbol, thesis, goalType, baselineSettledShares,
                targetDeltaShares, state, proposalTick, activationTick,
                Math.max(updatedTick, tick), pausedSinceTick, terminalTick,
                lastMeaningfulSettledProgressTick, lastMeaningfulProgressShares);
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
