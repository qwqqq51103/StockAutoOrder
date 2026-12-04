package StockMainAction.model.agent;

import StockMainAction.model.RestoreMutationGuard;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.bot.RetailBotConfig;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.model.agent.policy.AgentGoalPolicy;
import StockMainAction.model.agent.policy.AgentRiskPolicy;
import StockMainAction.model.agent.policy.AgentTacticalPolicy;
import StockMainAction.model.agent.policy.RetailTacticalPolicy;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.InstitutionalExecutionContext;
import StockMainAction.model.InstitutionalExecutionStrategy;
import StockMainAction.model.InstitutionalRuntimeInput;
import StockMainAction.model.strategy.ExecutionContext;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.ExecutionStrategy;
import StockMainAction.model.strategy.ExecutionStyle;
import StockMainAction.model.strategy.ExecutionUrgency;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.StrategyExecutionResult;
import StockMainAction.model.strategy.TacticalAction;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Thin per-named-agent orchestration root.
 *
 * <p>The runtime owns policy composition, Goal lifecycle and runtime evidence
 * callbacks, but never owns an account, Trader, portfolio, OrderBook, price,
 * or matching operation. Actor-specific cadence and diagnostics remain behind
 * {@link Support}; Kevin's implementation is injected by the compatibility
 * facade instead of becoming a dependency of this generic seam.</p>
 */
public final class NamedAgentRuntime {
    private final RestoreMutationGuard restoreMutationGuard = new RestoreMutationGuard();
    private static final int MAX_GOAL_HISTORY_ENTRIES = 512;

    private final AgentIdentity identity;
    private final String symbol;
    private final AgentGoalPolicy goalPolicy;
    private final AgentTacticalPolicy tacticalPolicy;
    private final AgentRiskPolicy riskPolicy;
    private final ExecutionStrategy compatibilityExecutionStrategy;
    private final ExecutionStrategy goalAwareExecutionStrategy;
    private final InstitutionalExecutionStrategy institutionalExecutionStrategy;
    private final Support support;
    private final List<AgentGoal> goalHistory = new ArrayList<>();

    private AgentGoal currentGoal;
    private GoalProgress lastProgress;
    private int nextGoalSequence = 1;
    private int lastTerminalTick = -1;
    private long decisionCycleCount;
    private boolean goalAwarePath;

    public NamedAgentRuntime(
            AgentIdentity identity,
            String symbol,
            AgentGoalPolicy goalPolicy,
            AgentTacticalPolicy tacticalPolicy,
            AgentRiskPolicy riskPolicy,
            ExecutionStrategy compatibilityExecutionStrategy,
            ExecutionStrategy goalAwareExecutionStrategy,
            Support support) {
        this(identity, symbol, goalPolicy, tacticalPolicy, riskPolicy,
                compatibilityExecutionStrategy, goalAwareExecutionStrategy, null, support);
    }

    /**
     * Institutional overload. The retail execution strategies are optional on
     * this route; an institutional actor receives its own execution context
     * and strategy so retail personality/configuration cannot leak across the
     * family boundary.
     */
    public NamedAgentRuntime(
            AgentIdentity identity,
            String symbol,
            AgentGoalPolicy goalPolicy,
            AgentTacticalPolicy tacticalPolicy,
            AgentRiskPolicy riskPolicy,
            ExecutionStrategy compatibilityExecutionStrategy,
            ExecutionStrategy goalAwareExecutionStrategy,
            InstitutionalExecutionStrategy institutionalExecutionStrategy,
            Support support) {
        this.identity = Objects.requireNonNull(identity, "identity");
        this.symbol = requireNonBlank(symbol, "symbol");
        this.goalPolicy = Objects.requireNonNull(goalPolicy, "goalPolicy");
        this.tacticalPolicy = Objects.requireNonNull(tacticalPolicy, "tacticalPolicy");
        this.riskPolicy = Objects.requireNonNull(riskPolicy, "riskPolicy");
        if (institutionalExecutionStrategy == null) {
            this.compatibilityExecutionStrategy = Objects.requireNonNull(
                    compatibilityExecutionStrategy, "compatibilityExecutionStrategy");
            this.goalAwareExecutionStrategy = Objects.requireNonNull(
                    goalAwareExecutionStrategy, "goalAwareExecutionStrategy");
        } else {
            this.compatibilityExecutionStrategy = compatibilityExecutionStrategy;
            this.goalAwareExecutionStrategy = goalAwareExecutionStrategy;
        }
        this.institutionalExecutionStrategy = institutionalExecutionStrategy;
        this.support = Objects.requireNonNull(support, "support");
    }

    /**
     * Performs one decision cycle. The returned proposal is not submitted;
     * the composition root still delegates submission to the existing
     * prepared-intent path.
     */
    public synchronized DecisionCycle prepare(
            MarketSnapshot snapshot,
            AccountSnapshot account,
            RetailBotConfig config,
            MarketEventDefinition.Effect eventEffect,
            boolean aggressiveOpportunity,
            boolean executionAllowed,
            int pendingOwnBuyStocks,
            double maxMarketSlippageRatio,
            ExecutionContext.TickSizeProvider tickSizeProvider,
            ExecutionContext.PriceNormalizer priceNormalizer) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(account, "account");
        RetailRuntimeExtension retailExtension =
                new RetailRuntimeExtension(aggressiveOpportunity);
        notifyRetailRuntimeSupport(retailExtension);
        AgentRuntimeContext runtimeContext = AgentRuntimeContext.observation(
                identity, snapshot, account, eventEffect, pendingOwnBuyStocks, 0);
        ensureGoal(runtimeContext);

