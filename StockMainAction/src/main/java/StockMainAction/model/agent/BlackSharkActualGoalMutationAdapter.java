package StockMainAction.model.agent;

import java.util.Objects;

/**
 * Applies one shared Black Shark {@link GoalDecision} to the real
 * {@link AgentGoal} lifecycle.
 *
 * <p>This class is intentionally a mutation adapter, not another policy.  It
 * does not inspect Belief, re-evaluate evidence, consult Tactical/Risk, or
 * submit an order.  It only translates the already-decided typed operation to
 * the existing {@code AgentGoal} transition API and keeps the actor-private
 * decision-Goal projection needed by the shared coordinator.</p>
 */
public final class BlackSharkActualGoalMutationAdapter {
    private final String actorId;
    private final String symbol;

    public BlackSharkActualGoalMutationAdapter(String actorId, String symbol) {
        this.actorId = requireNonBlank(actorId, "actorId");
        this.symbol = requireNonBlank(symbol, "symbol");
        if (!BlackSharkGoalThesis.ACTOR_ID.equals(this.actorId)) {
            throw new IllegalArgumentException("Black Shark actual Goal owner mismatch");
        }
    }

    /**
     * Translates a single coordinator result.  A CREATE is only scheduled;
     * its actual AgentGoal is created and activated by {@link #activatePending}
     * at the declared T+1 boundary.
     */
    public MutationResult apply(
            GoalDecision decision,
            BlackSharkGoalCandidate selectedCandidate,
            AgentGoal currentGoal,
            BlackSharkShadowGoal currentDecisionGoal,
            PendingCreate pendingCreate,
            int nextGoalSequence,
            long settledHoldings,
            int tick) {
        Objects.requireNonNull(decision, "decision");
        if (tick < 0 || tick != decision.tick()) {
            throw new IllegalArgumentException("actual Goal mutation tick mismatch");
        }
        int nextSequence = Math.max(1, nextGoalSequence);

        return switch (decision.operation()) {
            case CREATE -> scheduleCreate(
                    decision, selectedCandidate, currentGoal, currentDecisionGoal,
                    pendingCreate, nextSequence, settledHoldings, tick);
            case KEEP -> completeIfRequested(
                    decision, currentGoal, currentDecisionGoal, pendingCreate, nextSequence, tick);
            case PAUSE -> pause(
                    decision, currentGoal, currentDecisionGoal, pendingCreate, nextSequence, tick);
            case RESUME -> resume(
                    decision, currentGoal, currentDecisionGoal, pendingCreate, nextSequence, tick);
            case INVALIDATE -> invalidate(
                    decision, currentGoal, currentDecisionGoal, pendingCreate, nextSequence, tick);
            case NO_GOAL -> none(decision, currentGoal, currentDecisionGoal, pendingCreate, nextSequence);
            case REPLACE -> mismatch(
                    currentGoal, currentDecisionGoal, pendingCreate, nextSequence,
                    "REPLACE is not reachable in Black Shark V1");
        };
    }

    /** Activates a pending CREATE exactly once at T+1. */
    public MutationResult activatePending(PendingCreate pendingCreate, int tick) {
        if (pendingCreate == null) {
            return MutationResult.none(null, null, null, 1);
        }
        if (tick != pendingCreate.activationTick()) {
            throw new IllegalArgumentException(
                    "Black Shark actual Goal activation must occur at T+1");
        }
        AgentGoal active = AgentGoal.created(
                pendingCreate.actualGoalId(), actorId, symbol, pendingCreate.goalType(),
                pendingCreate.baselineSettledShares(), pendingCreate.targetDeltaShares(),
                pendingCreate.activationTick(), pendingCreate.reasonCategory())
                .activate(pendingCreate.activationTick());
        BlackSharkShadowGoal decisionGoal = BlackSharkShadowGoal.active(
                pendingCreate.decisionGoalId(), actorId, symbol, pendingCreate.goalType(),
                pendingCreate.baselineSettledShares(), pendingCreate.targetDeltaShares(),
                pendingCreate.proposalTick(), pendingCreate.activationTick());
        return new MutationResult(
                active, decisionGoal, null, pendingCreate.nextGoalSequence(),
                MutationKind.CREATED, false, "CREATE_ACTIVATED_T_PLUS_1");
    }

