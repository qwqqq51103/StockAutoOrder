package StockMainAction.model;

import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.Stock;
import StockMainAction.model.core.Trader;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.StrategyExecutionResult;
import StockMainAction.model.user.UserAccount;
import java.util.Objects;
import java.util.Random;

/** Directional institutional NPC. It never mutates cash/inventory outside the normal matching pipeline. */
public final class InstitutionalTraderAI implements Trader {
    public enum Type {
        FOREIGN("FOREIGN", "外資", MarketEventDefinition.Role.FOREIGN, 11, .34, .006, .018, .36, .18, .08),
        INVESTMENT_TRUST("INVESTMENT_TRUST", "投信", MarketEventDefinition.Role.INVESTMENT_TRUST, 8, .30, .004, .012, .28, .30, .12),
        DEALER("DEALER", "自營商", MarketEventDefinition.Role.DEALER, 4, .22, .002, .008, .16, .18, .42);

        final String code, label;
        final MarketEventDefinition.Role eventRole;
        final int baseCooldown;
        final double maxPosition, minCashRatio, maxCashRatio, trendWeight, meanWeight, patternWeight;
        Type(String code, String label, MarketEventDefinition.Role eventRole, int baseCooldown,
                double maxPosition, double minCashRatio, double maxCashRatio,
                double trendWeight, double meanWeight, double patternWeight) {
            this.code = code; this.label = label; this.eventRole = eventRole; this.baseCooldown = baseCooldown;
            this.maxPosition = maxPosition; this.minCashRatio = minCashRatio; this.maxCashRatio = maxCashRatio;
            this.trendWeight = trendWeight; this.meanWeight = meanWeight; this.patternWeight = patternWeight;
        }
        public String code() { return code; }
        public String label() { return label; }
        public int baseCooldown() { throw strategyProfileUnavailable(); }
        public double maxPosition() { throw strategyProfileUnavailable(); }
        public double minCashRatio() { throw strategyProfileUnavailable(); }
        public double maxCashRatio() { throw strategyProfileUnavailable(); }
        public double trendWeight() { throw strategyProfileUnavailable(); }
        public double meanWeight() { throw strategyProfileUnavailable(); }
        public double patternWeight() { throw strategyProfileUnavailable(); }
        public int maxQuantity() {
            throw strategyProfileUnavailable();
        }

        int configuredBaseCooldown() { return baseCooldown; }
        double configuredMaxPosition() { return maxPosition; }
        double configuredMinCashRatio() { return minCashRatio; }
        double configuredMaxCashRatio() { return maxCashRatio; }
        double configuredTrendWeight() { return trendWeight; }
        double configuredMeanWeight() { return meanWeight; }
        double configuredPatternWeight() { return patternWeight; }
        int configuredMaxQuantity() {
            return this == FOREIGN ? 8_000 : this == INVESTMENT_TRUST ? 4_000 : 2_000;
        }

        private static IllegalStateException strategyProfileUnavailable() {
            return new IllegalStateException("Institutional strategy profile is not publicly available");
        }
    }

    private final Type type;
    private final String displayName;
    private final StockMarketModel model;
    private final OrderBook orderBook;
    private final Stock stock;
    private final UserAccount account;
    private final Random random;
    private final double initialAssets;
    private final InstitutionalDecisionSource decisionSource;
    private final InstitutionalLegacyCadenceAdapter legacyCadence;
    private int cooldown;
    private String status = "觀察市場";
    private int runtimeTraceTick = -1;
    private InstitutionalLegacyCadenceAdapter.Gate lastCadenceGate;
    private InstitutionalDecision lastDecision;
    private OrderIntent lastIntent;
    private StrategyExecutionResult lastExecutionResult;
    private boolean sourceEvaluated;
    private boolean careerLegacyCadenceTransferred;

    public InstitutionalTraderAI(Type type, int number, double cash, int stocks,
            StockMarketModel model, OrderBook orderBook, Stock stock, Random random) {
        this.type = Objects.requireNonNull(type);
        this.displayName = type.label + " " + Math.max(1, number);
        this.model = Objects.requireNonNull(model);
        this.orderBook = Objects.requireNonNull(orderBook);
        this.stock = Objects.requireNonNull(stock);
        this.random = Objects.requireNonNull(random);
        this.account = new UserAccount(Math.max(0, cash), Math.max(0, stocks));
        this.initialAssets = Math.max(0, cash) + Math.max(0, stocks) * Math.max(0, stock.getPrice());
        this.decisionSource = new InstitutionalDecisionSource(type, this.random);
        this.legacyCadence = new InstitutionalLegacyCadenceAdapter(this, this.orderBook, this.stock, this.random);
    }

