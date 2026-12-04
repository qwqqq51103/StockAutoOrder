package StockMainAction.model;

import StockMainAction.model.agent.AgentIdentity;
import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.AgentRuntimeContext;
import StockMainAction.model.agent.BlackSharkBeliefDiagnostics;
import StockMainAction.model.agent.BlackSharkBeliefRuntime;
import StockMainAction.model.agent.BlackSharkBeliefRuntimeMode;
import StockMainAction.model.agent.BlackSharkGoalCandidate;
import StockMainAction.model.agent.BlackSharkGoalAwareDiagnosticsSnapshot;
import StockMainAction.model.agent.BlackSharkGoalAwareRuntime;
import StockMainAction.model.agent.BlackSharkGoalShadowDiagnosticsSnapshot;
import StockMainAction.model.agent.BlackSharkGoalShadowRuntime;
import StockMainAction.model.agent.BlackSharkShadowGoal;
import StockMainAction.model.agent.GoalEvidenceState;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.NamedAgentRuntime;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.belief.ActorObservation;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.ObservedOrderType;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.StrategyExecutionResult;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Compatibility wrapper for Black Shark. Runtime orchestration is delegated
 * to the shared InstitutionalRuntime so the frozen candidate path and the
 * Yongsheng path use the same execution/settlement boundary.
 */
public final class BlackSharkRuntime {
    private final RestoreMutationGuard restoreMutationGuard = new RestoreMutationGuard();
    public void bindRestoreMutationGuard(Runnable guard) {
        restoreMutationGuard.bind(guard);
        beliefRuntime.bindRestoreMutationGuard(guard);
        goalShadowRuntime.bindRestoreMutationGuard(guard);
        goalAwareRuntime.bindRestoreMutationGuard(guard);
        delegate.runtime().bindRestoreMutationGuard(guard);
    }
    private final AgentIdentity identity;
    private final String symbol;
    private final InstitutionalTraderAI actor;
    private final BlackSharkTacticalPolicyAdapter tacticalAdapter;
    private final BlackSharkGoalPolicyAdapter goalAdapter;
    private final BlackSharkRiskPolicyAdapter riskAdapter;
    private final InstitutionalExecutionStrategy executionStrategy;
    private final BlackSharkRuntimeSupport support;
    private final InstitutionalRuntime delegate;
    private final BlackSharkBeliefRuntime beliefRuntime;
    private final BlackSharkGoalShadowRuntime goalShadowRuntime;
    private final BlackSharkGoalAwareRuntime goalAwareRuntime;
    private long reportedBeliefDuplicateUpdateCount;

    public BlackSharkRuntime(AgentIdentity identity, String symbol, InstitutionalTraderAI actor) {
        this.identity = Objects.requireNonNull(identity, "identity");
        this.symbol = Objects.requireNonNull(symbol, "symbol");
        this.actor = Objects.requireNonNull(actor, "actor");
        tacticalAdapter = new BlackSharkTacticalPolicyAdapter(actor);
        goalAdapter = new BlackSharkGoalPolicyAdapter(tacticalAdapter);
        riskAdapter = new BlackSharkRiskPolicyAdapter(tacticalAdapter);
        executionStrategy = new InstitutionalExecutionStrategy(tacticalAdapter);
        support = new BlackSharkRuntimeSupport(
                identity.agentId(), actor.legacyCadence());
        beliefRuntime = new BlackSharkBeliefRuntime(identity.agentId());
        goalShadowRuntime = new BlackSharkGoalShadowRuntime(identity.agentId(), symbol);
        goalAwareRuntime = new BlackSharkGoalAwareRuntime(
                identity, symbol, goalAdapter);
        delegate = new InstitutionalRuntime(
                identity, symbol, actor, tacticalAdapter, goalAdapter, riskAdapter, support);
    }

    public synchronized NamedAgentRuntime.DecisionCycle tick(InstitutionalRuntimeInput input) {
        Objects.requireNonNull(input, "input");
        if (isGoalAwareActive()) return tickGoalAware(() -> input);
        return delegate.tick(input);
    }

    public synchronized NamedAgentRuntime.DecisionCycle tick(
            Supplier<InstitutionalRuntimeInput> inputSupplier) {
        if (isGoalAwareActive()) return tickGoalAware(inputSupplier);
        return delegate.tick(inputSupplier);
    }