    private MutationResult scheduleCreate(
            GoalDecision decision,
            BlackSharkGoalCandidate selectedCandidate,
            AgentGoal currentGoal,
            BlackSharkShadowGoal currentDecisionGoal,
            PendingCreate pendingCreate,
            int nextGoalSequence,
            long settledHoldings,
            int tick) {
        if (currentGoal != null && !currentGoal.isTerminal()) {
            return mismatch(currentGoal, currentDecisionGoal, pendingCreate, nextGoalSequence,
                    "CREATE received while an actual Goal is live");
        }
        if (pendingCreate != null) {
            return MutationResult.none(currentGoal, currentDecisionGoal,
                    pendingCreate, nextGoalSequence);
        }
        if (decision.shadowGoalId() == null || decision.candidateGoalType() == null
                || selectedCandidate == null || !selectedCandidate.eligible()
                || selectedCandidate.goalType() != decision.candidateGoalType()) {
            return mismatch(currentGoal, currentDecisionGoal, null, nextGoalSequence,
                    "CREATE has no eligible account candidate");
        }
        int activationTick = Math.addExact(tick, 1);
        String actualGoalId = actorId + ".goal." + nextGoalSequence;
        PendingCreate pending = new PendingCreate(
                actualGoalId,
                decision.shadowGoalId(),
                symbol,
                decision.candidateGoalType(),
                boundedHoldings(settledHoldings),
                selectedCandidate.targetDeltaShares(),
                tick,
                activationTick,
                "BLACK_SHARK_GOAL_AWARE_CREATE",
                nextGoalSequence + 1);
        return new MutationResult(
                currentGoal, currentDecisionGoal, pending, nextGoalSequence + 1,
                MutationKind.CREATE_SCHEDULED, false, "CREATE_PROPOSED_T_PLUS_1");
    }

    private MutationResult completeIfRequested(
            GoalDecision decision,
            AgentGoal currentGoal,
            BlackSharkShadowGoal currentDecisionGoal,
            PendingCreate pendingCreate,
            int nextGoalSequence,
            int tick) {
        if (decision.reason() != GoalDecisionReason.COMPLETED) {
            return MutationResult.none(currentGoal, currentDecisionGoal,
                    pendingCreate, nextGoalSequence);
        }
        if (currentGoal == null || currentGoal.isTerminal()) {
            return mismatch(currentGoal, currentDecisionGoal, pendingCreate, nextGoalSequence,
                    "COMPLETED decision has no live actual Goal");
        }
        return new MutationResult(
                currentGoal.complete(tick),
                currentDecisionGoal == null ? null : currentDecisionGoal.complete(tick),
                pendingCreate, nextGoalSequence, MutationKind.COMPLETED,
                false, "COMPLETED");
    }

    private MutationResult pause(
            GoalDecision decision,
            AgentGoal currentGoal,
            BlackSharkShadowGoal currentDecisionGoal,
            PendingCreate pendingCreate,
            int nextGoalSequence,
            int tick) {
        if (currentGoal == null || currentGoal.isTerminal()) {
            return mismatch(currentGoal, currentDecisionGoal, pendingCreate, nextGoalSequence,
                    "PAUSE decision has no live actual Goal");
        }
        if (currentGoal.state() == GoalState.PAUSED) {
            return MutationResult.none(currentGoal, currentDecisionGoal,
                    pendingCreate, nextGoalSequence);
        }
        if (currentGoal.state() != GoalState.ACTIVE) {
            return mismatch(currentGoal, currentDecisionGoal, pendingCreate, nextGoalSequence,
                    "PAUSE decision requires an active actual Goal");
        }
        return new MutationResult(
                currentGoal.pause(tick),
                currentDecisionGoal == null ? null : currentDecisionGoal.pause(tick),
                pendingCreate, nextGoalSequence, MutationKind.PAUSED,
                false, decision.reasonCode());
    }

