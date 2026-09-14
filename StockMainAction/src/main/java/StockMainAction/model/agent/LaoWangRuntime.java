package StockMainAction.model.agent;

import StockMainAction.model.RetailInvestorAI;
import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.BotStrategy;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.bot.RetailBotConfig;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.model.agent.policy.LaoWangGoalPolicyAdapter;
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
    private volatile LaoWangRuntimeMode mode = LaoWangRuntimeMode.LEGACY;
    private boolean compatibilityGoalHandoffActive;

    public LaoWangRuntime(
            AgentIdentity identity,
            String symbol,
            RetailInvestorAI owner,
            BotStrategy legacyStrategy) {
        AgentIdentity actorIdentity = Objects.requireNonNull(identity, "identity");
        if (!ACTOR_ID.equals(actorIdentity.agentId())) {
            throw new IllegalArgumentException("Lao Wang runtime identity mismatch");
        }
        if (!LEGACY_TRADER_ID.equals(actorIdentity.legacyTraderId())) {
            throw new IllegalArgumentException("Lao Wang legacy binding mismatch");
        }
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
                context, beliefView, candidate, feasibility, tactical, risk);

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

    public synchronized void requestBeliefMode(BeliefRuntimeMode mode) {
        beliefRuntime.requestMode(mode);
    }

    public synchronized void applyBeliefModeAtTick(long tick) {
        BeliefRuntimeMode previous = beliefRuntime.mode();
        beliefRuntime.applyModeAtTick(tick);
        BeliefRuntimeMode selected = beliefRuntime.mode();
        if (previous != BeliefRuntimeMode.GOAL_AWARE
                && selected == BeliefRuntimeMode.GOAL_AWARE) {
            activateGoalAwareAtBoundary(Math.toIntExact(tick));
        } else if (previous == BeliefRuntimeMode.GOAL_AWARE
                && selected != BeliefRuntimeMode.GOAL_AWARE) {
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

    public boolean isBeliefGoalShadowActive() {
        return beliefRuntime.mode() == BeliefRuntimeMode.GOAL_SHADOW
                && goalShadowRuntime.active();
    }

    public synchronized boolean isGoalAwareActive() {
        return beliefRuntime.mode() == BeliefRuntimeMode.GOAL_AWARE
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

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).trim();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
