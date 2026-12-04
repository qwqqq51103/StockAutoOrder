package StockMainAction.model.agent;

import StockMainAction.model.RestoreMutationGuard;

import StockMainAction.model.BlackSharkGoalPolicyAdapter;
import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.BlackSharkActualGoalMutationAdapter.MutationResult;
import StockMainAction.model.agent.BlackSharkActualGoalMutationAdapter.PendingCreate;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.StrategyExecutionResult;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Black Shark's actor-local production Belief-to-Goal owner.
 *
 * <p>The coordinator is shared with GOAL_SHADOW. This class only changes the
 * mutation target from a private shadow lifecycle to the existing immutable
 * {@link AgentGoal} transition API. It has no account, portfolio, order book,
 * price, matching, or execution authority.</p>
 */
public final class BlackSharkGoalAwareRuntime {
    private final RestoreMutationGuard restoreMutationGuard = new RestoreMutationGuard();
    public void bindRestoreMutationGuard(Runnable guard) { restoreMutationGuard.bind(guard); }
    private static final int MAX_GOAL_HISTORY_ENTRIES = 512;

    private final AgentIdentity identity;
    private final String symbol;
    private final BlackSharkGoalPolicyAdapter goalPolicy;
    private final BlackSharkGoalDecisionCoordinator coordinator;
    private final BlackSharkActualGoalMutationAdapter mutationAdapter;
    private final BlackSharkGoalAwareDiagnostics diagnostics;
    private final List<AgentGoal> goalHistory = new ArrayList<>();

    private boolean active;
    private AgentGoal currentGoal;
    private AgentGoal lastTerminalGoal;
    private BlackSharkShadowGoal currentDecisionGoal;
    private BlackSharkShadowGoal lastTerminalDecisionGoal;
    private GoalProgress lastProgress;
    private PendingCreate pendingCreate;
    private int nextGoalSequence = 1;
    private int lastGoalEvaluationTick = -1;
    private int lastRecordedDecisionTick = -1;
    private Evaluation lastEvaluation;
    private GoalEvidenceState restoredEvidenceState;
    private RiskAssessment lastRiskAssessment;
    private int lastRiskEvaluationTick = -1;
    private String lastRiskGoalId = "";
    private int riskRequiredStableTicks = RiskRecoveryPolicy.DEFAULT_REQUIRED_STABLE_TICKS;
    private int riskMaxPauseTicks = RiskRecoveryPolicy.DEFAULT_MAX_PAUSE_TICKS;

    public BlackSharkGoalAwareRuntime(
            AgentIdentity identity, String symbol, BlackSharkGoalPolicyAdapter goalPolicy) {
        this.identity = Objects.requireNonNull(identity, "identity");
        if (!BlackSharkGoalThesis.ACTOR_ID.equals(identity.agentId())) {
            throw new IllegalArgumentException("Black Shark GOAL_AWARE identity mismatch");
        }
        this.symbol = requireNonBlank(symbol, "symbol");
        this.goalPolicy = Objects.requireNonNull(goalPolicy, "goalPolicy");
        this.coordinator = new BlackSharkGoalDecisionCoordinator(identity.agentId(), symbol);
        this.mutationAdapter = new BlackSharkActualGoalMutationAdapter(
                identity.agentId(), symbol);
        this.diagnostics = new BlackSharkGoalAwareDiagnostics(identity.agentId());
    }

    /** Starts a clean actor-private GOAL_AWARE epoch at a tick boundary. */
    public synchronized void activateFresh() {
        active = true;
        coordinator.reset();
        diagnostics.reset();
        currentGoal = null;
        lastTerminalGoal = null;
        currentDecisionGoal = null;
        lastTerminalDecisionGoal = null;
        lastProgress = null;
        pendingCreate = null;
        nextGoalSequence = 1;
        lastGoalEvaluationTick = -1;
        lastRecordedDecisionTick = -1;
        lastEvaluation = null;
        restoredEvidenceState = null;
        lastRiskAssessment = null;
        lastRiskEvaluationTick = -1;
        lastRiskGoalId = "";
        goalHistory.clear();
    }

