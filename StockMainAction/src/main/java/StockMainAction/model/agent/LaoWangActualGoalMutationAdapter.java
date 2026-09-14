package StockMainAction.model.agent;

import java.util.Objects;

/**
 * Translates one shared {@link GoalDecision} into the existing production
 * {@link AgentGoal} transition API.
 *
 * <p>This adapter deliberately contains no Belief, confidence, persistence,
 * tactical, risk, account, or execution policy.  The coordinator has already
 * made the lifecycle decision; this class only applies that typed decision to
 * the actual Goal target and records a bounded pending CREATE for the required
 * next-tick activation.</p>
 */
public final class LaoWangActualGoalMutationAdapter {
    private final String actorId;

    public LaoWangActualGoalMutationAdapter(String actorId) {
        this.actorId = requireNonBlank(actorId, "actorId");
    }

    public MutationResult apply(
            GoalDecision decision,
            ShadowGoal decisionGoal,
            AgentGoal currentGoal,
            PendingCreate pendingCreate,
            int nextGoalSequence,
            int tick) {
        Objects.requireNonNull(decision, "decision");
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        int nextSequence = Math.max(1, nextGoalSequence);

        return switch (decision.operation()) {
            case CREATE -> scheduleCreate(
                    decision, decisionGoal, currentGoal, pendingCreate, nextSequence, tick);
            case KEEP -> completeIfRequested(decision, currentGoal, nextSequence, tick);
            case PAUSE -> pause(decision, currentGoal, nextSequence, tick);
            case RESUME -> resume(decision, currentGoal, nextSequence, tick);
            case INVALIDATE -> invalidate(decision, currentGoal, nextSequence, tick);
            case NO_GOAL -> MutationResult.none(currentGoal, pendingCreate, nextSequence);
            case REPLACE -> new MutationResult(
                    currentGoal, pendingCreate, nextSequence, MutationKind.NONE, true,
                    "REPLACE is not allowed by the Phase2C.6 V1 coordinator");
        };
    }

    /** Applies a previously scheduled CREATE at its exact activation tick. */
    public MutationResult activatePending(PendingCreate pendingCreate, int tick) {
        if (pendingCreate == null) {
            return MutationResult.none(null, null, 1);
        }
        if (tick != pendingCreate.activationTick()) {
            throw new IllegalArgumentException(
                    "pending Goal activation must be applied at T+1 boundary");
        }
        AgentGoal created = AgentGoal.created(
                pendingCreate.actualGoalId(), actorId, pendingCreate.symbol(),
                pendingCreate.goalType(), pendingCreate.baselineSettledShares(),
                pendingCreate.targetDeltaShares(), pendingCreate.activationTick(),
                pendingCreate.reasonCategory());
        AgentGoal active = created.activate(pendingCreate.activationTick());
        return new MutationResult(
                active, null, pendingCreate.nextGoalSequence(), MutationKind.CREATED,
                false, "CREATE_ACTIVATED_T_PLUS_1");
    }

    private MutationResult scheduleCreate(
            GoalDecision decision,
            ShadowGoal decisionGoal,
            AgentGoal currentGoal,
            PendingCreate pendingCreate,
            int nextGoalSequence,
            int tick) {
        if (currentGoal != null && !currentGoal.isTerminal()) {
            return new MutationResult(
                    currentGoal, pendingCreate, nextGoalSequence, MutationKind.NONE, true,
                    "CREATE received while an actual Goal is still active");
        }
        if (pendingCreate != null) {
            return MutationResult.none(currentGoal, pendingCreate, nextGoalSequence);
        }
        if (decisionGoal == null) {
            return new MutationResult(
                    currentGoal, null, nextGoalSequence, MutationKind.NONE, true,
                    "CREATE decision has no coordinator Goal state");
        }
        int activationTick = Math.addExact(tick, 1);
        String actualGoalId = actorId + ".goal." + nextGoalSequence;
        PendingCreate pending = new PendingCreate(
                actualGoalId,
                decisionGoal.goalId(),
                decisionGoal.symbol(),
                decisionGoal.goalType(),
                decisionGoal.baselineSettledShares(),
                decisionGoal.targetDeltaShares(),
                tick,
                activationTick,
                decisionGoal.thesis().thesisId(),
                nextGoalSequence + 1);
        return new MutationResult(
                currentGoal, pending, nextGoalSequence + 1,
                MutationKind.CREATE_SCHEDULED, false, "CREATE_PROPOSED_T_PLUS_1");
    }

