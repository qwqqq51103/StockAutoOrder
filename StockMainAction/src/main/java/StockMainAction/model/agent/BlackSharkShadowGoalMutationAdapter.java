package StockMainAction.model.agent;

import java.util.Objects;

/**
 * Applies a Black Shark GoalDecision to the actor-private ShadowGoal only.
 *
 * <p>The adapter is intentionally business-logic-free.  It does not inspect
 * Belief, re-evaluate thresholds, call AgentGoal transitions, or submit any
 * execution object.  Its only special safety rule is preserving
 * completion-first and the T+1 CREATE boundary.</p>
 */
public final class BlackSharkShadowGoalMutationAdapter {
    private final String actorId;
    private final String symbol;
    private BlackSharkShadowGoal currentGoal;
    private BlackSharkShadowGoal lastTerminalGoal;
    private BlackSharkPendingShadowCreate pendingCreate;
    private int lastMutationTick = -1;
    private int lastActivationTick = -1;
    private long duplicateGoalMutationCount;
    private MutationResult lastMutationResult;
    private MutationResult lastActivationResult;

    public BlackSharkShadowGoalMutationAdapter(String actorId, String symbol) {
        this.actorId = requireNonBlank(actorId, "actorId");
        this.symbol = requireNonBlank(symbol, "symbol");
        if (!BlackSharkGoalThesis.ACTOR_ID.equals(this.actorId)) {
            throw new IllegalArgumentException("Black Shark mutation owner mismatch");
        }
    }

    /** Clears only Black Shark private lifecycle state at an actor mode boundary. */
    public synchronized void reset() {
        currentGoal = null;
        lastTerminalGoal = null;
        pendingCreate = null;
        lastMutationTick = -1;
        lastActivationTick = -1;
        duplicateGoalMutationCount = 0;
        lastMutationResult = null;
        lastActivationResult = null;
    }

    /**
     * Activates a pending CREATE exactly at its declared T+1 boundary.
     * Activation is lifecycle bookkeeping, not an additional Goal decision.
     */
    public synchronized boolean activatePendingAtTick(int tick, long settledHoldings) {
        if (tick < 0 || settledHoldings < 0) {
            throw new IllegalArgumentException("invalid shadow activation boundary");
        }
        if (pendingCreate == null) return false;
        if (lastActivationTick == tick) return lastActivationResult != null
                && lastActivationResult.activated();
        if (tick < pendingCreate.activationTick()) return false;
        if (tick > pendingCreate.activationTick()) {
            throw new IllegalStateException("shadow CREATE missed its T+1 activation tick");
        }
        if (currentGoal != null && !currentGoal.state().terminal()) {
            throw new IllegalStateException("cannot activate shadow CREATE with live Goal");
        }
        currentGoal = BlackSharkShadowGoal.active(
                pendingCreate.goalId(), pendingCreate.ownerAgentId(), pendingCreate.symbol(),
                pendingCreate.goalType(), pendingCreate.baselineSettledShares(),
                pendingCreate.targetDeltaShares(), pendingCreate.proposalTick(), tick);
        pendingCreate = null;
        lastActivationTick = tick;
        lastActivationResult = new MutationResult(
                MutationKind.CREATED_AT_T_PLUS_1, true, false, true, tick,
                currentGoal, null);
        return true;
    }

    /** Applies a coordinator result using the selected account candidate. */
    public synchronized MutationResult apply(
            GoalDecision decision,
            BlackSharkGoalCandidate selectedCandidate,
            long settledHoldings,
            int tick,
            boolean riskPause) {
        Objects.requireNonNull(decision, "decision");
        if (selectedCandidate != null && selectedCandidate.goalType()
                != decision.candidateGoalType()) {
            return mismatch(decision, tick);
        }
        if (settledHoldings < 0 || tick < 0) {
            throw new IllegalArgumentException("invalid shadow mutation boundary");
        }
        if (lastMutationResult != null && lastMutationTick == tick) {
            duplicateGoalMutationCount++;
            return lastMutationResult;
        }
        if (tick != decision.tick()) {
            return mismatch(decision, tick);
        }
        if (tick < lastMutationTick) {
            throw new IllegalArgumentException("shadow mutation ticks must be monotonic");
        }

        MutationResult result = switch (decision.operation()) {
            case CREATE -> scheduleCreate(decision, selectedCandidate, settledHoldings, tick);
            case KEEP -> keep(decision, settledHoldings, tick, riskPause);
            case PAUSE -> pause(decision, settledHoldings, tick);
            case RESUME -> resume(decision, settledHoldings, tick);
            case INVALIDATE -> invalidate(decision, settledHoldings, tick, riskPause);
            case NO_GOAL -> none(decision, tick);
            case REPLACE -> mismatch(decision, tick);
        };
        lastMutationTick = tick;
        lastMutationResult = result;
        return result;
    }

    public synchronized MutationResult apply(
            GoalDecision decision,
            long settledHoldings,
            int tick,
            boolean riskPause) {
        return apply(decision, null, settledHoldings, tick, riskPause);
    }

    public synchronized boolean active() {
        return currentGoal != null && !currentGoal.state().terminal();
    }

    /** Returns only a live Goal to the decision engine. */
    public synchronized BlackSharkShadowGoal activeGoalForDecision() {
        return active() ? currentGoal : null;
    }

    /** Returns the terminal object too, for diagnostics and cross-direction gates. */
    public synchronized BlackSharkShadowGoal currentGoal() {
        return currentGoal;
    }

    public synchronized BlackSharkShadowGoal lastTerminalGoal() {
        return lastTerminalGoal;
    }

    public synchronized BlackSharkPendingShadowCreate pendingCreate() {
        return pendingCreate;
    }

