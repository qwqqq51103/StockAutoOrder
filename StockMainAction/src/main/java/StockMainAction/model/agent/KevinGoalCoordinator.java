package StockMainAction.model.agent;

import StockMainAction.model.RetailInvestorAI;
import StockMainAction.model.KevinNewsObservation;
import StockMainAction.model.CareerKevinCadenceSupportOwnerSnapshot;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.bot.BotPersonality;
import StockMainAction.model.bot.BotStrategy;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.bot.RetailBotConfig;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.model.agent.policy.KevinGoalPolicyAdapter;
import StockMainAction.model.agent.policy.KevinRiskPolicyAdapter;
import StockMainAction.model.agent.policy.KevinTacticalPolicyAdapter;
import StockMainAction.model.strategy.ExecutionContext;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.GoalAwareRetailExecutionStrategy;
import StockMainAction.model.strategy.LegacyRetailExecutionStrategy;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.StrategyExecutionResult;
import StockMainAction.model.core.Transaction;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Kevin public compatibility facade.
 *
 * <p>The facade intentionally preserves the Phase2B public API and the three
 * rollback modes. NamedAgentRuntime now owns Goal/tactical/risk/cadence
 * orchestration; this class only supplies Kevin's owner snapshot and
 * translates the runtime result back to the historical facade type.</p>
 */
public final class KevinGoalCoordinator {
    /** One-use authority for the exact Kevin tactical-cache child copy. */
    public static final class CareerKevinTacticalCapturePermit {
        private final KevinGoalCoordinator coordinator;
        private final StockMarketModel.CareerKevinCoordinatorCapturePermit modelPermit;
        private final KevinTacticalPolicyAdapter adapter;
        private final Thread issuingThread;
        private boolean active = true;
        private boolean consumed;

        private CareerKevinTacticalCapturePermit(KevinGoalCoordinator coordinator,
                StockMarketModel.CareerKevinCoordinatorCapturePermit modelPermit,
                KevinTacticalPolicyAdapter adapter) {
            this.coordinator = Objects.requireNonNull(coordinator, "coordinator");
            this.modelPermit = Objects.requireNonNull(modelPermit, "modelPermit");
            this.adapter = Objects.requireNonNull(adapter, "adapter");
            this.issuingThread = Thread.currentThread();
        }

        public void consumeFor(KevinTacticalPolicyAdapter candidate) {
            synchronized (this) {
                if (!active || consumed) {
                    throw new IllegalStateException(
                            "Career Kevin tactical permit is inactive or used");
                }
                consumed = true;
            }
            if (candidate != adapter || Thread.currentThread() != issuingThread
                    || !Thread.holdsLock(coordinator) || !modelPermit.isActiveOnIssuingThread()) {
                throw new IllegalStateException(
                        "Career Kevin tactical permit binding is invalid");
            }
        }

        public void revoke() {
            synchronized (this) { active = false; }
        }
    }

    private final String ownerAgentId;
    private final RetailInvestorAI owner;
    private final BotStrategy legacyStrategy;
    private final LegacyRetailExecutionStrategy compatibilityExecutionStrategy;
    private final GoalAwareRetailExecutionStrategy goalAwareExecutionStrategy;
    private final KevinRuntimeSupport runtimeSupport;
    private final KevinTacticalPolicyAdapter tacticalPolicy;
    private final NamedAgentRuntime runtime;
    private final RiskRecoveryPolicy riskRecoveryPolicy;
    private volatile KevinGoalStrategyMode strategyMode = KevinGoalStrategyMode.PHASE2B_COMPATIBILITY;

    public KevinGoalCoordinator(
            String ownerAgentId,
            RetailInvestorAI owner,
            BotStrategy legacyStrategy,
            BotPersonality personality) {
        this(ownerAgentId, "STOCK", owner, legacyStrategy, personality,
                new LegacyKevinGoalPolicy(), new GoalProgressEvaluator(),
                new RiskRecoveryPolicy());
    }