    public void onAfterSettlement(
            StockMainAction.model.account.AccountSnapshot account,
            double price,
            int tick,
            InstitutionalOpenOrderSnapshot openOrders) {
        if (isGoalAwareActive()) {
            Objects.requireNonNull(account, "account");
            Objects.requireNonNull(openOrders, "openOrders");
            goalAwareRuntime.onAfterSettlement(account, tick);
            support.onAccountObservation(tick, price, account);
            support.onOpenOrderIds(
                    openOrders.allOrders().stream()
                            .map(InstitutionalOpenOrderSnapshot.OwnedOrder::id).toList(), tick);
            support.onGoalEndState(
                    goalAwareRuntime.currentGoal().orElse(null),
                    goalAwareRuntime.lastProgress().orElse(null), tick);
            return;
        }
        delegate.onAfterSettlement(account, price, tick, openOrders);
    }

    /** Requests Black Shark's actor-scoped Phase2D.2 cognitive mode. */
    public void requestBeliefMode(StockMainAction.model.belief.BeliefRuntimeMode mode) {
        beliefRuntime.requestMode(mode);
    }

    public void requestBeliefMode(
            StockMainAction.model.agent.BlackSharkBeliefRuntimeMode mode) {
        beliefRuntime.requestMode(mode);
    }

    public void applyBeliefModeAtTick(long tick) {
        BlackSharkBeliefRuntimeMode previousMode = beliefRuntime.mode();
        beliefRuntime.applyModeAtTick(tick);
        BlackSharkBeliefRuntimeMode selectedMode = beliefRuntime.mode();
        if (previousMode != selectedMode) {
            reportedBeliefDuplicateUpdateCount = 0;
            if (selectedMode == BlackSharkBeliefRuntimeMode.GOAL_AWARE) {
                activateGoalAwareAtBoundary(Math.toIntExact(tick));
            } else if (previousMode == BlackSharkBeliefRuntimeMode.GOAL_AWARE) {
                handoffGoalAwareAtBoundary(Math.toIntExact(tick));
            }
        }
        goalShadowRuntime.applyActiveMode(
                selectedMode == BlackSharkBeliefRuntimeMode.GOAL_SHADOW);
    }

    /** Builds and consumes one Black Shark observation; Belief never enters the delegate. */
    public BeliefView observeBeliefPreDecision(
            InstitutionalRuntimeInput input, double publicFlowBias) {
        return observeBeliefPreDecision(input, publicFlowBias, null);
    }

    /** Builds one tick-bound Belief update with News delivered to Black Shark. */
    public BeliefView observeBeliefPreDecision(
            InstitutionalRuntimeInput input,
            double publicFlowBias,
            BlackSharkNewsObservation newsObservation) {
        Objects.requireNonNull(input, "input");
        if (newsObservation != null
                && (!identity.agentId().equals(newsObservation.recipient().value())
                        || input.tick() != newsObservation.tick())) {
            throw new IllegalArgumentException("Black Shark News observation mismatch");
        }
        ActorObservation observation =
                StockMainAction.model.agent.BlackSharkObservationAdapter.from(input, publicFlowBias);
        BeliefView view = beliefRuntime.observePreDecision(observation, newsObservation);
        synchronizeBeliefDuplicateDiagnostics();
        return view;
    }

