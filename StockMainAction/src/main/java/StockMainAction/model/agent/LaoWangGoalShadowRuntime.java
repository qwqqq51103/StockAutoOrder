package StockMainAction.model.agent;

import StockMainAction.model.RestoreMutationGuard;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.LaoWangGoalDecisionCoordinator.CandidateFeasibility;
import StockMainAction.model.agent.policy.AgentGoalPolicy;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.strategy.LegacyBotDecisionTacticalAdapter;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.Objects;
import java.util.Optional;
import java.util.Collection;

/**
 * Actor-scoped GOAL_SHADOW runtime.  It consumes immutable boundaries and
 * emits diagnostics only; it has no execution, account, market, or matching
 * authority.
 */
public final class LaoWangGoalShadowRuntime {
    private final RestoreMutationGuard restoreMutationGuard = new RestoreMutationGuard();
    private final String actorId;
    private final String symbol;
    private final LaoWangBeliefGoalInterpreter interpreter;
    private final LaoWangGoalDecisionCoordinator coordinator;
    private final LaoWangGoalShadowDiagnostics diagnostics;
    private final StockMainAction.model.agent.policy.LaoWangGoalPolicyAdapter candidatePolicy;
    private final LegacyBotDecisionTacticalAdapter tacticalAdapter =
            new LegacyBotDecisionTacticalAdapter();
    private final RiskRecoveryPolicy riskRecoveryPolicy = new RiskRecoveryPolicy();

    private boolean active;
    private long reportedDuplicateGoalEvaluationCount;
    private LaoWangGoalDecisionCoordinator.Evaluation lastEvaluation;
    private GoalEvidenceState restoredEvidenceState;

    public LaoWangGoalShadowRuntime(String actorId, String symbol) {
        this.actorId = requireNonBlank(actorId, "actorId");
        this.symbol = requireNonBlank(symbol, "symbol");
        this.interpreter = new LaoWangBeliefGoalInterpreter();
        this.coordinator = new LaoWangGoalDecisionCoordinator(actorId, symbol, interpreter);
        this.diagnostics = new LaoWangGoalShadowDiagnostics(actorId);
        this.candidatePolicy = new StockMainAction.model.agent.policy.LaoWangGoalPolicyAdapter();
    }

    /** Applies only at the caller's tick boundary; transitions reset private state. */
    public synchronized void applyActiveMode(boolean selected) {
        if (active == selected) return;
        active = selected;
        coordinator.reset();
        riskRecoveryPolicy.reset(null);
        diagnostics.reset();
        reportedDuplicateGoalEvaluationCount = 0;
        lastEvaluation = null;
        restoredEvidenceState = null;
    }

    /**
     * Restore-only continuation seam for GOAL_SHADOW.  It rebuilds the
     * bounded coordinator window without evaluating a policy, consuming a
     * queue, or touching a production Goal.
     */
    public synchronized void restoreContinuationState(
            ShadowGoal restoredShadowGoal,
            ShadowGoal restoredTerminalGoal,
            GoalEvidenceState restoredEvidence,
            int restoredNextGoalSequence) {
        restoreMutationGuard.assertAllowed();
        Objects.requireNonNull(restoredEvidence, "restoredEvidence");
        coordinator.restoreContinuationState(restoredShadowGoal, restoredTerminalGoal,
                restoredEvidence, restoredNextGoalSequence);
        active = true;
        riskRecoveryPolicy.reset(null);
        diagnostics.reset();
        reportedDuplicateGoalEvaluationCount = 0;
        lastEvaluation = null;
        restoredEvidenceState = restoredEvidence;
    }

    public void bindRestoreMutationGuard(Runnable guard) { restoreMutationGuard.bind(guard); }

    public synchronized boolean active() { return active; }