    public KevinGoalCoordinator(
            String ownerAgentId,
            String symbol,
            RetailInvestorAI owner,
            BotStrategy legacyStrategy,
            BotPersonality personality) {
        this(ownerAgentId, symbol, owner, legacyStrategy, personality,
                new LegacyKevinGoalPolicy(), new GoalProgressEvaluator(),
                new RiskRecoveryPolicy());
    }

    public KevinGoalCoordinator(
            String ownerAgentId,
            RetailInvestorAI owner,
            BotStrategy legacyStrategy,
            BotPersonality personality,
            LegacyKevinGoalPolicy goalPolicy,
            GoalProgressEvaluator progressEvaluator) {
        this(ownerAgentId, "STOCK", owner, legacyStrategy, personality,
                goalPolicy, progressEvaluator, new RiskRecoveryPolicy());
    }

    public KevinGoalCoordinator(
            String ownerAgentId,
            RetailInvestorAI owner,
            BotStrategy legacyStrategy,
            BotPersonality personality,
            LegacyKevinGoalPolicy goalPolicy,
            GoalProgressEvaluator progressEvaluator,
            RiskRecoveryPolicy riskRecoveryPolicy) {
        this(ownerAgentId, "STOCK", owner, legacyStrategy, personality,
                goalPolicy, progressEvaluator, riskRecoveryPolicy);
    }

    private KevinGoalCoordinator(
            String ownerAgentId,
            String symbol,
            RetailInvestorAI owner,
            BotStrategy legacyStrategy,
            BotPersonality personality,
            LegacyKevinGoalPolicy goalPolicy,
            GoalProgressEvaluator progressEvaluator,
            RiskRecoveryPolicy riskRecoveryPolicy) {
        this.ownerAgentId = requireNonBlank(ownerAgentId, "ownerAgentId");
        this.owner = Objects.requireNonNull(owner, "owner");
        BotStrategy source = Objects.requireNonNull(legacyStrategy, "legacyStrategy");
        LegacyKevinGoalPolicy frozenGoalPolicy = Objects.requireNonNull(goalPolicy, "goalPolicy");
        GoalProgressEvaluator frozenProgressEvaluator = Objects.requireNonNull(
                progressEvaluator, "progressEvaluator");
        RiskRecoveryPolicy frozenRiskPolicy = Objects.requireNonNull(
                riskRecoveryPolicy, "riskRecoveryPolicy");
        this.riskRecoveryPolicy = frozenRiskPolicy;

        AgentIdentity identity = new AgentIdentity(
                this.ownerAgentId,
                owner.getDisplayName(),
                "RETAIL",
                owner.getTraderID(),
                owner.getTraderType(),
                true,
                "Kevin named retail actor");
        this.legacyStrategy = source;
        this.compatibilityExecutionStrategy = new LegacyRetailExecutionStrategy(source);
        this.goalAwareExecutionStrategy = new GoalAwareRetailExecutionStrategy(
                source,
                new StockMainAction.model.strategy.BotDecisionToOrderIntentAdapter(),
                new StockMainAction.model.strategy.LegacyBotDecisionTacticalAdapter(),
                frozenRiskPolicy);
        KevinTacticalPolicyAdapter tacticalPolicy = new KevinTacticalPolicyAdapter(source);
        this.tacticalPolicy = tacticalPolicy;
        this.runtimeSupport = new KevinRuntimeSupport(new KevinCadencePolicy(), tacticalPolicy);
        this.runtime = new NamedAgentRuntime(
                identity,
                requireNonBlank(symbol, "symbol"),
                new KevinGoalPolicyAdapter(frozenGoalPolicy, frozenProgressEvaluator, personality),
                tacticalPolicy,
                new KevinRiskPolicyAdapter(frozenRiskPolicy, tacticalPolicy),
                this.compatibilityExecutionStrategy,
                this.goalAwareExecutionStrategy,
                runtimeSupport);
        // Preserve the historical construction-time source cadence mode.
        source.configureCooldownCommitMode(
                StockMainAction.model.bot.CooldownCommitMode.LEGACY_SOURCE_DECISION);
    }