    private MutationResult resume(
            GoalDecision decision,
            AgentGoal currentGoal,
            BlackSharkShadowGoal currentDecisionGoal,
            PendingCreate pendingCreate,
            int nextGoalSequence,
            int tick) {
        if (currentGoal == null || currentGoal.isTerminal()
                || currentGoal.state() != GoalState.PAUSED) {
            return mismatch(currentGoal, currentDecisionGoal, pendingCreate, nextGoalSequence,
                    "RESUME decision requires a paused actual Goal");
        }
        return new MutationResult(
                currentGoal.resume(tick),
                currentDecisionGoal == null ? null : currentDecisionGoal.resume(tick),
                pendingCreate, nextGoalSequence, MutationKind.RESUMED,
                false, decision.reasonCode());
    }

    private MutationResult invalidate(
            GoalDecision decision,
            AgentGoal currentGoal,
            BlackSharkShadowGoal currentDecisionGoal,
            PendingCreate pendingCreate,
            int nextGoalSequence,
            int tick) {
        if (currentGoal == null || currentGoal.isTerminal()) {
            return mismatch(currentGoal, currentDecisionGoal, pendingCreate, nextGoalSequence,
                    "INVALIDATE decision has no live actual Goal");
        }
        return new MutationResult(
                currentGoal.abort(tick, GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE),
                currentDecisionGoal == null ? null : currentDecisionGoal.invalidate(tick),
                pendingCreate, nextGoalSequence, MutationKind.INVALIDATED,
                false, decision.reasonCode());
    }

    private MutationResult none(
            GoalDecision decision,
            AgentGoal currentGoal,
            BlackSharkShadowGoal currentDecisionGoal,
            PendingCreate pendingCreate,
            int nextGoalSequence) {
        if (decision.shadowGoalId() != null && currentDecisionGoal != null
                && !decision.shadowGoalId().equals(currentDecisionGoal.goalId())) {
            return mismatch(currentGoal, currentDecisionGoal, pendingCreate, nextGoalSequence,
                    "decision Goal does not match the actual Goal projection");
        }
        return MutationResult.none(currentGoal, currentDecisionGoal,
                pendingCreate, nextGoalSequence);
    }

    private MutationResult mismatch(
            AgentGoal currentGoal,
            BlackSharkShadowGoal currentDecisionGoal,
            PendingCreate pendingCreate,
            int nextGoalSequence,
            String reasonCode) {
        return new MutationResult(
                currentGoal, currentDecisionGoal, pendingCreate, nextGoalSequence,
                MutationKind.CONTRACT_MISMATCH, true, reasonCode);
    }

    private static int boundedHoldings(long holdings) {
        if (holdings < 0) throw new IllegalArgumentException("settled holdings must not be negative");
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
        CREATED,
        PAUSED,
        RESUMED,
        COMPLETED,
        INVALIDATED,
        CONTRACT_MISMATCH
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
                throw new IllegalArgumentException("invalid pending Black Shark actual Goal");
            }
            reasonCategory = reasonCategory == null ? "" : reasonCategory.strip();
        }
    }

    public record MutationResult(
            AgentGoal actualGoal,
            BlackSharkShadowGoal decisionGoal,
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

        public boolean mutated() {
            return kind != MutationKind.NONE;
        }

        public static MutationResult none(
                AgentGoal actualGoal,
                BlackSharkShadowGoal decisionGoal,
                PendingCreate pendingCreate,
                int nextGoalSequence) {
            return new MutationResult(actualGoal, decisionGoal, pendingCreate,
                    Math.max(1, nextGoalSequence), MutationKind.NONE, false,
                    "NO_LIFECYCLE_MUTATION");
        }
    }
}
