package StockMainAction.model;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.AgentRuntimeContext;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.agent.NamedAgentRuntime;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.StrategyExecutionResult;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.Collection;
import java.util.Objects;

/**
 * Shared actor-scoped institutional evidence and cadence boundary.
 *
 * <p>This class owns no account, order book or matching state. It records the
 * canonical trace needed by candidate validation while keeping Goal/Tactical/
 * Risk details outside the production UI.</p>
 */
public class InstitutionalRuntimeSupport implements NamedAgentRuntime.Support {
    private final String actorAgentId;
    private final InstitutionalLegacyCadenceAdapter cadence;
    private final String actorLabel;
    private GateTrace lastGate;
    private DecisionTrace lastDecision;
    private ExecutionTrace lastExecution;
    private long sourceEvaluations;
    private long gateBlocks;
    private long executionAttempts;
    private long acceptedExecutions;
    private long rejectedExecutions;
    private AccountObservation lastAccountObservation;
    private OpenOrderObservation lastOpenOrderObservation;
    private GoalProgress lastGoalProgress;

    public InstitutionalRuntimeSupport(
            String actorAgentId,
            InstitutionalLegacyCadenceAdapter cadence,
            String actorLabel) {
        this.actorAgentId = requireNonBlank(actorAgentId, "actorAgentId");
        this.cadence = Objects.requireNonNull(cadence, "cadence");
        this.actorLabel = requireNonBlank(actorLabel, "actorLabel");
    }

    @Override
    public synchronized SourceEvaluationGate beforeSourceEvaluation(
            AgentRuntimeContext context, AgentGoal goal) {
        InstitutionalLegacyCadenceAdapter.Gate gate = cadence.beforeSourceEvaluation();
        lastGate = new GateTrace(context.tick(), gate);
        if (!gate.sourceAllowed()) gateBlocks++;
        return new SourceEvaluationGate(
                true, gate.sourceAllowed(), gate.reasonCode(), gate.reasonCode());
    }

    @Override
    public synchronized void recordSourceEvaluation(AgentRuntimeContext context, AgentGoal goal) {
        sourceEvaluations++;
    }

    @Override
    public synchronized void onInstitutionalGateDecision(
            InstitutionalGateDecisionEvidence evidence) {
        if (evidence != null && !evidence.sourceEligible()) gateBlocks++;
    }

    @Override
    public synchronized void onInstitutionalDecision(InstitutionalDecisionEvidence evidence) {
        if (evidence == null) return;
        lastDecision = new DecisionTrace(
                evidence.runtimeContext().tick(), evidence.goal(), evidence.tacticalAssessment(),
                evidence.riskAssessment(), evidence.proposal(), evidence.sourceEvaluated());
    }

    @Override
    public synchronized void onInstitutionalExecution(InstitutionalExecutionEvidence evidence) {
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
    public synchronized void onAccountObservation(int tick, double price, AccountSnapshot account) {
        lastAccountObservation = new AccountObservation(tick, price, account);
    }

    @Override
    public synchronized void onOpenOrderIds(Collection<String> openOrderIds, int tick) {
        lastOpenOrderObservation = new OpenOrderObservation(
                tick, openOrderIds == null ? 0 : openOrderIds.size());
    }

    @Override
    public synchronized boolean cadenceEnabled() {
        return true;
    }

    @Override
    public synchronized String noActiveGoalReason() {
        return actorLabel + " candidate has no active Goal";
    }

    @Override
    public synchronized void resetCadence() {
        // Cadence belongs to the actor and must not be reset by a generic
        // retail or Kevin cadence operation.
    }

    public synchronized Snapshot snapshot() {
        return new Snapshot(actorAgentId, sourceEvaluations, gateBlocks,
                executionAttempts, acceptedExecutions, rejectedExecutions,
                lastGate, lastDecision, lastExecution, lastAccountObservation,
                lastOpenOrderObservation, lastGoalProgress);
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).trim();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }

    public record GateTrace(int tick, InstitutionalLegacyCadenceAdapter.Gate gate) {
        public GateTrace {
            if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
            gate = Objects.requireNonNull(gate, "gate");
        }
    }

    public record DecisionTrace(
            int tick,
            AgentGoal goal,
            TacticalAssessment tacticalAssessment,
            StockMainAction.model.agent.policy.RiskAssessment riskAssessment,
            ExecutionProposal proposal,
            boolean sourceEvaluated) {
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
            long sourceEvaluations,
            long gateBlocks,
            long executionAttempts,
            long acceptedExecutions,
            long rejectedExecutions,
            GateTrace lastGate,
            DecisionTrace lastDecision,
            ExecutionTrace lastExecution,
            AccountObservation lastAccountObservation,
            OpenOrderObservation lastOpenOrderObservation,
            GoalProgress lastGoalProgress) {
        public Snapshot {
            actorAgentId = requireNonBlank(actorAgentId, "actorAgentId");
            if (sourceEvaluations < 0 || gateBlocks < 0 || executionAttempts < 0
                    || acceptedExecutions < 0 || rejectedExecutions < 0) {
                throw new IllegalArgumentException("diagnostic counters must not be negative");
            }
        }
    }
}