    public synchronized DecisionCycle prepare(
            MarketSnapshot snapshot,
            RetailBotConfig config,
            MarketEventDefinition.Effect eventEffect,
            boolean aggressiveOpportunity,
            boolean executionAllowed,
            int pendingOwnBuyStocks,
            double maxMarketSlippageRatio,
            ExecutionContext.TickSizeProvider tickSizeProvider,
            ExecutionContext.PriceNormalizer priceNormalizer) {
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
        return new DecisionCycle(cycle.goal(), cycle.proposal());
    }

    /** Root/model-authorized exact copy of Kevin's cadence, support, and tactical caches. */
    public synchronized CareerKevinCadenceSupportOwnerSnapshot
            captureCareerKevinCadenceSupportOwnerSnapshotFromModel(
                    StockMarketModel.CareerKevinCoordinatorCapturePermit modelPermit) {
        Objects.requireNonNull(modelPermit, "modelPermit");
        modelPermit.consumeForCoordinator(this);
        modelPermit.assertConsumedActiveFor(this, owner, legacyStrategy, runtime);
        if (!CareerKevinCadenceSupportOwnerSnapshot.ACTOR_ID.equals(ownerAgentId)
                || runtime.getClass() != NamedAgentRuntime.class
                || !runtime.matchesKevinCadenceCaptureBindings(ownerAgentId,
                        modelPermit.captureSymbolForCoordinator(this), runtimeSupport,
                        tacticalPolicy)
                || tacticalPolicy.getClass() != KevinTacticalPolicyAdapter.class
                || tacticalPolicy.source() != legacyStrategy) {
            throw new IllegalStateException(
                    "Career Kevin coordinator child binding is invalid");
        }

        KevinRuntimeSupport.CareerCaptureState supportState =
                runtimeSupport.captureCareerKevinCadenceSupportState();
        modelPermit.assertConsumedActiveFor(this, owner, legacyStrategy, runtime);

        CareerKevinTacticalCapturePermit tacticalPermit =
                new CareerKevinTacticalCapturePermit(this, modelPermit, tacticalPolicy);
        CareerKevinCadenceSupportOwnerSnapshot.TacticalState tacticalState;
        try {
            tacticalState = tacticalPolicy.captureCareerKevinTacticalStateFromCoordinator(
                    tacticalPermit);
        } finally {
            tacticalPermit.revoke();
        }
        modelPermit.assertConsumedActiveFor(this, owner, legacyStrategy, runtime);
        return modelPermit.completeForCoordinator(this,
                supportState.cadencePolicyState(), supportState.supportState(), tacticalState);
    }

    public synchronized void bindCareerOwnerRestoreMutationGuard(Runnable ownerGuard) {
        Objects.requireNonNull(ownerGuard, "ownerGuard");
        runtimeSupport.bindCareerOwnerRestoreMutationGuard(ownerGuard);
        tacticalPolicy.bindCareerOwnerRestoreMutationGuard(ownerGuard);
    }