    /** Leaves the mode after the caller has completed any Goal handoff. */
    public synchronized void deactivateAfterHandoff() {
        active = false;
        coordinator.reset();
        currentGoal = null;
        lastTerminalGoal = null;
        currentDecisionGoal = null;
        lastTerminalDecisionGoal = null;
        lastProgress = null;
        pendingCreate = null;
        lastGoalEvaluationTick = -1;
        lastRecordedDecisionTick = -1;
        lastEvaluation = null;
        restoredEvidenceState = null;
        lastRiskAssessment = null;
        lastRiskEvaluationTick = -1;
        lastRiskGoalId = "";
        goalHistory.clear();
        diagnostics.reset();
    }

    public synchronized boolean active() { return active; }

    /** Activates a delayed CREATE exactly at its declared T+1 boundary. */
    public synchronized void applyTickBoundary(int tick, AccountSnapshot account) {
        if (!active) return;
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        Objects.requireNonNull(account, "account");
        if (currentGoal != null && currentGoal.isTerminal()
                && currentGoal.updatedTick() < tick) {
            lastTerminalGoal = currentGoal;
            lastTerminalDecisionGoal = currentDecisionGoal;
            currentGoal = null;
            currentDecisionGoal = null;
            lastProgress = null;
        }
        if (pendingCreate == null) return;
        if (tick != pendingCreate.activationTick()) {
            throw new IllegalStateException(
                    "Black Shark GOAL_AWARE CREATE crossed its T+1 activation boundary");
        }
        MutationResult result = mutationAdapter.activatePending(pendingCreate, tick);
        currentGoal = result.actualGoal();
        currentDecisionGoal = result.decisionGoal();
        pendingCreate = result.pendingCreate();
        nextGoalSequence = result.nextGoalSequence();
        appendHistory(currentGoal);
        lastProgress = goalPolicy.evaluateProgress(currentGoal, account);
        diagnostics.recordBoundaryCreation(currentGoal);
        diagnostics.recordCurrentGoal(currentGoal);
    }

    /**
     * Evaluates exactly one shared Black Shark Goal decision. Execution is
     * intentionally absent; the caller composes the existing strategy later.
     */
    public synchronized Evaluation evaluateGoal(
            AgentRuntimeContext context,
            BeliefView beliefView,
            BlackSharkGoalCandidate.Candidates candidates,
            TacticalAssessment tactical,
            RiskAssessment risk) {
        if (!active) throw new IllegalStateException("Black Shark GOAL_AWARE is inactive");
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(beliefView, "beliefView");
        Objects.requireNonNull(candidates, "candidates");
        Objects.requireNonNull(tactical, "tactical");
        Objects.requireNonNull(risk, "risk");
        validateContext(context);
        if (!identity.agentId().equals(beliefView.ownerActorId())) {
            throw new IllegalArgumentException("Black Shark GOAL_AWARE Belief owner mismatch");
        }
        int tick = context.tick();
        lastRiskAssessment = risk;
        lastRiskEvaluationTick = tick;
        lastRiskGoalId = currentGoal == null ? "" : currentGoal.goalId();
        if (lastEvaluation != null && lastGoalEvaluationTick == tick) {
            diagnostics.recordDuplicateGoalEvaluation();
            return lastEvaluation;
        }
        if (tick < lastGoalEvaluationTick) {
            throw new IllegalArgumentException("Black Shark GOAL_AWARE ticks must be monotonic");
        }

        boolean paused = currentGoal != null && currentGoal.state() == GoalState.PAUSED;
        if (currentGoal != null && !currentGoal.isTerminal()) {
            lastProgress = goalPolicy.evaluateProgress(currentGoal, context.accountSnapshot());
        }
        if (currentDecisionGoal != null && !currentDecisionGoal.state().terminal()) {
            currentDecisionGoal = currentDecisionGoal.advanceSettledProgress(
                    context.settledHoldings(), tick, paused);
        }

        BlackSharkShadowGoal activeDecisionGoal = currentDecisionGoal != null
                && !currentDecisionGoal.state().terminal() ? currentDecisionGoal : null;
        BlackSharkShadowGoal terminalDecisionGoal = lastTerminalDecisionGoal;
        BlackSharkGoalDecisionCoordinator.Evaluation coordinatorEvaluation = coordinator.evaluate(
                context, beliefView, candidates, activeDecisionGoal, terminalDecisionGoal,
                tactical, risk);
        MutationResult mutation = mutationAdapter.apply(
                coordinatorEvaluation.decision(), coordinatorEvaluation.selectedCandidate(),
                currentGoal, currentDecisionGoal, pendingCreate, nextGoalSequence,
                context.settledHoldings(), tick);
        if (mutation.contractMismatch()) diagnostics.recordMutationAuditMismatch();
        currentGoal = mutation.actualGoal();
        currentDecisionGoal = mutation.decisionGoal();
        pendingCreate = mutation.pendingCreate();
        nextGoalSequence = mutation.nextGoalSequence();
        if (currentGoal != null && currentGoal.isTerminal()) {
            lastTerminalGoal = currentGoal;
            lastTerminalDecisionGoal = currentDecisionGoal;
        }
        if (currentGoal != null) {
            lastProgress = goalPolicy.evaluateProgress(currentGoal, context.accountSnapshot());
        }

        lastGoalEvaluationTick = tick;
        lastEvaluation = new Evaluation(
                coordinatorEvaluation, mutation, currentGoal, lastProgress, tactical, risk);
        restoredEvidenceState = null;
        return lastEvaluation;
    }

