package StockMainAction.model.agent;

import StockMainAction.model.RestoreMutationGuard;
import StockMainAction.model.CareerLaoWangBeliefOwnerSnapshot;
import StockMainAction.model.StockMarketModel;

import StockMainAction.model.RetailInvestorAI;
import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.BotStrategy;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.bot.RetailBotConfig;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.model.agent.policy.LaoWangGoalPolicyAdapter;
import StockMainAction.model.agent.policy.LaoWangGoalLifecyclePolicy;
import StockMainAction.model.agent.policy.LaoWangRiskPolicyAdapter;
import StockMainAction.model.agent.policy.AgentGoalPolicy;
import StockMainAction.model.agent.policy.LegacyRetailTacticalPolicyAdapter;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.strategy.ExecutionContext;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.GoalAwareRetailExecutionStrategy;
import StockMainAction.model.strategy.LegacyRetailExecutionStrategy;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.StrategyExecutionResult;
import StockMainAction.model.strategy.TacticalAssessment;
import StockMainAction.model.belief.ActorObservation;
import StockMainAction.model.belief.BeliefDiagnosticSnapshot;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.ObservedOrderType;
import StockMainAction.model.belief.OwnExecutionKind;
import StockMainAction.model.belief.OwnExecutionObservation;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Actor-scoped Lao Wang facade over the common Retail named-agent runtime.
 *
 * <p>The facade owns no account, portfolio, order book or price. Its only
 * mutable switch is the actor-local rollback mode; all execution remains on
 * the existing RetailInvestorAI gateway.</p>
 */
public final class LaoWangRuntime {
    private final RestoreMutationGuard restoreMutationGuard = new RestoreMutationGuard();
    public void bindRestoreMutationGuard(Runnable guard) {
        restoreMutationGuard.bind(guard);
        runtime.bindRestoreMutationGuard(guard);
        beliefRuntime.bindRestoreMutationGuard(guard);
        goalShadowRuntime.bindRestoreMutationGuard(guard);
        goalAwareRuntime.bindRestoreMutationGuard(guard);
        support.bindRestoreMutationGuard(guard);
        goalPolicy.lifecyclePolicy().bindRestoreMutationGuard(guard);
    }
    public static final String ACTOR_ID = "actor.lao_wang";
    public static final String LEGACY_TRADER_ID = "RetailInvestor3";

    private final RetailInvestorAI owner;
    private final BotStrategy legacyStrategy;
    private final LegacyRetailTacticalPolicyAdapter tacticalPolicy;
    private final LaoWangGoalPolicyAdapter goalPolicy;
    private final LaoWangRiskPolicyAdapter riskPolicy;
    private final LegacyRetailExecutionStrategy compatibilityExecutionStrategy;
    private final GoalAwareRetailExecutionStrategy goalAwareExecutionStrategy;
    private final LaoWangRuntimeSupport support;
    private final NamedAgentRuntime runtime;
    private final LaoWangBeliefRuntime beliefRuntime;
    private final LaoWangGoalShadowRuntime goalShadowRuntime;
    private final LaoWangGoalAwareRuntime goalAwareRuntime;
    private final Object sessionLifecycleLock;
    private final java.util.function.LongSupplier simulationTickProvider;
    private volatile LaoWangRuntimeMode mode = LaoWangRuntimeMode.LEGACY;
    private boolean compatibilityGoalHandoffActive;
    private boolean loadedFromV1Origin;

    public LaoWangRuntime(
            AgentIdentity identity,
            String symbol,
            RetailInvestorAI owner,
            BotStrategy legacyStrategy) {
        // Compatibility construction has no session tick authority, so depth V2 fails closed.
        this(identity, symbol, owner, legacyStrategy, new Object(), () -> -1L);
    }

    public LaoWangRuntime(
            AgentIdentity identity,
            String symbol,
            RetailInvestorAI owner,
            BotStrategy legacyStrategy,
            Object sessionLifecycleLock,
            java.util.function.LongSupplier simulationTickProvider) {
        AgentIdentity actorIdentity = Objects.requireNonNull(identity, "identity");
        if (!ACTOR_ID.equals(actorIdentity.agentId())) {
            throw new IllegalArgumentException("Lao Wang runtime identity mismatch");
        }
        if (!LEGACY_TRADER_ID.equals(actorIdentity.legacyTraderId())) {
            throw new IllegalArgumentException("Lao Wang legacy binding mismatch");
        }
        this.sessionLifecycleLock = Objects.requireNonNull(
                sessionLifecycleLock, "sessionLifecycleLock");
        this.simulationTickProvider = Objects.requireNonNull(
                simulationTickProvider, "simulationTickProvider");
        this.owner = Objects.requireNonNull(owner, "owner");
        if (!LEGACY_TRADER_ID.equals(owner.getTraderID())) {
            throw new IllegalArgumentException("Lao Wang owner must be RetailInvestor3");
        }
        if (!"RETAIL_INVESTOR".equals(owner.getTraderType())) {
            throw new IllegalArgumentException("Lao Wang owner must be a RetailInvestorAI");
        }
        this.legacyStrategy = Objects.requireNonNull(legacyStrategy, "legacyStrategy");
        this.tacticalPolicy = new LegacyRetailTacticalPolicyAdapter(legacyStrategy);
        this.goalPolicy = new LaoWangGoalPolicyAdapter();
        this.riskPolicy = new LaoWangRiskPolicyAdapter();
        this.compatibilityExecutionStrategy = new LegacyRetailExecutionStrategy(legacyStrategy);
        this.goalAwareExecutionStrategy = GoalAwareRetailExecutionStrategy
                .forLegacyRetailSource(legacyStrategy);
        this.support = new LaoWangRuntimeSupport(actorIdentity.agentId());
        this.runtime = new NamedAgentRuntime(
                actorIdentity,
                requireNonBlank(symbol, "symbol"),
                goalPolicy,
                tacticalPolicy,
                riskPolicy,
                compatibilityExecutionStrategy,
                goalAwareExecutionStrategy,
                support);
        this.beliefRuntime = new LaoWangBeliefRuntime(actorIdentity.agentId());
        this.goalShadowRuntime = new LaoWangGoalShadowRuntime(actorIdentity.agentId(), symbol);
        this.goalAwareRuntime = new LaoWangGoalAwareRuntime(
                actorIdentity, symbol, goalPolicy, riskPolicy);
        legacyStrategy.configureCooldownCommitMode(
                StockMainAction.model.bot.CooldownCommitMode.LEGACY_SOURCE_DECISION);
    }

