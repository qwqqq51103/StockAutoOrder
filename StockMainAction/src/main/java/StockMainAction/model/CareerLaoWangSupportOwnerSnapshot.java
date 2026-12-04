package StockMainAction.model;

import StockMainAction.model.agent.LaoWangRuntimeSupport;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.Objects;

/** Detached revision-1 Career snapshot for Lao Wang's private support owner. */
public final class CareerLaoWangSupportOwnerSnapshot {
    public static final int REVISION = 1;
    public static final String ACTOR_ID = "actor.lao_wang";
    public static final String STABLE_INSTANCE_ID = "PRIMARY";

    public enum OwnerKind { CAREER_LAO_WANG_SUPPORT }
    public enum Capability { PRESENT }
    public enum ProductionContinuity { UNKNOWN_UNPROVEN }
    public enum StateCoverage { INCOMPLETE }
    public enum Origin { TRUSTED_FACTORY }

    public record CaptureIdentity(CareerId careerId, long generation, Origin origin,
            int day, CareerTradingPhase phase, int tradingTicksCompleted, long phaseEpoch,
            int simulationTick, String symbol) {
        public CaptureIdentity {
            Objects.requireNonNull(careerId, "careerId");
            Objects.requireNonNull(origin, "origin");
            Objects.requireNonNull(phase, "phase");
            symbol = Objects.requireNonNull(symbol, "symbol");
            if (generation <= 0 || day <= 0 || tradingTicksCompleted < 0
                    || tradingTicksCompleted > 1_200 || phaseEpoch < 0
                    || simulationTick < 0 || symbol.isBlank()) {
                throw new IllegalArgumentException(
                        "Career Lao Wang support capture stamp is invalid");
            }
            boolean validPhase = switch (phase) {
                case PRE_MARKET -> tradingTicksCompleted == 0;
                case OPEN -> tradingTicksCompleted <= 179;
                case INTRADAY -> tradingTicksCompleted >= 180
                        && tradingTicksCompleted <= 959;
                case LATE -> tradingTicksCompleted >= 960
                        && tradingTicksCompleted <= 1_199;
                case CLOSE_PENDING, AFTER_MARKET -> tradingTicksCompleted == 1_200;
            };
            if (!validPhase || phase == CareerTradingPhase.CLOSE_PENDING) {
                throw new IllegalArgumentException(
                        "Career Lao Wang support phase/tick state is not capturable");
            }
        }
    }

    private final CaptureIdentity captureIdentity;
    private final OwnerKind ownerKind = OwnerKind.CAREER_LAO_WANG_SUPPORT;
    private final String stableInstanceId = STABLE_INSTANCE_ID;
    private final int revision = REVISION;
    private final Capability capability = Capability.PRESENT;
    private final ProductionContinuity productionContinuity =
            ProductionContinuity.UNKNOWN_UNPROVEN;
    private final StateCoverage stateCoverage = StateCoverage.INCOMPLETE;
    private final LaoWangRuntimeSupport.ContinuationState continuationState;

    CareerLaoWangSupportOwnerSnapshot(CaptureIdentity captureIdentity,
            LaoWangRuntimeSupport.ContinuationState continuationState) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.continuationState = copyState(
                Objects.requireNonNull(continuationState, "continuationState"));
        if (!ACTOR_ID.equals(this.continuationState.snapshot().actorAgentId())) {
            throw new IllegalArgumentException(
                    "Career Lao Wang support actor identity is invalid");
        }
    }

    private static LaoWangRuntimeSupport.ContinuationState copyState(
            LaoWangRuntimeSupport.ContinuationState state) {
        LaoWangRuntimeSupport.Snapshot snapshot = state.snapshot();
        LaoWangRuntimeSupport.Snapshot detached = new LaoWangRuntimeSupport.Snapshot(
                snapshot.actorAgentId(), snapshot.aggressiveOpportunity(),
                snapshot.sourceEvaluations(), snapshot.gateBlocks(),
                snapshot.executionAttempts(), snapshot.acceptedExecutions(),
                snapshot.rejectedExecutions(), snapshot.holdDecisions(),
                snapshot.waitDecisions(), snapshot.allowedDecisions(),
                snapshot.riskOverrideDecisions(), snapshot.lastDecision(),
                snapshot.lastExecution(), snapshot.lastAccountObservation(),
                snapshot.lastOpenOrderObservation(), snapshot.lastGoalProgress());
        return new LaoWangRuntimeSupport.ContinuationState(
                state.version(), detached, state.lastSourceEvaluationTick());
    }

    public CaptureIdentity captureIdentity() { return captureIdentity; }
    public OwnerKind ownerKind() { return ownerKind; }
    public String stableInstanceId() { return stableInstanceId; }
    public int revision() { return revision; }
    public Capability capability() { return capability; }
    public ProductionContinuity productionContinuity() { return productionContinuity; }
    public StateCoverage stateCoverage() { return stateCoverage; }
    public LaoWangRuntimeSupport.ContinuationState continuationState() {
        return continuationState;
    }
}