    /**
     * Evaluates Black Shark's private Goal Shadow after the existing
     * institutional source/risk cycle.  This method has no production Goal,
     * execution, matching, accounting, or price mutation authority.
     */
    public BlackSharkGoalShadowRuntime.Evaluation evaluateGoalShadow(
            InstitutionalRuntimeInput input) {
        Objects.requireNonNull(input, "input");
        if (!isGoalShadowActive()) {
            throw new IllegalStateException("Black Shark GOAL_SHADOW is inactive");
        }
        InstitutionalTraderAI.RuntimeTrace trace = actor.runtimeTrace();
        TacticalAssessment tactical = trace.decision() == null
                ? TacticalAssessment.neutral(input.tick())
                : InstitutionalTacticalPolicyAdapter.adapt(trace.decision(), input.tick());
        AgentRuntimeContext context = shadowContext(input);
        StockMainAction.model.agent.policy.RiskAssessment risk = riskForShadow(
                context, tactical, trace.decision(), input.tick());
        BlackSharkGoalCandidate.Candidates candidates = BlackSharkGoalCandidate.Candidates.from(context);
        AgentGoal actualGoal = runtime().currentGoal().orElse(null);
        BlackSharkGoalShadowRuntime.Evaluation evaluation = goalShadowRuntime.evaluate(
                context, beliefRuntime.currentView(), candidates, actualGoal, tactical, risk);
        BlackSharkBeliefDiagnostics.Snapshot beliefDiagnostics = beliefRuntime.diagnosticsSnapshot();
        long duplicateCount = beliefDiagnostics.duplicateBeliefUpdateCount();
        if (duplicateCount > reportedBeliefDuplicateUpdateCount) {
            long delta = duplicateCount - reportedBeliefDuplicateUpdateCount;
            if (isGoalAwareActive()) goalAwareRuntime.recordDuplicateBeliefUpdate(delta);
            else if (isGoalShadowActive()) goalShadowRuntime.recordDuplicateBeliefUpdate(delta);
            reportedBeliefDuplicateUpdateCount = duplicateCount;
        }
        return evaluation;
    }

    private void synchronizeBeliefDuplicateDiagnostics() {
        long duplicateCount = beliefRuntime.diagnosticsSnapshot()
                .duplicateBeliefUpdateCount();
        if (duplicateCount <= reportedBeliefDuplicateUpdateCount) return;
        long delta = duplicateCount - reportedBeliefDuplicateUpdateCount;
        if (isGoalAwareActive()) goalAwareRuntime.recordDuplicateBeliefUpdate(delta);
        else if (isGoalShadowActive()) goalShadowRuntime.recordDuplicateBeliefUpdate(delta);
        reportedBeliefDuplicateUpdateCount = duplicateCount;
    }

    /** Records the already-completed institutional gateway attempt as own observation. */
    public void recordBeliefExecution(int tick) {
        InstitutionalTraderAI.RuntimeTrace trace = actor.runtimeTrace();
        OrderIntent intent = trace.intent();
        StrategyExecutionResult result = trace.executionResult();
        if (intent == null || result == null) return;
        if (isGoalAwareActive()) {
            // Actual GOAL_AWARE diagnostics are recorded at the execution
            // composition boundary; this hook only schedules the primitive
            // own-execution observation for Belief at T+1.
            beliefRuntime.recordOwnSubmission(
                    tick,
                    intent.side() == StockMainAction.model.core.OrderSide.BUY
                            ? ObservedOrderSide.BUY : ObservedOrderSide.SELL,
                    ObservedOrderType.fromLabel(intent.type().name()),
                    intent.price(), intent.quantity(), result.accepted(),
                    result.accepted() ? intent.reason() : result.failureReason());
            return;
        }
        goalShadowRuntime.recordActualExecution(intent, result);
        beliefRuntime.recordOwnSubmission(
                tick,
                intent.side() == StockMainAction.model.core.OrderSide.BUY
                        ? ObservedOrderSide.BUY : ObservedOrderSide.SELL,
                ObservedOrderType.fromLabel(intent.type().name()),
                intent.price(), intent.quantity(), result.accepted(),
                result.accepted() ? intent.reason() : result.failureReason());
    }

    /** Records a committed fill without exposing transaction identity to Belief. */
    public void recordBeliefCommittedTransaction(Transaction transaction, int tick) {
        Objects.requireNonNull(transaction, "transaction");
        boolean buyer = transaction.getBuyer() == actor
                || transaction.getBuyOrder() != null
                && transaction.getBuyOrder().getTrader() == actor;
        boolean seller = transaction.getSeller() == actor
                || transaction.getSellOrder() != null
                && transaction.getSellOrder().getTrader() == actor;
        if (!buyer && !seller) return;
        int volume = transaction.isMarketOrder()
                ? transaction.getActualVolume() : transaction.getVolume();
        if (volume <= 0) return;
        if (isGoalAwareActive()) goalAwareRuntime.recordActualFill();
        else goalShadowRuntime.recordActualFill();
        double price = transaction.isMarketOrder()
                ? transaction.getAveragePrice() : transaction.getPrice();
        beliefRuntime.recordSettledFill(tick,
                buyer ? ObservedOrderSide.BUY : ObservedOrderSide.SELL,
                observedOrderType(transaction),
                price, volume);
    }

