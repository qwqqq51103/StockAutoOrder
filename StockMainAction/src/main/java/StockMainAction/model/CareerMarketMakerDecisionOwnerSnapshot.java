package StockMainAction.model;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Detached revisioned decision-state copy for the fixed Career Market Maker roster. */
public final class CareerMarketMakerDecisionOwnerSnapshot {
    public static final int REVISION = 1;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";

    public enum OwnerKind { CAREER_MARKET_MAKER_DECISION }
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
                        "Career Market Maker capture stamp is invalid");
            }
            validatePhaseTick(phase, tradingTicksCompleted);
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
            if (role != CareerParticipantAccountOwnerSnapshot.ParticipantRole.MARKET_MAKER
                    || ordinal < 1 || ordinal > 5
                    || !participantInstanceId.equals(role.participantId(ordinal))
                    || !accountInstanceId.equals("ACCOUNT:" + participantInstanceId)) {
                throw new IllegalArgumentException(
                        "Career Market Maker participant slot is invalid");
            }
        }
    }

    /** Raw MarketBehavior values that can affect a later decision. */
    public record DecisionState(int timeStep, double marketTrend, double longTermMeanPrice,
            boolean hasPlacedOrder, long lastOrderTimeMillis,
            DecisionParameters parameters) {
        public DecisionState {
            Objects.requireNonNull(parameters, "parameters");
        }
    }

    public record DecisionParameters(double buyPriceOffsetRatio,
            double sellPriceOffsetRatio, double smaWeight, double imbalanceWeight,
            double momentumWeight, double volumeWeight, double bullishThreshold,
            double bearishThreshold, long orderCooldownMillis) { }

    private final CaptureIdentity captureIdentity;
    private final OwnerKind ownerKind = OwnerKind.CAREER_MARKET_MAKER_DECISION;
    private final String stableInstanceId = STABLE_INSTANCE_ID;
    private final int revision = REVISION;
    private final Capability capability = Capability.PRESENT;
    private final ProductionContinuity productionContinuity =
            ProductionContinuity.UNKNOWN_UNPROVEN;
    private final StateCoverage stateCoverage = StateCoverage.INCOMPLETE;
    private final List<ActorSlot> actorSlots;

    CareerMarketMakerDecisionOwnerSnapshot(CaptureIdentity captureIdentity,
            List<ActorSlot> actorSlots) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.actorSlots = List.copyOf(Objects.requireNonNull(actorSlots, "actorSlots"));
        validateFixedRoster(this.actorSlots);
    }

    private static void validateFixedRoster(List<ActorSlot> slots) {
        if (slots.size() != 5) {
            throw new IllegalArgumentException(
                    "Career Market Maker decision owner requires five actor slots");
        }
        List<String> expectedIds = new ArrayList<>(5);
        for (int ordinal = 1; ordinal <= 5; ordinal++) {
            expectedIds.add(CareerParticipantAccountOwnerSnapshot.ParticipantRole.MARKET_MAKER
                    .participantId(ordinal));
        }
        for (int index = 0; index < expectedIds.size(); index++) {
            ActorSlot slot = slots.get(index);
            if (slot == null || slot.role()
                    != CareerParticipantAccountOwnerSnapshot.ParticipantRole.MARKET_MAKER
                    || slot.ordinal() != index + 1
                    || !slot.participantInstanceId().equals(expectedIds.get(index))) {
                throw new IllegalArgumentException(
                        "Career Market Maker actor manifest differs from revision 1");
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
                    "Career Market Maker phase/tick state is not capturable");
        }
    }

    public CaptureIdentity captureIdentity() { return captureIdentity; }
    public OwnerKind ownerKind() { return ownerKind; }
    public String stableInstanceId() { return stableInstanceId; }
    public int revision() { return revision; }
    public Capability capability() { return capability; }
    public ProductionContinuity productionContinuity() { return productionContinuity; }
    public StateCoverage stateCoverage() { return stateCoverage; }
    public List<ActorSlot> actorSlots() { return actorSlots; }
}