    /** Records the already-composed Goal/Tactical/Risk/Execution boundary. */
    public synchronized void recordDecisionEvaluation(
            Evaluation evaluation,
            ExecutionProposal proposal,
            boolean executionAllowed,
            boolean tacticalSourceEvaluated,
            BlackSharkGoalCandidate.Candidates candidates) {
        Objects.requireNonNull(evaluation, "evaluation");
        Objects.requireNonNull(proposal, "proposal");
        Objects.requireNonNull(candidates, "candidates");
        int tick = evaluation.decision().tick();
        if (lastRecordedDecisionTick == tick) {
            diagnostics.recordDuplicateGoalMutation();
            return;
        }
        lastRecordedDecisionTick = tick;
        diagnostics.recordEvaluation(
                evaluation.decision(), evaluation.coordinatorEvaluation().observedCurrentGoal(),
                evaluation.actualGoal(), evaluation.coordinatorEvaluation().assessment(),
                evaluation.tacticalAssessment(), evaluation.riskAssessment(), proposal,
                executionAllowed, candidates, evaluation.mutation(), tacticalSourceEvaluated);
    }

    /** Goal progress is derived from settled account state only. */
    public synchronized Optional<GoalProgress> onAfterSettlement(
            AccountSnapshot account, int tick) {
        Objects.requireNonNull(account, "account");
        if (currentGoal == null) return Optional.ofNullable(lastProgress);
        lastProgress = goalPolicy.evaluateProgress(currentGoal, account);
        if (currentDecisionGoal != null && !currentDecisionGoal.state().terminal()) {
            boolean paused = currentGoal.state() == GoalState.PAUSED;
            currentDecisionGoal = currentDecisionGoal.advanceSettledProgress(
                    account.totalStocks(), tick, paused);
        }
        diagnostics.recordCurrentGoal(currentGoal);
        return Optional.of(lastProgress);
    }

    public synchronized void recordExecutionResult(StrategyExecutionResult result) {
        diagnostics.recordExecutionResult(result);
    }

    public synchronized void recordActualFill() {
        diagnostics.recordActualFill();
    }

    public synchronized void recordTacticalEvaluation(int tick) {
        diagnostics.recordTacticalEvaluation(tick);
    }

    public synchronized void recordRiskEvaluation(int tick) {
        diagnostics.recordRiskEvaluation(tick);
    }

    public synchronized void recordDuplicateBeliefUpdate(long count) {
        diagnostics.recordDuplicateBeliefUpdate(count);
    }

    /** Returns a live Goal for actor-mode rollback; pending CREATE is parked. */
    public synchronized Optional<Handoff> handoffState() {
        if (pendingCreate != null) {
            diagnostics.recordBoundaryPendingCreateCancelled();
            pendingCreate = null;
        }
        if (currentGoal == null || currentGoal.isTerminal() || lastProgress == null) {
            return Optional.empty();
        }
        return Optional.of(new Handoff(currentGoal, lastProgress, List.copyOf(goalHistory)));
    }