    private static ObservedOrderType observedOrderType(Transaction transaction) {
        if (transaction.isMarketOrder()) return ObservedOrderType.MARKET;
        return switch (transaction.getTransactionType()) {
            case LIMIT_ORDER -> ObservedOrderType.LIMIT;
            case FOK_ORDER -> ObservedOrderType.FOK;
            case MARKET_ORDER -> ObservedOrderType.MARKET;
        };
    }

    public void onBeliefAfterSettlement(long tick) {
        beliefRuntime.onAfterSettlement(tick);
    }

    public boolean isBeliefObserveOnlyActive() {
        return beliefRuntime.mode()
                == BlackSharkBeliefRuntimeMode.OBSERVE_ONLY;
    }

    public boolean isBeliefActive() {
        return beliefRuntime.mode() == BlackSharkBeliefRuntimeMode.OBSERVE_ONLY
                || beliefRuntime.mode() == BlackSharkBeliefRuntimeMode.GOAL_SHADOW
                || beliefRuntime.mode() == BlackSharkBeliefRuntimeMode.GOAL_AWARE;
    }

    public boolean isGoalAwareActive() {
        return beliefRuntime.mode() == BlackSharkBeliefRuntimeMode.GOAL_AWARE
                && goalAwareRuntime.active();
    }

    public boolean isGoalShadowActive() {
        return beliefRuntime.mode() == BlackSharkBeliefRuntimeMode.GOAL_SHADOW
                && goalShadowRuntime.active();
    }

    public BlackSharkBeliefRuntime beliefRuntime() {
        return beliefRuntime;
    }

    public BlackSharkBeliefDiagnostics.Snapshot beliefDiagnosticsSnapshot() {
        return beliefRuntime.diagnosticsSnapshot();
    }

    public BlackSharkGoalShadowDiagnosticsSnapshot goalShadowDiagnosticsSnapshot() {
        return goalShadowRuntime.diagnosticsSnapshot();
    }

    /** Restore-only GOAL_SHADOW seam; no mode transition or policy evaluation. */
    public synchronized void restoreDetachedGoalShadowState(
            BlackSharkShadowGoal current,
            BlackSharkShadowGoal terminal,
            GoalEvidenceState evidence,
            int nextGoalSequence) {
        restoreMutationGuard.assertAllowed();
        goalShadowRuntime.restoreContinuationState(current, terminal, evidence, nextGoalSequence);
    }

    /** Restore-only continuation seam for private diagnostics. */
    public synchronized void restoreGoalAwareEvaluationCount(long count) {
        restoreMutationGuard.assertAllowed();
        goalAwareRuntime.restoreEvaluationCount(count);
    }

    public BlackSharkGoalShadowRuntime goalShadowRuntime() {
        return goalShadowRuntime;
    }

    public BlackSharkGoalAwareDiagnosticsSnapshot goalAwareDiagnosticsSnapshot(int tick) {
        return goalAwareRuntime.diagnosticsSnapshot(tick);
    }

    public InstitutionalTraderAI actor() {
        return actor;
    }

    public BlackSharkTacticalPolicyAdapter tacticalAdapter() {
        return tacticalAdapter;
    }

    public BlackSharkGoalPolicyAdapter goalAdapter() {
        return goalAdapter;
    }

    public BlackSharkRiskPolicyAdapter riskAdapter() {
        return riskAdapter;
    }

    public InstitutionalExecutionStrategy executionStrategy() {
        return executionStrategy;
    }

    public BlackSharkRuntimeSupport support() {
        return support;
    }

    public NamedAgentRuntime runtime() {
        return delegate.runtime();
    }

    /** Runtime-only detached capture seam for deterministic lifecycle fixtures. */
    public BlackSharkGoalAwareRuntime goalAwareRuntimeForVerification() {
        return goalAwareRuntime;
    }

    /** Restore-only Belief mode seam; no tick-boundary activation is invoked. */
    public synchronized void restoreDetachedBeliefState(
            BlackSharkBeliefRuntime.RuntimeState restoredBeliefState) {
        restoreMutationGuard.assertAllowed();
        beliefRuntime.restoreContinuationState(restoredBeliefState);
        reportedBeliefDuplicateUpdateCount = restoredBeliefState.duplicateUpdateCount();
    }