    private MutationResult completeIfRequested(
            GoalDecision decision, AgentGoal currentGoal, int nextGoalSequence, int tick) {
        if (decision.reason() != GoalDecisionReason.COMPLETED) {
            return MutationResult.none(currentGoal, null, nextGoalSequence);
        }
        if (currentGoal == null || currentGoal.isTerminal()) {
            return new MutationResult(
                    currentGoal, null, nextGoalSequence, MutationKind.NONE, true,
                    "COMPLETED decision has no non-terminal actual Goal");
        }
        return new MutationResult(
                currentGoal.complete(tick), null, nextGoalSequence, MutationKind.COMPLETED,
                false, "COMPLETED");
    }

    private MutationResult pause(
            GoalDecision decision, AgentGoal currentGoal, int nextGoalSequence, int tick) {
        if (currentGoal == null || currentGoal.isTerminal()) {
            return new MutationResult(
                    currentGoal, null, nextGoalSequence, MutationKind.NONE, true,
                    "PAUSE decision has no non-terminal actual Goal");
        }
        if (currentGoal.state() == GoalState.PAUSED) {
            return MutationResult.none(currentGoal, null, nextGoalSequence);
        }
        return new MutationResult(
                currentGoal.pause(tick), null, nextGoalSequence, MutationKind.PAUSED,
                false, decision.reasonCode());
    }

    private MutationResult resume(
            GoalDecision decision, AgentGoal currentGoal, int nextGoalSequence, int tick) {
        if (currentGoal == null || currentGoal.isTerminal()
                || currentGoal.state() != GoalState.PAUSED) {
            return new MutationResult(
                    currentGoal, null, nextGoalSequence, MutationKind.NONE, true,
                    "RESUME decision does not have a paused actual Goal");
        }
        return new MutationResult(
                currentGoal.resume(tick), null, nextGoalSequence, MutationKind.RESUMED,
                false, decision.reasonCode());
    }

    private MutationResult invalidate(
            GoalDecision decision, AgentGoal currentGoal, int nextGoalSequence, int tick) {
        if (currentGoal == null || currentGoal.isTerminal()) {
            return new MutationResult(
                    currentGoal, null, nextGoalSequence, MutationKind.NONE, true,
                    "INVALIDATE decision has no non-terminal actual Goal");
        }
        return new MutationResult(
                currentGoal.abort(tick,
                        GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE),
                null, nextGoalSequence, MutationKind.INVALIDATED, false, decision.reasonCode());
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }

    public enum MutationKind {
        NONE,
        CREATE_SCHEDULED,
        CREATED,
        PAUSED,
        RESUMED,
        COMPLETED,
        INVALIDATED
    }

    public record PendingCreate(
            String actualGoalId,
            String decisionGoalId,
            String symbol,
            GoalType goalType,
            int baselineSettledShares,
            int targetDeltaShares,
            int proposalTick,
            int activationTick,
            String reasonCategory,
            int nextGoalSequence) {
        public PendingCreate {
            actualGoalId = requireNonBlank(actualGoalId, "actualGoalId");
            decisionGoalId = requireNonBlank(decisionGoalId, "decisionGoalId");
            symbol = requireNonBlank(symbol, "symbol");
            goalType = Objects.requireNonNull(goalType, "goalType");
            if (baselineSettledShares < 0 || targetDeltaShares <= 0
                    || proposalTick < 0 || activationTick != proposalTick + 1
                    || nextGoalSequence <= 0) {
                throw new IllegalArgumentException("invalid pending Goal creation");
            }
            reasonCategory = reasonCategory == null ? "" : reasonCategory.strip();
        }
    }

    public record MutationResult(
            AgentGoal actualGoal,
            PendingCreate pendingCreate,
            int nextGoalSequence,
            MutationKind kind,
            boolean contractMismatch,
            String reasonCode) {
        public MutationResult {
            if (nextGoalSequence <= 0) throw new IllegalArgumentException("invalid Goal sequence");
            kind = Objects.requireNonNull(kind, "kind");
            reasonCode = reasonCode == null ? "" : reasonCode.strip();
        }

        public static MutationResult none(
                AgentGoal actualGoal, PendingCreate pendingCreate, int nextGoalSequence) {
            return new MutationResult(
                    actualGoal, pendingCreate, Math.max(1, nextGoalSequence),
                    MutationKind.NONE, false, "NO_LIFECYCLE_MUTATION");
        }

        public boolean mutated() {
            return kind != MutationKind.NONE;
        }
    }
}