    synchronized boolean isInactiveAndEmpty() {
        LaoWangGoalDecisionCoordinator.ContinuationState emptyCoordinator =
                new LaoWangGoalDecisionCoordinator(actorId, symbol)
                        .captureExactContinuationState();
        return !active && coordinator.captureExactContinuationState().equals(emptyCoordinator)
                && riskRecoveryPolicy.captureState().equals(new RiskRecoveryPolicy().captureState())
                && reportedDuplicateGoalEvaluationCount == 0
                && lastEvaluation == null && restoredEvidenceState == null
                && diagnosticsSnapshot().equals(GoalShadowDiagnosticsSnapshot.empty(actorId));
    }

    public synchronized Evaluation evaluate(
            AgentRuntimeContext context,
            BeliefView beliefView,
            AgentGoal actualGoal,
            BotDecision legacyDecision) {
        return evaluate(context, beliefView, actualGoal, legacyDecision, null);
    }

    /**
     * Evaluates shadow cognition with an owner-filtered diagnostic order cut.
     * The cut explains execution pressure only; it cannot block shadow Goal
     * formation and has no submission authority.
     */
    public synchronized Evaluation evaluate(
            AgentRuntimeContext context,
            BeliefView beliefView,
            AgentGoal actualGoal,
            BotDecision legacyDecision,
            Collection<OwnerOpenOrderDiagnostic> openOrders) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(beliefView, "beliefView");
        if (!active) {
            throw new IllegalStateException("GOAL_SHADOW runtime is inactive");
        }
        TacticalAssessment tactical = tacticalAdapter.assess(legacyDecision, context.tick());
        Optional<AgentGoalPolicy.GoalProposal> candidate = candidatePolicy.propose(context);
        CandidateFeasibility feasibility = candidateFeasibility(context, candidate);
        OpenOrderExecutionAssessment executionAssessment = OpenOrderExecutionAssessment.from(
                context, openOrders);
        RiskAssessment risk = assessRisk(context, legacyDecision);
        lastEvaluation = coordinator.evaluate(context, beliefView, candidate.orElse(null),
                feasibility, tactical, risk);