    public synchronized NamedAgentRuntime.DecisionCycle prepare(
            MarketSnapshot snapshot,
            RetailBotConfig config,
            MarketEventDefinition.Effect eventEffect,
            boolean aggressiveOpportunity,
            boolean executionAllowed,
            int pendingOwnBuyStocks,
            double maxMarketSlippageRatio,
            ExecutionContext.TickSizeProvider tickSizeProvider,
            ExecutionContext.PriceNormalizer priceNormalizer) {
        if (isGoalAwareActive()) {
            throw new IllegalStateException(
                    "GOAL_AWARE must use LaoWangGoalAwareRuntime as the sole Goal owner");
        }
        NamedAgentRuntime.DecisionCycle cycle = runtime.prepare(
                snapshot,
                owner.getAccount().snapshot(),
                config,
                eventEffect,
                aggressiveOpportunity,
                executionAllowed,
                pendingOwnBuyStocks,
                maxMarketSlippageRatio,
                tickSizeProvider,
                priceNormalizer);
        return cycle;
    }

    /**
     * Phase2C.6 production path. The source has already been normalized to a
     * TacticalAssessment by {@link #evaluateSource}; this method composes
     * Goal + Tactical + Risk and only then delegates to the existing execution
     * strategy.
     */
    public synchronized NamedAgentRuntime.DecisionCycle prepareGoalAware(
            MarketSnapshot snapshot,
            RetailBotConfig config,
            MarketEventDefinition.Effect eventEffect,
            BeliefView beliefView,
            TacticalAssessment tactical,
            boolean aggressiveOpportunity,
            boolean executionAllowed,
            int pendingOwnBuyStocks,
            double maxMarketSlippageRatio,
            ExecutionContext.TickSizeProvider tickSizeProvider,
            ExecutionContext.PriceNormalizer priceNormalizer) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(config, "config");
        Objects.requireNonNull(beliefView, "beliefView");
        Objects.requireNonNull(tactical, "tactical");
        if (!isGoalAwareActive()) {
            throw new IllegalStateException("Lao Wang GOAL_AWARE mode is not active");
        }
        goalAwareRuntime.applyTickBoundary(snapshot.tick(), owner.getAccount().snapshot());
        AgentRuntimeContext context = AgentRuntimeContext.observation(
                runtime.identity(), snapshot, owner.getAccount().snapshot(), eventEffect,
                pendingOwnBuyStocks, 0);
        AgentGoalPolicy.GoalProposal candidate = goalPolicy.propose(context).orElse(null);
        LaoWangGoalDecisionCoordinator.CandidateFeasibility feasibility =
                candidateFeasibility(context, candidate);
        RiskAssessment risk = goalAwareRuntime.assessRisk(
                context, tacticalPolicy.decisionFor(snapshot.tick()), tactical);
        LaoWangGoalAwareRuntime.Evaluation evaluation = goalAwareRuntime.evaluateGoal(
                context, beliefView, candidate, feasibility, tactical, risk,
                beliefRuntime.pressurePolicy());