    /** Rehydrates a compatibility Goal after a mode-boundary handoff. */
    public synchronized void adoptCompatibilityGoal(
            AgentGoal goal, GoalProgress progress, List<AgentGoal> history, int boundaryTick) {
        if (!active) throw new IllegalStateException("Black Shark GOAL_AWARE is inactive");
        Objects.requireNonNull(goal, "goal");
        Objects.requireNonNull(progress, "progress");
        if (!identity.agentId().equals(goal.ownerAgentId()) || !symbol.equals(goal.symbol())) {
            throw new IllegalArgumentException("compatibility Goal identity mismatch");
        }
        if (goal.state() != GoalState.ACTIVE && goal.state() != GoalState.PAUSED) {
            throw new IllegalArgumentException("only live Goals can enter GOAL_AWARE");
        }
        int activationTick = Math.max(1, goal.activatedTick());
        int proposalTick = activationTick - 1;
        int projectionTick = Math.max(activationTick,
                Math.max(boundaryTick, goal.updatedTick()));
        BlackSharkShadowGoal projection = BlackSharkShadowGoal.active(
                goal.goalId(), identity.agentId(), symbol, goal.goalType(),
                goal.baselineSettledShares(), goal.targetDeltaShares(),
                proposalTick, activationTick)
                .advanceSettledProgress(progress.currentSettledShares(), projectionTick,
                        goal.state() == GoalState.PAUSED);
        if (goal.state() == GoalState.PAUSED) projection = projection.pause(projectionTick);

        currentGoal = goal;
        currentDecisionGoal = projection;
        lastProgress = progress;
        pendingCreate = null;
        lastTerminalGoal = null;
        lastTerminalDecisionGoal = null;
        nextGoalSequence = nextSequenceAfter(history, goal);
        goalHistory.clear();
        if (history != null) goalHistory.addAll(history);
        appendHistory(goal);
        lastGoalEvaluationTick = boundaryTick - 1;
        lastRecordedDecisionTick = boundaryTick - 1;
        lastEvaluation = null;
        restoredEvidenceState = null;
        diagnostics.recordCurrentGoal(goal);
    }

    /** Detached restore seam; it never applies a mode transition or gameplay policy. */
    public synchronized void restoreContinuationState(
            AgentGoal restoredCurrentGoal,
            AgentGoal restoredTerminalGoal,
            GoalProgress restoredProgress,
            List<AgentGoal> restoredHistory,
            PendingCreate restoredPendingCreate,
            int restoredNextGoalSequence,
            GoalEvidenceState restoredEvidence) {
        restoreMutationGuard.assertAllowed();
        Objects.requireNonNull(restoredEvidence, "restoredEvidence");
        if (!identity.agentId().equals(restoredEvidence.actorId())
                || restoredNextGoalSequence <= 0) {
            throw new IllegalArgumentException("invalid Black Shark Goal restore state");
        }
        validateGoalIdentity(restoredCurrentGoal);
        validateGoalIdentity(restoredTerminalGoal);
        if (restoredPendingCreate != null
                && (!symbol.equals(restoredPendingCreate.symbol())
                || !restoredPendingCreate.actualGoalId().startsWith(identity.agentId() + ".goal."))) {
            throw new IllegalArgumentException("invalid Black Shark pending Goal owner");
        }
        active = true;
        currentGoal = restoredCurrentGoal;
        lastTerminalGoal = restoredTerminalGoal;
        lastProgress = restoredProgress;
        pendingCreate = restoredPendingCreate;
        nextGoalSequence = restoredNextGoalSequence;
        lastGoalEvaluationTick = restoredEvidence.lastEvaluatedTick();
        lastRecordedDecisionTick = restoredEvidence.lastEvaluatedTick();
        lastEvaluation = null;
        restoredEvidenceState = restoredEvidence;
        lastRiskAssessment = null;
        lastRiskEvaluationTick = -1;
        lastRiskGoalId = "";
        goalHistory.clear();
        if (restoredHistory != null) goalHistory.addAll(restoredHistory);
        if (restoredCurrentGoal != null) appendHistory(restoredCurrentGoal);

        BlackSharkShadowGoal decisionGoal = toDecisionGoal(restoredCurrentGoal,
                restoredProgress, false);
        if (decisionGoal == null && restoredPendingCreate != null) {
            decisionGoal = BlackSharkShadowGoal.active(
                    restoredPendingCreate.decisionGoalId(), identity.agentId(), symbol,
                    restoredPendingCreate.goalType(), restoredPendingCreate.baselineSettledShares(),
                    restoredPendingCreate.targetDeltaShares(), restoredPendingCreate.proposalTick(),
                    restoredPendingCreate.activationTick());
        }
        BlackSharkShadowGoal terminalGoal = toDecisionGoal(restoredTerminalGoal, null, true);
        coordinator.restoreContinuationState(decisionGoal, terminalGoal,
                restoredEvidence, restoredNextGoalSequence);
        diagnostics.reset();
        if (restoredCurrentGoal != null) diagnostics.recordCurrentGoal(restoredCurrentGoal);
    }

