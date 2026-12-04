package StockMainAction.model.agent;

import StockMainAction.model.RestoreMutationGuard;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.StrategyExecutionResult;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.Objects;

/**
 * Actor-scoped Black Shark GOAL_SHADOW runtime.  It ends at a private
 * ShadowGoal lifecycle and exposes no order or production Goal mutation API.
 */
public final class BlackSharkGoalShadowRuntime {
    private final RestoreMutationGuard restoreMutationGuard = new RestoreMutationGuard();
    public void bindRestoreMutationGuard(Runnable guard) { restoreMutationGuard.bind(guard); }
    private final String actorId;
    private final String symbol;
    private final BlackSharkGoalDecisionCoordinator coordinator;
    private final BlackSharkShadowGoalMutationAdapter mutationAdapter;
    private final BlackSharkGoalDecisionMutationAudit mutationAudit;
    private final BlackSharkGoalShadowDiagnostics diagnostics;
    private boolean active;
    private int lastEvaluationTick = -1;
    private Evaluation lastEvaluation;
    private GoalEvidenceState restoredEvidenceState;

    public BlackSharkGoalShadowRuntime(String actorId, String symbol) {
        this.actorId = requireNonBlank(actorId, "actorId");
        this.symbol = requireNonBlank(symbol, "symbol");
        coordinator = new BlackSharkGoalDecisionCoordinator(actorId, symbol);
        mutationAdapter = new BlackSharkShadowGoalMutationAdapter(actorId, symbol);
        mutationAudit = new BlackSharkGoalDecisionMutationAudit();
        diagnostics = new BlackSharkGoalShadowDiagnostics(actorId);
    }

    /** Applies the actor-local mode at a tick boundary and resets private state on change. */
    public synchronized void applyActiveMode(boolean selected) {
        if (active == selected) return;
        active = selected;
        coordinator.reset();
        mutationAdapter.reset();
        mutationAudit.reset();
        diagnostics.reset();
        lastEvaluationTick = -1;
        lastEvaluation = null;
        restoredEvidenceState = null;
    }

    /** Restore-only continuation seam; no shadow policy evaluation is run. */
    public synchronized void restoreContinuationState(
            BlackSharkShadowGoal restoredShadowGoal,
            BlackSharkShadowGoal restoredTerminalGoal,
            GoalEvidenceState restoredEvidence,
            int restoredNextGoalSequence) {
        restoreMutationGuard.assertAllowed();
        Objects.requireNonNull(restoredEvidence, "restoredEvidence");
        coordinator.restoreContinuationState(restoredShadowGoal, restoredTerminalGoal,
                restoredEvidence, restoredNextGoalSequence);
        active = true;
        mutationAdapter.reset();
        mutationAudit.reset();
        diagnostics.reset();
        lastEvaluationTick = restoredEvidence.lastEvaluatedTick();
        lastEvaluation = null;
        restoredEvidenceState = restoredEvidence;
    }

    public synchronized boolean active() {
        return active;
    }

    public synchronized Evaluation evaluate(
            AgentRuntimeContext context,
            BeliefView beliefView,
            BlackSharkGoalCandidate.Candidates candidates,
            AgentGoal actualGoal,
            TacticalAssessment tacticalAssessment,
            RiskAssessment riskAssessment) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(beliefView, "beliefView");
        Objects.requireNonNull(candidates, "candidates");
        if (!active) throw new IllegalStateException("Black Shark GOAL_SHADOW is inactive");
        if (!actorId.equals(context.agentId()) || context.tick() != context.marketSnapshot().tick()) {
            throw new IllegalArgumentException("Black Shark shadow context mismatch");
        }
        if (!actorId.equals(beliefView.ownerActorId())) {
            throw new IllegalArgumentException("Black Shark shadow Belief owner mismatch");
        }
        int tick = context.tick();
        if (lastEvaluation != null && lastEvaluationTick == tick) {
            diagnostics.recordDuplicateShadowGoalEvaluation(1);
            return lastEvaluation;
        }
        if (tick < lastEvaluationTick) {
            throw new IllegalArgumentException("Black Shark shadow ticks must be monotonic");
        }

        boolean hadPendingCreate = mutationAdapter.pendingCreate() != null;
        boolean activated = mutationAdapter.activatePendingAtTick(tick, context.settledHoldings());
        if (hadPendingCreate) mutationAudit.recordActivatedCreate(activated);

        BlackSharkShadowGoal current = mutationAdapter.activeGoalForDecision();
        BlackSharkShadowGoal terminal = mutationAdapter.lastTerminalGoal();
        TacticalAssessment tactical = tacticalAssessment == null
                ? TacticalAssessment.neutral(tick) : tacticalAssessment;
        diagnostics.recordTacticalEvaluation();
        diagnostics.recordRiskEvaluation();
        BlackSharkGoalDecisionCoordinator.Evaluation coordinatorEvaluation = coordinator.evaluate(
                context, beliefView, candidates, current, terminal, tactical, riskAssessment);
        GoalDecision decision = coordinatorEvaluation.decision();
        BlackSharkShadowGoalMutationAdapter.MutationResult mutation = mutationAdapter.apply(
                decision, coordinatorEvaluation.selectedCandidate(), context.settledHoldings(),
                tick, riskPause(riskAssessment));
        mutationAudit.recordDecision(decision, mutation);

