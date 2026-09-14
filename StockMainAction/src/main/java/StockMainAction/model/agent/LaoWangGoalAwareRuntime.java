package StockMainAction.model.agent;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.LaoWangActualGoalMutationAdapter.MutationResult;
import StockMainAction.model.agent.LaoWangActualGoalMutationAdapter.PendingCreate;
import StockMainAction.model.agent.LaoWangGoalDecisionCoordinator.CandidateFeasibility;
import StockMainAction.model.agent.policy.AgentGoalPolicy;
import StockMainAction.model.agent.policy.LaoWangGoalPolicyAdapter;
import StockMainAction.model.agent.policy.LaoWangRiskPolicyAdapter;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.LegacyBotDecisionTacticalAdapter;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Lao Wang's actor-local production Belief-aware Goal owner.
 *
 * <p>The class deliberately stops at Goal lifecycle. It receives immutable
 * Belief, account, tactical and risk boundaries, delegates the decision to
 * the same coordinator used by GOAL_SHADOW, and hands execution back through
 * the existing GoalAwareRetailExecutionStrategy owned by the facade.</p>
 */
public final class LaoWangGoalAwareRuntime {
    private static final int MAX_GOAL_HISTORY_ENTRIES = 512;

    private final AgentIdentity identity;
    private final String symbol;
    private final LaoWangGoalPolicyAdapter goalPolicy;
    private final LaoWangRiskPolicyAdapter riskPolicy;
    private final LaoWangGoalDecisionCoordinator coordinator;
    private final LaoWangActualGoalMutationAdapter mutationAdapter;
    private final LegacyBotDecisionTacticalAdapter tacticalAdapter =
            new LegacyBotDecisionTacticalAdapter();
    private final RiskRecoveryPolicy riskRecoveryPolicy = new RiskRecoveryPolicy();
    private final LaoWangGoalAwareDiagnostics diagnostics;
    private final List<AgentGoal> goalHistory = new ArrayList<>();

    private boolean active;
    private AgentGoal currentGoal;
    private AgentGoal lastTerminalGoal;
    private GoalProgress lastProgress;
    private PendingCreate pendingCreate;
    private int nextGoalSequence = 1;
    private int lastGoalEvaluationTick = -1;
    private int lastRecordedDecisionTick = -1;
    private int lastRiskTick = -1;
    private RiskAssessment lastRiskAssessment;
    private Evaluation lastEvaluation;

    public LaoWangGoalAwareRuntime(
            AgentIdentity identity,
            String symbol,
            LaoWangGoalPolicyAdapter goalPolicy,
            LaoWangRiskPolicyAdapter riskPolicy) {
        this.identity = Objects.requireNonNull(identity, "identity");
        this.symbol = requireNonBlank(symbol, "symbol");
        this.goalPolicy = Objects.requireNonNull(goalPolicy, "goalPolicy");
        this.riskPolicy = Objects.requireNonNull(riskPolicy, "riskPolicy");
        this.coordinator = new LaoWangGoalDecisionCoordinator(
                identity.agentId(), symbol);
        this.mutationAdapter = new LaoWangActualGoalMutationAdapter(identity.agentId());
        this.diagnostics = new LaoWangGoalAwareDiagnostics(identity.agentId());
    }

    /** Starts a clean actor-local GOAL_AWARE epoch at an explicit mode boundary. */
    public synchronized void activateFresh() {
        active = true;
        coordinator.reset();
        riskRecoveryPolicy.reset(null);
        diagnostics.reset();
        currentGoal = null;
        lastTerminalGoal = null;
        lastProgress = null;
        pendingCreate = null;
        lastGoalEvaluationTick = -1;
        lastRecordedDecisionTick = -1;
        lastRiskTick = -1;
        lastRiskAssessment = null;
        lastEvaluation = null;
        goalHistory.clear();
    }

    /**
     * Leaves GOAL_AWARE only after the caller has transferred any live Goal to
     * the compatibility runtime. No actual Goal is silently discarded here.
     */
    public synchronized void deactivateAfterHandoff() {
        active = false;
        coordinator.reset();
        riskRecoveryPolicy.reset(null);
        currentGoal = null;
        lastProgress = null;
        pendingCreate = null;
        lastGoalEvaluationTick = -1;
        lastRecordedDecisionTick = -1;
        lastRiskTick = -1;
        lastRiskAssessment = null;
        lastEvaluation = null;
        diagnostics.reset();
    }

    public synchronized boolean active() { return active; }

