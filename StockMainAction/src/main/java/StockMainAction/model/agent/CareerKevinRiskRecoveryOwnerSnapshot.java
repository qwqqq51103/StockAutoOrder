package StockMainAction.model.agent;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.Objects;

/** Detached revisioned owner copy of Kevin's shared risk-recovery policy. */
public final class CareerKevinRiskRecoveryOwnerSnapshot {
    public static final int REVISION = 1;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";
    public static final String ACTOR_ID = "actor.kevin";
    public static final String PARTICIPANT_INSTANCE_ID = "RETAIL_INVESTOR:4";

    public enum OwnerKind { CAREER_KEVIN_RISK_RECOVERY }
    public enum Capability { PRESENT }
    public enum ProductionContinuity { UNKNOWN_UNPROVEN }
    public enum StateCoverage { INCOMPLETE }
    public enum Origin { TRUSTED_FACTORY }

    public record CaptureIdentity(CareerId careerId, long generation, Origin origin,
            int day, CareerTradingPhase phase, int tradingTicksCompleted,
            long phaseEpoch, int simulationTick, String symbol) {
        public CaptureIdentity {
            Objects.requireNonNull(careerId, "careerId");
            Objects.requireNonNull(origin, "origin");
            Objects.requireNonNull(phase, "phase");
            Objects.requireNonNull(symbol, "symbol");
            if (generation <= 0 || day <= 0 || tradingTicksCompleted < 0
                    || tradingTicksCompleted > 1_200 || phaseEpoch < 0
                    || simulationTick < 0 || symbol.isBlank()) {
                throw new IllegalArgumentException("Career Kevin risk capture stamp is invalid");
            }
        }
    }

    public record EvaluationState(
            RiskRecoveryPolicy.State state,
            RiskRecoveryPolicy.Cause cause,
            boolean riskActive,
            boolean defensiveRequired,
            boolean recoverySafe,
            boolean resolved,
            boolean fallbackActive,
            int stableTicks,
            int pauseAgeTicks,
            double stopDistance,
            String reasonCode) {
        public EvaluationState {
            Objects.requireNonNull(state, "state");
            Objects.requireNonNull(cause, "cause");
            Objects.requireNonNull(reasonCode, "reasonCode");
        }

        static EvaluationState copyOf(RiskRecoveryPolicy.Evaluation value) {
            if (value == null) return null;
            return new EvaluationState(value.state(), value.cause(), value.riskActive(),
                    value.defensiveRequired(), value.recoverySafe(), value.resolved(),
                    value.fallbackActive(), value.stableTicks(), value.pauseAgeTicks(),
                    value.stopDistance(), value.reasonCode());
        }
    }

    public record PolicyState(
            String trackedGoalId,
            int stableTicks,
            int lastEvaluationTick,
            int requiredStableTicks,
            int maxPauseTicks,
            EvaluationState lastEvaluation) {
        public PolicyState {
            Objects.requireNonNull(trackedGoalId, "trackedGoalId");
            if (requiredStableTicks <= 0 || maxPauseTicks < requiredStableTicks) {
                throw new IllegalArgumentException("Career Kevin risk state is invalid");
            }
        }

        static PolicyState copyOf(RiskRecoveryPolicy.OwnerState value) {
            Objects.requireNonNull(value, "value");
            return new PolicyState(value.trackedGoalId(), value.stableTicks(),
                    value.lastEvaluationTick(), value.requiredStableTicks(),
                    value.maxPauseTicks(), EvaluationState.copyOf(value.lastEvaluation()));
        }
    }

    private final CaptureIdentity identity;
    private final PolicyState policyState;

    CareerKevinRiskRecoveryOwnerSnapshot(CaptureIdentity identity, PolicyState policyState) {
        this.identity = Objects.requireNonNull(identity, "identity");
        this.policyState = Objects.requireNonNull(policyState, "policyState");
    }

    public OwnerKind ownerKind() { return OwnerKind.CAREER_KEVIN_RISK_RECOVERY; }
    public int revision() { return REVISION; }
    public String stableInstanceId() { return STABLE_INSTANCE_ID; }
    public String actorId() { return ACTOR_ID; }
    public String participantInstanceId() { return PARTICIPANT_INSTANCE_ID; }
    public Capability capability() { return Capability.PRESENT; }
    public ProductionContinuity productionContinuity() {
        return ProductionContinuity.UNKNOWN_UNPROVEN;
    }
    public StateCoverage stateCoverage() { return StateCoverage.INCOMPLETE; }
    public CaptureIdentity identity() { return identity; }
    public PolicyState policyState() { return policyState; }
}