        GoalTacticalSignal signal = decision.tacticalSignal();
        BlackSharkShadowGoal postMutationGoal = mutationAdapter.currentGoal();
        boolean hasCurrentGoal = decision.currentGoalType() != null;
        boolean wouldWait = hasCurrentGoal
                && signal == GoalTacticalSignal.MEANINGFUL_OPPOSITE
                && decision.operation() == GoalDecisionOperation.KEEP;
        boolean wouldHold = !hasCurrentGoal
                && signal == GoalTacticalSignal.NO_ACTIONABLE;
        boolean wouldAllow = hasCurrentGoal
                && signal == GoalTacticalSignal.COMPATIBLE
                && decision.operation() != GoalDecisionOperation.PAUSE
                && decision.operation() != GoalDecisionOperation.INVALIDATE
                && decision.reason() != GoalDecisionReason.COMPLETED;
        BlackSharkGoalShadowTrace point = new BlackSharkGoalShadowTrace(
                tick, actualGoal, postMutationGoal, mutation.pendingCreate(),
                coordinatorEvaluation.assessment(), decision, signal, tactical,
                riskAssessment, context.settledHoldings(), candidates, mutation,
                wouldWait, wouldHold, wouldAllow);
        diagnostics.record(point, activated);
        lastEvaluationTick = tick;
        lastEvaluation = new Evaluation(
                decision, coordinatorEvaluation.assessment(), postMutationGoal,
                mutationAdapter.activeGoalForDecision(), mutationAdapter.lastTerminalGoal(),
                mutation.pendingCreate(), signal, tactical, riskAssessment,
                context.settledHoldings(), candidates, mutation, actualGoal, point);
        restoredEvidenceState = null;
        return lastEvaluation;
    }

    public synchronized Evaluation evaluate(
            AgentRuntimeContext context,
            BeliefView beliefView,
            BlackSharkGoalCandidate.Candidates candidates,
            AgentGoal actualGoal) {
        return evaluate(context, beliefView, candidates, actualGoal,
                TacticalAssessment.neutral(context.tick()), null);
    }

    public synchronized Evaluation lastEvaluation() {
        return lastEvaluation;
    }

    public synchronized BlackSharkShadowGoal currentShadowGoal() {
        return mutationAdapter.activeGoalForDecision();
    }

    public synchronized BlackSharkShadowGoal currentGoalForDiagnostics() {
        return mutationAdapter.currentGoal();
    }

    public synchronized BlackSharkShadowGoal lastTerminalGoal() {
        return mutationAdapter.lastTerminalGoal();
    }

    public synchronized BlackSharkPendingShadowCreate pendingCreate() {
        return mutationAdapter.pendingCreate();
    }

    public synchronized BlackSharkGoalShadowDiagnosticsSnapshot diagnosticsSnapshot() {
        GoalEvidenceState evidenceState = lastEvaluation == null
                ? (restoredEvidenceState == null ? GoalEvidenceState.empty(actorId)
                        : restoredEvidenceState)
                : lastEvaluation.decision().evidenceState();
        return diagnostics.snapshot(active, mutationAdapter.currentGoal(),
                mutationAdapter.lastTerminalGoal(), mutationAdapter.pendingCreate(), evidenceState,
                mutationAudit.snapshot());
    }

    public synchronized BlackSharkGoalDecisionMutationAudit.Snapshot mutationAuditSnapshot() {
        return mutationAudit.snapshot();
    }

    public synchronized long duplicateGoalEvaluationCount() {
        return diagnosticsSnapshot().duplicateShadowGoalEvaluationCount();
    }

    public synchronized void recordDuplicateBeliefUpdate(long count) {
        diagnostics.recordDuplicateBeliefUpdate(count);
    }

    /**
     * Observes an already-produced actor gateway result for the formal run
     * report. It never creates, edits, or retries an order.
     */
    public synchronized void recordActualExecution(
            OrderIntent intent, StrategyExecutionResult result) {
        if (active) diagnostics.recordActualExecution(intent, result);
    }

    /** Observes one committed fill after OrderBook settlement. */
    public synchronized void recordActualFill() {
        if (active) diagnostics.recordActualFill();
    }

    private static boolean riskPause(RiskAssessment risk) {
        return risk != null && (risk.riskActive() || risk.defensiveRequired()
                || risk.fallbackActive() || risk.state() == RiskAssessment.State.DEFENSIVE);
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }

    public record Evaluation(
            GoalDecision decision,
            BlackSharkGoalEvidenceAssessment assessment,
            BlackSharkShadowGoal shadowGoal,
            BlackSharkShadowGoal activeShadowGoal,
            BlackSharkShadowGoal lastTerminalGoal,
            BlackSharkPendingShadowCreate pendingCreate,
            GoalTacticalSignal tacticalSignal,
            TacticalAssessment tacticalAssessment,
            RiskAssessment riskAssessment,
            long settledHoldings,
            BlackSharkGoalCandidate.Candidates candidates,
            BlackSharkShadowGoalMutationAdapter.MutationResult mutation,
            AgentGoal actualGoal,
            BlackSharkGoalShadowTrace trace) {
        public Evaluation {
            decision = Objects.requireNonNull(decision, "decision");
            assessment = Objects.requireNonNull(assessment, "assessment");
            tacticalAssessment = Objects.requireNonNull(tacticalAssessment, "tacticalAssessment");
            candidates = Objects.requireNonNull(candidates, "candidates");
            mutation = Objects.requireNonNull(mutation, "mutation");
            trace = Objects.requireNonNull(trace, "trace");
            if (settledHoldings < 0) {
                throw new IllegalArgumentException("settled holdings must not be negative");
            }
        }
    }
}
