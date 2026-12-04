package StockMainAction.model;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.Objects;

/** Detached revisioned copy of the Career Main Force decision owner. */
public final class CareerMainForceDecisionOwnerSnapshot {
    public static final int REVISION = 1;
    public static final String STABLE_INSTANCE_ID = "MAIN_FORCE:1";

    public enum OwnerKind { CAREER_MAIN_FORCE_DECISION }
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
                    || tradingTicksCompleted > 1_200 || phaseEpoch < 0 || simulationTick < 0
                    || symbol.isBlank()) {
                throw new IllegalArgumentException("Career Main Force capture stamp is invalid");
            }
            validatePhaseTick(phase, tradingTicksCompleted);
        }
    }

    /** Stable E3B.4 participant/account slot that owns this actor state. */
    public record ParticipantIdentity(String participantInstanceId,
            CareerParticipantAccountOwnerSnapshot.ParticipantRole role,
            int ordinal, String accountInstanceId) {
        public ParticipantIdentity {
            Objects.requireNonNull(participantInstanceId, "participantInstanceId");
            Objects.requireNonNull(role, "role");
            Objects.requireNonNull(accountInstanceId, "accountInstanceId");
            if (role != CareerParticipantAccountOwnerSnapshot.ParticipantRole.MAIN_FORCE
                    || ordinal != 1
                    || !participantInstanceId.equals(STABLE_INSTANCE_ID)
                    || !accountInstanceId.equals("ACCOUNT:" + STABLE_INSTANCE_ID)) {
                throw new IllegalArgumentException(
                        "Career Main Force participant identity is invalid");
            }
        }
    }

    /** Exact actor-owned mutable values that can affect a later decision. */
    public record DecisionState(String phase, int phaseTicks, int cooldownTicks,
            boolean manualLock, String manualPhase, double targetPrice,
            double averageCostPrice, double peakTotalAssets,
            int orderManagementCounter, int nextMarketEventTick,
            DecisionParameters parameters) {
        public DecisionState {
            phase = requireNonBlank(phase, "phase");
            manualPhase = requireNonBlank(manualPhase, "manualPhase");
            Objects.requireNonNull(parameters, "parameters");
        }
    }

    public record DecisionParameters(PhaseTiming phaseTiming,
            OrderManagement orderManagement, RiskModel riskModel,
            LimitPricing limitPricing) {
        public DecisionParameters {
            Objects.requireNonNull(phaseTiming, "phaseTiming");
            Objects.requireNonNull(orderManagement, "orderManagement");
            Objects.requireNonNull(riskModel, "riskModel");
            Objects.requireNonNull(limitPricing, "limitPricing");
        }
    }

    public record PhaseTiming(int accumulateMinTicks, int accumulateMaxTicks,
            int markupMinTicks, int markupMaxTicks,
            int distributeMinTicks, int distributeMaxTicks,
            int washMinTicks, int washMaxTicks) { }

    public record OrderManagement(int replaceIntervalTicks, int intervalTicks,
            double maxDeviationIdle, double maxDeviationAccumulate,
            double maxDeviationMarkup, double maxDeviationDistribute,
            double maxDeviationWash, long maxAgeIdleMillis,
            long maxAgeAccumulateMillis, long maxAgeMarkupMillis,
            long maxAgeDistributeMillis, long maxAgeWashMillis,
            double markupCancelBuyBelowRatio, double markupCancelSellAboveRatio,
            double distributeCancelSellAboveRatio, double washCancelBuyBelowRatio,
            double washCancelSellAboveRatio) { }

    public record RiskModel(double exposureWeight, double unrealizedWeight,
            double drawdownWeight, double volatilityWeight, double trendWeight,
            double unrealizedLossFull, double drawdownFull,
            double volatilityFull, double trendDownFull,
            double profitReliefMax, double profitReliefSlope) { }

    public record LimitPricing(double smaWeight, double rsiWeight,
            double volatilityWeight, double maxOffsetRatio) { }

    private final CaptureIdentity captureIdentity;
    private final OwnerKind ownerKind = OwnerKind.CAREER_MAIN_FORCE_DECISION;
    private final String stableInstanceId = STABLE_INSTANCE_ID;
    private final int revision = REVISION;
    private final Capability capability = Capability.PRESENT;
    private final ProductionContinuity productionContinuity =
            ProductionContinuity.UNKNOWN_UNPROVEN;
    private final StateCoverage stateCoverage = StateCoverage.INCOMPLETE;
    private final ParticipantIdentity participantIdentity;
    private final DecisionState decisionState;

    CareerMainForceDecisionOwnerSnapshot(CaptureIdentity captureIdentity,
            ParticipantIdentity participantIdentity, DecisionState decisionState) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.participantIdentity = Objects.requireNonNull(
                participantIdentity, "participantIdentity");
        this.decisionState = Objects.requireNonNull(decisionState, "decisionState");
    }

    public CaptureIdentity captureIdentity() { return captureIdentity; }
    public OwnerKind ownerKind() { return ownerKind; }
    public String stableInstanceId() { return stableInstanceId; }
    public int revision() { return revision; }
    public Capability capability() { return capability; }
    public ProductionContinuity productionContinuity() { return productionContinuity; }
    public StateCoverage stateCoverage() { return stateCoverage; }
    public ParticipantIdentity participantIdentity() { return participantIdentity; }
    public DecisionState decisionState() { return decisionState; }

    private static void validatePhaseTick(CareerTradingPhase phase, int ticks) {
        boolean valid = switch (phase) {
            case PRE_MARKET -> ticks == 0;
            case OPEN -> ticks <= 179;
            case INTRADAY -> ticks >= 180 && ticks <= 959;
            case LATE -> ticks >= 960 && ticks <= 1_199;
            case CLOSE_PENDING, AFTER_MARKET -> ticks == 1_200;
        };
        if (!valid || phase == CareerTradingPhase.CLOSE_PENDING) {
            throw new IllegalArgumentException("Career phase/tick state is not capturable");
        }
    }

    private static String requireNonBlank(String value, String field) {
        String raw = Objects.requireNonNull(value, field);
        if (raw.isBlank()) throw new IllegalArgumentException(field + " is blank");
        return raw;
    }
}