        AgentGoal actualGoal = evaluation.actualGoal();
        ExecutionProposal proposal;
        if (!executionAllowed) {
            proposal = ExecutionProposal.hold(
                    tactical.sourceAction(), support.executionGateClosedReason(),
                    StockMainAction.model.strategy.ExecutionUrgency.DEFERRED,
                    StockMainAction.model.strategy.ExecutionStyle.NORMAL,
                    "EXECUTION_GATE_CLOSED");
        } else if (actualGoal == null || actualGoal.isTerminal()
                || (actualGoal.state() != GoalState.ACTIVE
                && actualGoal.state() != GoalState.PAUSED)
                || evaluation.progress() == null) {
            String reasonCode = evaluation.decision().operation()
                    == GoalDecisionOperation.INVALIDATE
                    ? "GOAL_INVALIDATED" : "GOAL_NOT_ACTIVE";
            proposal = ExecutionProposal.hold(
                    tactical.sourceAction(), "Belief-aware Goal 目前不可執行",
                    StockMainAction.model.strategy.ExecutionUrgency.DEFERRED,
                    StockMainAction.model.strategy.ExecutionStyle.NORMAL,
                    reasonCode);
        } else {
            ExecutionContext executionContext = new ExecutionContext(
                    ACTOR_ID, snapshot, owner.getAccount().snapshot(), actualGoal,
                    evaluation.progress(), StockMainAction.model.bot.BotPersonality.CONTRARIAN,
                    eventEffect, config, snapshot.tick(), aggressiveOpportunity,
                    pendingOwnBuyStocks, maxMarketSlippageRatio,
                    tickSizeProvider, priceNormalizer);
            proposal = goalAwareExecutionStrategy.propose(
                    executionContext, tactical, risk);
        }
        goalAwareRuntime.recordDecisionEvaluation(evaluation, proposal, executionAllowed);
        return new NamedAgentRuntime.DecisionCycle(
                Optional.ofNullable(actualGoal), proposal);
    }

    public synchronized Optional<AgentGoal> ensureGoalBeforeStrategy(MarketSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        if (isGoalAwareActive()) {
            return goalAwareRuntime.currentGoal();
        }
        return runtime.ensureGoalBeforeStrategy(snapshot, owner.getAccount().snapshot());
    }

    /** Evaluates the legacy source once; NamedAgentRuntime consumes this tick cache. */
    public synchronized TacticalAssessment evaluateSource(
            MarketSnapshot snapshot, boolean aggressiveOpportunity) {
        TacticalAssessment assessment = tacticalPolicy.evaluateSource(
                snapshot, aggressiveOpportunity);
        if (isGoalAwareActive()) {
            goalAwareRuntime.recordTacticalEvaluation(snapshot.tick());
        }
        support.recordSourceEvaluation(snapshot.tick(), assessment);
        return assessment;
    }

    public synchronized Optional<GoalProgress> onAfterSettlement(
            int tick, double price, Collection<String> ownedOpenOrderIds) {
        if (isGoalAwareActive()) {
            return goalAwareRuntime.onAfterSettlement(
                    owner.getAccount().snapshot(), tick);
        }
        Optional<GoalProgress> progress = NamedAgentSettlementObserver.observe(
                runtime, owner.getAccount().snapshot(), price, tick, ownedOpenOrderIds);
        runtime.recordGoalEndState(tick);
        return progress;
    }

    public synchronized void configure(RetailBotConfig config) {
        legacyStrategy.configure(config);
    }

    public synchronized void configureEvent(MarketEventDefinition.Effect eventEffect) {
        legacyStrategy.configureEvent(eventEffect);
    }

    public synchronized void setMode(LaoWangRuntimeMode selected) {
        mode = Objects.requireNonNull(selected, "mode");
        runtime.setGoalAwarePath(selected == LaoWangRuntimeMode.CANDIDATE);
    }

    public LaoWangRuntimeMode mode() {
        return mode;
    }

    /** Exact detached Career Belief-owner copy under model -> wrapper -> runtime lock order. */
    public synchronized CareerLaoWangBeliefOwnerSnapshot.RuntimeState
            captureCareerBeliefOwnerState(
                    StockMarketModel.CareerLaoWangRuntimeCapturePermit permit,
                    LaoWangRuntimeMode modelRuntimeMode,
                    BeliefRuntimeMode modelCachedBeliefMode,
                    boolean modelDepthV2EverEnabled, boolean modelLoadedFromV1Origin) {
        Objects.requireNonNull(permit, "permit").consumeFor(this);
        StockMainAction.model.StockMarketModel.CareerLaoWangBeliefRuntimeCapturePermit child =
                permit.issueBeliefRuntimePermit(beliefRuntime);
        try {
            CareerLaoWangBeliefOwnerSnapshot.RuntimeState result =
                    beliefRuntime.captureCareerOwnerState(child, modelRuntimeMode,
                            modelCachedBeliefMode, modelDepthV2EverEnabled,
                            modelLoadedFromV1Origin, mode,
                            compatibilityGoalHandoffActive, loadedFromV1Origin);
            permit.assertConsumedActiveFor(this);
            child.assertConsumedActiveFor(beliefRuntime);
            return result;
        } finally {
            child.revoke();
        }
    }

    /** Exact detached Career copy of the separate support owner. */
    public synchronized LaoWangRuntimeSupport.ContinuationState
            captureCareerSupportOwnerState(
                    StockMarketModel.CareerLaoWangSupportRuntimeCapturePermit permit) {
        Objects.requireNonNull(permit, "permit").consumeFor(this);
        if (mode != LaoWangRuntimeMode.LEGACY || loadedFromV1Origin
                || compatibilityGoalHandoffActive) {
            throw new IllegalStateException(
                    "Career Lao Wang support capture requires the untouched legacy wrapper");
        }
        beliefRuntime.assertCareerSupportOwnerCaptureMode();
        StockMarketModel.CareerLaoWangSupportRuntimeCaptureChildPermit child =
                permit.issueSupportPermit(support);
        try {
            synchronized (support) {
                child.consumeFor(support);
                LaoWangRuntimeSupport.ContinuationState state =
                        support.captureContinuationState();
                support.validateContinuationState(
                        state, permit.captureSimulationTickFor(this));
                child.assertConsumedActiveFor(support);
                return state;
            }
        } finally {
            child.revoke();
        }
    }

    public synchronized void recordPreparedIntentExecution(
            OrderIntent intent, StrategyExecutionResult result, int tick) {
        if (isGoalAwareActive()) {
            goalAwareRuntime.recordExecutionResult(result);
        } else {
            runtime.recordPreparedIntentExecution(intent, result, tick);
        }
        recordBeliefPreparedIntentExecution(intent, result, tick);
    }

    public void recordCommittedTransaction(
            Transaction transaction, TransactionAttribution attribution, int tick) {
        if (!isGoalAwareActive()) {
            runtime.recordCommittedTransaction(transaction, attribution, tick);
        }
    }

    /** Phase2C.2 observe-only hook; it records only a primitive own-fill projection. */
    public synchronized void recordBeliefCommittedTransaction(
            Transaction transaction, TransactionAttribution attribution, int tick) {
        if (transaction == null || attribution == null) return;
        boolean buyer = attribution.buyerAgentId().map(ACTOR_ID::equals)
                .orElse(transaction.getBuyer() == owner);
        boolean seller = attribution.sellerAgentId().map(ACTOR_ID::equals)
                .orElse(transaction.getSeller() == owner);
        if (!buyer && !seller) return;
        ObservedOrderSide side = buyer ? ObservedOrderSide.BUY : ObservedOrderSide.SELL;
        int volume = Math.max(1, transaction.getVolume());
        double price = Math.max(0.0, transaction.getPrice());
        beliefRuntime.queueOwnExecution(new OwnExecutionObservation(
                tick, OwnExecutionKind.SETTLED_FILL, side,
                ObservedOrderType.fromLabel(transaction.getOrderType()),
                price, volume, true, "settled-fill"));
    }

    /** Phase2C.2 compatibility-route hook; it never changes submission semantics. */
    public synchronized void recordBeliefPreparedIntentExecution(
            OrderIntent intent, StrategyExecutionResult result, int tick) {
        if (intent == null || result == null) return;
        beliefRuntime.queueOwnExecution(new OwnExecutionObservation(
                tick,
                result.accepted() ? OwnExecutionKind.ACCEPTED : OwnExecutionKind.REJECTED,
                intent.side() == StockMainAction.model.core.OrderSide.BUY
                        ? ObservedOrderSide.BUY : ObservedOrderSide.SELL,
                ObservedOrderType.fromLabel(intent.type().name()),
                Math.max(0.0, intent.price()), intent.quantity(), result.accepted(),
                result.failureReason()));
    }

    public void requestBeliefMode(BeliefRuntimeMode mode) {
        BeliefRuntimeMode selected = Objects.requireNonNull(mode, "mode");
        synchronized (sessionLifecycleLock) {
            synchronized (this) {
                if (selected == BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2) {
                    if (loadedFromV1Origin) {
                        throw new IllegalStateException(
                                "a V1-restored session cannot enter GOAL_AWARE_DEPTH_V2");
                    }
                    if (simulationTickProvider.getAsLong() != 0L) {
                        throw new IllegalStateException(
                                "GOAL_AWARE_DEPTH_V2 can only be selected before the first tick");
                    }
                    beliefRuntime.requestDepthV2Mode();
                } else {
                    beliefRuntime.requestMode(selected);
                }
            }
        }
    }

    /** Session-local metadata installed only by detached V1 restoration. */
    public void markLoadedFromV1Origin() {
        synchronized (sessionLifecycleLock) {
            synchronized (this) {
                loadedFromV1Origin = true;
                beliefRuntime.markLoadedFromV1Origin();
            }
        }
    }

    /** Captures one exact actor-owned cut under the shared model lifecycle lock. */
    public synchronized ContinuationState captureExactContinuationState(
            boolean modelDepthV2EverEnabled, long simulationTick) {
        requireLifecycleLock();
        if (simulationTick < 0 || !beliefRuntime.hasEverRequestedDepthV2()) {
            throw new IllegalStateException("exact Lao Wang continuation requires the actor V2 latch");
        }
        if (!goalShadowRuntime.isInactiveAndEmpty()) {
            throw new IllegalStateException(
                    "GOAL_SHADOW must be inactive and empty for V2 continuation");
        }
        return new ContinuationState(ContinuationState.CURRENT_VERSION,
                simulationTick, modelDepthV2EverEnabled,
                beliefRuntime.hasEverRequestedDepthV2(), mode,
                compatibilityGoalHandoffActive, beliefRuntime.captureState(),
                runtime.captureContinuationState(),
                goalAwareRuntime.captureExactContinuationState(),
                goalPolicy.lifecyclePolicy().captureContinuationState(),
                support.captureContinuationState(), goalShadowRuntime.active(),
                loadedFromV1Origin);
    }

    /** Restores the exact actor bundle into a detached model at its captured tick. */
    public synchronized void restoreExactContinuationState(
            ContinuationState restored, long detachedSimulationTick) {
        restoreMutationGuard.assertAllowed();
        requireLifecycleLock();
        validateExactContinuationState(restored, detachedSimulationTick);

        beliefRuntime.restoreContinuationState(restored.beliefState());
        goalPolicy.lifecyclePolicy().restoreContinuationState(restored.lifecycleState());
        runtime.restoreExactContinuationState(restored.compatibilityState());
        goalAwareRuntime.restoreExactContinuationState(restored.goalAwareState());
        support.restoreContinuationState(restored.supportState());
        mode = restored.runtimeMode();
        compatibilityGoalHandoffActive = restored.compatibilityGoalHandoffActive();
    }

    public synchronized void validateExactContinuationState(
            ContinuationState restored, long detachedSimulationTick) {
        requireLifecycleLock();
        Objects.requireNonNull(restored, "restored");
        if (restored.version() != ContinuationState.CURRENT_VERSION
                || restored.simulationTick() != detachedSimulationTick
                || !restored.actorDepthV2EverRequested()
                || !restored.beliefState().depthV2EverRequested()
                || restored.loadedV1OriginGuarded()
                || restored.goalShadowActive()
                || !allowedContinuationMode(restored.beliefState().activeMode())
                || !allowedContinuationMode(restored.beliefState().requestedMode())
                || restored.goalAwareState().active()
                        != isGoalAwareMode(restored.beliefState().activeMode())
                || restored.goalAwareState().active()
                        && restored.compatibilityGoalHandoffActive()
                || restored.compatibilityGoalHandoffActive()
                        && !restored.compatibilityState().goalAwarePath()
                || !goalShadowRuntime.isInactiveAndEmpty()
                || loadedFromV1Origin) {
            throw new IllegalArgumentException("invalid Lao Wang actor continuation boundary");
        }
        validateTickBounds(restored, detachedSimulationTick);
        beliefRuntime.validateContinuationState(restored.beliefState());
        runtime.validateExactContinuationState(restored.compatibilityState());
        goalAwareRuntime.validateExactContinuationState(restored.goalAwareState());
        support.validateContinuationState(restored.supportState(), detachedSimulationTick);
        var account = owner.getAccount().snapshot();
        validateGoalProgress(restored.compatibilityState().currentGoal(),
                restored.compatibilityState().progress(), account);
        validateGoalProgress(restored.goalAwareState().currentGoal(),
                restored.goalAwareState().lastProgress(), account);
        if (!ACTOR_ID.equals(restored.supportState().snapshot().actorAgentId())
                || restored.lifecycleState() == null) {
            throw new IllegalArgumentException("invalid Lao Wang actor-owned state");
        }
    }

    private static void validateTickBounds(ContinuationState state, long tick) {
        LaoWangBeliefRuntime.RuntimeState belief = state.beliefState();
        if (belief.lastObservationTick() > tick || belief.lastUpdateTick() > tick
                || belief.currentView().observedTick() > tick) {
            throw new IllegalArgumentException("Lao Wang Belief state is ahead of its session tick");
        }
        for (var observation : belief.currentTickQueue()) {
            if (observation.tick() > tick) {
                throw new IllegalArgumentException("current own-execution queue is ahead of session");
            }
        }
        for (var observation : belief.nextTickQueue()) {
            if (observation.tick() > tick) {
                throw new IllegalArgumentException("next own-execution queue is ahead of session");
            }
        }
        var goal = state.goalAwareState();
        if (goal.lastGoalEvaluationTick() > tick || goal.lastRecordedDecisionTick() > tick
                || goal.lastRiskTick() > tick
                || goal.coordinatorState().lastEvaluatedTick() > tick
                || goal.riskState().lastEvaluationTick() != Integer.MIN_VALUE
                        && goal.riskState().lastEvaluationTick() > tick
                || state.compatibilityState().lastTerminalTick() > tick
                || state.lifecycleState().lastEvaluatedTick() > tick
                || state.supportState().lastSourceEvaluationTick() > tick) {
            throw new IllegalArgumentException("Lao Wang continuation clock is ahead of session");
        }
        long pendingBoundary = tick == Long.MAX_VALUE ? Long.MAX_VALUE : tick + 1;
        if (!goalWithinTick(goal.currentGoal(), pendingBoundary)
                || !goalWithinTick(goal.lastTerminalGoal(), pendingBoundary)
                || goal.goalHistory().stream().anyMatch(value -> !goalWithinTick(value, pendingBoundary))) {
            throw new IllegalArgumentException("Lao Wang Goal history is ahead of session");
        }
        if (goal.pendingCreate() != null
                && goal.pendingCreate().activationTick() > pendingBoundary) {
            throw new IllegalArgumentException("pending Lao Wang Goal exceeds T+1 boundary");
        }
    }

    private static boolean goalWithinTick(AgentGoal goal, long maximumTick) {
        return goal == null || goal.createdTick() <= maximumTick
                && goal.activatedTick() <= maximumTick
                && goal.updatedTick() <= maximumTick;
    }

    private void validateGoalProgress(
            AgentGoal goal, GoalProgress progress,
            StockMainAction.model.account.AccountSnapshot account) {
        if (!new GoalProgressEvaluator().isValidContinuation(goal, progress, account)) {
            throw new IllegalArgumentException(
                    "Lao Wang Goal progress is inconsistent with its continuation state");
        }
    }

    private static boolean allowedContinuationMode(BeliefRuntimeMode value) {
        return value == BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2
                || value == BeliefRuntimeMode.BELIEF_OFF;
    }

    private void requireLifecycleLock() {
        if (!Thread.holdsLock(sessionLifecycleLock)) {
            throw new IllegalStateException(
                    "Lao Wang continuation requires the model lifecycle lock");
        }
    }

    public synchronized void applyBeliefModeAtTick(long tick) {
        BeliefRuntimeMode previous = beliefRuntime.mode();
        beliefRuntime.applyModeAtTick(tick);
        BeliefRuntimeMode selected = beliefRuntime.mode();
        boolean previousGoalAware = isGoalAwareMode(previous);
        boolean selectedGoalAware = isGoalAwareMode(selected);
        if (!previousGoalAware && selectedGoalAware) {
            activateGoalAwareAtBoundary(Math.toIntExact(tick));
        } else if (previousGoalAware && !selectedGoalAware) {
            handoffGoalAwareAtBoundary(Math.toIntExact(tick));
        }
        goalShadowRuntime.applyActiveMode(selected == BeliefRuntimeMode.GOAL_SHADOW);
    }

    public BeliefRuntimeMode beliefMode() { return beliefRuntime.mode(); }
    public BeliefRuntimeMode requestedBeliefMode() { return beliefRuntime.requestedMode(); }

    public synchronized BeliefView observeBeliefPreDecision(ActorObservation observation) {
        return beliefRuntime.observePreDecision(observation);
    }

    /**
     * Evaluates the actor-private Belief→Goal shadow after the existing
     * one-tick legacy decision has already been produced.  The result cannot
     * submit an intent or mutate the production Goal/account/market path.
     */
    public synchronized LaoWangGoalShadowRuntime.Evaluation evaluateBeliefGoalShadow(
            MarketSnapshot snapshot,
            AccountSnapshot account,
            MarketEventDefinition.Effect eventEffect,
            BeliefView beliefView,
            BotDecision legacyDecision) {
        return evaluateBeliefGoalShadow(snapshot, account, eventEffect, beliefView,
                legacyDecision, null);
    }

    /**
     * Shadow-only overload carrying an owner-filtered order diagnostic cut.
     * The production execution path remains unchanged and the projection is
     * not passed into Belief interpretation.
     */
    public synchronized LaoWangGoalShadowRuntime.Evaluation evaluateBeliefGoalShadow(
            MarketSnapshot snapshot,
            AccountSnapshot account,
            MarketEventDefinition.Effect eventEffect,
            BeliefView beliefView,
            BotDecision legacyDecision,
            Collection<OwnerOpenOrderDiagnostic> openOrders) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(beliefView, "beliefView");
        if (beliefRuntime.mode() != BeliefRuntimeMode.GOAL_SHADOW) {
            throw new IllegalStateException("Lao Wang Belief Goal shadow is not active");
        }
        AgentRuntimeContext context = AgentRuntimeContext.observation(
                runtime.identity(),
                snapshot, account, eventEffect, 0, 0);
        return goalShadowRuntime.evaluate(
                context, beliefView, runtime.currentGoal().orElse(null), legacyDecision,
                openOrders);
    }

    public synchronized void onBeliefAfterSettlement(long tick) {
        beliefRuntime.onAfterSettlement(tick);
    }

    public synchronized BeliefDiagnosticSnapshot beliefDiagnosticsSnapshot() {
        return beliefRuntime.diagnosticsSnapshot();
    }

    public synchronized GoalShadowDiagnosticsSnapshot goalShadowDiagnosticsSnapshot() {
        return goalShadowRuntime.diagnosticsSnapshot();
    }

    /** Restore-only GOAL_SHADOW seam; no mode transition or policy evaluation. */
    public synchronized void restoreDetachedGoalShadowState(
            ShadowGoal current,
            ShadowGoal terminal,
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

    public boolean isBeliefGoalShadowActive() {
        return beliefRuntime.mode() == BeliefRuntimeMode.GOAL_SHADOW
                && goalShadowRuntime.active();
    }

    public synchronized boolean isGoalAwareActive() {
        return isGoalAwareMode(beliefRuntime.mode())
                && goalAwareRuntime.active();
    }

    /** True only while a live actual Goal is being continued by Phase2B. */
    public synchronized boolean isCompatibilityGoalHandoffActive() {
        return compatibilityGoalHandoffActive;
    }

    public synchronized LaoWangGoalAwareDiagnosticsSnapshot goalAwareDiagnosticsSnapshot(
            int currentTick) {
        return goalAwareRuntime.diagnosticsSnapshot(currentTick);
    }

    public synchronized Optional<AgentGoal> actualGoal() {
        return isGoalAwareActive()
                ? goalAwareRuntime.currentGoal() : runtime.currentGoal();
    }

    public void recordAccountObservation(int tick, double price) {
        runtime.recordAccountObservation(tick, price, owner.getAccount().snapshot());
    }

    public void recordOpenOrderIds(Collection<String> openOrderIds, int tick) {
        runtime.recordOpenOrderIds(openOrderIds, tick);
    }

    public synchronized LaoWangRuntimeSupport.Snapshot diagnosticsSnapshot() {
        return support.snapshot();
    }

    public RetailInvestorAI owner() {
        return owner;
    }

    public BotStrategy legacyStrategy() {
        return legacyStrategy;
    }

    public LegacyRetailTacticalPolicyAdapter tacticalPolicy() {
        return tacticalPolicy;
    }

    public LaoWangGoalPolicyAdapter goalPolicy() {
        return goalPolicy;
    }

    public LaoWangRiskPolicyAdapter riskPolicy() {
        return riskPolicy;
    }

    public GoalAwareRetailExecutionStrategy goalAwareExecutionStrategy() {
        return goalAwareExecutionStrategy;
    }

    public NamedAgentRuntime runtime() {
        return runtime;
    }

    /** Runtime-only detached capture seam; it never consumes Belief queues. */
    public LaoWangBeliefRuntime beliefRuntime() {
        return beliefRuntime;
    }

    /** Runtime-only detached capture seam for the actor-private Goal owner. */
    public LaoWangGoalAwareRuntime goalAwareRuntimeForVerification() {
        return goalAwareRuntime;
    }

    /** Restore-only mode seam; unlike the public setter it does not queue or apply a handoff. */
    public synchronized void restoreDetachedBeliefState(
            LaoWangRuntimeMode restoredMode,
            LaoWangBeliefRuntime.RuntimeState restoredBeliefState) {
        restoreMutationGuard.assertAllowed();
        Objects.requireNonNull(restoredMode, "restoredMode");
        Objects.requireNonNull(restoredBeliefState, "restoredBeliefState");
        if (restoredBeliefState.activeMode() == BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2
                || restoredBeliefState.requestedMode() == BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2) {
            throw new IllegalArgumentException("GOAL_AWARE_DEPTH_V2 sessions cannot be restored");
        }
        mode = restoredMode;
        beliefRuntime.restoreContinuationState(restoredBeliefState);
        runtime.setGoalAwarePath(mode == LaoWangRuntimeMode.CANDIDATE
                && !isGoalAwareMode(beliefRuntime.mode()));
        compatibilityGoalHandoffActive = mode == LaoWangRuntimeMode.CANDIDATE
                && !isGoalAwareMode(beliefRuntime.mode());
    }

    /** Restores the detached Career Belief owner without applying a mode handoff. */
    public synchronized void restoreCareerBeliefOwnerStateFromModel(
            CareerLaoWangBeliefOwnerSnapshot.RuntimeState ownerState) {
        restoreMutationGuard.assertAllowed();
        Objects.requireNonNull(ownerState, "ownerState");
        if (ownerState.wrapperRuntimeMode() != LaoWangRuntimeMode.LEGACY
                || ownerState.compatibilityGoalHandoffActive()
                || ownerState.wrapperLoadedFromV1Origin()
                || ownerState.beliefRuntimeLoadedFromV1Origin()
                || ownerState.maxDiagnosticEntries() != beliefRuntime.maxDiagnosticEntries()
                || loadedFromV1Origin || beliefRuntime.loadedFromV1Origin()) {
            throw new IllegalArgumentException(
                    "Career Lao Wang Belief wrapper state is unsupported");
        }
        LaoWangBeliefRuntime.RuntimeState beliefState =
                new LaoWangBeliefRuntime.RuntimeState(ownerState.activeMode(),
                        ownerState.requestedMode(), ownerState.lastObservationTick(),
                        ownerState.lastUpdateTick(), ownerState.updateCount(),
                        ownerState.duplicateUpdateCount(), ownerState.currentView(),
                        ownerState.currentTickQueue(), ownerState.nextTickQueue(),
                        ownerState.trace(), ownerState.depthV2EverRequested(),
                        ownerState.engineState(), ownerState.lastEvidence());
        beliefRuntime.validateContinuationState(beliefState);
        restoreDetachedBeliefState(ownerState.wrapperRuntimeMode(), beliefState);
        compatibilityGoalHandoffActive = ownerState.compatibilityGoalHandoffActive();
        loadedFromV1Origin = ownerState.wrapperLoadedFromV1Origin();
        if (!matchesCareerBeliefRuntimeState(ownerState)) {
            throw new IllegalStateException("Career Lao Wang Belief detached readback failed");
        }
    }

    /** Restores Lao Wang's separately captured support owner at the same tick boundary. */
    public synchronized void restoreCareerSupportOwnerStateFromModel(
            LaoWangRuntimeSupport.ContinuationState restored, long simulationTick) {
        restoreMutationGuard.assertAllowed();
        Objects.requireNonNull(restored, "restored");
        if (mode != LaoWangRuntimeMode.LEGACY || loadedFromV1Origin
                || compatibilityGoalHandoffActive
                || beliefRuntime.mode() != BeliefRuntimeMode.BELIEF_OFF
                || beliefRuntime.loadedFromV1Origin()) {
            throw new IllegalStateException(
                    "Career Lao Wang support restore requires the untouched legacy wrapper");
        }
        support.validateContinuationState(restored, simulationTick);
        support.restoreContinuationState(restored);
        if (!support.captureContinuationState().equals(restored)) {
            throw new IllegalStateException("Career Lao Wang support detached readback failed");
        }
    }

    private boolean matchesCareerBeliefRuntimeState(
            CareerLaoWangBeliefOwnerSnapshot.RuntimeState expected) {
        LaoWangBeliefRuntime.RuntimeState actual = beliefRuntime.captureState();
        return mode == expected.wrapperRuntimeMode()
                && compatibilityGoalHandoffActive
                        == expected.compatibilityGoalHandoffActive()
                && loadedFromV1Origin == expected.wrapperLoadedFromV1Origin()
                && beliefRuntime.loadedFromV1Origin()
                        == expected.beliefRuntimeLoadedFromV1Origin()
                && beliefRuntime.maxDiagnosticEntries() == expected.maxDiagnosticEntries()
                && actual.activeMode() == expected.activeMode()
                && actual.requestedMode() == expected.requestedMode()
                && actual.depthV2EverRequested() == expected.depthV2EverRequested()
                && actual.lastObservationTick() == expected.lastObservationTick()
                && actual.lastUpdateTick() == expected.lastUpdateTick()
                && actual.updateCount() == expected.updateCount()
                && actual.duplicateUpdateCount() == expected.duplicateUpdateCount()
                && actual.currentView().equals(expected.currentView())
                && actual.currentTickQueue().equals(expected.currentTickQueue())
                && actual.nextTickQueue().equals(expected.nextTickQueue())
                && actual.trace().equals(expected.trace())
                && Objects.equals(actual.engineContinuation(), expected.engineState())
                && actual.lastEvidence().equals(expected.lastEvidence());
    }

    private void activateGoalAwareAtBoundary(int tick) {
        if (compatibilityGoalHandoffActive) {
            Optional<AgentGoal> goal = runtime.currentGoal();
            Optional<GoalProgress> progress = runtime.lastProgress();
            if (goal.isPresent() && progress.isPresent()
                    && !goal.get().isTerminal()) {
                goalAwareRuntime.activateFresh();
                goalAwareRuntime.adoptCompatibilityGoal(
                        goal.get(), progress.get(), runtime.goalHistory(), tick);
                runtime.detachCurrentGoalForExternalHandoff();
            } else {
                goalAwareRuntime.activateFresh();
            }
            runtime.setGoalAwarePath(false);
            compatibilityGoalHandoffActive = false;
        } else {
            goalAwareRuntime.activateFresh();
        }
    }

    private void handoffGoalAwareAtBoundary(int tick) {
        Optional<LaoWangGoalAwareRuntime.Handoff> handoff = goalAwareRuntime.handoffState();
        if (handoff.isPresent()) {
            runtime.adoptExternalGoal(
                    handoff.get().goal(), handoff.get().progress(), handoff.get().history());
            runtime.setGoalAwarePath(true);
            compatibilityGoalHandoffActive = true;
        }
        goalAwareRuntime.deactivateAfterHandoff();
    }

    private static LaoWangGoalDecisionCoordinator.CandidateFeasibility candidateFeasibility(
            AgentRuntimeContext context, AgentGoalPolicy.GoalProposal candidate) {
        if (candidate == null) return LaoWangGoalDecisionCoordinator.CandidateFeasibility.NO_ACCOUNT_CANDIDATE;
        double price = context.marketSnapshot().price();
        if (!Double.isFinite(price) || price <= 0.0) {
            return LaoWangGoalDecisionCoordinator.CandidateFeasibility.INVALID_MARKET;
        }
        AccountSnapshot account = context.accountSnapshot();
        if (candidate.goalType() == GoalType.BUILD_POSITION) {
            double minimumCents = Math.ceil(price * 100.0);
            if (account.availableCashCents() <= 0 || account.availableCashCents() < minimumCents) {
                return LaoWangGoalDecisionCoordinator.CandidateFeasibility.NO_CASH_CAPACITY;
            }
        } else if (account.availableStocks() <= 0) {
            return LaoWangGoalDecisionCoordinator.CandidateFeasibility.NO_SETTLED_SHARES;
        }
        return LaoWangGoalDecisionCoordinator.CandidateFeasibility.ELIGIBLE;
    }

    private static boolean isGoalAwareMode(BeliefRuntimeMode mode) {
        return mode == BeliefRuntimeMode.GOAL_AWARE
                || mode == BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2;
    }

    public record ContinuationState(
            int version,
            long simulationTick,
            boolean modelDepthV2EverEnabled,
            boolean actorDepthV2EverRequested,
            LaoWangRuntimeMode runtimeMode,
            boolean compatibilityGoalHandoffActive,
            LaoWangBeliefRuntime.RuntimeState beliefState,
            NamedAgentRuntime.ContinuationState compatibilityState,
            LaoWangGoalAwareRuntime.ContinuationState goalAwareState,
            LaoWangGoalLifecyclePolicy.ContinuationState lifecycleState,
            LaoWangRuntimeSupport.ContinuationState supportState,
            boolean goalShadowActive,
            boolean loadedV1OriginGuarded) {
        public static final int CURRENT_VERSION = 1;

        public ContinuationState(
                int version,
                long simulationTick,
                boolean modelDepthV2EverEnabled,
                boolean actorDepthV2EverRequested,
                LaoWangRuntimeMode runtimeMode,
                boolean compatibilityGoalHandoffActive,
                LaoWangBeliefRuntime.RuntimeState beliefState,
                NamedAgentRuntime.ContinuationState compatibilityState,
                LaoWangGoalAwareRuntime.ContinuationState goalAwareState,
                LaoWangGoalLifecyclePolicy.ContinuationState lifecycleState,
                LaoWangRuntimeSupport.ContinuationState supportState,
                boolean goalShadowActive) {
            this(version, simulationTick, modelDepthV2EverEnabled,
                    actorDepthV2EverRequested, runtimeMode, compatibilityGoalHandoffActive,
                    beliefState, compatibilityState, goalAwareState, lifecycleState,
                    supportState, goalShadowActive, false);
        }

        public ContinuationState {
            runtimeMode = Objects.requireNonNull(runtimeMode, "runtimeMode");
            beliefState = Objects.requireNonNull(beliefState, "beliefState");
            compatibilityState = Objects.requireNonNull(compatibilityState, "compatibilityState");
            goalAwareState = Objects.requireNonNull(goalAwareState, "goalAwareState");
            lifecycleState = Objects.requireNonNull(lifecycleState, "lifecycleState");
            supportState = Objects.requireNonNull(supportState, "supportState");
            if (version != CURRENT_VERSION || simulationTick < 0) {
                throw new IllegalArgumentException("invalid Lao Wang actor continuation state");
            }
        }
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).trim();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