    public synchronized Optional<AgentGoal> currentGoal() {
        return Optional.ofNullable(currentGoal);
    }

    public synchronized Optional<GoalProgress> lastProgress() {
        return Optional.ofNullable(lastProgress);
    }

    public synchronized AgentGoal terminalGoal() { return lastTerminalGoal; }

    public synchronized List<AgentGoal> goalHistory() {
        return List.copyOf(goalHistory);
    }

    public synchronized BlackSharkGoalAwareDiagnosticsSnapshot diagnosticsSnapshot(int tick) {
        return diagnostics.snapshot(active, tick, diagnostics.mutationAuditSnapshot());
    }

    /** Restore-only continuation seam for the bounded evaluation counter. */
    public synchronized void restoreEvaluationCount(long count) {
        restoreMutationGuard.assertAllowed();
        diagnostics.restoreEvaluationCount(count);
    }

    /** Captures the risk boundary without re-evaluating it. */
    public synchronized RiskContinuation riskContinuation() {
        if (lastRiskAssessment == null) return null;
        return new RiskContinuation(lastRiskAssessment, lastRiskEvaluationTick,
                lastRiskGoalId, riskRequiredStableTicks, riskMaxPauseTicks);
    }

    /** Restores the last risk boundary as detached continuation state. */
    public synchronized void restoreRiskContinuation(RiskContinuation continuation) {
        restoreMutationGuard.assertAllowed();
        if (continuation == null) {
            lastRiskAssessment = null;
            lastRiskEvaluationTick = -1;
            lastRiskGoalId = "";
            return;
        }
        lastRiskAssessment = Objects.requireNonNull(continuation.assessment(), "assessment");
        lastRiskEvaluationTick = continuation.lastEvaluationTick();
        lastRiskGoalId = continuation.trackedGoalId();
        riskRequiredStableTicks = continuation.requiredStableTicks();
        riskMaxPauseTicks = continuation.maxPauseTicks();
    }

    public synchronized BlackSharkGoalAwareMutationAudit.Snapshot mutationAuditSnapshot() {
        return diagnostics.mutationAuditSnapshot();
    }

    /** Pure capture seam for the actor-private evidence clocks. */
    public synchronized GoalEvidenceState evidenceState() {
        return lastEvaluation == null
                ? restoredEvidenceState == null
                ? GoalEvidenceState.empty(identity.agentId()) : restoredEvidenceState
                : lastEvaluation.decision().evidenceState();
    }

    /** Next deterministic Goal sequence; capture never allocates from it. */
    public synchronized int nextGoalSequence() {
        return nextGoalSequence;
    }

    /** Restore/capture seam for the actor-private delayed CREATE boundary. */
    public synchronized PendingCreate pendingCreate() {
        return pendingCreate;
    }

    private void appendHistory(AgentGoal goal) {
        if (goal == null) return;
        if (goalHistory.isEmpty()
                || !goalHistory.get(goalHistory.size() - 1).equals(goal)) {
            goalHistory.add(goal);
            while (goalHistory.size() > MAX_GOAL_HISTORY_ENTRIES) goalHistory.remove(0);
        }
    }

    private void validateContext(AgentRuntimeContext context) {
        if (!identity.agentId().equals(context.agentId())) {
            throw new IllegalArgumentException("Black Shark context owner mismatch");
        }
        if (context.tick() != context.marketSnapshot().tick()) {
            throw new IllegalArgumentException("Black Shark context tick mismatch");
        }
    }

