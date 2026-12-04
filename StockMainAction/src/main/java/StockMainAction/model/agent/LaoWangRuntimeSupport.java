package StockMainAction.model.agent;

import StockMainAction.model.RestoreMutationGuard;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.NamedAgentRuntime.Support.DecisionEvidence;
import StockMainAction.model.agent.NamedAgentRuntime.Support.ExecutionEvidence;
import StockMainAction.model.agent.NamedAgentRuntime.Support.GateDecisionEvidence;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.StrategyExecutionResult;
import StockMainAction.model.strategy.TacticalAssessment;
import StockMainAction.model.agent.policy.RiskAssessment;
import java.util.Collection;
import java.util.Objects;

/**
 * Minimal actor-scoped evidence sink for Lao Wang's candidate route.
 *
 * <p>This is validation evidence only. It does not expose private state to the
 * public UI, does not create a cadence/risk policy, and never draws randomness
 * or mutates market/account truth.</p>
 */
public final class LaoWangRuntimeSupport
        implements NamedAgentRuntime.Support, RetailRuntimeSupport {
    private final RestoreMutationGuard restoreMutationGuard = new RestoreMutationGuard();
    private final String actorAgentId;
    private boolean aggressiveOpportunity;
    private long sourceEvaluations;
    private long gateBlocks;
    private long executionAttempts;
    private long acceptedExecutions;
    private long rejectedExecutions;
    private long holdDecisions;
    private long waitDecisions;
    private long allowedDecisions;
    private long riskOverrideDecisions;
    private DecisionTrace lastDecision;
    private ExecutionTrace lastExecution;
    private AccountObservation lastAccountObservation;
    private OpenOrderObservation lastOpenOrderObservation;
    private GoalProgress lastGoalProgress;
    private int lastSourceEvaluationTick = -1;

    public LaoWangRuntimeSupport(String actorAgentId) {
        this.actorAgentId = requireNonBlank(actorAgentId, "actorAgentId");
    }

    @Override
    public synchronized void onRetailRuntimeExtension(RetailRuntimeExtension extension) {
        aggressiveOpportunity = Objects.requireNonNull(
                extension, "extension").aggressiveOpportunity();
    }

    @Override
    public synchronized void onGateDecision(GateDecisionEvidence evidence) {
        if (evidence != null && !evidence.sourceEligible()) gateBlocks++;
    }

    /** Records the stateful source evaluation before the existing execution gate. */
    public synchronized void recordSourceEvaluation(
            int tick, TacticalAssessment tacticalAssessment) {
        if (tick < 0 || tacticalAssessment == null) return;
        if (lastSourceEvaluationTick == tick) return;
        sourceEvaluations++;
        lastSourceEvaluationTick = tick;
    }

    @Override
    public synchronized void onDecision(DecisionEvidence evidence) {
        if (evidence == null) return;
        switch (evidence.proposal().disposition()) {
            case HOLD -> holdDecisions++;
            case WAIT -> waitDecisions++;
            case ALLOWED -> allowedDecisions++;
            case RISK_OVERRIDE -> riskOverrideDecisions++;
            case BLOCKED_BY_GOAL -> { }
        }
        lastDecision = new DecisionTrace(
                evidence.runtimeContext().tick(),
                evidence.goal(),
                evidence.tacticalAssessment(),
                evidence.riskAssessment(),
                evidence.proposal(),
                evidence.sourceEvaluated(),
                evidence.goalAwarePath());
    }

    @Override
    public synchronized void onExecution(ExecutionEvidence evidence) {
        if (evidence == null) return;
        executionAttempts++;
        if (evidence.result().accepted()) acceptedExecutions++;
        else rejectedExecutions++;
        lastExecution = new ExecutionTrace(
                evidence.tick(), evidence.intent(), evidence.result(), evidence.goal());
    }

    @Override
    public synchronized void onGoalProgress(AgentGoal goal, GoalProgress progress, int tick) {
        lastGoalProgress = progress;
    }

    @Override
    public synchronized void onAccountObservation(
            int tick, double price, AccountSnapshot account) {
        if (!Double.isFinite(price)) return;
        lastAccountObservation = new AccountObservation(tick, price, account);
    }

    @Override
    public synchronized void onOpenOrderIds(Collection<String> openOrderIds, int tick) {
        lastOpenOrderObservation = new OpenOrderObservation(
                tick, openOrderIds == null ? 0 : openOrderIds.size());
    }

    @Override
    public synchronized String noActiveGoalReason() {
        return "Lao Wang candidate has no active Goal";
    }

    public synchronized Snapshot snapshot() {
        return new Snapshot(
                actorAgentId,
                aggressiveOpportunity,
                sourceEvaluations,
                gateBlocks,
                executionAttempts,
                acceptedExecutions,
                rejectedExecutions,
                holdDecisions,
                waitDecisions,
                allowedDecisions,
                riskOverrideDecisions,
                lastDecision,
                lastExecution,
                lastAccountObservation,
                lastOpenOrderObservation,
                lastGoalProgress);
    }

    public synchronized ContinuationState captureContinuationState() {
        return new ContinuationState(ContinuationState.CURRENT_VERSION,
                snapshot(), lastSourceEvaluationTick);
    }

    public synchronized void restoreContinuationState(ContinuationState restored) {
        restoreMutationGuard.assertAllowed();
        validateContinuationState(restored, Long.MAX_VALUE);
        Snapshot state = restored.snapshot();
        aggressiveOpportunity = state.aggressiveOpportunity();
        sourceEvaluations = state.sourceEvaluations();
        gateBlocks = state.gateBlocks();
        executionAttempts = state.executionAttempts();
        acceptedExecutions = state.acceptedExecutions();
        rejectedExecutions = state.rejectedExecutions();
        holdDecisions = state.holdDecisions();
        waitDecisions = state.waitDecisions();
        allowedDecisions = state.allowedDecisions();
        riskOverrideDecisions = state.riskOverrideDecisions();
        lastDecision = state.lastDecision();
        lastExecution = state.lastExecution();
        lastAccountObservation = state.lastAccountObservation();
        lastOpenOrderObservation = state.lastOpenOrderObservation();
        lastGoalProgress = state.lastGoalProgress();
        lastSourceEvaluationTick = restored.lastSourceEvaluationTick();
    }

    public void bindRestoreMutationGuard(Runnable guard) { restoreMutationGuard.bind(guard); }

    public synchronized void validateContinuationState(
            ContinuationState restored, long simulationTick) {
        Objects.requireNonNull(restored, "restored");
        Snapshot state = restored.snapshot();
        if (simulationTick < 0 || !actorAgentId.equals(state.actorAgentId())
                || restored.lastSourceEvaluationTick() > simulationTick
                || state.lastDecision() != null && state.lastDecision().tick() > simulationTick
                || state.lastExecution() != null && state.lastExecution().tick() > simulationTick
                || state.lastAccountObservation() != null
                        && state.lastAccountObservation().tick() > simulationTick
                || state.lastOpenOrderObservation() != null
                        && state.lastOpenOrderObservation().tick() > simulationTick) {
            throw new IllegalArgumentException("invalid Lao Wang support continuation state");
        }
    }

    public static Snapshot empty(String actorAgentId) {
        return new Snapshot(
                actorAgentId, false, 0, 0, 0, 0, 0, 0, 0, 0, 0,
                null, null, null, null, null);
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).trim();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }

    public record DecisionTrace(
            int tick,
            AgentGoal goal,
            TacticalAssessment tacticalAssessment,
            RiskAssessment riskAssessment,
            ExecutionProposal proposal,
            boolean sourceEvaluated,
            boolean goalAwarePath) {
        public DecisionTrace {
            if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
            proposal = Objects.requireNonNull(proposal, "proposal");
        }
    }

    public record ExecutionTrace(
            int tick, OrderIntent intent, StrategyExecutionResult result, AgentGoal goal) {
        public ExecutionTrace {
            if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
            intent = Objects.requireNonNull(intent, "intent");
            result = Objects.requireNonNull(result, "result");
        }
    }

    public record AccountObservation(int tick, double price, AccountSnapshot account) {
        public AccountObservation {
            if (tick < 0 || !Double.isFinite(price)) {
                throw new IllegalArgumentException("invalid account observation");
            }
            account = Objects.requireNonNull(account, "account");
        }
    }

    public record OpenOrderObservation(int tick, int orderCount) {
        public OpenOrderObservation {
            if (tick < 0 || orderCount < 0) {
                throw new IllegalArgumentException("invalid open-order observation");
            }
        }
    }

    public record Snapshot(
            String actorAgentId,
            boolean aggressiveOpportunity,
            long sourceEvaluations,
            long gateBlocks,
            long executionAttempts,
            long acceptedExecutions,
            long rejectedExecutions,
            long holdDecisions,
            long waitDecisions,
            long allowedDecisions,
            long riskOverrideDecisions,
            DecisionTrace lastDecision,
            ExecutionTrace lastExecution,
            AccountObservation lastAccountObservation,
            OpenOrderObservation lastOpenOrderObservation,
            GoalProgress lastGoalProgress) {
        public Snapshot {
            actorAgentId = requireNonBlank(actorAgentId, "actorAgentId");
            if (sourceEvaluations < 0 || gateBlocks < 0 || executionAttempts < 0
                    || acceptedExecutions < 0 || rejectedExecutions < 0
                    || holdDecisions < 0 || waitDecisions < 0 || allowedDecisions < 0
                    || riskOverrideDecisions < 0) {
                throw new IllegalArgumentException("diagnostic counters must not be negative");
            }
        }
    }

    public record ContinuationState(
            int version, Snapshot snapshot, int lastSourceEvaluationTick) {
        public static final int CURRENT_VERSION = 1;

        public ContinuationState {
            snapshot = Objects.requireNonNull(snapshot, "snapshot");
            if (version != CURRENT_VERSION || lastSourceEvaluationTick < -1) {
                throw new IllegalArgumentException("invalid Lao Wang support continuation");
            }
        }
    }
}