        long duplicateTotal = coordinator.duplicateGoalEvaluationCount();
        if (duplicateTotal > reportedDuplicateGoalEvaluationCount) {
            diagnostics.recordDuplicateGoalEvaluation(
                    duplicateTotal - reportedDuplicateGoalEvaluationCount);
            reportedDuplicateGoalEvaluationCount = duplicateTotal;
        }
        GoalDecision decision = lastEvaluation.decision();
        GoalDecisionAttribution attribution = GoalDecisionAttribution.classify(
                decision, feasibility);
        diagnostics.record(new GoalShadowTrace(
                context.tick(), actualGoal, lastEvaluation.shadowGoal(),
                decision.assessment(), decision, decision.tacticalSignal(), tactical, risk,
                context.settledHoldings(), feasibility, attribution, executionAssessment),
                lastEvaluation, openOrders);
        restoredEvidenceState = null;
        return new Evaluation(lastEvaluation, tactical, risk, feasibility, executionAssessment);
    }

    public synchronized GoalShadowDiagnosticsSnapshot diagnosticsSnapshot() {
        if (lastEvaluation == null) {
            return diagnostics.snapshot(active, coordinator.currentShadowGoal(),
                    coordinator.lastTerminalGoal(), restoredEvidenceState == null
                            ? GoalEvidenceState.empty(actorId) : restoredEvidenceState);
        }
        return diagnostics.snapshot(active, coordinator.currentShadowGoal(),
                coordinator.lastTerminalGoal(), lastEvaluation.evidenceState());
    }

    public synchronized ShadowGoal currentShadowGoal() {
        return coordinator.currentShadowGoal();
    }

    public synchronized ShadowGoal lastTerminalGoal() {
        return coordinator.lastTerminalGoal();
    }

    private RiskAssessment assessRisk(AgentRuntimeContext context, BotDecision decision) {
        ShadowGoal goal = coordinator.currentShadowGoal();
        if (goal == null || goal.state().terminal()) return normalRisk();
        int pauseAge = goal.state() == ShadowGoalState.PAUSED
                ? Math.max(0, context.tick() - goal.pausedSinceTick()) : 0;
        RiskRecoveryPolicy.Evaluation evaluation = riskRecoveryPolicy.evaluate(
                goal.goalId(), context.marketSnapshot(), decision, pauseAge);
        BotDecision defensive = riskRecoveryPolicy.defensiveDecision(
                evaluation, decision, context.marketSnapshot());
        TacticalAssessment defensiveAssessment = defensive == null
                ? null : tacticalAdapter.assess(defensive, context.tick());
        return new RiskAssessment(
                RiskAssessment.State.valueOf(evaluation.state().name()),
                RiskAssessment.Cause.valueOf(evaluation.cause().name()),
                evaluation.riskActive(), evaluation.defensiveRequired(),
                evaluation.recoverySafe(), evaluation.resolved(), evaluation.fallbackActive(),
                evaluation.stableTicks(), evaluation.pauseAgeTicks(), evaluation.stopDistance(),
                evaluation.reasonCode(), defensiveAssessment);
    }

    private CandidateFeasibility candidateFeasibility(
            AgentRuntimeContext context, Optional<AgentGoalPolicy.GoalProposal> candidate) {
        if (candidate.isEmpty()) return CandidateFeasibility.NO_ACCOUNT_CANDIDATE;
        double price = context.marketSnapshot().price();
        if (!Double.isFinite(price) || price <= 0.0) return CandidateFeasibility.INVALID_MARKET;
        AccountSnapshot account = context.accountSnapshot();
        if (candidate.get().goalType() == GoalType.BUILD_POSITION) {
            double minimumCents = Math.ceil(price * 100.0);
            if (account.availableCashCents() <= 0 || account.availableCashCents() < minimumCents) {
                return CandidateFeasibility.NO_CASH_CAPACITY;
            }
        } else if (account.availableStocks() <= 0) {
            return CandidateFeasibility.NO_SETTLED_SHARES;
        }
        return CandidateFeasibility.ELIGIBLE;
    }

    private RiskAssessment normalRisk() {
        return new RiskAssessment(RiskAssessment.State.NORMAL, RiskAssessment.Cause.NONE,
                false, false, true, true, false, 0, 0, 0.0,
                "NO_ACTIVE_SHADOW_GOAL", null);
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }

    public record Evaluation(
            LaoWangGoalDecisionCoordinator.Evaluation coordinatorEvaluation,
            TacticalAssessment tacticalAssessment,
            RiskAssessment riskAssessment,
            CandidateFeasibility candidateFeasibility,
            OpenOrderExecutionAssessment openOrderExecutionAssessment) {
        public Evaluation(
                LaoWangGoalDecisionCoordinator.Evaluation coordinatorEvaluation,
                TacticalAssessment tacticalAssessment,
                RiskAssessment riskAssessment,
                CandidateFeasibility candidateFeasibility) {
            this(coordinatorEvaluation, tacticalAssessment, riskAssessment,
                    candidateFeasibility, OpenOrderExecutionAssessment.empty());
        }

        public Evaluation {
            coordinatorEvaluation = Objects.requireNonNull(coordinatorEvaluation,
                    "coordinatorEvaluation");
            tacticalAssessment = Objects.requireNonNull(tacticalAssessment, "tacticalAssessment");
            candidateFeasibility = Objects.requireNonNull(candidateFeasibility,
                    "candidateFeasibility");
            openOrderExecutionAssessment = Objects.requireNonNull(
                    openOrderExecutionAssessment, "openOrderExecutionAssessment");
        }

        public GoalDecision decision() { return coordinatorEvaluation.decision(); }
        public ShadowGoal shadowGoal() { return coordinatorEvaluation.shadowGoal(); }
    }
}
