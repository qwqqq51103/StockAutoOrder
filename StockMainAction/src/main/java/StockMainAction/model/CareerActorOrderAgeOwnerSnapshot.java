package StockMainAction.model;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Detached revisioned owner copy of Career actor-local order-age trackers. */
public final class CareerActorOrderAgeOwnerSnapshot {
    public static final int REVISION = 1;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";

    public enum OwnerKind { CAREER_ACTOR_ORDER_AGE }
    public enum Capability { PRESENT }
    public enum ProductionContinuity { UNKNOWN_UNPROVEN }
    public enum HistoryCoverage { INCOMPLETE }
    public enum Origin { TRUSTED_FACTORY }
    public enum ClockBinding { CAREER_MODEL_CLOCK, SYSTEM_UTC }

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
                throw new IllegalArgumentException("Career order-age capture stamp is invalid");
            }
            validatePhaseTick(phase, tradingTicksCompleted);
        }
    }

    /** Stable participant slot plus the exact, detached tracker map. */
    public record ActorSlot(String participantInstanceId,
            CareerParticipantAccountOwnerSnapshot.ParticipantRole role, int ordinal,
            ClockBinding clockBinding, Map<String, Long> creationTimesMillis) {
        public ActorSlot {
            Objects.requireNonNull(participantInstanceId, "participantInstanceId");
            Objects.requireNonNull(role, "role");
            Objects.requireNonNull(clockBinding, "clockBinding");
            creationTimesMillis = Map.copyOf(Objects.requireNonNull(
                    creationTimesMillis, "creationTimesMillis"));
            if (!participantInstanceId.equals(role.participantId(ordinal))) {
                throw new IllegalArgumentException("Career order-age slot identity is invalid");
            }
        }
    }

    private final CaptureIdentity captureIdentity;
    private final OwnerKind ownerKind = OwnerKind.CAREER_ACTOR_ORDER_AGE;
    private final String stableInstanceId = STABLE_INSTANCE_ID;
    private final int revision = REVISION;
    private final Capability capability = Capability.PRESENT;
    private final ProductionContinuity productionContinuity =
            ProductionContinuity.UNKNOWN_UNPROVEN;
    private final HistoryCoverage historyCoverage = HistoryCoverage.INCOMPLETE;
    private final List<ActorSlot> actorSlots;

    CareerActorOrderAgeOwnerSnapshot(CaptureIdentity captureIdentity,
            List<ActorSlot> actorSlots) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.actorSlots = List.copyOf(Objects.requireNonNull(actorSlots, "actorSlots"));
        validateFixedRoster(this.actorSlots);
    }

    private static void validateFixedRoster(List<ActorSlot> slots) {
        if (slots.size() != 17) {
            throw new IllegalArgumentException("Career order-age owner requires 17 actor slots");
        }
        List<ActorSlot> expected = new ArrayList<>(17);
        expected.add(new ActorSlot("MAIN_FORCE:1",
                CareerParticipantAccountOwnerSnapshot.ParticipantRole.MAIN_FORCE, 1,
                ClockBinding.CAREER_MODEL_CLOCK, Map.of()));
        expected.add(new ActorSlot("PLAYER:1",
                CareerParticipantAccountOwnerSnapshot.ParticipantRole.PLAYER, 1,
                ClockBinding.SYSTEM_UTC, Map.of()));
        for (int ordinal = 1; ordinal <= 15; ordinal++) {
            expected.add(new ActorSlot("RETAIL_INVESTOR:" + ordinal,
                    CareerParticipantAccountOwnerSnapshot.ParticipantRole.RETAIL_INVESTOR,
                    ordinal, ClockBinding.CAREER_MODEL_CLOCK, Map.of()));
        }
        for (int i = 0; i < expected.size(); i++) {
            ActorSlot actual = slots.get(i);
            ActorSlot manifest = expected.get(i);
            if (actual == null || !actual.participantInstanceId().equals(
                    manifest.participantInstanceId()) || actual.role() != manifest.role()
                    || actual.ordinal() != manifest.ordinal()
                    || actual.clockBinding() != manifest.clockBinding()) {
                throw new IllegalArgumentException(
                        "Career order-age owner actor manifest differs from revision 1");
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
            throw new IllegalArgumentException("Career phase/tick state is not capturable");
        }
    }

    public CaptureIdentity captureIdentity() { return captureIdentity; }
    public OwnerKind ownerKind() { return ownerKind; }
    public String stableInstanceId() { return stableInstanceId; }
    public int revision() { return revision; }
    public Capability capability() { return capability; }
    public ProductionContinuity productionContinuity() { return productionContinuity; }
    public HistoryCoverage historyCoverage() { return historyCoverage; }
    public List<ActorSlot> actorSlots() { return actorSlots; }
}