    private AgentRuntimeContext shadowContext(InstitutionalRuntimeInput input) {
        return new AgentRuntimeContext(
                identity,
                input.marketSnapshot(),
                input.accountSnapshot(),
                input.accountSnapshot().totalStocks(),
                new AgentRuntimeContext.OpenOrderSummary(
                        input.openOrders().orderCount(),
                        input.openOrders().pendingBuyShares(),
                        input.openOrders().pendingSellShares()),
                input.eventEffect(),
                input.tick());
    }

    private StockMainAction.model.agent.policy.RiskAssessment riskForShadow(
            AgentRuntimeContext context,
            TacticalAssessment tactical,
            InstitutionalDecision decision,
            int tick) {
        BlackSharkRuntimeSupport.Snapshot snapshot = support.snapshot();
        BlackSharkRuntimeSupport.DecisionTrace lastDecision = snapshot.lastDecision();
        if (lastDecision != null && lastDecision.tick() == tick
                && lastDecision.riskAssessment() != null) {
            return lastDecision.riskAssessment();
        }
        return riskAdapter.assess(context, tactical, decision);
    }

    /** Actor-local production Goal-aware institutional cycle. */
    private NamedAgentRuntime.DecisionCycle tickGoalAware(
            Supplier<InstitutionalRuntimeInput> inputSupplier) {
        Objects.requireNonNull(inputSupplier, "inputSupplier");
        actor.beginRuntimeCycle();
        InstitutionalRuntimeInput input = requireInput(inputSupplier.get());
        goalAwareRuntime.applyTickBoundary(input.tick(), input.accountSnapshot());
        AgentRuntimeContext context = runtimeContext(input);
        AgentGoal actualGoal = goalAwareRuntime.currentGoal().orElse(null);
        NamedAgentRuntime.Support.SourceEvaluationGate cadenceGate =
                support.beforeSourceEvaluation(context, actualGoal);
        boolean sourceBlocked = cadenceGate.enabled() && !cadenceGate.sourceAllowed();
        boolean sourceEvaluated = false;
        InstitutionalDecision sourceDecision = null;
        TacticalAssessment tactical;
        if (sourceBlocked) {
            tactical = TacticalAssessment.neutral(input.tick());
        } else {
            input = requireInput(inputSupplier.get());
            context = runtimeContext(input);
            actualGoal = goalAwareRuntime.currentGoal().orElse(null);
            if (cadenceGate.enabled()) support.recordSourceEvaluation(context, actualGoal);
            tactical = tacticalAdapter.assess(context);
            sourceDecision = tacticalAdapter.decisionFor(input.tick());
            sourceEvaluated = true;
        }
        goalAwareRuntime.recordTacticalEvaluation(input.tick());

        RiskAssessment risk = riskAdapter.assess(context, tactical, sourceDecision);
        goalAwareRuntime.recordRiskEvaluation(input.tick());
        BlackSharkGoalCandidate.Candidates candidates =
                BlackSharkGoalCandidate.Candidates.from(context);
        BlackSharkGoalAwareRuntime.Evaluation evaluation = goalAwareRuntime.evaluateGoal(
                context, beliefRuntime.currentView(), candidates, tactical, risk);
        actualGoal = evaluation.actualGoal();

        InstitutionalExecutionContext executionContext = null;
        StockMainAction.model.strategy.ExecutionProposal proposal;
        if (actualGoal == null || actualGoal.isTerminal()
                || actualGoal.state() != GoalState.ACTIVE
                || evaluation.progress() == null || evaluation.progress().completed()) {
            proposal = StockMainAction.model.strategy.ExecutionProposal.hold(
                    tactical.sourceAction(), "Black Shark Goal 目前不可執行", "GOAL_NOT_ACTIVE");
        } else {
            executionContext = new InstitutionalExecutionContext(
                    input.ownerAgentId(), input.marketSnapshot(), input.accountSnapshot(),
                    actualGoal, evaluation.progress(), input.eventEffect(), input.tick(),
                    input.openOrders(), input.tickSizeProvider(), input.priceNormalizer());
            proposal = executionStrategy.propose(executionContext, tactical, risk);
        }
        if (sourceBlocked) {
            proposal = StockMainAction.model.strategy.ExecutionProposal.hold(
                    tactical.sourceAction(), cadenceGate.reason(),
                    StockMainAction.model.strategy.ExecutionUrgency.DEFERRED,
                    StockMainAction.model.strategy.ExecutionStyle.NORMAL,
                    cadenceGate.reasonCode());
        }
        if (!isExecutionAllowed(input)) {
            proposal = StockMainAction.model.strategy.ExecutionProposal.hold(
                    tactical.sourceAction(), support.executionGateClosedReason(),
                    StockMainAction.model.strategy.ExecutionUrgency.DEFERRED,
                    StockMainAction.model.strategy.ExecutionStyle.NORMAL,
                    "EXECUTION_GATE_CLOSED");
        }

        support.onInstitutionalGateDecision(new NamedAgentRuntime.Support.InstitutionalGateDecisionEvidence(
                context, actualGoal, proposal, !sourceBlocked,
                isExecutionAllowed(input), sourceBlocked
                        ? cadenceGate.reasonCode() : proposal.reasonCode()));
        support.onInstitutionalDecision(new NamedAgentRuntime.Support.InstitutionalDecisionEvidence(
                context, executionContext, actualGoal, evaluation.progress(), tactical, risk,
                proposal, sourceEvaluated));
        goalAwareRuntime.recordDecisionEvaluation(
                evaluation, proposal, isExecutionAllowed(input), sourceEvaluated, candidates);

        if (sourceDecision != null) {
            for (OrderIntent intent : proposal.intents()) {
                StrategyExecutionResult result = actor.executeIntent(actor.orderBook(), intent);
                actor.recordIntentExecution(intent, result);
                support.onInstitutionalExecution(
                        new NamedAgentRuntime.Support.InstitutionalExecutionEvidence(
                                intent, result, input.tick(), actualGoal));
                goalAwareRuntime.recordExecutionResult(result);
            }
            actor.applyDecisionOutcome(sourceDecision);
        }
        return new NamedAgentRuntime.DecisionCycle(
                Optional.ofNullable(actualGoal), proposal);
    }