    public synchronized long duplicateGoalMutationCount() {
        return duplicateGoalMutationCount;
    }

    public synchronized MutationResult lastMutationResult() {
        return lastMutationResult;
    }

    public synchronized MutationResult lastActivationResult() {
        return lastActivationResult;
    }

    private MutationResult scheduleCreate(
            GoalDecision decision,
            BlackSharkGoalCandidate selectedCandidate,
            long settledHoldings,
            int tick) {
        if (decision.shadowGoalId() == null || decision.candidateGoalType() == null
                || selectedCandidate == null || !selectedCandidate.eligible()
                || selectedCandidate.goalType() != decision.candidateGoalType()
                || pendingCreate != null || active()) {
            return mismatch(decision, tick);
        }
        pendingCreate = BlackSharkPendingShadowCreate.from(
                actorId, symbol, decision.shadowGoalId(), decision.candidateGoalType(),
                boundedHoldings(settledHoldings), selectedCandidate.targetDeltaShares(), tick);
        return new MutationResult(MutationKind.CREATE_SCHEDULED, true, false, false,
                tick, currentGoal, pendingCreate);
    }

    private MutationResult keep(
            GoalDecision decision, long settledHoldings, int tick, boolean riskPause) {
        if (!matchesCurrent(decision) || currentGoal == null) return mismatch(decision, tick);
        currentGoal = advance(settledHoldings, tick,
                riskPause || currentGoal.state() == ShadowGoalState.PAUSED);
        if (currentGoal.completed(settledHoldings)) {
            currentGoal = currentGoal.complete(tick);
            lastTerminalGoal = currentGoal;
            return new MutationResult(MutationKind.COMPLETED, true, false, false,
                    tick, currentGoal, pendingCreate);
        }
        return new MutationResult(MutationKind.NONE, false, false, false,
                tick, currentGoal, pendingCreate);
    }

    private MutationResult pause(GoalDecision decision, long settledHoldings, int tick) {
        if (!matchesCurrent(decision) || currentGoal == null) return mismatch(decision, tick);
        if (currentGoal.state() == ShadowGoalState.PAUSED) {
            currentGoal = advance(settledHoldings, tick, true);
            return new MutationResult(MutationKind.NONE, false, false, false,
                    tick, currentGoal, pendingCreate);
        }
        currentGoal = advance(settledHoldings, tick, true).pause(tick);
        return new MutationResult(MutationKind.PAUSED, true, false, false,
                tick, currentGoal, pendingCreate);
    }

    private MutationResult resume(GoalDecision decision, long settledHoldings, int tick) {
        if (!matchesCurrent(decision) || currentGoal == null) return mismatch(decision, tick);
        if (currentGoal.state() != ShadowGoalState.PAUSED) {
            return new MutationResult(MutationKind.NONE, false, false, false,
                    tick, currentGoal, pendingCreate);
        }
        currentGoal = advance(settledHoldings, tick, true).resume(tick);
        return new MutationResult(MutationKind.RESUMED, true, false, false,
                tick, currentGoal, pendingCreate);
    }

    private MutationResult invalidate(
            GoalDecision decision, long settledHoldings, int tick, boolean riskPause) {
        if (!matchesCurrent(decision) || currentGoal == null) return mismatch(decision, tick);
        currentGoal = advance(settledHoldings, tick,
                riskPause || currentGoal.state() == ShadowGoalState.PAUSED);
        if (currentGoal.completed(settledHoldings)) {
            currentGoal = currentGoal.complete(tick);
            lastTerminalGoal = currentGoal;
            return new MutationResult(MutationKind.COMPLETED, true, false, false,
                    tick, currentGoal, pendingCreate);
        }
        currentGoal = currentGoal.invalidate(tick);
        lastTerminalGoal = currentGoal;
        return new MutationResult(MutationKind.INVALIDATED, true, false, false,
                tick, currentGoal, pendingCreate);
    }

    private MutationResult none(GoalDecision decision, int tick) {
        if (decision.shadowGoalId() != null && active()
                && !decision.shadowGoalId().equals(currentGoal.goalId())) {
            return mismatch(decision, tick);
        }
        return new MutationResult(MutationKind.NONE, false, false, false,
                tick, currentGoal, pendingCreate);
    }

    private MutationResult mismatch(GoalDecision decision, int tick) {
        return new MutationResult(MutationKind.CONTRACT_MISMATCH, false, true, false,
                tick, currentGoal, pendingCreate);
    }

    private boolean matchesCurrent(GoalDecision decision) {
        return currentGoal != null && !currentGoal.state().terminal()
                && decision.shadowGoalId() != null
                && decision.shadowGoalId().equals(currentGoal.goalId());
    }

    private BlackSharkShadowGoal advance(long settledHoldings, int tick, boolean freeze) {
        return currentGoal.advanceSettledProgress(settledHoldings, tick, freeze);
    }

    private static int boundedHoldings(long holdings) {
        return (int) Math.min(Integer.MAX_VALUE, holdings);
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }

    public enum MutationKind {
        NONE,
        CREATE_SCHEDULED,
        CREATED_AT_T_PLUS_1,
        PAUSED,
        RESUMED,
        INVALIDATED,
        COMPLETED,
        CONTRACT_MISMATCH
    }

    public record MutationResult(
            MutationKind kind,
            boolean mutated,
            boolean contractMismatch,
            boolean activated,
            int tick,
            BlackSharkShadowGoal goal,
            BlackSharkPendingShadowCreate pendingCreate) {
        public MutationResult {
            kind = Objects.requireNonNull(kind, "kind");
            if (tick < 0) throw new IllegalArgumentException("mutation tick must not be negative");
        }
    }
}