    public void makeDecision() {
        assertCareerDecisionMutationAdmitted();
        beginRuntimeCycle();
        InstitutionalLegacyCadenceAdapter.Gate gate = legacyCadence.beforeSourceEvaluation();
        if (!gate.sourceAllowed()) return;
        MarketEventDefinition.Effect event = model.getEventEffect(type.eventRole, displayName);
        InstitutionalDecision decision = assessDecision(model.createInstitutionalMarketSnapshot(this), event);
        if (decision.hasIntent()) {
            OrderIntent intent = toOrderIntent(decision);
            StrategyExecutionResult result = executeIntent(orderBook, intent);
            recordIntentExecution(intent, result);
        }
        applyDecisionOutcome(decision);
    }

    InstitutionalDecision assessDecision(StockMainAction.model.bot.MarketSnapshot snapshot,
            MarketEventDefinition.Effect event) {
        assertCareerDecisionMutationAdmitted();
        InstitutionalDecision decision = decisionSource.assess(new InstitutionalDecisionSource.Input(
                type, account.snapshot(), snapshot, event,
                orderBook::getTickSize, orderBook::adjustPriceToUnit));
        lastDecision = decision;
        sourceEvaluated = true;
        return decision;
    }

    InstitutionalDecisionSource decisionSource() {
        rejectCareerMutableDependencyAlias();
        return decisionSource;
    }
    InstitutionalLegacyCadenceAdapter legacyCadence() {
        if (model != null && model.isCareerSession()) {
            if (careerLegacyCadenceTransferred) {
                throw new IllegalStateException("Career institutional cadence was already transferred");
            }
            careerLegacyCadenceTransferred = true;
        }
        return legacyCadence;
    }
    OrderBook orderBook() {
        assertCareerDecisionMutationAdmitted();
        return orderBook;
    }
    Stock stock() {
        rejectCareerMutableDependencyAlias();
        return stock;
    }
    Random random() {
        rejectCareerMutableDependencyAlias();
        return random;
    }
    int currentTick() { return model.getTimeStep(); }
    int cooldownValue() { return cooldown; }
    boolean consumeCooldownForRuntime() {
        assertCareerDecisionMutationAdmitted();
        return cooldown-- > 0;
    }

    /** Read-only logical cadence state for the Phase 2F.2A capture seam. */
    public int getCooldownTicksForSnapshot() { return Math.max(0, cooldown); }

    /** Read-only source-cycle tick for detached actor runtime capture. */
    public int getRuntimeTraceTickForSnapshot() { return runtimeTraceTick; }

    CareerInstitutionalCoreOwnerSnapshot.ActorState
            captureCareerInstitutionalCoreStateForOwner(
                    StockMarketModel.CareerInstitutionalCoreDecisionCapturePermit permit) {
        Objects.requireNonNull(permit, "permit").consumeFor(this);
        return careerInstitutionalCoreStateForOwner(permit);
    }

    private CareerInstitutionalCoreOwnerSnapshot.ActorState careerInstitutionalCoreStateForOwner(
            StockMarketModel.CareerInstitutionalCoreDecisionCapturePermit permit) {
        return new CareerInstitutionalCoreOwnerSnapshot.ActorState(cooldown, status,
                careerLegacyCadenceTransferred,
                legacyCadence.snapshotFirstSeenTicksForCareerOwner(permit));
    }

    boolean matchesCareerInstitutionalCoreStateForOwner(
            CareerInstitutionalCoreOwnerSnapshot.ActorState expected) {
        Objects.requireNonNull(expected, "expected");
        return cooldown == expected.cooldownTicks()
                && status.equals(expected.status())
                && careerLegacyCadenceTransferred == expected.careerLegacyCadenceTransferred()
                && legacyCadence.snapshotFirstSeenTicksForCareerReadback()
                        .equals(expected.firstSeenOrderAges());
    }

    boolean isBoundToCareerInstitutionalCoreOwner(
            StockMarketModel candidate, OrderBook expectedOrderBook, Stock expectedStock) {
        return model == candidate && orderBook == expectedOrderBook && stock == expectedStock
                && account != null && decisionSource != null && legacyCadence != null;
    }

    void validateCareerInstitutionalCoreStateForRestore(
            CareerInstitutionalCoreOwnerSnapshot.ActorState restored, int restoreTick) {
        Objects.requireNonNull(restored, "restored");
        if (restored.status().isBlank()) {
            throw new IllegalArgumentException("invalid Career institutional core state");
        }
        legacyCadence.validateFirstSeenTicksForCareerRestore(
                restored.firstSeenOrderAges(), restoreTick);
    }

