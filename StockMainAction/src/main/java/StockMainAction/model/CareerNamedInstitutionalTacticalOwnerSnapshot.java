package StockMainAction.model;

import StockMainAction.model.core.OrderType;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.List;
import java.util.Objects;

/** Detached raw tactical-cache copy for the two fixed named institutional actors. */
public final class CareerNamedInstitutionalTacticalOwnerSnapshot {
    public static final int REVISION = 1;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";
    public static final String BLACK_SHARK_ACTOR_ID = "actor.black_shark_capital";
    public static final String BLACK_SHARK_PARTICIPANT_ID = "INSTITUTIONAL:FOREIGN:1";
    public static final String YONGSHENG_ACTOR_ID = "actor.yongsheng_investment";
    public static final String YONGSHENG_PARTICIPANT_ID = "INSTITUTIONAL:INVESTMENT_TRUST:1";

    public enum OwnerKind { CAREER_NAMED_INSTITUTIONAL_TACTICAL }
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
                        "Career named Institutional tactical capture stamp is invalid");
            }
            boolean validPhaseTick = switch (phase) {
                case PRE_MARKET -> tradingTicksCompleted == 0;
                case OPEN -> tradingTicksCompleted <= 179;
                case INTRADAY -> tradingTicksCompleted >= 180
                        && tradingTicksCompleted <= 959;
                case LATE -> tradingTicksCompleted >= 960
                        && tradingTicksCompleted <= 1_199;
                case AFTER_MARKET -> tradingTicksCompleted == 1_200;
                case CLOSE_PENDING -> false;
            };
            if (!validPhaseTick) {
                throw new IllegalArgumentException(
                        "Career named Institutional tactical phase stamp is invalid");
            }
        }
    }

    /** Exact immutable-value copy of every field in InstitutionalDecision. */
    public record DecisionState(
            InstitutionalDecision.Action scoredDirection,
            InstitutionalDecision.Action action,
            boolean actionable,
            double score,
            double actionChance,
            double confidence,
            double cashRatio,
            double eventActivity,
            double eventVolumeMultiplier,
            double eventAggression,
            int quantity,
            double quantityRatio,
            OrderType orderType,
            double price,
            int priceOffsetTicks,
            String reason,
            String status,
            int cooldownTicks,
            boolean cooldownCommit,
            boolean eventSuppressed,
            int randomDrawCount) {
        public DecisionState {
            Objects.requireNonNull(scoredDirection, "scoredDirection");
            Objects.requireNonNull(action, "action");
            Objects.requireNonNull(orderType, "orderType");
            Objects.requireNonNull(reason, "reason");
            Objects.requireNonNull(status, "status");
            if (!Double.isFinite(score) || !Double.isFinite(actionChance)
                    || !Double.isFinite(confidence) || !Double.isFinite(cashRatio)
                    || !Double.isFinite(eventActivity) || !Double.isFinite(eventVolumeMultiplier)
                    || !Double.isFinite(eventAggression) || !Double.isFinite(quantityRatio)
                    || !Double.isFinite(price) || quantity < 0 || cooldownTicks < 0
                    || randomDrawCount < 0) {
                throw new IllegalArgumentException(
                        "Career named Institutional tactical decision is invalid");
            }
        }

        static DecisionState copyOf(InstitutionalDecision value) {
            if (value == null) return null;
            return new DecisionState(value.scoredDirection(), value.action(), value.actionable(),
                    value.score(), value.actionChance(), value.confidence(), value.cashRatio(),
                    value.eventActivity(), value.eventVolumeMultiplier(), value.eventAggression(),
                    value.quantity(), value.quantityRatio(), value.orderType(), value.price(),
                    value.priceOffsetTicks(), value.reason(), value.status(),
                    value.cooldownTicks(), value.cooldownCommit(), value.eventSuppressed(),
                    value.randomDrawCount());
        }
    }

    /** Raw cache pair; deliberately does not repair decision/tick inconsistencies. */
    public record TacticalCacheState(DecisionState lastDecision, int lastDecisionTick) {
        static TacticalCacheState copyOf(
                InstitutionalTacticalPolicyAdapter.CareerOwnerRawState value) {
            Objects.requireNonNull(value, "value");
            return new TacticalCacheState(DecisionState.copyOf(value.lastDecision()),
                    value.lastDecisionTick());
        }
    }

    public record ActorSlot(String actorId, String participantInstanceId,
            TacticalCacheState state) {
        public ActorSlot {
            actorId = Objects.requireNonNull(actorId, "actorId");
            participantInstanceId = Objects.requireNonNull(
                    participantInstanceId, "participantInstanceId");
            Objects.requireNonNull(state, "state");
        }
    }

    private final CaptureIdentity captureIdentity;
    private final List<ActorSlot> actorSlots;

    CareerNamedInstitutionalTacticalOwnerSnapshot(
            CaptureIdentity captureIdentity, List<ActorSlot> actorSlots) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.actorSlots = List.copyOf(Objects.requireNonNull(actorSlots, "actorSlots"));
        if (this.actorSlots.size() != 2
                || !matches(this.actorSlots.get(0), BLACK_SHARK_ACTOR_ID,
                        BLACK_SHARK_PARTICIPANT_ID)
                || !matches(this.actorSlots.get(1), YONGSHENG_ACTOR_ID,
                        YONGSHENG_PARTICIPANT_ID)) {
            throw new IllegalArgumentException(
                    "Career named Institutional tactical roster differs from revision 1");
        }
    }

    private static boolean matches(ActorSlot slot, String actorId, String participantId) {
        return slot != null && actorId.equals(slot.actorId())
                && participantId.equals(slot.participantInstanceId());
    }

    public CaptureIdentity captureIdentity() { return captureIdentity; }
    public OwnerKind ownerKind() { return OwnerKind.CAREER_NAMED_INSTITUTIONAL_TACTICAL; }
    public String stableInstanceId() { return STABLE_INSTANCE_ID; }
    public int revision() { return REVISION; }
    public Capability capability() { return Capability.PRESENT; }
    public ProductionContinuity productionContinuity() {
        return ProductionContinuity.UNKNOWN_UNPROVEN;
    }
    public StateCoverage stateCoverage() { return StateCoverage.INCOMPLETE; }
    public List<ActorSlot> actorSlots() { return actorSlots; }
}