    /** Applies delayed CREATE and clears a previous terminal Goal at T+1. */
    public synchronized void applyTickBoundary(int tick, AccountSnapshot account) {
        if (!active) return;
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        Objects.requireNonNull(account, "account");
        if (currentGoal != null && currentGoal.isTerminal()
                && currentGoal.updatedTick() < tick) {
            lastTerminalGoal = currentGoal;
            currentGoal = null;
            lastProgress = null;
        }
        if (pendingCreate != null) {
            if (tick != pendingCreate.activationTick()) {
                throw new IllegalStateException(
                        "GOAL_AWARE pending CREATE crossed its T+1 activation boundary");
            }
            MutationResult result = mutationAdapter.activatePending(pendingCreate, tick);
            currentGoal = result.actualGoal();
            pendingCreate = result.pendingCreate();
            nextGoalSequence = result.nextGoalSequence();
            appendHistory(currentGoal);
            lastProgress = goalPolicy.evaluateProgress(currentGoal, account);
            diagnostics.recordBoundaryCreation(currentGoal);
            diagnostics.recordCurrentGoal(currentGoal);
        }
    }

    /**
     * Evaluates exactly one shared Belief-aware Goal decision for the tick.
     * Execution is intentionally absent from this method.
     */
    public synchronized Evaluation evaluateGoal(
            AgentRuntimeContext context,
            BeliefView beliefView,
            AgentGoalPolicy.GoalProposal accountCandidate,
            CandidateFeasibility candidateFeasibility,
            TacticalAssessment tactical,
            RiskAssessment risk) {
        if (!active) throw new IllegalStateException("GOAL_AWARE runtime is inactive");
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(beliefView, "beliefView");
        Objects.requireNonNull(candidateFeasibility, "candidateFeasibility");
        Objects.requireNonNull(tactical, "tactical");
        Objects.requireNonNull(risk, "risk");
        int tick = context.tick();
        if (lastEvaluation != null && lastGoalEvaluationTick == tick) {
            diagnostics.recordDuplicateGoalEvaluation();
            return lastEvaluation;
        }
        if (tick < lastGoalEvaluationTick) {
            throw new IllegalArgumentException("GOAL_AWARE Goal ticks must be monotonic");
        }
        if (currentGoal != null && !currentGoal.isTerminal()) {
            lastProgress = goalPolicy.evaluateProgress(currentGoal,
                    context.accountSnapshot());
        }

        LaoWangGoalDecisionCoordinator.Evaluation coordinatorEvaluation = coordinator.evaluate(
                context, beliefView, accountCandidate, candidateFeasibility, tactical, risk);
        MutationResult mutation = mutationAdapter.apply(
                coordinatorEvaluation.decision(), coordinatorEvaluation.shadowGoal(),
                currentGoal, pendingCreate, nextGoalSequence, tick);
        if (mutation.contractMismatch()) diagnostics.recordDuplicateGoalMutation();
        currentGoal = mutation.actualGoal();
        pendingCreate = mutation.pendingCreate();
        nextGoalSequence = mutation.nextGoalSequence();
        if (currentGoal != null && currentGoal.isTerminal()) {
            lastTerminalGoal = currentGoal;
        }
        if (currentGoal != null && !currentGoal.isTerminal()) {
            lastProgress = goalPolicy.evaluateProgress(
                    currentGoal, context.accountSnapshot());
        }
        lastGoalEvaluationTick = tick;
        lastEvaluation = new Evaluation(
                coordinatorEvaluation, mutation, currentGoal, lastProgress,
                candidateFeasibility, tactical, risk);
        return lastEvaluation;
    }

    /** Records the composed execution proposal after Goal mutation. */
    public synchronized void recordDecisionEvaluation(
            Evaluation evaluation, ExecutionProposal proposal, boolean executionAllowed) {
        Objects.requireNonNull(evaluation, "evaluation");
        Objects.requireNonNull(proposal, "proposal");
        int tick = evaluation.decision().tick();
        if (lastRecordedDecisionTick == tick) {
            diagnostics.recordDuplicateGoalMutation();
            return;
        }
        lastRecordedDecisionTick = tick;
        diagnostics.recordEvaluation(
                evaluation.decision(), evaluation.coordinatorEvaluation().shadowGoal(),
                evaluation.actualGoal(), evaluation.tacticalAssessment(),
                evaluation.riskAssessment(), proposal, executionAllowed,
                evaluation.candidateFeasibility(), evaluation.mutation());
    }

    /** Risk is evaluated once and only from the existing production policy. */
    public synchronized RiskAssessment assessRisk(
            AgentRuntimeContext context,
            BotDecision legacyDecision,
            TacticalAssessment tactical) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(tactical, "tactical");
        int tick = context.tick();
        if (lastRiskAssessment != null && lastRiskTick == tick) {
            diagnostics.recordDuplicateRiskEvaluation();
            return lastRiskAssessment;
        }