    /** Restores only the fixed Career cadence/support/tactical cache owner. */
    public synchronized void restoreCareerCadenceSupportOwnerFromModel(
            CareerKevinCadenceSupportOwnerSnapshot snapshot,
            StockMarketModel.CareerKevinCoordinatorRestorePermit permit) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(permit, "permit");
        permit.consumeForCoordinator(this, owner, legacyStrategy, runtime, snapshot);
        if (!CareerKevinCadenceSupportOwnerSnapshot.ACTOR_ID.equals(ownerAgentId)
                || runtime.getClass() != NamedAgentRuntime.class
                || tacticalPolicy.getClass() != KevinTacticalPolicyAdapter.class
                || tacticalPolicy.source() != legacyStrategy) {
            throw new IllegalStateException("Career Kevin restore coordinator binding is invalid");
        }
        runtimeSupport.restoreCareerKevinCadenceSupportState(
                snapshot.cadencePolicyState(), snapshot.supportState());
        tacticalPolicy.restoreCareerOwnerState(snapshot.tacticalState());
        KevinRuntimeSupport.CareerCaptureState actualSupport =
                runtimeSupport.captureCareerKevinCadenceSupportState();
        if (!actualSupport.cadencePolicyState().equals(snapshot.cadencePolicyState())
                || !actualSupport.supportState().equals(snapshot.supportState())) {
            throw new IllegalStateException(
                    "Career Kevin cadence/support detached readback failed");
        }
        // The paired BotStrategy owner restores its cooldown mode as a separate snapshot field.
    }

    /** Root/model-authorized exact copy of the single shared Kevin risk policy owner. */
    public synchronized CareerKevinRiskRecoveryOwnerSnapshot
            captureCareerKevinRiskRecoveryOwnerSnapshotFromModel(
                    StockMarketModel.CareerKevinRiskRecoveryCoordinatorCapturePermit modelPermit) {
        Objects.requireNonNull(modelPermit, "modelPermit");
        modelPermit.consumeForCoordinator(this);
        modelPermit.assertConsumedActiveFor(this);
        if (!CareerKevinRiskRecoveryOwnerSnapshot.ACTOR_ID.equals(ownerAgentId)
                || riskRecoveryPolicy == null || runtime.getClass() != NamedAgentRuntime.class
                || tacticalPolicy.getClass() != KevinTacticalPolicyAdapter.class
                || tacticalPolicy.source() != legacyStrategy) {
            throw new IllegalStateException(
                    "Career Kevin risk coordinator binding is invalid");
        }

        RiskRecoveryPolicy.OwnerState state = riskRecoveryPolicy.captureOwnerState();
        modelPermit.assertConsumedActiveFor(this);
        return new CareerKevinRiskRecoveryOwnerSnapshot(
                modelPermit.captureIdentityForCoordinator(this),
                CareerKevinRiskRecoveryOwnerSnapshot.PolicyState.copyOf(state));
    }

    /** Restores the exact Kevin risk episode after mode callbacks have completed. */
    public synchronized void restoreCareerKevinRiskRecoveryOwnerFromModel(
            CareerKevinRiskRecoveryOwnerSnapshot snapshot,
            StockMarketModel.CareerKevinRiskRecoveryCoordinatorRestorePermit permit) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(permit, "permit");
        permit.consumeForCoordinator(this, owner, legacyStrategy, runtime, snapshot);
        if (!CareerKevinRiskRecoveryOwnerSnapshot.ACTOR_ID.equals(ownerAgentId)
                || riskRecoveryPolicy == null || runtime.getClass() != NamedAgentRuntime.class
                || tacticalPolicy.getClass() != KevinTacticalPolicyAdapter.class
                || tacticalPolicy.source() != legacyStrategy
                || !runtime.matchesCareerKevinRiskRecoveryPolicy(riskRecoveryPolicy)
                || goalAwareExecutionStrategy.riskRecoveryPolicy() != riskRecoveryPolicy) {
            throw new IllegalStateException("Career Kevin risk restore coordinator binding is invalid");
        }
        riskRecoveryPolicy.restoreCareerOwnerState(snapshot.policyState());
        if (!CareerKevinRiskRecoveryOwnerSnapshot.PolicyState.copyOf(
                riskRecoveryPolicy.captureOwnerState()).equals(snapshot.policyState())) {
            throw new IllegalStateException(
                    "Career Kevin risk-recovery detached readback failed");
        }
    }

    public synchronized Optional<AgentGoal> ensureGoalBeforeStrategy(MarketSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        return runtime.ensureGoalBeforeStrategy(snapshot, owner.getAccount().snapshot());
    }

    public synchronized Optional<GoalProgress> onAfterSettlement(int tick) {
        return runtime.onAfterSettlement(owner.getAccount().snapshot(), tick);
    }

    /** Shared post-settlement observation path used by the composition root. */
    public synchronized Optional<GoalProgress> onAfterSettlement(
            int tick, double price, Collection<String> ownedOpenOrderIds) {
        return NamedAgentSettlementObserver.observe(
                runtime, owner.getAccount().snapshot(), price, tick, ownedOpenOrderIds);
    }

    public synchronized void configure(RetailBotConfig config) {
        compatibilityExecutionStrategy.configure(config);
        goalAwareExecutionStrategy.configure(config);
    }

    public synchronized void configureEvent(MarketEventDefinition.Effect eventEffect) {
        compatibilityExecutionStrategy.configureEvent(eventEffect);
        goalAwareExecutionStrategy.configureEvent(eventEffect);
    }

    public synchronized void configureNewsObservation(KevinNewsObservation observation) {
        Objects.requireNonNull(observation, "observation");
        if (!ownerAgentId.equals(observation.recipient().value())) {
            throw new IllegalArgumentException("News observation belongs to another actor");
        }
        tacticalPolicy.configureNewsObservation(observation);
    }

    public synchronized void setStrategyMode(KevinGoalStrategyMode mode) {
        strategyMode = Objects.requireNonNull(mode, "mode");
        runtime.setGoalAwarePath(mode == KevinGoalStrategyMode.PHASE2B2_GOAL_AWARE);
    }

    public KevinGoalStrategyMode strategyMode() {
        return strategyMode;
    }

    public String ownerAgentId() {
        return ownerAgentId;
    }

    public synchronized Optional<AgentGoal> currentGoal() {
        return runtime.currentGoal();
    }

    public synchronized Optional<GoalProgress> lastProgress() {
        return runtime.lastProgress();
    }

    public synchronized List<AgentGoal> goalHistory() {
        return runtime.goalHistory();
    }

    public synchronized long decisionCycleCount() {
        return runtime.decisionCycleCount();
    }

    /** Runtime-only continuation seam; no account or order ownership is transferred. */
    public NamedAgentRuntime runtime() {
        return runtime;
    }

    public BotStrategy legacyStrategy() {
        return legacyStrategy;
    }

    public synchronized void setCadenceProfile(KevinCadenceProfile profile) {
        runtimeSupport.configureCadence(Objects.requireNonNull(profile, "profile"));
        runtime.refreshCadenceMode();
    }

    public synchronized KevinCadenceProfile cadenceProfile() {
        return runtimeSupport.cadenceProfile();
    }

    public synchronized boolean isCadenceCandidateEnabled() {
        return runtime.isCadenceCandidateEnabled();
    }

    public synchronized boolean canTakeOpportunity(MarketSnapshot snapshot) {
        return runtime.canTakeOpportunity(snapshot);
    }

    public synchronized void recordPreparedIntentExecution(
            OrderIntent intent, StrategyExecutionResult result, int tick) {
        runtime.recordPreparedIntentExecution(intent, result, tick);
    }

    public void recordCommittedTransaction(
            Transaction transaction, TransactionAttribution attribution, int tick) {
        runtime.recordCommittedTransaction(transaction, attribution, tick);
    }

    public void recordAccountObservation(int tick, double price) {
        runtime.recordAccountObservation(tick, price, owner.getAccount().snapshot());
    }

    public void recordOpenOrderIds(Collection<String> openOrderIds, int tick) {
        runtime.recordOpenOrderIds(openOrderIds, tick);
    }

    public synchronized void recordGoalEndState(int tick) {
        runtime.recordGoalEndState(tick);
    }

    public synchronized KevinGoalDiagnosticsSnapshot diagnosticsSnapshot() {
        return runtimeSupport.diagnosticsSnapshot(runtime.goalHistory().size());
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).trim();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }

    public record DecisionCycle(Optional<AgentGoal> goal, ExecutionProposal proposal) {
        public DecisionCycle {
            goal = goal == null ? Optional.empty() : goal;
            proposal = Objects.requireNonNull(proposal, "proposal");
        }
    }
}