        // Legacy and compatibility routes retain their historical execution
        // gate ordering. The goal-aware route must still consume its cached
        // tactical observation so Lao Wang's lifecycle can record evidence
        // before the downstream resource gate turns the proposal into HOLD.
        boolean lifecycleNeedsBlockedObservation = goalAwarePath
                && goalPolicy.requiresContinuationEvaluationWhenExecutionBlocked();
        if (!executionAllowed && !lifecycleNeedsBlockedObservation) {
            ExecutionProposal proposal = ExecutionProposal.hold(
                    support.executionGateClosedReason());
            support.onGateDecision(new Support.GateDecisionEvidence(
                    runtimeContext, currentGoal, lastProgress, proposal,
                    false, false, goalAwarePath));
            return new DecisionCycle(Optional.ofNullable(currentGoal), proposal);
        }
        boolean pausedGoalCanRun = goalAwarePath
                && currentGoal != null && currentGoal.state() == GoalState.PAUSED;
        if (currentGoal == null
                || (currentGoal.state() != GoalState.ACTIVE && !pausedGoalCanRun)) {
            ExecutionProposal proposal = ExecutionProposal.hold(
                    support.noActiveGoalReason());
            support.onGateDecision(new Support.GateDecisionEvidence(
                    runtimeContext, currentGoal, lastProgress, proposal,
                    false, true, goalAwarePath));
            return new DecisionCycle(Optional.ofNullable(currentGoal), proposal);
        }

        Support.SourceEvaluationGate cadenceGate = goalAwarePath
                ? support.beforeSourceEvaluation(runtimeContext, currentGoal)
                : Support.SourceEvaluationGate.disabled();
        if (cadenceGate.enabled() && !cadenceGate.sourceAllowed()) {
            ExecutionProposal proposal = ExecutionProposal.hold(
                    cadenceGate.reason(), ExecutionUrgency.DEFERRED,
                    ExecutionStyle.NORMAL, cadenceGate.reasonCode());
            support.onGateDecision(new Support.GateDecisionEvidence(
                    runtimeContext, currentGoal, lastProgress, proposal,
                    false, true, true));
            return new DecisionCycle(Optional.of(currentGoal), proposal);
        }
        if (cadenceGate.enabled()) {
            support.recordSourceEvaluation(runtimeContext, currentGoal);
        }

        ExecutionContext context = new ExecutionContext(
                identity.agentId(), snapshot, account, currentGoal,
                Objects.requireNonNull(lastProgress, "active Goal progress is unavailable"),
                null, eventEffect, config, snapshot.tick(), aggressiveOpportunity,
                pendingOwnBuyStocks, maxMarketSlippageRatio, tickSizeProvider, priceNormalizer);
        ExecutionProposal proposal;
        TacticalAssessment tactical = null;
        RiskAssessment risk = null;
        boolean lifecycleTerminated = false;
        ExecutionStrategy selectedStrategy = goalAwarePath
                ? goalAwareExecutionStrategy : compatibilityExecutionStrategy;
        if (goalAwarePath) {
            // Exactly one stateful tactical source evaluation for this tick.
            tactical = assessRetailTactical(runtimeContext, retailExtension);
            risk = riskPolicy.assess(runtimeContext, currentGoal, tactical);
            proposal = goalAwareExecutionStrategy.propose(context, tactical, risk);

            AgentGoalPolicy.ContinuationDecision continuation = goalPolicy.evaluateContinuation(
                    runtimeContext, currentGoal, lastProgress, tactical, risk,
                    proposal, executionAllowed);
            if (continuation.outcome() != AgentGoalPolicy.ContinuationDecision.Outcome.CONTINUE) {
                lifecycleTerminated = true;
                currentGoal = currentGoal.abort(snapshot.tick(), continuation.terminationReason());
                appendHistory(currentGoal);
                lastTerminalTick = snapshot.tick();
                proposal = ExecutionProposal.hold(
                        tactical == null ? TacticalAction.HOLD : tactical.sourceAction(),
                        continuation.reason(), ExecutionUrgency.DEFERRED,
                        ExecutionStyle.NORMAL, continuation.reasonCode());
            }
        } else {
            proposal = selectedStrategy.propose(context);
        }

        if (!executionAllowed) {
            if (goalAwarePath && !lifecycleTerminated) {
                proposal = ExecutionProposal.hold(
                        proposal.sourceAction(), support.executionGateClosedReason(),
                        ExecutionUrgency.DEFERRED, ExecutionStyle.NORMAL,
                        "EXECUTION_GATE_CLOSED");
            }
            support.onDecision(new Support.DecisionEvidence(
                    runtimeContext, context, currentGoal, proposal, true, tactical, risk,
                    false, goalAwarePath, 0, 0));
            support.onGateDecision(new Support.GateDecisionEvidence(
                    runtimeContext, currentGoal, lastProgress, proposal,
                    false, false, goalAwarePath));
            return new DecisionCycle(Optional.ofNullable(currentGoal), proposal);
        }

