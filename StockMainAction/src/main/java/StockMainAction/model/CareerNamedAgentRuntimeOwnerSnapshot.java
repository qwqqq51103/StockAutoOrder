package StockMainAction.model;

import StockMainAction.model.agent.NamedAgentRuntime;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.List;
import java.util.Objects;

/** Detached revisioned continuation values for four named-agent runtime owners. */
public final class CareerNamedAgentRuntimeOwnerSnapshot {
    public static final int REVISION = 2;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";
    public static final String BLACK_SHARK_ACTOR_ID = "actor.black_shark_capital";
    public static final String YONGSHENG_ACTOR_ID = "actor.yongsheng_investment";
    public static final String KEVIN_ACTOR_ID = "actor.kevin";
    public static final String LAO_WANG_ACTOR_ID = "actor.lao_wang";

    public enum OwnerKind { CAREER_NAMED_AGENT_RUNTIME }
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
                        "Career named-agent capture stamp is invalid");
            }
            validatePhaseTick(phase, tradingTicksCompleted);
        }
    }

    /** Stable actor identity reference and detached named runtime state. */
    public record ActorSlot(String actorId, String participantInstanceId,
            NamedAgentRuntime.ContinuationState continuationState) {
        public ActorSlot {
            actorId = Objects.requireNonNull(actorId, "actorId");
            participantInstanceId = Objects.requireNonNull(
                    participantInstanceId, "participantInstanceId");
            continuationState = copyState(Objects.requireNonNull(
                    continuationState, "continuationState"));
            String expectedParticipant = participantForActor(actorId);
            if (!expectedParticipant.equals(participantInstanceId)
                    || !actorId.equals(continuationState.actorId())) {
                throw new IllegalArgumentException(
                        "Career named-agent owner slot is invalid");
            }
        }
    }

    private final CaptureIdentity captureIdentity;
    private final OwnerKind ownerKind = OwnerKind.CAREER_NAMED_AGENT_RUNTIME;
    private final String stableInstanceId = STABLE_INSTANCE_ID;
    private final int revision = REVISION;
    private final Capability capability = Capability.PRESENT;
    private final ProductionContinuity productionContinuity =
            ProductionContinuity.UNKNOWN_UNPROVEN;
    private final StateCoverage stateCoverage = StateCoverage.INCOMPLETE;
    private final List<ActorSlot> actorSlots;

    CareerNamedAgentRuntimeOwnerSnapshot(CaptureIdentity captureIdentity,
            List<ActorSlot> actorSlots) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.actorSlots = List.copyOf(Objects.requireNonNull(actorSlots, "actorSlots"));
        if (this.actorSlots.size() != 4
                || !BLACK_SHARK_ACTOR_ID.equals(this.actorSlots.get(0).actorId())
                || !YONGSHENG_ACTOR_ID.equals(this.actorSlots.get(1).actorId())
                || !KEVIN_ACTOR_ID.equals(this.actorSlots.get(2).actorId())
                || !LAO_WANG_ACTOR_ID.equals(this.actorSlots.get(3).actorId())) {
            throw new IllegalArgumentException(
                    "Career named-agent owner roster differs from revision 2");
        }
        for (ActorSlot slot : this.actorSlots) {
            if (!captureIdentity.symbol().equals(slot.continuationState().symbol())) {
                throw new IllegalArgumentException(
                        "Career named-agent runtime symbol differs from capture stamp");
            }
        }
    }

    private static NamedAgentRuntime.ContinuationState copyState(
            NamedAgentRuntime.ContinuationState state) {
        return new NamedAgentRuntime.ContinuationState(state.version(), state.actorId(),
                state.symbol(), state.currentGoal(), state.progress(), state.goalHistory(),
                state.nextGoalSequence(), state.lastTerminalTick(),
                state.decisionCycleCount(), state.goalAwarePath());
    }

    private static String participantForActor(String actorId) {
        return switch (actorId) {
            case BLACK_SHARK_ACTOR_ID -> "INSTITUTIONAL:FOREIGN:1";
            case YONGSHENG_ACTOR_ID -> "INSTITUTIONAL:INVESTMENT_TRUST:1";
            case KEVIN_ACTOR_ID -> "RETAIL_INVESTOR:4";
            case LAO_WANG_ACTOR_ID -> "RETAIL_INVESTOR:3";
            default -> throw new IllegalArgumentException(
                    "actor is not in the Career named-agent owner manifest");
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
                    "Career named-agent phase/tick state is not capturable");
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
