package StockMainAction.model;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Detached revisioned decision-core values for the fixed Career retail roster. */
public final class CareerRetailCoreOwnerSnapshot {
    public static final int REVISION = 1;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";
    public static final int ACTOR_SLOT_COUNT = 15;

    public enum OwnerKind { CAREER_RETAIL_CORE }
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
                throw new IllegalArgumentException("Career retail capture stamp is invalid");
            }
            validatePhaseTick(phase, tradingTicksCompleted);
        }
    }

    /** Raw decision inputs and cross-tick actor-owned values for one retail slot. */
    public record ActorState(
            boolean careerProfileRandomTransferred,
            double buyThreshold,
            double sellThreshold,
            boolean ignoreThreshold,
            String strategyProfileName,
            double riskFactor,
            double marketOrderBias,
            double fokBias,
            Double stopLossPrice,
            Double takeProfitPrice,
            double averageCostPrice,
            double realizedPnl,
            int consecutiveLosses,
            int lastTradeStep,
            int cooldownSteps,
            double peakPriceSinceEntry,
            int orderCancelCounter,
            Map<String, Integer> botOrderTicks,
            double riskPerTrade,
            boolean retailConfigCachePresent,
            int cachedLossCooldownPerLoss,
            int cachedMinTradeWaitTicks,
            double smaWeight,
            double rsiWeight,
            double volatilityWeight,
            double maxOffsetRatio) {
        public ActorState {
            strategyProfileName = Objects.requireNonNull(
                    strategyProfileName, "strategyProfileName");
            botOrderTicks = Collections.unmodifiableMap(new HashMap<>(
                    Objects.requireNonNull(botOrderTicks, "botOrderTicks")));
        }
    }

    /** Stable E3B.4 participant/account references and detached retail actor state. */
    public record ActorSlot(String participantInstanceId, String accountInstanceId,
            int ordinal, String traderId, ActorState state) {
        public ActorSlot {
            participantInstanceId = Objects.requireNonNull(
                    participantInstanceId, "participantInstanceId");
            accountInstanceId = Objects.requireNonNull(accountInstanceId, "accountInstanceId");
            traderId = Objects.requireNonNull(traderId, "traderId");
            Objects.requireNonNull(state, "state");
            String expectedParticipant = participantForOrdinal(ordinal);
            if (!expectedParticipant.equals(participantInstanceId)
                    || !("ACCOUNT:" + expectedParticipant).equals(accountInstanceId)
                    || !("RetailInvestor" + ordinal).equals(traderId)) {
                throw new IllegalArgumentException("Career retail owner slot is invalid");
            }
        }
    }

    private final CaptureIdentity captureIdentity;
    private final OwnerKind ownerKind = OwnerKind.CAREER_RETAIL_CORE;
    private final String stableInstanceId = STABLE_INSTANCE_ID;
    private final int revision = REVISION;
    private final Capability capability = Capability.PRESENT;
    private final ProductionContinuity productionContinuity =
            ProductionContinuity.UNKNOWN_UNPROVEN;
    private final StateCoverage stateCoverage = StateCoverage.INCOMPLETE;
    private final List<ActorSlot> actorSlots;

    CareerRetailCoreOwnerSnapshot(CaptureIdentity captureIdentity,
            List<ActorSlot> actorSlots) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.actorSlots = List.copyOf(Objects.requireNonNull(actorSlots, "actorSlots"));
        if (this.actorSlots.size() != ACTOR_SLOT_COUNT) {
            throw new IllegalArgumentException(
                    "Career retail owner requires fifteen actor slots");
        }
        for (int index = 0; index < this.actorSlots.size(); index++) {
            ActorSlot slot = this.actorSlots.get(index);
            int ordinal = index + 1;
            if (slot == null || slot.ordinal() != ordinal
                    || !participantForOrdinal(ordinal).equals(slot.participantInstanceId())) {
                throw new IllegalArgumentException(
                        "Career retail owner roster differs from revision 1");
            }
        }
    }

    private static String participantForOrdinal(int ordinal) {
        return CareerParticipantAccountOwnerSnapshot.ParticipantRole.RETAIL_INVESTOR
                .participantId(ordinal);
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
                    "Career retail phase/tick state is not capturable");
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