        RiskAssessment result;
        if (currentGoal == null || currentGoal.isTerminal()) {
            result = riskPolicy.assess(context, null, tactical);
        } else {
            int pauseAge = currentGoal.state() == GoalState.PAUSED
                    ? Math.max(0, tick - currentGoal.updatedTick()) : 0;
            RiskRecoveryPolicy.Evaluation evaluation = riskRecoveryPolicy.evaluate(
                    currentGoal.goalId(), context.marketSnapshot(), legacyDecision, pauseAge);
            BotDecision defensive = riskRecoveryPolicy.defensiveDecision(
                    evaluation, legacyDecision, context.marketSnapshot());
            TacticalAssessment defensiveAssessment = defensive == null
                    ? null : tacticalAdapter.assess(defensive, tick);
            result = new RiskAssessment(
                    RiskAssessment.State.valueOf(evaluation.state().name()),
                    RiskAssessment.Cause.valueOf(evaluation.cause().name()),
                    evaluation.riskActive(), evaluation.defensiveRequired(),
                    evaluation.recoverySafe(), evaluation.resolved(), evaluation.fallbackActive(),
                    evaluation.stableTicks(), evaluation.pauseAgeTicks(), evaluation.stopDistance(),
                    evaluation.reasonCode(), defensiveAssessment);
        }
        lastRiskTick = tick;
        lastRiskAssessment = result;
        diagnostics.recordRiskEvaluation(tick);
        return result;
    }

    public synchronized void recordTacticalEvaluation(int tick) {
        diagnostics.recordTacticalEvaluation(tick);
    }

    public synchronized void recordExecutionResult(
            StockMainAction.model.strategy.StrategyExecutionResult result) {
        diagnostics.recordExecutionResult(result);
    }

    /** Goal progress is sampled from settled account state only. */
    public synchronized Optional<GoalProgress> onAfterSettlement(
            AccountSnapshot account, int tick) {
        Objects.requireNonNull(account, "account");
        if (currentGoal == null || currentGoal.isTerminal()) {
            return Optional.ofNullable(lastProgress);
        }
        lastProgress = goalPolicy.evaluateProgress(currentGoal, account);
        diagnostics.recordCurrentGoal(currentGoal);
        return Optional.of(lastProgress);
    }

    /** Returns a live Goal for the explicit actor-mode handoff. */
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

    /** Rehydrates a live Goal after returning from the compatibility route. */
    public synchronized void adoptCompatibilityGoal(
            AgentGoal goal, GoalProgress progress, List<AgentGoal> history, int boundaryTick) {
        if (!active) throw new IllegalStateException("GOAL_AWARE runtime is inactive");
        Objects.requireNonNull(goal, "goal");
        Objects.requireNonNull(progress, "progress");
        if (goal.state() != GoalState.ACTIVE && goal.state() != GoalState.PAUSED) {
            throw new IllegalArgumentException("only active or paused Goals can re-enter GOAL_AWARE");
        }
        coordinator.adoptActualGoal(goal, progress, boundaryTick);
        currentGoal = goal;
        lastProgress = progress;
        pendingCreate = null;
        nextGoalSequence = nextSequenceAfter(history, goal);
        goalHistory.clear();
        if (history != null) goalHistory.addAll(history);
        appendHistory(goal);
        lastGoalEvaluationTick = boundaryTick - 1;
        lastRecordedDecisionTick = boundaryTick - 1;
        lastRiskTick = -1;
        lastRiskAssessment = null;
        lastEvaluation = null;
        diagnostics.recordCurrentGoal(goal);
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

    public synchronized LaoWangGoalAwareDiagnosticsSnapshot diagnosticsSnapshot(int currentTick) {
        return diagnostics.snapshot(active, currentTick, diagnostics.mutationAuditSnapshot());
    }

    public synchronized GoalDecisionMutationAudit.Snapshot mutationAuditSnapshot() {
        return diagnostics.mutationAuditSnapshot();
    }

    private void appendHistory(AgentGoal goal) {
        if (goal == null) return;
        if (goalHistory.isEmpty()
                || !goalHistory.get(goalHistory.size() - 1).equals(goal)) {
            goalHistory.add(goal);
            while (goalHistory.size() > MAX_GOAL_HISTORY_ENTRIES) goalHistory.remove(0);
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

    public record Evaluation(
            LaoWangGoalDecisionCoordinator.Evaluation coordinatorEvaluation,
            MutationResult mutation,
            AgentGoal actualGoal,
            GoalProgress progress,
            CandidateFeasibility candidateFeasibility,
            TacticalAssessment tacticalAssessment,
            RiskAssessment riskAssessment) {
        public Evaluation {
            coordinatorEvaluation = Objects.requireNonNull(coordinatorEvaluation,
                    "coordinatorEvaluation");
            mutation = Objects.requireNonNull(mutation, "mutation");
            candidateFeasibility = Objects.requireNonNull(candidateFeasibility,
                    "candidateFeasibility");
            tacticalAssessment = Objects.requireNonNull(tacticalAssessment,
                    "tacticalAssessment");
            riskAssessment = Objects.requireNonNull(riskAssessment, "riskAssessment");
        }

        public GoalDecision decision() { return coordinatorEvaluation.decision(); }
    }

    public record Handoff(
            AgentGoal goal, GoalProgress progress, List<AgentGoal> history) {
        public Handoff {
            goal = Objects.requireNonNull(goal, "goal");
            progress = Objects.requireNonNull(progress, "progress");
            history = history == null ? List.of() : List.copyOf(history);
        }
    }
}
