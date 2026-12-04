package StockMainAction.application.intelligence;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.intelligence.SignalEvidenceQuality;
import StockMainAction.model.intelligence.SignalStrength;
import StockMainAction.model.intelligence.activity.ParticipantActivityBias;
import StockMainAction.model.intelligence.activity.ParticipantActivityType;
import java.util.List;
import java.util.Objects;

/** Detached, revisioned copy of the trusted Career player's E0-8 candidate owner. */
public final class CareerPlayerNamedActorInferenceOwnerSnapshot {
    public static final int REVISION = 1;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";

    public enum OwnerKind { CAREER_PLAYER_NAMED_ACTOR_INFERENCE }
    public enum Capability { PRESENT }
    public enum ProductionContinuity { UNKNOWN_UNPROVEN }
    public enum StateCoverage { INCOMPLETE }
    public enum Origin { TRUSTED_FACTORY }

    public record CaptureIdentity(CareerId careerId, long generation, Origin origin,
            int day, CareerTradingPhase phase, int tradingTicksCompleted,
            long phaseEpoch, long simulationTick, String symbol, long journalGeneration) {
        public CaptureIdentity {
            Objects.requireNonNull(careerId, "careerId");
            Objects.requireNonNull(origin, "origin");
            Objects.requireNonNull(phase, "phase");
            symbol = Objects.requireNonNull(symbol, "symbol").strip();
            if (generation <= 0 || day <= 0 || tradingTicksCompleted < 0
                    || tradingTicksCompleted > 1_200 || phaseEpoch < 0 || simulationTick < 0
                    || symbol.isEmpty() || journalGeneration <= 0) {
                throw new IllegalArgumentException("Career player inference capture stamp is invalid");
            }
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

    /** Key and value are distinct and remain in the original map's insertion order. */
    public record PointEntry(ObservationKey key, EvidencePoint point) {
        public PointEntry {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(point, "point");
        }
    }

    /** Only actually present EnumMap entries are copied, in EnumMap order. */
    public record LastCountedObservationTick(ParticipantActivityType activityType, long tick) {
        public LastCountedObservationTick {
            Objects.requireNonNull(activityType, "activityType");
        }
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
    private final long runtimeGeneration;
    private final AccumulatorState accumulator;

    CareerPlayerNamedActorInferenceOwnerSnapshot(CaptureIdentity identity,
            long runtimeGeneration, AccumulatorState accumulator) {
        this.identity = Objects.requireNonNull(identity, "identity");
        this.runtimeGeneration = runtimeGeneration;
        this.accumulator = Objects.requireNonNull(accumulator, "accumulator");
        if (runtimeGeneration <= 0 || runtimeGeneration != identity.generation()
                || accumulator.generation() != runtimeGeneration) {
            throw new IllegalArgumentException("Career player inference generations are inconsistent");
        }
    }

    public OwnerKind ownerKind() { return OwnerKind.CAREER_PLAYER_NAMED_ACTOR_INFERENCE; }
    public int revision() { return REVISION; }
    public String stableInstanceId() { return STABLE_INSTANCE_ID; }
    public Capability capability() { return Capability.PRESENT; }
    public ProductionContinuity productionContinuity() {
        return ProductionContinuity.UNKNOWN_UNPROVEN;
    }
    public StateCoverage stateCoverage() { return StateCoverage.INCOMPLETE; }
    public CaptureIdentity identity() { return identity; }
    public long runtimeGeneration() { return runtimeGeneration; }
    public AccumulatorState accumulator() { return accumulator; }

    /** Exact revision-1 value comparison used by the detached restore permit. */
    public boolean hasSameEncodedValues(CareerPlayerNamedActorInferenceOwnerSnapshot other) {
        return other != null && CareerPlayerNamedActorInferenceOwnerBinaryCodec.hasSameEncoding(
                this, other);
    }
}
