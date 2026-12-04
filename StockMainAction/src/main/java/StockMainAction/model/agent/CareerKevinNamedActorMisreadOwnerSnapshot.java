package StockMainAction.model.agent;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.intelligence.SignalEvidenceQuality;
import StockMainAction.model.intelligence.SignalStrength;
import StockMainAction.model.intelligence.activity.ParticipantActivityBias;
import StockMainAction.model.intelligence.activity.ParticipantActivityType;
import java.util.List;
import java.util.Objects;

/** Detached, revisioned copy of Kevin's private E0-8 inference owner. */
public final class CareerKevinNamedActorMisreadOwnerSnapshot {
    public static final int REVISION = 1;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";
    public static final String ACTOR_ID = "actor.kevin";
    public static final String PARTICIPANT_INSTANCE_ID = "RETAIL_INVESTOR:4";

    public enum OwnerKind { CAREER_KEVIN_NAMED_ACTOR_MISREAD }
    public enum Capability { PRESENT }
    public enum ProductionContinuity { UNKNOWN_UNPROVEN }
    public enum StateCoverage { INCOMPLETE }
    public enum Origin { TRUSTED_FACTORY }
    public enum InitializationState { NOT_YET_INITIALIZED, INITIALIZED }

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
                throw new IllegalArgumentException("Career Kevin misread capture stamp is invalid");
            }
        }
    }

    /** A null initialized body denotes the actual uninitialized model field only. */
    public record RuntimeState(InitializationState initializationState, InitializedState initialized) {
        public RuntimeState {
            Objects.requireNonNull(initializationState, "initializationState");
            if ((initializationState == InitializationState.INITIALIZED) != (initialized != null)) {
                throw new IllegalArgumentException("Career Kevin misread initialization is inconsistent");
            }
        }
    }

    public record InitializedState(long eligibleDecisionTick, boolean breakoutChaseMisread,
            AccumulatorState accumulator) {
        public InitializedState {
            Objects.requireNonNull(accumulator, "accumulator");
        }
    }

    public record ObservationKey(ParticipantActivityType activityType, long firstObservedTick) {
        public ObservationKey { Objects.requireNonNull(activityType, "activityType"); }
    }

    public record EvidencePoint(long sourceTick, long firstObservedTick,
            ParticipantActivityType activityType, ParticipantActivityBias bias,
            SignalStrength strength, SignalEvidenceQuality evidenceQuality, int signedWeight) {
        public EvidencePoint {
            Objects.requireNonNull(activityType, "activityType");
            Objects.requireNonNull(bias, "bias");
            Objects.requireNonNull(strength, "strength");
            Objects.requireNonNull(evidenceQuality, "evidenceQuality");
        }
    }

    /** Key and value are kept separately, in the original map's insertion order. */
    public record PointEntry(ObservationKey key, EvidencePoint point) {
        public PointEntry {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(point, "point");
        }
    }

    /** Only actually present EnumMap entries are included, in EnumMap order. */
    public record LastCountedObservationTick(ParticipantActivityType activityType, long tick) {
        public LastCountedObservationTick { Objects.requireNonNull(activityType, "activityType"); }
    }

    public record EvaluationState(boolean available, long sourceTick, int score,
            int supportingDistinctTicks, List<ParticipantActivityType> supportingActivityTypes,
            boolean meetsThreshold, boolean risingPriceConfirmed, List<EvidencePoint> evidence) {
        public EvaluationState {
            supportingActivityTypes = List.copyOf(supportingActivityTypes);
            evidence = List.copyOf(evidence);
        }
    }

    public record AccumulatorState(long generation, int threshold, int minimumDistinctTicks,
            int minimumActivityTypes, List<PointEntry> points,
            List<LastCountedObservationTick> lastCountedObservationTicks,
            long lastSourceTick, long lastSupportingTick, long lastRisingPriceTick,
            boolean available, EvaluationState latest) {
        public AccumulatorState {
            points = List.copyOf(points);
            lastCountedObservationTicks = List.copyOf(lastCountedObservationTicks);
            Objects.requireNonNull(latest, "latest");
        }
    }

    private final CaptureIdentity identity;
    private final RuntimeState runtimeState;

    CareerKevinNamedActorMisreadOwnerSnapshot(CaptureIdentity identity, RuntimeState runtimeState) {
        this.identity = Objects.requireNonNull(identity, "identity");
        this.runtimeState = Objects.requireNonNull(runtimeState, "runtimeState");
        if (runtimeState.initialized() != null
                && runtimeState.initialized().accumulator().generation() != identity.generation()) {
            throw new IllegalArgumentException("Career Kevin misread generation does not match capture");
        }
    }

    public OwnerKind ownerKind() { return OwnerKind.CAREER_KEVIN_NAMED_ACTOR_MISREAD; }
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
    public RuntimeState runtimeState() { return runtimeState; }
}