    private static int nextSequenceAfter(List<AgentGoal> history, AgentGoal current) {
        int next = sequenceFrom(current == null ? null : current.goalId()) + 1;
        if (history != null) {
            for (AgentGoal goal : history) {
                next = Math.max(next, sequenceFrom(goal == null ? null : goal.goalId()) + 1);
            }
        }
        return Math.max(1, next);
    }

    private static int sequenceFrom(String goalId) {
        if (goalId == null) return 0;
        int separator = goalId.lastIndexOf(".goal.");
        if (separator < 0) return 0;
        try {
            return Math.max(0, Integer.parseInt(goalId.substring(separator + 6)));
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }

    private void validateGoalIdentity(AgentGoal goal) {
        if (goal != null && (!identity.agentId().equals(goal.ownerAgentId())
                || !symbol.equals(goal.symbol()))) {
            throw new IllegalArgumentException("Black Shark Goal identity mismatch");
        }
    }

    private static BlackSharkShadowGoal toDecisionGoal(
            AgentGoal goal, GoalProgress progress, boolean terminal) {
        if (goal == null) return null;
        if (!terminal && (goal.state() == GoalState.ACTIVE || goal.state() == GoalState.PAUSED)) {
            int activation = Math.max(1, goal.activatedTick());
            BlackSharkShadowGoal value = BlackSharkShadowGoal.active(
                    goal.goalId(), goal.ownerAgentId(), goal.symbol(), goal.goalType(),
                    goal.baselineSettledShares(), goal.targetDeltaShares(), activation - 1,
                    activation).advanceSettledProgress(
                    progress == null ? goal.baselineSettledShares() : progress.currentSettledShares(),
                    Math.max(activation, goal.updatedTick()), goal.state() == GoalState.PAUSED);
            return goal.state() == GoalState.PAUSED ? value.pause(goal.updatedTick()) : value;
        }
        if (!goal.isTerminal()) return null;
        BlackSharkShadowGoal value = BlackSharkShadowGoal.active(
                goal.goalId(), goal.ownerAgentId(), goal.symbol(), goal.goalType(),
                goal.baselineSettledShares(), goal.targetDeltaShares(),
                Math.max(0, goal.activatedTick() - 1), Math.max(1, goal.activatedTick()));
        return goal.state() == GoalState.COMPLETED
                ? value.complete(goal.updatedTick()) : value.invalidate(goal.updatedTick());
    }

    public record Evaluation(
            BlackSharkGoalDecisionCoordinator.Evaluation coordinatorEvaluation,
            MutationResult mutation,
            AgentGoal actualGoal,
            GoalProgress progress,
            TacticalAssessment tacticalAssessment,
            RiskAssessment riskAssessment) {
        public Evaluation {
            coordinatorEvaluation = Objects.requireNonNull(coordinatorEvaluation,
                    "coordinatorEvaluation");
            mutation = Objects.requireNonNull(mutation, "mutation");
            tacticalAssessment = Objects.requireNonNull(tacticalAssessment,
                    "tacticalAssessment");
            riskAssessment = Objects.requireNonNull(riskAssessment, "riskAssessment");
        }

        public GoalDecision decision() { return coordinatorEvaluation.decision(); }

        public BlackSharkGoalEvidenceAssessment assessment() {
            return coordinatorEvaluation.assessment();
        }
    }

    public record RiskContinuation(
            RiskAssessment assessment,
            int lastEvaluationTick,
            String trackedGoalId,
            int requiredStableTicks,
            int maxPauseTicks) {
        public RiskContinuation {
            assessment = Objects.requireNonNull(assessment, "assessment");
            if (lastEvaluationTick < -1 || requiredStableTicks <= 0
                    || maxPauseTicks < requiredStableTicks) {
                throw new IllegalArgumentException("invalid Black Shark risk continuation");
            }
            trackedGoalId = trackedGoalId == null ? "" : trackedGoalId.strip();
        }
    }

    public record Handoff(AgentGoal goal, GoalProgress progress, List<AgentGoal> history) {
        public Handoff {
            goal = Objects.requireNonNull(goal, "goal");
            progress = Objects.requireNonNull(progress, "progress");
            history = history == null ? List.of() : List.copyOf(history);
        }
    }
}
