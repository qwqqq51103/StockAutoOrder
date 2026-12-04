package StockMainAction.model.agent;

import StockMainAction.model.CareerKevinCadenceSupportOwnerSnapshot;
import StockMainAction.model.RestoreMutationGuard;
import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.policy.KevinTacticalPolicyAdapter;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.agent.NamedAgentRuntime.Support.DecisionEvidence;
import StockMainAction.model.agent.NamedAgentRuntime.Support.ExecutionEvidence;
import StockMainAction.model.agent.NamedAgentRuntime.Support.GateDecisionEvidence;
import StockMainAction.model.agent.NamedAgentRuntime.Support.SourceEvaluationGate;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.LegacyBotDecisionTacticalAdapter;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.Collection;
import java.util.Optional;

/**
 * Kevin-only runtime support.
 *
 * <p>This class keeps Kevin's frozen cadence and diagnostics evidence outside
 * {@link NamedAgentRuntime}. It is an actor adapter, not a second domain truth
 * source: all values are observations of the existing runtime, order and
 * settlement paths.</p>
 */
public final class KevinRuntimeSupport
        implements NamedAgentRuntime.Support, RetailRuntimeSupport {
    private final KevinCadencePolicy cadencePolicy;
    private final KevinGoalDiagnostics diagnostics = new KevinGoalDiagnostics();
    private final KevinTacticalPolicyAdapter tacticalPolicy;
    private final LegacyBotDecisionTacticalAdapter tacticalAdapter =
            new LegacyBotDecisionTacticalAdapter();
    private final RestoreMutationGuard restoreMutationGuard = new RestoreMutationGuard();
    private boolean aggressiveOpportunity;

    private ExecutionProposal lastCadenceProposal;
    private KevinCadencePolicy.Evaluation lastCadenceGate;
    private int lastCadenceProposalTick = -1;

    public KevinRuntimeSupport() {
        this(new KevinCadencePolicy(), null);
    }

    public KevinRuntimeSupport(KevinCadencePolicy cadencePolicy) {
        this(cadencePolicy, null);
    }

    public KevinRuntimeSupport(
            KevinCadencePolicy cadencePolicy,
            KevinTacticalPolicyAdapter tacticalPolicy) {
        this.cadencePolicy = java.util.Objects.requireNonNull(cadencePolicy, "cadencePolicy");
        this.tacticalPolicy = tacticalPolicy;
    }

    public void bindCareerOwnerRestoreMutationGuard(Runnable ownerGuard) {
        restoreMutationGuard.bind(ownerGuard);
    }

    @Override
    public synchronized void onRetailRuntimeExtension(RetailRuntimeExtension extension) {
        aggressiveOpportunity = java.util.Objects.requireNonNull(
                extension, "extension").aggressiveOpportunity();
    }

    @Override
    public synchronized SourceEvaluationGate beforeSourceEvaluation(
            AgentRuntimeContext context, AgentGoal goal) {
        if (!cadencePolicy.enabled()) {
            lastCadenceGate = null;
            return SourceEvaluationGate.disabled();
        }
        KevinCadencePolicy.Evaluation evaluation = cadencePolicy.beforeSourceEvaluation(
                context.marketSnapshot(), goal.goalId(), goal.state() == GoalState.PAUSED);
        lastCadenceGate = evaluation;
        String reason = switch (evaluation.gate()) {
            case TRADE_COOLDOWN -> "Kevin normal trade cooldown 尚未結束";
            case TACTICAL_RECHECK_DELAY -> "Kevin tactical re-check 尚未到期";
            default -> evaluation.reasonCode();
        };
        return new SourceEvaluationGate(
                true, evaluation.sourceAllowed(), reason, evaluation.reasonCode());
    }

    @Override
    public synchronized void recordSourceEvaluation(
            AgentRuntimeContext context, AgentGoal goal) {
        cadencePolicy.recordSourceEvaluation(context.tick(), goal.goalId());
    }

    @Override
    public synchronized void onGateDecision(GateDecisionEvidence evidence) {
        KevinActionabilityTrace actionability = KevinActionabilityTrace.preStrategy(
                evidence.context().tick(), Optional.ofNullable(evidence.goal()),
                evidence.progress(), evidence.context().accountSnapshot(),
                evidence.context().marketSnapshot(), evidence.proposal());
        diagnostics.recordDecision(
                evidence.context().tick(), Optional.ofNullable(evidence.goal()),
                evidence.proposal(), false, actionability);

        KevinCadencePolicy.Evaluation gate = matchingGate(evidence.context(), evidence.goal());
        if (evidence.goalAwarePath() && cadencePolicy.enabled() && gate != null
                && !gate.sourceAllowed()) {
            diagnostics.recordCadence(cadencePolicy.trace(
                    gate, evidence.proposal(), false, "NOT_ATTEMPTED"));
            lastCadenceProposal = null;
            lastCadenceGate = gate;
            lastCadenceProposalTick = evidence.context().tick();
        } else if (!evidence.goalAwarePath() || gate == null) {
            lastCadenceProposal = null;
            lastCadenceProposalTick = -1;
        }

        if (evidence.goalAwarePath()) {
            recordReentry(
                    evidence.context(), evidence.goal(), evidence.sourceEligible(), false,
                    evidence.executionAllowed(), evidence.proposal(), actionability, gate,
                    0, 0);
        }
    }

    @Override
    public synchronized void onDecision(DecisionEvidence evidence) {
        TacticalAssessment tactical = evidence.tacticalAssessment();
        BotDecision sourceDecision = sourceDecisionFor(
                evidence.runtimeContext().tick(), tactical);
        KevinActionabilityTrace actionability = tactical == null
                ? null
                : KevinActionabilityTrace.from(
                        evidence.executionContext(), sourceDecision, tactical,
                        evidence.riskAssessment(), evidence.proposal());

        if (evidence.goalAwarePath() && cadencePolicy.enabled()) {
            KevinCadencePolicy.Evaluation gate = matchingGate(
                    evidence.runtimeContext(), evidence.goal());
            cadencePolicy.recordProposal(
                    evidence.runtimeContext().tick(), evidence.goal().goalId(),
                    evidence.proposal(), actionability);
            lastCadenceProposal = evidence.proposal();
            lastCadenceGate = gate;
            lastCadenceProposalTick = evidence.runtimeContext().tick();
            if (gate != null) {
                diagnostics.recordCadence(cadencePolicy.trace(
                        gate, evidence.proposal(), true,
                        evidence.proposal().intents().isEmpty() ? "NO_INTENT" : "PENDING"));
            }
        }

        diagnostics.recordDecision(
                evidence.runtimeContext().tick(), Optional.of(evidence.goal()),
                evidence.proposal(), evidence.sourceEvaluated(), actionability);
        if (evidence.goalAwarePath()) {
            recordReentry(
                    evidence.runtimeContext(), evidence.goal(), true,
                    evidence.sourceEvaluated(), evidence.executionAllowed(),
                    evidence.proposal(), actionability,
                    evidence.goalAwarePath() && cadencePolicy.enabled()
                            ? matchingGate(evidence.runtimeContext(), evidence.goal()) : null,
                    evidence.sourceSuggestedCooldownTicks(),
                    evidence.sourceCommittedCooldownUntilTick());
        }

        if (evidence.riskAssessment() != null) {
            diagnostics.recordRiskEvaluation(
                    evidence.runtimeContext().tick(), evidence.goal().goalId(),
                    evidence.riskAssessment(), evidence.runtimeContext().marketSnapshot());
        } else if (evidence.proposal().disposition()
                == ExecutionProposal.Disposition.RISK_OVERRIDE) {
            diagnostics.recordRiskEvaluation(
                    evidence.runtimeContext().tick(), evidence.goal().goalId(),
                    evidence.proposal().reasonCode(), false, false);
        }
    }

    @Override
    public synchronized void onRiskEvaluation(
            AgentRuntimeContext context, AgentGoal goal, RiskAssessment assessment) {
        diagnostics.recordRiskEvaluation(
                context.tick(), goal.goalId(), assessment, context.marketSnapshot());
    }

    @Override
    public synchronized void onRiskPauseCause(
            AgentRuntimeContext context, AgentGoal goal, String reasonCode) {
        diagnostics.recordRiskPauseCause(context.tick(), goal.goalId(), reasonCode);
    }

    @Override
    public synchronized void onPauseCondition(AgentRuntimeContext context, boolean resolved) {
        diagnostics.recordPauseCondition(context.tick(), resolved);
    }

    @Override
    public synchronized void onGoalTransition(AgentGoal previous, AgentGoal next) {
        diagnostics.recordGoalTransition(previous, next);
    }

    @Override
    public synchronized void onGoalProgress(AgentGoal goal, GoalProgress progress, int tick) {
        diagnostics.recordGoalProgress(goal, progress, tick);
    }

    @Override
    public synchronized void onExecution(ExecutionEvidence evidence) {
        diagnostics.recordExecution(evidence.intent(), evidence.result(), evidence.tick());
        if (!evidence.cadenceActive() || evidence.intent() == null || evidence.goal() == null
                || lastCadenceProposalTick != evidence.tick() || lastCadenceProposal == null) {
            return;
        }
        if (lastCadenceProposal.disposition() == ExecutionProposal.Disposition.ALLOWED) {
            if (evidence.result() != null && evidence.result().accepted()) {
                cadencePolicy.recordAccepted(
                        evidence.tick(), evidence.goal().goalId(),
                        evidence.sourceSuggestedCooldownTicks());
            } else {
                cadencePolicy.recordNoOpOrRejected(evidence.tick(), evidence.goal().goalId());
            }
        } else if (lastCadenceProposal.disposition()
                == ExecutionProposal.Disposition.RISK_OVERRIDE) {
            cadencePolicy.recordRiskOutcome(evidence.tick(), evidence.goal().goalId());
        }
        if (lastCadenceGate != null) {
            diagnostics.recordCadence(cadencePolicy.trace(
                    lastCadenceGate, lastCadenceProposal, true,
                    evidence.result() != null && evidence.result().accepted()
                            ? "ACCEPTED" : "REJECTED"));
            diagnostics.recordReentryCadenceState(
                    evidence.tick(), evidence.goal().goalId(),
                    cadencePolicy.recheckNotBeforeTick(),
                    cadencePolicy.tradeCooldownUntilTick(),
                    cadencePolicy.rejectionBackoffUntilTick(),
                    evidence.sourceSuggestedCooldownTicks());
        }
    }

    @Override
    public synchronized void onCommittedTransaction(
            Transaction transaction, TransactionAttribution attribution, int tick) {
        diagnostics.recordCommittedTransaction(transaction, attribution, tick);
    }

    @Override
    public synchronized void onAccountObservation(
            int tick, double price, AccountSnapshot account) {
        diagnostics.recordAccountObservation(tick, price, account);
    }

    @Override
    public synchronized void onOpenOrderIds(Collection<String> openOrderIds, int tick) {
        diagnostics.recordOpenOrderIds(openOrderIds, tick);
    }

    @Override
    public synchronized void onGoalEndState(
            AgentGoal goal, GoalProgress progress, int tick) {
        diagnostics.recordEndState(goal, progress, tick);
    }

    @Override
    public synchronized String executionGateClosedReason() {
        return "Kevin execution gate is closed";
    }

    @Override
    public synchronized String noActiveGoalReason() {
        return "Kevin has no active Goal";
    }

    @Override
    public synchronized boolean cadenceEnabled() {
        return cadencePolicy.enabled();
    }

    @Override
    public synchronized boolean allowsNormalOpportunity(
            MarketSnapshot snapshot, AgentGoal goal) {
        if (!cadencePolicy.enabled()) return true;
        return cadencePolicy.allowsNormalOpportunity(snapshot.tick(), goal.goalId());
    }

    @Override
    public synchronized void resetCadence() {
        cadencePolicy.reset();
        lastCadenceProposal = null;
        lastCadenceGate = null;
        lastCadenceProposalTick = -1;
    }

    public synchronized void configureCadence(KevinCadenceProfile profile) {
        cadencePolicy.configure(profile);
        lastCadenceProposal = null;
        lastCadenceGate = null;
        lastCadenceProposalTick = -1;
    }

    public synchronized KevinCadenceProfile cadenceProfile() {
        return cadencePolicy.profile();
    }

    synchronized CareerCaptureState captureCareerKevinCadenceSupportState() {
        CareerKevinCadenceSupportOwnerSnapshot.ProposalState proposal =
                copyProposal(lastCadenceProposal);
        CareerKevinCadenceSupportOwnerSnapshot.EvaluationState gate = copyEvaluation(
                lastCadenceGate);
        return new CareerCaptureState(cadencePolicy.captureCareerKevinCadencePolicyState(),
                new CareerKevinCadenceSupportOwnerSnapshot.SupportState(
                        aggressiveOpportunity, proposal, gate, lastCadenceProposalTick));
    }

    synchronized void restoreCareerKevinCadenceSupportState(
            CareerKevinCadenceSupportOwnerSnapshot.CadencePolicyState cadenceState,
            CareerKevinCadenceSupportOwnerSnapshot.SupportState supportState) {
        restoreMutationGuard.assertAllowed();
        cadencePolicy.restoreCareerCadencePolicyState(cadenceState);
        aggressiveOpportunity = supportState.aggressiveOpportunity();
        lastCadenceProposal = restoreProposal(supportState.lastCadenceProposal());
        lastCadenceGate = restoreEvaluation(supportState.lastCadenceGate());
        lastCadenceProposalTick = supportState.lastCadenceProposalTick();
    }

    private static ExecutionProposal restoreProposal(
            CareerKevinCadenceSupportOwnerSnapshot.ProposalState restored) {
        if (restored == null) return null;
        java.util.List<StockMainAction.model.strategy.OrderIntent> intents = restored.intents()
                .stream().map(intent -> new StockMainAction.model.strategy.OrderIntent(
                        intent.side(), intent.type(), intent.quantity(), intent.price(),
                        intent.reason())).toList();
        return new ExecutionProposal(intents, restored.disposition(), restored.reason(),
                restored.sourceAction(), restored.urgency(), restored.style(),
                restored.reasonCode());
    }

    private static KevinCadencePolicy.Evaluation restoreEvaluation(
            CareerKevinCadenceSupportOwnerSnapshot.EvaluationState restored) {
        return restored == null ? null : new KevinCadencePolicy.Evaluation(
                restored.gate(), restored.sourceAllowed(), restored.riskOwned(), restored.tick(),
                restored.goalId(), restored.recheckNotBeforeTick(),
                restored.tradeCooldownUntilTick(), restored.rejectionBackoffUntilTick(),
                restored.fingerprintClass(), restored.fingerprintHash(), restored.reasonCode());
    }

    private static CareerKevinCadenceSupportOwnerSnapshot.ProposalState copyProposal(
            ExecutionProposal value) {
        if (value == null) return null;
        return new CareerKevinCadenceSupportOwnerSnapshot.ProposalState(
                value.intents().stream().map(intent ->
                        new CareerKevinCadenceSupportOwnerSnapshot.OrderIntentState(
                                intent.side(), intent.type(), intent.quantity(), intent.price(),
                                intent.reason())).toList(),
                value.disposition(), value.reason(), value.sourceAction(), value.urgency(),
                value.style(), value.reasonCode());
    }

    private static CareerKevinCadenceSupportOwnerSnapshot.EvaluationState copyEvaluation(
            KevinCadencePolicy.Evaluation value) {
        if (value == null) return null;
        return new CareerKevinCadenceSupportOwnerSnapshot.EvaluationState(
                value.gate(), value.sourceAllowed(), value.riskOwned(), value.tick(),
                value.goalId(), value.recheckNotBeforeTick(), value.tradeCooldownUntilTick(),
                value.rejectionBackoffUntilTick(), value.fingerprintClass(),
                value.fingerprintHash(), value.reasonCode());
    }

    record CareerCaptureState(
            CareerKevinCadenceSupportOwnerSnapshot.CadencePolicyState cadencePolicyState,
            CareerKevinCadenceSupportOwnerSnapshot.SupportState supportState) { }

    public synchronized KevinGoalDiagnosticsSnapshot diagnosticsSnapshot(int goalHistorySize) {
        return diagnostics.snapshot(goalHistorySize);
    }

    private KevinCadencePolicy.Evaluation matchingGate(
            AgentRuntimeContext context, AgentGoal goal) {
        if (lastCadenceGate == null || goal == null
                || lastCadenceGate.tick() != context.tick()
                || !lastCadenceGate.goalId().equals(goal.goalId())) {
            return null;
        }
        return lastCadenceGate;
    }

    private void recordReentry(
            AgentRuntimeContext context,
            AgentGoal goal,
            boolean sourceEligible,
            boolean sourceEvaluated,
            boolean executionAllowed,
            ExecutionProposal proposal,
            KevinActionabilityTrace actionability,
            KevinCadencePolicy.Evaluation cadenceEvaluation,
            int sourceSuggestedCooldownTicks,
            int sourceCommittedCooldownUntilTick) {
        diagnostics.recordReentryAttribution(KevinReentryAttributionTrace.from(
                context.tick(), goal, sourceEligible, executionAllowed,
                context.openOrderSummary().pendingBuyShares(), aggressiveOpportunity,
                cadenceEvaluation,
                cadencePolicy.recheckNotBeforeTick(), cadencePolicy.tradeCooldownUntilTick(),
                cadencePolicy.rejectionBackoffUntilTick(), sourceSuggestedCooldownTicks,
                sourceCommittedCooldownUntilTick, actionability, proposal));
    }

    private BotDecision sourceDecisionFor(int tick, TacticalAssessment tactical) {
        if (tacticalPolicy != null) {
            BotDecision sourceDecision = tacticalPolicy.decisionFor(tick);
            if (sourceDecision != null) return sourceDecision;
        }
        return tacticalAdapter.toLegacyDecision(tactical);
    }
}
