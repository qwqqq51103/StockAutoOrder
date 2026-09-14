package StockMainAction.model.agent;

import java.util.Objects;

/**
 * Immutable desired asset outcome for one named actor.
 *
 * <p>The goal deliberately contains no account, portfolio, market, order or
 * strategy reference. Current holdings are read from the existing account
 * truth by {@link GoalProgressEvaluator}.</p>
 */
public record AgentGoal(
        String goalId,
        String ownerAgentId,
        String symbol,
        GoalType goalType,
        int baselineSettledShares,
        int targetDeltaShares,
        GoalState state,
        int createdTick,
        int activatedTick,
        int updatedTick,
        String reasonCategory,
        GoalTerminationReason terminationReason) {

    /** Backward-compatible constructor for the pre-reason Goal shape. */
    public AgentGoal(
            String goalId,
            String ownerAgentId,
            String symbol,
            GoalType goalType,
            int baselineSettledShares,
            int targetDeltaShares,
            GoalState state,
            int createdTick,
            int activatedTick,
            int updatedTick,
            String reasonCategory) {
        this(goalId, ownerAgentId, symbol, goalType, baselineSettledShares,
                targetDeltaShares, state, createdTick, activatedTick, updatedTick,
                reasonCategory, null);
    }

    public AgentGoal {
        goalId = requireNonBlank(goalId, "goalId");
        ownerAgentId = requireNonBlank(ownerAgentId, "ownerAgentId");
        symbol = requireNonBlank(symbol, "symbol");
        goalType = Objects.requireNonNull(goalType, "goalType");
        state = Objects.requireNonNull(state, "state");
        if (baselineSettledShares < 0) {
            throw new IllegalArgumentException("baselineSettledShares must not be negative");
        }
        if (targetDeltaShares <= 0) {
            throw new IllegalArgumentException("targetDeltaShares must be positive");
        }
        if (createdTick < 0 || updatedTick < createdTick) {
            throw new IllegalArgumentException("goal ticks are invalid");
        }
        if (activatedTick < -1 || (activatedTick >= 0 && activatedTick < createdTick)) {
            throw new IllegalArgumentException("activatedTick is invalid");
        }
        if (state == GoalState.CREATED && activatedTick != -1) {
            throw new IllegalArgumentException("created goal must not have an activation tick");
        }
        if (state != GoalState.CREATED && activatedTick < 0) {
            throw new IllegalArgumentException("non-created goal must have an activation tick");
        }
        reasonCategory = reasonCategory == null ? "" : reasonCategory.strip();
    }

    public static AgentGoal created(
            String goalId,
            String ownerAgentId,
            String symbol,
            GoalType goalType,
            int baselineSettledShares,
            int targetDeltaShares,
            int createdTick,
            String reasonCategory) {
        return new AgentGoal(goalId, ownerAgentId, symbol, goalType,
                baselineSettledShares, targetDeltaShares, GoalState.CREATED,
                createdTick, -1, createdTick, reasonCategory, null);
    }

    /** Target settled holdings after applying the relative share delta. */
    public long targetSettledShares() {
        return goalType == GoalType.BUILD_POSITION
                ? (long) baselineSettledShares + targetDeltaShares
                : Math.max(0L, (long) baselineSettledShares - targetDeltaShares);
    }

    public boolean isTerminal() {
        return state.terminal();
    }

    public AgentGoal activate(int tick) {
        requireState(GoalState.CREATED, "activate");
        return copy(GoalState.ACTIVE, tick, tick);
    }

    public AgentGoal pause(int tick) {
        requireState(GoalState.ACTIVE, "pause");
        return copy(GoalState.PAUSED, activatedTick, tick);
    }

    public AgentGoal resume(int tick) {
        requireState(GoalState.PAUSED, "resume");
        return copy(GoalState.ACTIVE, activatedTick, tick);
    }

    public AgentGoal complete(int tick) {
        requireStateOneOf("complete", GoalState.ACTIVE, GoalState.PAUSED);
        return copy(GoalState.COMPLETED, activatedTick, tick,
                GoalTerminationReason.TARGET_REACHED);
    }

    public AgentGoal abort(int tick) {
        return abort(tick, GoalTerminationReason.REPLACED);
    }

    public AgentGoal abort(int tick, GoalTerminationReason reason) {
        requireStateOneOf("abort", GoalState.CREATED, GoalState.ACTIVE, GoalState.PAUSED);
        int activation = activatedTick;
        if (state == GoalState.CREATED) activation = -1;
        return copy(GoalState.ABORTED, activation, tick,
                Objects.requireNonNull(reason, "reason"));
    }

    public AgentGoal fail(int tick) {
        requireStateOneOf("fail", GoalState.CREATED, GoalState.ACTIVE, GoalState.PAUSED);
        int activation = activatedTick;
        if (state == GoalState.CREATED) activation = -1;
        return copy(GoalState.FAILED, activation, tick, null);
    }

    private AgentGoal copy(GoalState nextState, int nextActivatedTick, int tick) {
        return copy(nextState, nextActivatedTick, tick, null);
    }

    private AgentGoal copy(
            GoalState nextState,
            int nextActivatedTick,
            int tick,
            GoalTerminationReason nextTerminationReason) {
        if (tick < updatedTick) {
            throw new IllegalArgumentException("goal transition tick must not move backwards");
        }
        return new AgentGoal(goalId, ownerAgentId, symbol, goalType,
                baselineSettledShares, targetDeltaShares, nextState,
                createdTick, nextActivatedTick, tick, reasonCategory,
                nextTerminationReason);
    }

    private void requireState(GoalState expected, String operation) {
        if (state != expected) {
            throw new IllegalStateException(operation + " requires " + expected + ", actual " + state);
        }
    }

    private void requireStateOneOf(String operation, GoalState... allowed) {
        for (GoalState candidate : allowed) {
            if (state == candidate) return;
        }
        throw new IllegalStateException(operation + " is not allowed from " + state);
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return normalized;
    }
}
