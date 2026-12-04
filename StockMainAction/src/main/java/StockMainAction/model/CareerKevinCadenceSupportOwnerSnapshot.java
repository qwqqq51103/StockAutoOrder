package StockMainAction.model;

import StockMainAction.model.agent.KevinCadencePolicy;
import StockMainAction.model.agent.KevinCadenceProfile;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.ExecutionStyle;
import StockMainAction.model.strategy.ExecutionUrgency;
import StockMainAction.model.strategy.TacticalAction;
import java.util.List;
import java.util.Objects;

/** Detached revisioned snapshot for Kevin's Career cadence and tactical caches. */
public final class CareerKevinCadenceSupportOwnerSnapshot {
    public static final int REVISION = 1;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";
    public static final String ACTOR_ID = "actor.kevin";
    public static final String PARTICIPANT_INSTANCE_ID = "RETAIL_INVESTOR:4";

    public enum OwnerKind { CAREER_KEVIN_CADENCE_SUPPORT }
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
                throw new IllegalArgumentException("Career Kevin capture stamp is invalid");
            }
            validatePhaseTick(phase, tradingTicksCompleted);
        }
    }

    public record ProfileState(boolean enabled, int tacticalRecheckIntervalTicks,
            int tradeCooldownTicks, int rejectionBackoffTicks) {
        static ProfileState copyOf(KevinCadenceProfile profile) {
            Objects.requireNonNull(profile, "profile");
            return new ProfileState(profile.enabled(), profile.tacticalRecheckIntervalTicks(),
                    profile.tradeCooldownTicks(), profile.rejectionBackoffTicks());
        }
    }

    public record EvaluationState(KevinCadencePolicy.Gate gate, boolean sourceAllowed,
            boolean riskOwned, int tick, String goalId, int recheckNotBeforeTick,
            int tradeCooldownUntilTick, int rejectionBackoffUntilTick,
            String fingerprintClass, String fingerprintHash, String reasonCode) {
        public EvaluationState {
            Objects.requireNonNull(gate, "gate");
            Objects.requireNonNull(goalId, "goalId");
            Objects.requireNonNull(fingerprintClass, "fingerprintClass");
            Objects.requireNonNull(fingerprintHash, "fingerprintHash");
            Objects.requireNonNull(reasonCode, "reasonCode");
        }

    }

    public record CadencePolicyState(ProfileState profile, String currentGoalId,
            int recheckNotBeforeTick, int tradeCooldownUntilTick,
            int rejectionBackoffUntilTick, String lastFingerprintClass,
            String lastFingerprintHash, String lastCadenceReason,
            int lastSourceEvaluationTick, long sourceEvaluations,
            long sourceSkippedByCadence, long sourceSkippedByTradeCooldown,
            EvaluationState lastEvaluation) {
        public CadencePolicyState {
            Objects.requireNonNull(profile, "profile");
            Objects.requireNonNull(currentGoalId, "currentGoalId");
            Objects.requireNonNull(lastFingerprintClass, "lastFingerprintClass");
            Objects.requireNonNull(lastFingerprintHash, "lastFingerprintHash");
            Objects.requireNonNull(lastCadenceReason, "lastCadenceReason");
        }
    }

    public record OrderIntentState(OrderSide side, OrderType type, int quantity,
            double price, String reason) {
        public OrderIntentState {
            Objects.requireNonNull(side, "side");
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(reason, "reason");
        }

    }

    public record ProposalState(List<OrderIntentState> intents,
            ExecutionProposal.Disposition disposition, String reason,
            TacticalAction sourceAction, ExecutionUrgency urgency,
            ExecutionStyle style, String reasonCode) {
        public ProposalState {
            intents = List.copyOf(Objects.requireNonNull(intents, "intents"));
            Objects.requireNonNull(disposition, "disposition");
            Objects.requireNonNull(reason, "reason");
            Objects.requireNonNull(sourceAction, "sourceAction");
            Objects.requireNonNull(urgency, "urgency");
            Objects.requireNonNull(style, "style");
            Objects.requireNonNull(reasonCode, "reasonCode");
        }

    }

    public record SupportState(boolean aggressiveOpportunity,
            ProposalState lastCadenceProposal, EvaluationState lastCadenceGate,
            int lastCadenceProposalTick) { }

    public record TacticalDecisionState(BotDecision.Action action, OrderType orderType,
            double quantityRatio, int priceOffsetTicks, double confidence, String reason,
            BotDecision.RiskDisposition riskDisposition) {
        public TacticalDecisionState {
            Objects.requireNonNull(action, "action");
            Objects.requireNonNull(orderType, "orderType");
            Objects.requireNonNull(reason, "reason");
            Objects.requireNonNull(riskDisposition, "riskDisposition");
        }

        static TacticalDecisionState copyOf(BotDecision value) {
            if (value == null) return null;
            return new TacticalDecisionState(value.action(), value.orderType(),
                    value.quantityRatio(), value.priceOffsetTicks(), value.confidence(),
                    value.reason(), value.riskDisposition());
        }
    }

    public record TacticalState(TacticalDecisionState lastDecision, int lastDecisionTick) { }

    private final CaptureIdentity captureIdentity;
    private final OwnerKind ownerKind = OwnerKind.CAREER_KEVIN_CADENCE_SUPPORT;
    private final String stableInstanceId = STABLE_INSTANCE_ID;
    private final int revision = REVISION;
    private final Capability capability = Capability.PRESENT;
    private final ProductionContinuity productionContinuity =
            ProductionContinuity.UNKNOWN_UNPROVEN;
    private final StateCoverage stateCoverage = StateCoverage.INCOMPLETE;
    private final ProfileState modelCadenceProfile;
    private final CadencePolicyState cadencePolicyState;
    private final SupportState supportState;
    private final TacticalState tacticalState;

    CareerKevinCadenceSupportOwnerSnapshot(CaptureIdentity captureIdentity,
            KevinCadenceProfile modelCadenceProfile, CadencePolicyState cadencePolicyState,
            SupportState supportState, TacticalState tacticalState) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.modelCadenceProfile = ProfileState.copyOf(modelCadenceProfile);
        this.cadencePolicyState = Objects.requireNonNull(cadencePolicyState,
                "cadencePolicyState");
        this.supportState = Objects.requireNonNull(supportState, "supportState");
        this.tacticalState = Objects.requireNonNull(tacticalState, "tacticalState");
    }

    public CaptureIdentity captureIdentity() { return captureIdentity; }
    public OwnerKind ownerKind() { return ownerKind; }
    public String stableInstanceId() { return stableInstanceId; }
    public String actorId() { return ACTOR_ID; }
    public String participantInstanceId() { return PARTICIPANT_INSTANCE_ID; }
    public int revision() { return revision; }
    public Capability capability() { return capability; }
    public ProductionContinuity productionContinuity() { return productionContinuity; }
    public StateCoverage stateCoverage() { return stateCoverage; }
    public ProfileState modelCadenceProfile() { return modelCadenceProfile; }
    public CadencePolicyState cadencePolicyState() { return cadencePolicyState; }
    public SupportState supportState() { return supportState; }
    public TacticalState tacticalState() { return tacticalState; }

    private static void validatePhaseTick(CareerTradingPhase phase, int ticks) {
        boolean valid = switch (phase) {
            case PRE_MARKET -> ticks == 0;
            case OPEN -> ticks <= 179;
            case INTRADAY -> ticks >= 180 && ticks <= 959;
            case LATE -> ticks >= 960 && ticks <= 1_199;
            case CLOSE_PENDING -> false;
            case AFTER_MARKET -> ticks == 1_200;
        };
        if (!valid) throw new IllegalArgumentException("Career Kevin phase/tick stamp is invalid");
    }
}