    void restoreCareerInstitutionalCoreStateForOwner(
            CareerInstitutionalCoreOwnerSnapshot.ActorState restored, int restoreTick) {
        validateCareerInstitutionalCoreStateForRestore(restored, restoreTick);
        model.assertRestoreMutationAllowed();
        legacyCadence.restoreFirstSeenTicksForCareerOwner(
                restored.firstSeenOrderAges(), restoreTick);
        cooldown = restored.cooldownTicks();
        status = restored.status();
        careerLegacyCadenceTransferred = restored.careerLegacyCadenceTransferred();
        runtimeTraceTick = -1;
        lastCadenceGate = null;
        lastDecision = null;
        lastIntent = null;
        lastExecutionResult = null;
        sourceEvaluated = false;
    }

    /** Restore-only cadence state; no institutional source evaluation runs. */
    public void restoreContinuationState(int restoredCooldown, String restoredStatus,
            int restoredRuntimeTraceTick) {
        if (model != null) model.assertRestoreMutationAllowed();
        if (restoredCooldown < 0 || restoredRuntimeTraceTick < -1
                || restoredStatus == null || restoredStatus.isBlank()) {
            throw new IllegalArgumentException("invalid institutional continuation state");
        }
        cooldown = restoredCooldown;
        status = restoredStatus;
        runtimeTraceTick = restoredRuntimeTraceTick;
        lastCadenceGate = null;
        lastDecision = null;
        lastIntent = null;
        lastExecutionResult = null;
        sourceEvaluated = false;
    }

    /** Begins an actor-scoped validation cycle without changing gameplay state. */
    void beginRuntimeCycle() {
        assertCareerDecisionMutationAdmitted();
        runtimeTraceTick = currentTick();
        lastCadenceGate = null;
        lastDecision = null;
        lastIntent = null;
        lastExecutionResult = null;
        sourceEvaluated = false;
    }

    /** Records the actual cadence gate; it performs no additional decision work. */
    void recordCadenceGate(InstitutionalLegacyCadenceAdapter.Gate gate) {
        assertCareerDecisionMutationAdmitted();
        lastCadenceGate = Objects.requireNonNull(gate, "gate");
    }

    /** Records the actual gateway result; account/order truth remains downstream. */
    void recordIntentExecution(OrderIntent intent, StrategyExecutionResult result) {
        assertCareerDecisionMutationAdmitted();
        lastIntent = Objects.requireNonNull(intent, "intent");
        lastExecutionResult = Objects.requireNonNull(result, "result");
    }

    /** Read-only package-local evidence for deterministic legacy/candidate validation. */
    RuntimeTrace runtimeTrace() {
        return new RuntimeTrace(runtimeTraceTick, lastCadenceGate, lastDecision,
                lastIntent, lastExecutionResult, sourceEvaluated);
    }
    void applyDecisionOutcome(InstitutionalDecision decision) {
        if (decision == null) return;
        assertCareerDecisionMutationAdmitted();
        status = decision.status();
        if (decision.cooldownCommit()) cooldown = decision.cooldownTicks();
    }

    OrderIntent toOrderIntent(InstitutionalDecision decision) {
        OrderSide side = decision.action() == InstitutionalDecision.Action.BUY
                ? OrderSide.BUY : OrderSide.SELL;
        return decision.orderType() == StockMainAction.model.core.OrderType.MARKET
                ? OrderIntent.market(side, decision.quantity(), decision.reason())
                : OrderIntent.limit(side, decision.quantity(), decision.price(), decision.reason());
    }

    public Type getInstitutionType() { return type; }
    public double getInitialAssets() { return initialAssets; }
    public String getStatus() { return status; }
    @Override public UserAccount getAccount() { return account; }
    @Override public String getTraderType() { return type.code; }
    @Override public String getDisplayName() { return displayName; }
    @Override public void updateAfterTransaction(String type, int volume, double price) { }
    @Override public void updateAverageCostPrice(String type, int volume, double price) { }

    private void assertCareerDecisionMutationAdmitted() {
        if (model != null && model.isCareerSession()) {
            model.assertCareerOrderAdmissionAllowed(
                    StockMarketModel.CareerOrderMutation.PROCESS_ORDERS, null, this);
        }
    }

    private void rejectCareerMutableDependencyAlias() {
        if (model != null && model.isCareerSession()) {
            throw new IllegalStateException("Career institutional dependencies are not directly available");
        }
    }

    record RuntimeTrace(
            int tick,
            InstitutionalLegacyCadenceAdapter.Gate cadenceGate,
            InstitutionalDecision decision,
            OrderIntent intent,
            StrategyExecutionResult executionResult,
            boolean sourceEvaluated) {
        RuntimeTrace {
            if (tick < -1) throw new IllegalArgumentException("trace tick is invalid");
            if (!sourceEvaluated && decision != null) {
                throw new IllegalArgumentException("decision requires source evaluation");
            }
            if ((intent == null) != (executionResult == null)) {
                throw new IllegalArgumentException("intent and execution result must be paired");
            }
        }
    }
}