    private boolean isExecutionAllowed(InstitutionalRuntimeInput input) {
        // InstitutionalRuntimeInput has no separate gate field. The existing
        // institutional caller is always execution-eligible; this helper keeps
        // the actor-local path explicit without inventing a second gate.
        return input != null;
    }

    private AgentRuntimeContext runtimeContext(InstitutionalRuntimeInput input) {
        return new AgentRuntimeContext(
                identity, input.marketSnapshot(), input.accountSnapshot(),
                input.accountSnapshot().totalStocks(),
                new AgentRuntimeContext.OpenOrderSummary(
                        input.openOrders().orderCount(), input.openOrders().pendingBuyShares(),
                        input.openOrders().pendingSellShares()),
                input.eventEffect(), input.tick());
    }

    private InstitutionalRuntimeInput requireInput(InstitutionalRuntimeInput input) {
        Objects.requireNonNull(input, "institutional input supplier returned null");
        if (!identity.agentId().equals(input.ownerAgentId())) {
            throw new IllegalArgumentException("institutional input owner mismatch");
        }
        return input;
    }

    private void activateGoalAwareAtBoundary(int tick) {
        goalAwareRuntime.activateFresh();
        Optional<AgentGoal> existing = delegate.runtime().currentGoal();
        if (existing.isPresent() && !existing.get().isTerminal()) {
            GoalProgress progress = delegate.runtime().lastProgress().orElseGet(
                    () -> goalAdapter.evaluateProgress(existing.get(), actor.getAccount().snapshot()));
            goalAwareRuntime.adoptCompatibilityGoal(
                    existing.get(), progress, delegate.runtime().goalHistory(), tick);
        }
        if (existing.isPresent()) delegate.runtime().detachCurrentGoalForExternalHandoff();
    }

    private void handoffGoalAwareAtBoundary(int tick) {
        java.util.Optional<BlackSharkGoalAwareRuntime.Handoff> handoff =
                goalAwareRuntime.handoffState();
        if (handoff.isPresent()) {
            delegate.runtime().adoptExternalGoal(
                    handoff.get().goal(), handoff.get().progress(), handoff.get().history());
        }
        goalAwareRuntime.deactivateAfterHandoff();
    }
}