        int sourceSuggestedCooldownTicks = tactical == null
                ? 0 : tacticalPolicy.suggestedTradeCooldownTicks();
        int sourceCommittedCooldownUntilTick = tactical == null
                ? 0 : tacticalPolicy.committedCooldownUntilTick();
        support.onDecision(new Support.DecisionEvidence(
                runtimeContext, context, currentGoal, proposal, true, tactical, risk,
                true, goalAwarePath, sourceSuggestedCooldownTicks,
                sourceCommittedCooldownUntilTick));

        if (proposal.disposition() == ExecutionProposal.Disposition.RISK_OVERRIDE
                && currentGoal != null && currentGoal.state() == GoalState.ACTIVE) {
            support.onRiskPauseCause(runtimeContext, currentGoal, proposal.reasonCode());
            currentGoal = currentGoal.pause(snapshot.tick());
            appendHistory(currentGoal);
        } else if (proposal.disposition() == ExecutionProposal.Disposition.RISK_OVERRIDE
                && currentGoal != null && currentGoal.state() == GoalState.PAUSED
                && risk != null && risk.resolved() && !risk.fallbackActive()) {
            String goalId = currentGoal.goalId();
            currentGoal = currentGoal.resume(snapshot.tick());
            appendHistory(currentGoal);
            riskPolicy.reset(goalId);
        }
        decisionCycleCount++;
        return new DecisionCycle(Optional.ofNullable(currentGoal), proposal);
    }

    /**
     * Performs one institutional decision cycle from an immutable observation.
     * The institutional path evaluates cadence before the side-effect-free
     * decision source, derives a temporary Goal from that same tactical result,
     * and returns an OrderIntent proposal without submitting or matching it.
     */
    public synchronized DecisionCycle prepareInstitutional(
            InstitutionalRuntimeInput input,
            boolean executionAllowed) {
        Objects.requireNonNull(input, "input");
        return prepareInstitutional(() -> input, executionAllowed);
    }

    /**
     * Supplier overload used when the actor-scoped cadence may cancel stale
     * orders. The first observation gates cadence; an allowed source then
     * receives a fresh post-maintenance snapshot so quote selection remains
     * identical to the legacy order of operations.
     */
    public synchronized DecisionCycle prepareInstitutional(
            Supplier<InstitutionalRuntimeInput> inputSupplier,
            boolean executionAllowed) {
        Objects.requireNonNull(inputSupplier, "inputSupplier");
        if (institutionalExecutionStrategy == null) {
            throw new IllegalStateException("institutional execution strategy is not configured");
        }
        InstitutionalRuntimeInput input = requireInstitutionalInput(inputSupplier.get());
        AgentRuntimeContext runtimeContext = AgentRuntimeContext.observation(
                identity, input.marketSnapshot(), input.accountSnapshot(), input.eventEffect(),
                input.openOrders().pendingBuyShares(), input.openOrders().pendingSellShares());

        if (!executionAllowed) {
            ExecutionProposal proposal = ExecutionProposal.hold(
                    support.executionGateClosedReason());
            support.onInstitutionalGateDecision(new Support.InstitutionalGateDecisionEvidence(
                    runtimeContext, currentGoal, proposal, false, false, "EXECUTION_GATE_CLOSED"));
            return new DecisionCycle(Optional.ofNullable(currentGoal), proposal);
        }

        Support.SourceEvaluationGate cadenceGate = support.beforeSourceEvaluation(
                runtimeContext, currentGoal);
        if (cadenceGate.enabled() && !cadenceGate.sourceAllowed()) {
            ExecutionProposal proposal = ExecutionProposal.hold(
                    cadenceGate.reason(), cadenceGate.reasonCode());
            support.onInstitutionalGateDecision(new Support.InstitutionalGateDecisionEvidence(
                    runtimeContext, currentGoal, proposal, false, true, cadenceGate.reasonCode()));
            return new DecisionCycle(Optional.ofNullable(currentGoal), proposal);
        }
        input = requireInstitutionalInput(inputSupplier.get());
        runtimeContext = AgentRuntimeContext.observation(
                identity, input.marketSnapshot(), input.accountSnapshot(), input.eventEffect(),
                input.openOrders().pendingBuyShares(), input.openOrders().pendingSellShares());
        if (cadenceGate.enabled()) {
            support.recordSourceEvaluation(runtimeContext, currentGoal);
        }

        TacticalAssessment tactical = tacticalPolicy.assess(runtimeContext);
        ensureGoal(runtimeContext, tactical);
        if (currentGoal == null) {
            ExecutionProposal proposal = ExecutionProposal.hold(
                    "沒有可建立的 institutional Goal", "NO_GOAL_PROPOSAL");
            emitInstitutionalDecision(runtimeContext, null, tactical, null, proposal, true);
            decisionCycleCount++;
            return new DecisionCycle(Optional.empty(), proposal);
        }
        if (currentGoal.state() != GoalState.ACTIVE
                || lastProgress == null || lastProgress.completed()) {
            ExecutionProposal proposal = ExecutionProposal.hold(
                    "institutional Goal 目前不可執行", "GOAL_NOT_ACTIVE");
            emitInstitutionalDecision(runtimeContext, null, tactical, null, proposal, true);
            decisionCycleCount++;
            return new DecisionCycle(Optional.of(currentGoal), proposal);
        }

        InstitutionalExecutionContext executionContext = new InstitutionalExecutionContext(
                input.ownerAgentId(), input.marketSnapshot(), input.accountSnapshot(),
                currentGoal, lastProgress, input.eventEffect(), input.tick(), input.openOrders(),
                input.tickSizeProvider(), input.priceNormalizer());
        RiskAssessment risk = riskPolicy.assess(runtimeContext, currentGoal, tactical);
        ExecutionProposal proposal = institutionalExecutionStrategy.propose(
                executionContext, tactical, risk);
        emitInstitutionalDecision(
                runtimeContext, executionContext, tactical, risk, proposal, true);
        decisionCycleCount++;
        return new DecisionCycle(Optional.of(currentGoal), proposal);
    }

    private InstitutionalRuntimeInput requireInstitutionalInput(InstitutionalRuntimeInput input) {
        Objects.requireNonNull(input, "institutional input supplier returned null");
        if (!identity.agentId().equals(input.ownerAgentId())) {
            throw new IllegalArgumentException("institutional input owner does not match runtime identity");
        }
        return input;
    }

    private void emitInstitutionalDecision(
            AgentRuntimeContext runtimeContext,
            InstitutionalExecutionContext executionContext,
            TacticalAssessment tactical,
            RiskAssessment risk,
            ExecutionProposal proposal,
            boolean sourceEvaluated) {
        support.onInstitutionalDecision(new Support.InstitutionalDecisionEvidence(
                runtimeContext, executionContext, currentGoal, lastProgress,
                tactical, risk, proposal, sourceEvaluated));
    }

    /** Creates or reconciles the Goal without calling the tactical source. */
    public synchronized Optional<AgentGoal> ensureGoalBeforeStrategy(
            MarketSnapshot snapshot, AccountSnapshot account) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(account, "account");
        ensureGoal(AgentRuntimeContext.observation(
                identity, snapshot, account, MarketEventDefinition.Effect.none(), 0, 0));
        return Optional.ofNullable(currentGoal);
    }

    private TacticalAssessment assessRetailTactical(
            AgentRuntimeContext context, RetailRuntimeExtension extension) {
        if (tacticalPolicy instanceof RetailTacticalPolicy retailPolicy) {
            return retailPolicy.assess(context, extension);
        }
        return tacticalPolicy.assess(context);
    }

    private void notifyRetailRuntimeSupport(RetailRuntimeExtension extension) {
        if (support instanceof RetailRuntimeSupport retailSupport) {
            retailSupport.onRetailRuntimeExtension(extension);
        }
    }

    /** Samples settled holdings after the market has committed this tick's trades. */
    public synchronized Optional<GoalProgress> onAfterSettlement(
            AccountSnapshot account, int tick) {
        if (currentGoal == null || currentGoal.isTerminal()) return Optional.ofNullable(lastProgress);
        lastProgress = goalPolicy.evaluateProgress(currentGoal, account);
        support.onGoalProgress(currentGoal, lastProgress, tick);
        if (lastProgress.completed()) {
            currentGoal = currentGoal.complete(tick);
            appendHistory(currentGoal);
            lastTerminalTick = tick;
        }
        return Optional.of(lastProgress);
    }

    /** Re-applies cadence ownership after a Kevin-specific cadence profile change. */
    public synchronized void refreshCadenceMode() {
        boolean external = isCadenceCandidate();
        tacticalPolicy.configureExternalExecutionOutcomeOwnership(external);
        if (!external) support.resetCadence();
    }

    /** Selects whether the generic goal-aware composition is active. */
    public synchronized void setGoalAwarePath(boolean enabled) {
        goalAwarePath = enabled;
        refreshCadenceMode();
        if (enabled && currentGoal != null && currentGoal.state() == GoalState.PAUSED) {
            riskPolicy.reset(currentGoal.goalId());
        }
    }

    public synchronized boolean isGoalAwarePath() {
        return goalAwarePath;
    }

    public synchronized boolean isCadenceCandidateEnabled() {
        return isCadenceCandidate();
    }

    /** Read-only opportunity gate; it never calls the stateful tactical source. */
    public synchronized boolean canTakeOpportunity(MarketSnapshot snapshot) {
        if (!isCadenceCandidate() || snapshot == null || currentGoal == null
                || currentGoal.state() != GoalState.ACTIVE) return !isCadenceCandidate();
        return support.allowsNormalOpportunity(snapshot, currentGoal);
    }

    /** Runtime-only execution callback; account mutation remains downstream. */
    public synchronized void recordPreparedIntentExecution(
            OrderIntent intent, StrategyExecutionResult result, int tick) {
        int sourceSuggestedCooldownTicks = isCadenceCandidate()
                ? tacticalPolicy.suggestedTradeCooldownTicks() : 0;
        support.onExecution(new Support.ExecutionEvidence(
                intent, result, tick, currentGoal, isCadenceCandidate(),
                sourceSuggestedCooldownTicks));
    }

    /** Runtime-only institutional execution callback; mutation stays downstream. */
    public synchronized void recordInstitutionalIntentExecution(
            OrderIntent intent, StrategyExecutionResult result, int tick) {
        support.onInstitutionalExecution(new Support.InstitutionalExecutionEvidence(
                intent, result, tick, currentGoal));
    }

    public synchronized void recordCommittedTransaction(
            Transaction transaction, TransactionAttribution attribution, int tick) {
        support.onCommittedTransaction(transaction, attribution, tick);
    }

    public synchronized void recordAccountObservation(int tick, double price, AccountSnapshot account) {
        support.onAccountObservation(tick, price, account);
    }

    public synchronized void recordOpenOrderIds(Collection<String> openOrderIds, int tick) {
        support.onOpenOrderIds(openOrderIds, tick);
    }

    public synchronized void recordGoalEndState(int tick) {
        support.onGoalEndState(currentGoal, lastProgress, tick);
    }

    public AgentIdentity identity() {
        return identity;
    }

    boolean matchesKevinCadenceCaptureBindings(String actorId, String expectedSymbol,
            KevinRuntimeSupport expectedSupport,
            StockMainAction.model.agent.policy.KevinTacticalPolicyAdapter expectedTactical) {
        return identity.agentId().equals(actorId) && symbol.equals(expectedSymbol)
                && support == expectedSupport && tacticalPolicy == expectedTactical;
    }

    boolean matchesCareerKevinRiskRecoveryPolicy(RiskRecoveryPolicy expectedPolicy) {
        return riskPolicy.getClass()
                        == StockMainAction.model.agent.policy.KevinRiskPolicyAdapter.class
                && ((StockMainAction.model.agent.policy.KevinRiskPolicyAdapter) riskPolicy)
                        .legacyPolicy() == expectedPolicy;
    }

    public String ownerAgentId() {
        return identity.agentId();
    }

    public synchronized Optional<AgentGoal> currentGoal() {
        return Optional.ofNullable(currentGoal);
    }

    public synchronized Optional<GoalProgress> lastProgress() {
        return Optional.ofNullable(lastProgress);
    }

    public synchronized List<AgentGoal> goalHistory() {
        return List.copyOf(goalHistory);
    }

    public synchronized long decisionCycleCount() {
        return decisionCycleCount;
    }

    /** Next deterministic Goal sequence for detached continuation capture. */
    public synchronized int nextGoalSequence() {
        return nextGoalSequence;
    }

    /** Last terminal transition tick, or -1 when none has occurred. */
    public synchronized int lastTerminalTick() {
        return lastTerminalTick;
    }

    /** Captures the exact compatibility Goal owner without advancing policy. */
    public synchronized ContinuationState captureContinuationState() {
        return new ContinuationState(ContinuationState.CURRENT_VERSION,
                identity.agentId(), symbol, currentGoal, lastProgress, goalHistory,
                nextGoalSequence, lastTerminalTick, decisionCycleCount, goalAwarePath);
    }

    /** Restores a detached compatibility owner, retaining its handoff path. */
    public synchronized void restoreExactContinuationState(ContinuationState restored) {
        restoreMutationGuard.assertAllowed();
        validateExactContinuationState(restored);
        currentGoal = restored.currentGoal();
        lastProgress = restored.progress();
        goalHistory.clear();
        goalHistory.addAll(restored.goalHistory());
        nextGoalSequence = restored.nextGoalSequence();
        lastTerminalTick = restored.lastTerminalTick();
        decisionCycleCount = restored.decisionCycleCount();
        goalAwarePath = restored.goalAwarePath();
        refreshCadenceMode();
    }

    public synchronized void validateExactContinuationState(ContinuationState restored) {
        validateExactContinuationState(identity.agentId(), symbol, restored);
    }

    /**
     * Pure DTO validation shared by detached restore and the pre-model
     * snapshot validator. It deliberately reads no account, clock, or runtime
     * state so malformed compatibility history is rejected before allocation.
     */
    public static void validateExactContinuationState(
            String expectedActorId, String expectedSymbol, ContinuationState restored) {
        Objects.requireNonNull(expectedActorId, "expectedActorId");
        Objects.requireNonNull(expectedSymbol, "expectedSymbol");
        Objects.requireNonNull(restored, "restored");
        if (!expectedActorId.equals(restored.actorId())
                || !expectedSymbol.equals(restored.symbol())) {
            throw new IllegalArgumentException("named-agent continuation owner mismatch");
        }
        validateGoalOwner(expectedActorId, expectedSymbol, restored.currentGoal());
        for (AgentGoal goal : restored.goalHistory()) {
            validateGoalOwner(expectedActorId, expectedSymbol, goal);
        }
        if (restored.currentGoal() != null && !restored.currentGoal().isTerminal()
                && restored.progress() == null) {
            throw new IllegalArgumentException("active Goal requires restored progress");
        }
        if (restored.currentGoal() != null && restored.progress() != null
                && !new GoalProgressEvaluator().matchesGoal(
                        restored.currentGoal(), restored.progress())) {
            throw new IllegalArgumentException("named-agent Goal progress is internally inconsistent");
        }
        int minimumNextSequence = nextSequenceAfter(
                restored.goalHistory(), restored.currentGoal());
        if (restored.nextGoalSequence() < minimumNextSequence) {
            throw new IllegalArgumentException("named-agent Goal sequence would be reused");
        }
    }

    /**
     * Transfers an already-live Goal from an actor-scoped runtime at a tick
     * boundary. This is a compatibility handoff only; it does not create a
     * Goal and it does not inspect Belief state.
     */
    public synchronized void adoptExternalGoal(
            AgentGoal goal, GoalProgress progress, List<AgentGoal> history) {
        Objects.requireNonNull(goal, "goal");
        Objects.requireNonNull(progress, "progress");
        if (!identity.agentId().equals(goal.ownerAgentId())
                || !symbol.equals(goal.symbol())) {
            throw new IllegalArgumentException("external Goal identity does not match runtime");
        }
        if (goal.isTerminal()) {
            throw new IllegalArgumentException("terminal Goal cannot be adopted");
        }
        if (currentGoal != null && !currentGoal.isTerminal()) {
            throw new IllegalStateException("compatibility runtime already owns a live Goal");
        }
        goalHistory.clear();
        if (history != null) goalHistory.addAll(history);
        currentGoal = goal;
        lastProgress = progress;
        lastTerminalTick = -1;
        nextGoalSequence = Math.max(nextGoalSequence, nextSequenceAfter(history, goal));
    }

    /** Detaches the live Goal after a successful mode-boundary handoff. */
    public synchronized void detachCurrentGoalForExternalHandoff() {
        currentGoal = null;
        lastProgress = null;
        lastTerminalTick = -1;
    }

    /**
     * Restore-only lifecycle seam.  It installs already-validated immutable
     * Goal data and does not propose, evaluate, or transition a Goal.
     */
    public synchronized void restoreContinuationState(
            AgentGoal restoredCurrentGoal,
            GoalProgress restoredProgress,
            List<AgentGoal> restoredHistory,
            long restoredDecisionCycleCount,
            int restoredNextGoalSequence,
            int restoredLastTerminalTick,
            boolean restoredGoalAwarePath) {
        restoreMutationGuard.assertAllowed();
        if (restoredDecisionCycleCount < 0 || restoredNextGoalSequence < 1
                || restoredLastTerminalTick < -1) {
            throw new IllegalArgumentException("invalid named-agent continuation counters");
        }
        validateGoalOwner(identity.agentId(), symbol, restoredCurrentGoal);
        if (restoredHistory != null) {
            for (AgentGoal goal : restoredHistory) {
                validateGoalOwner(identity.agentId(), symbol, goal);
            }
        }
        if (restoredCurrentGoal != null && !restoredCurrentGoal.isTerminal()
                && restoredProgress == null) {
            throw new IllegalArgumentException("active Goal requires restored progress");
        }
        currentGoal = restoredCurrentGoal;
        lastProgress = restoredProgress;
        goalHistory.clear();
        if (restoredHistory != null) goalHistory.addAll(restoredHistory);
        decisionCycleCount = restoredDecisionCycleCount;
        nextGoalSequence = restoredNextGoalSequence;
        lastTerminalTick = restoredLastTerminalTick;
        goalAwarePath = restoredGoalAwarePath;
        refreshCadenceMode();
    }

    public void bindRestoreMutationGuard(Runnable guard) {
        restoreMutationGuard.bind(guard);
    }

    public record ContinuationState(
            int version,
            String actorId,
            String symbol,
            AgentGoal currentGoal,
            GoalProgress progress,
            List<AgentGoal> goalHistory,
            int nextGoalSequence,
            int lastTerminalTick,
            long decisionCycleCount,
            boolean goalAwarePath) {
        public static final int CURRENT_VERSION = 1;
        private static final int MAX_HISTORY_ENTRIES = 512;

        public ContinuationState {
            actorId = Objects.requireNonNull(actorId, "actorId").strip();
            symbol = Objects.requireNonNull(symbol, "symbol").strip();
            goalHistory = goalHistory == null ? List.of() : List.copyOf(goalHistory);
            if (version != CURRENT_VERSION || actorId.isEmpty() || symbol.isEmpty()
                    || nextGoalSequence < 1 || lastTerminalTick < -1
                    || decisionCycleCount < 0 || goalHistory.size() > MAX_HISTORY_ENTRIES) {
                throw new IllegalArgumentException("invalid named-agent continuation state");
            }
            if (currentGoal != null && !currentGoal.isTerminal() && progress == null) {
                throw new IllegalArgumentException("active Goal requires continuation progress");
            }
        }
    }

    private static void validateGoalOwner(String expectedActorId, String expectedSymbol,
            AgentGoal goal) {
        if (goal != null && (!expectedActorId.equals(goal.ownerAgentId())
                || !expectedSymbol.equals(goal.symbol()))) {
            throw new IllegalArgumentException("restored Goal identity does not match runtime");
        }
    }

    private void ensureGoal(AgentRuntimeContext context) {
        ensureGoal(context, null);
    }

    private void ensureGoal(
            AgentRuntimeContext context, TacticalAssessment tacticalAssessment) {
        int tick = context.tick();
        if (currentGoal != null && currentGoal.isTerminal()) {
            if (lastTerminalTick == tick) return;
            currentGoal = null;
        }

        if (currentGoal != null) {
            lastProgress = goalPolicy.evaluateProgress(currentGoal, context.accountSnapshot());
            if (lastProgress.completed()) {
                currentGoal = currentGoal.complete(tick);
                appendHistory(currentGoal);
                lastTerminalTick = tick;
                return;
            }
        }

        if (currentGoal != null && currentGoal.state() == GoalState.PAUSED && goalAwarePath) {
            RiskAssessment recovery = riskPolicy.assess(context, currentGoal, null);
            support.onRiskEvaluation(context, currentGoal, recovery);
            // A paused Goal is never replaced by a tactical direction. The
            // same tick's goal-aware evaluation decides whether it can resume.
            return;
        }

        boolean pauseResolved = currentGoal != null
                && currentGoal.state() == GoalState.PAUSED
                && goalPolicy.riskPauseResolved(context);
        if (currentGoal != null && currentGoal.state() == GoalState.PAUSED) {
            support.onPauseCondition(context, pauseResolved);
        }

        Optional<AgentGoalPolicy.GoalProposal> next = tacticalAssessment == null
                ? goalPolicy.propose(context)
                : goalPolicy.propose(context, tacticalAssessment);
        if (next.isEmpty()) return;

        if (goalAwarePath && !goalPolicy.allowsGoalProposal(next.get(), context)) return;

        if (currentGoal == null) {
            createAndActivate(next.get(), Math.toIntExact(context.settledHoldings()), tick);
            lastProgress = goalPolicy.evaluateProgress(currentGoal, context.accountSnapshot());
            return;
        }

        if (currentGoal.state() == GoalState.PAUSED
                && currentGoal.goalType() == next.get().goalType()) {
            if (pauseResolved) {
                currentGoal = currentGoal.resume(tick);
                appendHistory(currentGoal);
            }
            return;
        }

        if (currentGoal.state() == GoalState.ACTIVE
                && currentGoal.goalType() == next.get().goalType()) return;

        if (currentGoal.state() == GoalState.CREATED) {
            currentGoal = currentGoal.activate(tick);
            appendHistory(currentGoal);
            return;
        }

        if (currentGoal.state() == GoalState.ACTIVE || currentGoal.state() == GoalState.PAUSED) {
            currentGoal = currentGoal.abort(tick);
            appendHistory(currentGoal);
            createAndActivate(next.get(), Math.toIntExact(context.settledHoldings()), tick);
            lastProgress = goalPolicy.evaluateProgress(currentGoal, context.accountSnapshot());
        }
    }

    private boolean isCadenceCandidate() {
        return goalAwarePath && support.cadenceEnabled();
    }

    private void createAndActivate(
            AgentGoalPolicy.GoalProposal proposal,
            int baselineSettledShares,
            int tick) {
        String goalId = identity.agentId() + ".goal." + nextGoalSequence++;
        AgentGoal created = AgentGoal.created(
                goalId, identity.agentId(), symbol, proposal.goalType(), baselineSettledShares,
                proposal.targetDeltaShares(), tick, proposal.reasonCategory());
        appendHistory(created);
        currentGoal = created.activate(tick);
        appendHistory(currentGoal);
        lastTerminalTick = -1;
    }

    private void appendHistory(AgentGoal goal) {
        if (goalHistory.isEmpty() || !goalHistory.get(goalHistory.size() - 1).equals(goal)) {
            AgentGoal previous = goalHistory.isEmpty() ? null : goalHistory.get(goalHistory.size() - 1);
            goalHistory.add(goal);
            if (goalHistory.size() > MAX_GOAL_HISTORY_ENTRIES) goalHistory.remove(0);
            support.onGoalTransition(previous, goal);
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
        String normalized = Objects.requireNonNull(value, field).trim();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }

    /** Actor-specific evidence/cadence boundary kept outside the generic runtime. */
    public interface Support {
        default SourceEvaluationGate beforeSourceEvaluation(
                AgentRuntimeContext context, AgentGoal goal) {
            return SourceEvaluationGate.disabled();
        }

        default void recordSourceEvaluation(AgentRuntimeContext context, AgentGoal goal) { }

        default void onGateDecision(GateDecisionEvidence evidence) { }

        default void onDecision(DecisionEvidence evidence) { }

        default void onInstitutionalGateDecision(
                InstitutionalGateDecisionEvidence evidence) { }

        default void onInstitutionalDecision(
                InstitutionalDecisionEvidence evidence) { }

        default void onRiskEvaluation(
                AgentRuntimeContext context, AgentGoal goal, RiskAssessment assessment) { }

        default void onRiskPauseCause(
                AgentRuntimeContext context, AgentGoal goal, String reasonCode) { }

        default void onPauseCondition(AgentRuntimeContext context, boolean resolved) { }

        default void onGoalTransition(AgentGoal previous, AgentGoal next) { }

        default void onGoalProgress(AgentGoal goal, GoalProgress progress, int tick) { }

        default void onExecution(ExecutionEvidence evidence) { }

        default void onInstitutionalExecution(
                InstitutionalExecutionEvidence evidence) { }

        default void onCommittedTransaction(
                Transaction transaction, TransactionAttribution attribution, int tick) { }

        default void onAccountObservation(int tick, double price, AccountSnapshot account) { }

        default void onOpenOrderIds(Collection<String> openOrderIds, int tick) { }

        default void onGoalEndState(AgentGoal goal, GoalProgress progress, int tick) { }

        default String executionGateClosedReason() {
            return "execution gate is closed";
        }

        default String noActiveGoalReason() {
            return "has no active Goal";
        }

        default boolean cadenceEnabled() {
            return false;
        }

        default boolean allowsNormalOpportunity(MarketSnapshot snapshot, AgentGoal goal) {
            return true;
        }

        default void resetCadence() { }

        record SourceEvaluationGate(
                boolean enabled,
                boolean sourceAllowed,
                String reason,
                String reasonCode) {
            public SourceEvaluationGate {
                reason = reason == null ? "" : reason.strip();
                reasonCode = reasonCode == null ? "" : reasonCode.strip();
            }

            public static SourceEvaluationGate disabled() {
                return new SourceEvaluationGate(false, true, "", "CADENCE_DISABLED");
            }
        }

        record GateDecisionEvidence(
                AgentRuntimeContext context,
                AgentGoal goal,
                GoalProgress progress,
                ExecutionProposal proposal,
                boolean sourceEligible,
                boolean executionAllowed,
                boolean goalAwarePath) {
            public GateDecisionEvidence {
                context = Objects.requireNonNull(context, "context");
                proposal = Objects.requireNonNull(proposal, "proposal");
            }
        }

        record DecisionEvidence(
                AgentRuntimeContext runtimeContext,
                ExecutionContext executionContext,
                AgentGoal goal,
                ExecutionProposal proposal,
                boolean sourceEvaluated,
                TacticalAssessment tacticalAssessment,
                RiskAssessment riskAssessment,
                boolean executionAllowed,
                boolean goalAwarePath,
                int sourceSuggestedCooldownTicks,
                int sourceCommittedCooldownUntilTick) {
            public DecisionEvidence {
                runtimeContext = Objects.requireNonNull(runtimeContext, "runtimeContext");
                executionContext = Objects.requireNonNull(executionContext, "executionContext");
                goal = Objects.requireNonNull(goal, "goal");
                proposal = Objects.requireNonNull(proposal, "proposal");
                if (sourceSuggestedCooldownTicks < 0 || sourceCommittedCooldownUntilTick < 0) {
                    throw new IllegalArgumentException("source cadence values must not be negative");
                }
            }
        }

        /** Actor-scoped gate evidence; it is not a generic decision switch. */
        record InstitutionalGateDecisionEvidence(
                AgentRuntimeContext context,
                AgentGoal goal,
                ExecutionProposal proposal,
                boolean sourceEligible,
                boolean executionAllowed,
                String reasonCode) {
            public InstitutionalGateDecisionEvidence {
                context = Objects.requireNonNull(context, "context");
                proposal = Objects.requireNonNull(proposal, "proposal");
                reasonCode = reasonCode == null ? "" : reasonCode.strip();
            }
        }

        /** Actor-scoped composition evidence with no mutable domain owner. */
        record InstitutionalDecisionEvidence(
                AgentRuntimeContext runtimeContext,
                InstitutionalExecutionContext executionContext,
                AgentGoal goal,
                GoalProgress progress,
                TacticalAssessment tacticalAssessment,
                RiskAssessment riskAssessment,
                ExecutionProposal proposal,
                boolean sourceEvaluated) {
            public InstitutionalDecisionEvidence {
                runtimeContext = Objects.requireNonNull(runtimeContext, "runtimeContext");
                proposal = Objects.requireNonNull(proposal, "proposal");
            }
        }

        record ExecutionEvidence(
                OrderIntent intent,
                StrategyExecutionResult result,
                int tick,
                AgentGoal goal,
                boolean cadenceActive,
                int sourceSuggestedCooldownTicks) {
            public ExecutionEvidence {
                if (tick < 0 || sourceSuggestedCooldownTicks < 0) {
                    throw new IllegalArgumentException("execution evidence values are invalid");
                }
            }
        }

        record InstitutionalExecutionEvidence(
                OrderIntent intent,
                StrategyExecutionResult result,
                int tick,
                AgentGoal goal) {
            public InstitutionalExecutionEvidence {
                intent = Objects.requireNonNull(intent, "intent");
                result = Objects.requireNonNull(result, "result");
                if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
            }
        }
    }

    public record DecisionCycle(Optional<AgentGoal> goal, ExecutionProposal proposal) {
        public DecisionCycle {
            goal = goal == null ? Optional.empty() : goal;
            proposal = Objects.requireNonNull(proposal, "proposal");
        }
    }
}
