package StockMainAction.model;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.List;
import java.util.Objects;

/** Detached revisioned core state for the fixed seven Career institutional actors. */
public final class CareerInstitutionalCoreOwnerSnapshot {
    public static final int REVISION = 1;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";

    public enum OwnerKind { CAREER_INSTITUTIONAL_CORE }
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
                        "Career institutional capture stamp is invalid");
            }
            validatePhaseTick(phase, tradingTicksCompleted);
        }
    }

    /** Exact adapter-local first-seen tick, including entries awaiting cadence cleanup. */
    public record FirstSeenOrderAge(long orderSequence, int firstSeenTick) {
        public FirstSeenOrderAge {
            if (orderSequence < 1L || firstSeenTick < 0) {
                throw new IllegalArgumentException(
                        "Career institutional cadence entry is invalid");
            }
        }
    }

    /** Raw cross-tick state owned by one InstitutionalTraderAI and its cadence adapter. */
    public record ActorState(int cooldownTicks, String status,
            boolean careerLegacyCadenceTransferred,
            List<FirstSeenOrderAge> firstSeenOrderAges) {
        public ActorState {
            status = Objects.requireNonNull(status, "status");
            firstSeenOrderAges = List.copyOf(
                    Objects.requireNonNull(firstSeenOrderAges, "firstSeenOrderAges"));
            long previousSequence = -1;
            for (FirstSeenOrderAge age : firstSeenOrderAges) {
                Objects.requireNonNull(age, "firstSeenOrderAge");
                if (age.orderSequence() <= previousSequence) {
                    throw new IllegalArgumentException(
                            "Career institutional cadence entries must be unique and ordered");
                }
                previousSequence = age.orderSequence();
            }
        }
    }

    /** Stable E3B.4 slot and detached actor state. */
    public record ActorSlot(String participantInstanceId,
            CareerParticipantAccountOwnerSnapshot.ParticipantRole role, int ordinal,
            String accountInstanceId, String institutionTypeCode, ActorState state) {
        public ActorSlot {
            Objects.requireNonNull(role, "role");
            participantInstanceId = Objects.requireNonNull(
                    participantInstanceId, "participantInstanceId");
            accountInstanceId = Objects.requireNonNull(accountInstanceId, "accountInstanceId");
            institutionTypeCode = Objects.requireNonNull(institutionTypeCode,
                    "institutionTypeCode");
            Objects.requireNonNull(state, "state");
            String expectedTypeCode = typeCodeFor(role);
            if (ordinal < 1 || ordinal > role.count()
                    || !participantInstanceId.equals(role.participantId(ordinal))
                    || !accountInstanceId.equals("ACCOUNT:" + participantInstanceId)
                    || !institutionTypeCode.equals(expectedTypeCode)) {
                throw new IllegalArgumentException(
                        "Career institutional participant slot is invalid");
            }
        }
    }

    private final CaptureIdentity captureIdentity;
    private final OwnerKind ownerKind = OwnerKind.CAREER_INSTITUTIONAL_CORE;
    private final String stableInstanceId = STABLE_INSTANCE_ID;
    private final int revision = REVISION;
    private final Capability capability = Capability.PRESENT;
    private final ProductionContinuity productionContinuity =
            ProductionContinuity.UNKNOWN_UNPROVEN;
    private final StateCoverage stateCoverage = StateCoverage.INCOMPLETE;
    private final List<ActorSlot> actorSlots;

    CareerInstitutionalCoreOwnerSnapshot(CaptureIdentity captureIdentity,
            List<ActorSlot> actorSlots) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.actorSlots = List.copyOf(Objects.requireNonNull(actorSlots, "actorSlots"));
        validateFixedRoster(this.actorSlots);
        for (ActorSlot slot : this.actorSlots) {
            for (FirstSeenOrderAge age : slot.state().firstSeenOrderAges()) {
                if (age.firstSeenTick() > captureIdentity.simulationTick()) {
                    throw new IllegalArgumentException(
                            "Career institutional cadence tick exceeds the capture tick");
                }
            }
        }
    }

    private static void validateFixedRoster(List<ActorSlot> slots) {
        if (slots.size() != 7) {
            throw new IllegalArgumentException(
                    "Career institutional owner requires seven actor slots");
        }
        int index = 0;
        index = validateRoleSlots(slots, index,
                CareerParticipantAccountOwnerSnapshot.ParticipantRole.INSTITUTIONAL_FOREIGN);
        index = validateRoleSlots(slots, index,
                CareerParticipantAccountOwnerSnapshot.ParticipantRole.INSTITUTIONAL_INVESTMENT_TRUST);
        index = validateRoleSlots(slots, index,
                CareerParticipantAccountOwnerSnapshot.ParticipantRole.INSTITUTIONAL_DEALER);
        if (index != slots.size()) {
            throw new IllegalArgumentException(
                    "Career institutional roster differs from revision 1");
        }
    }

    private static int validateRoleSlots(List<ActorSlot> slots, int start,
            CareerParticipantAccountOwnerSnapshot.ParticipantRole role) {
        for (int ordinal = 1; ordinal <= role.count(); ordinal++) {
            ActorSlot slot = slots.get(start++);
            if (slot == null || slot.role() != role || slot.ordinal() != ordinal) {
                throw new IllegalArgumentException(
                        "Career institutional roster differs from revision 1");
            }
        }
        return start;
    }

    private static String typeCodeFor(
            CareerParticipantAccountOwnerSnapshot.ParticipantRole role) {
        return switch (role) {
            case INSTITUTIONAL_FOREIGN -> "FOREIGN";
            case INSTITUTIONAL_INVESTMENT_TRUST -> "INVESTMENT_TRUST";
            case INSTITUTIONAL_DEALER -> "DEALER";
            default -> throw new IllegalArgumentException(
                    "participant role is not an institutional role");
        };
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
                    "Career institutional phase/tick state is not capturable");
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
