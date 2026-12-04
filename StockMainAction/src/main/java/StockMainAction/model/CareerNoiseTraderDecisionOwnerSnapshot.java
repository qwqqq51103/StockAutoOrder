package StockMainAction.model;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Detached revisioned decision-state copy for the fixed Career NoiseTrader roster. */
public final class CareerNoiseTraderDecisionOwnerSnapshot {
    public static final int REVISION = 1;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";

    public enum OwnerKind { CAREER_NOISE_TRADER_DECISION }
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
                throw new IllegalArgumentException(
                        "Career NoiseTrader capture stamp is invalid");
            }
            validatePhaseTick(phase, tradingTicksCompleted);
        }
    }

    /** Scalar representation of the immutable model/actor signal-quality value. */
    public record SignalQuality(double longHitRate01, double shortHitRate01,
            int sampleN, long updatedAtMs, boolean enabled) { }

    /** Scalar representation of the model/actor adaptive strategy configuration. */
    public record AdaptiveConfig(boolean enabled, int sampleMin, double followHi,
            double followLo, double biasWeight, int maxChaseTicks, double marketProbMin,
            double marketProbMax, double cancelProbBase, double cancelProbSlope,
            double replaceThBase, double replaceThSlope) { }

    /** Scalar representation of the baseline noise trading configuration. */
    public record TradingConfig(boolean enabled, int cooldownMin, int cooldownMax,
            int volumeMin, int volumeMax, double buyProbability, double marketProbability,
            double cancelProbability, double cancelDeviation) { }

    /** Model-owned configuration and quality; kept distinct from each actor's cache. */
    public record ModelState(SignalQuality noiseSignalQuality,
            AdaptiveConfig noiseAdaptiveConfig, TradingConfig noiseTradingConfig) { }

    /** Raw actor-owned decision state. Nullable values preserve the source null presence. */
    public record DecisionState(String traderId, int cooldownTicks, boolean adaptiveEnabled,
            SignalQuality noiseQuality, AdaptiveConfig adaptiveConfig,
            TradingConfig tradingConfig) {
        public DecisionState {
            Objects.requireNonNull(traderId, "traderId");
        }
    }

    /** Fixed E3B.4 participant/account slot and its detached actor state. */
    public record ActorSlot(String participantInstanceId,
            CareerParticipantAccountOwnerSnapshot.ParticipantRole role, int ordinal,
            String accountInstanceId, DecisionState decisionState) {
        public ActorSlot {
            Objects.requireNonNull(participantInstanceId, "participantInstanceId");
            Objects.requireNonNull(role, "role");
            Objects.requireNonNull(accountInstanceId, "accountInstanceId");
            Objects.requireNonNull(decisionState, "decisionState");
            if (role != CareerParticipantAccountOwnerSnapshot.ParticipantRole.NOISE_TRADER
                    || ordinal < 1 || ordinal > 8
                    || !participantInstanceId.equals(role.participantId(ordinal))
                    || !accountInstanceId.equals("ACCOUNT:" + participantInstanceId)
                    || !decisionState.traderId().equals("NoiseTrader" + ordinal)) {
                throw new IllegalArgumentException(
                        "Career NoiseTrader participant slot is invalid");
            }
        }
    }

    private final CaptureIdentity captureIdentity;
    private final OwnerKind ownerKind = OwnerKind.CAREER_NOISE_TRADER_DECISION;
    private final String stableInstanceId = STABLE_INSTANCE_ID;
    private final int revision = REVISION;
    private final Capability capability = Capability.PRESENT;
    private final ProductionContinuity productionContinuity =
            ProductionContinuity.UNKNOWN_UNPROVEN;
    private final StateCoverage stateCoverage = StateCoverage.INCOMPLETE;
    private final ModelState modelState;
    private final List<ActorSlot> actorSlots;

    CareerNoiseTraderDecisionOwnerSnapshot(CaptureIdentity captureIdentity,
            ModelState modelState, List<ActorSlot> actorSlots) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.modelState = Objects.requireNonNull(modelState, "modelState");
        this.actorSlots = List.copyOf(Objects.requireNonNull(actorSlots, "actorSlots"));
        validateFixedRoster(this.actorSlots);
    }

    private static void validateFixedRoster(List<ActorSlot> slots) {
        if (slots.size() != 8) {
            throw new IllegalArgumentException(
                    "Career NoiseTrader decision owner requires eight actor slots");
        }
        List<String> expectedIds = new ArrayList<>(8);
        for (int ordinal = 1; ordinal <= 8; ordinal++) {
            expectedIds.add(CareerParticipantAccountOwnerSnapshot.ParticipantRole.NOISE_TRADER
                    .participantId(ordinal));
        }
        for (int index = 0; index < expectedIds.size(); index++) {
            ActorSlot slot = slots.get(index);
            if (slot == null || slot.role()
                    != CareerParticipantAccountOwnerSnapshot.ParticipantRole.NOISE_TRADER
                    || slot.ordinal() != index + 1
                    || !slot.participantInstanceId().equals(expectedIds.get(index))) {
                throw new IllegalArgumentException(
                        "Career NoiseTrader actor manifest differs from revision 1");
            }
        }
    }

    private static void validatePhaseTick(CareerTradingPhase phase, int ticks) {
        boolean valid = switch (phase) {
            case PRE_MARKET -> ticks == 0;
            case OPEN -> ticks <= 179;
            case INTRADAY -> ticks >= 180 && ticks <= 959;
            case LATE -> ticks >= 960 && ticks <= 1_199;
            case CLOSE_PENDING, AFTER_MARKET -> ticks == 1_200;
        };
        if (!valid || phase == CareerTradingPhase.CLOSE_PENDING) {
            throw new IllegalArgumentException(
                    "Career NoiseTrader phase/tick state is not capturable");
        }
    }

    public CaptureIdentity captureIdentity() { return captureIdentity; }
    public OwnerKind ownerKind() { return ownerKind; }
    public String stableInstanceId() { return stableInstanceId; }
    public int revision() { return revision; }
    public Capability capability() { return capability; }
    public ProductionContinuity productionContinuity() { return productionContinuity; }
    public StateCoverage stateCoverage() { return stateCoverage; }
    public ModelState modelState() { return modelState; }
    public List<ActorSlot> actorSlots() { return actorSlots; }
}
