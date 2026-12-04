package StockMainAction.model.intelligence.player;

import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.PublicMarketActivityEvent;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Detached revisioned copy of the bounded Career G-06 owner state. */
public final class CareerAnonymousPlayerActivityOwnerSnapshot {
    public static final int REVISION = 2;
    public static final String STABLE_INSTANCE_ID = "actor.lao_wang";
    public static final String SOURCE_PRODUCER_KIND = "CAREER_PUBLIC_MARKET_ACTIVITY";
    public static final String SOURCE_PRODUCER_INSTANCE = "ORDER_BOOK:PRIMARY";

    public enum OwnerKind { G06_ANONYMOUS_PLAYER_ACTIVITY }

    public enum Capability { PRESENT }

    public enum ProductionContinuity { UNKNOWN_UNPROVEN }

    public enum HistoryCoverage { UNKNOWN }

    /** Complete root/model stamp for this owner-only copy. */
    public record CaptureIdentity(CareerId careerId, long generation, int day,
            CareerTradingPhase phase, int tradingTicksCompleted, long phaseEpoch,
            long simulationTick, String symbol) {
        public CaptureIdentity {
            Objects.requireNonNull(careerId, "careerId");
            Objects.requireNonNull(phase, "phase");
            symbol = Objects.requireNonNull(symbol, "symbol").strip();
            if (generation <= 0 || day <= 0 || tradingTicksCompleted < 0
                    || phaseEpoch < 0 || simulationTick < 0 || symbol.isEmpty()) {
                throw new IllegalArgumentException("Career G-06 capture identity is invalid");
            }
        }
    }

    /** Side group and candidate order as held by the owner. */
    public record SideCandidates(OrderSide side, List<CandidateState> candidates) {
        public SideCandidates {
            Objects.requireNonNull(side, "side");
            candidates = List.copyOf(Objects.requireNonNull(candidates, "candidates"));
        }
    }

    /** One accepted G-06 observation and the exact new source events it processed. */
    public record ConsumedFrameObservation(long observationSequence, long logicalTick,
            long windowStartTick, long previousSourceSequenceHighWater,
            long frameSourceSequenceHighWater, List<PublicMarketActivityEvent> consumedEvents) {
        public ConsumedFrameObservation {
            consumedEvents = List.copyOf(Objects.requireNonNull(consumedEvents,
                    "consumedEvents"));
            if (observationSequence <= 0 || logicalTick < 0 || windowStartTick < 0
                    || windowStartTick > logicalTick || previousSourceSequenceHighWater < 0
                    || frameSourceSequenceHighWater < previousSourceSequenceHighWater) {
                throw new IllegalArgumentException("Career G-06 consumed-frame identity is invalid");
            }
            long previousSequence = previousSourceSequenceHighWater;
            for (PublicMarketActivityEvent event : consumedEvents) {
                Objects.requireNonNull(event, "consumed event");
                if (event.sequence() <= previousSequence
                        || event.sequence() > frameSourceSequenceHighWater
                        || event.logicalTick() < windowStartTick
                        || event.logicalTick() > logicalTick) {
                    throw new IllegalArgumentException(
                            "Career G-06 consumed-frame source link is invalid");
                }
                previousSequence = event.sequence();
            }
        }
    }

    /** Raw candidate state; derived values are copied without recalculation. */
    public record CandidateState(OrderSide side, long createdSequence,
            List<PublicMarketActivityEvent> evidence, long lastMatchedTick,
            int score, int evidenceTicks, int evidenceKinds, boolean hypothesis,
            int attention, int idleCompleteTicks, int appliedDecaySteps,
            boolean pendingEffect, long hypothesisSinceObservationTick,
            Map<Long, Integer> appliedAttentionWeightsByTick) {
        public CandidateState {
            Objects.requireNonNull(side, "side");
            evidence = List.copyOf(Objects.requireNonNull(evidence, "evidence"));
            Map<Long, Integer> copiedWeights = new LinkedHashMap<>(
                    Objects.requireNonNull(appliedAttentionWeightsByTick,
                            "appliedAttentionWeightsByTick"));
            appliedAttentionWeightsByTick = Collections.unmodifiableMap(copiedWeights);
        }
    }

    private final CaptureIdentity captureIdentity;
    private final OwnerKind ownerKind;
    private final String stableInstanceId;
    private final boolean enabled;
    private final AnonymousPlayerActivityConfig config;
    private final long sequenceHighWater;
    private final long lastObservedTick;
    private final long lastCompletedLogicalTickProcessed;
    private final List<SideCandidates> candidatesBySide;
    private final List<ConsumedFrameObservation> consumedFrameObservations;

    CareerAnonymousPlayerActivityOwnerSnapshot(CaptureIdentity captureIdentity,
            boolean enabled, AnonymousPlayerActivityConfig config, long sequenceHighWater,
            long lastObservedTick, long lastCompletedLogicalTickProcessed,
            List<SideCandidates> candidatesBySide,
            List<ConsumedFrameObservation> consumedFrameObservations) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.ownerKind = OwnerKind.G06_ANONYMOUS_PLAYER_ACTIVITY;
        this.stableInstanceId = STABLE_INSTANCE_ID;
        if (!enabled) throw new IllegalArgumentException("Career G-06 owner must be enabled");
        this.enabled = true;
        this.config = Objects.requireNonNull(config, "config");
        this.sequenceHighWater = sequenceHighWater;
        this.lastObservedTick = lastObservedTick;
        this.lastCompletedLogicalTickProcessed = lastCompletedLogicalTickProcessed;
        this.candidatesBySide = List.copyOf(
                Objects.requireNonNull(candidatesBySide, "candidatesBySide"));
        this.consumedFrameObservations = List.copyOf(Objects.requireNonNull(
                consumedFrameObservations, "consumedFrameObservations"));
        long expectedObservationSequence = 1;
        long expectedSourceHighWater = 0;
        long previousObservationTick = -1;
        for (ConsumedFrameObservation observation : this.consumedFrameObservations) {
            if (observation.observationSequence() != expectedObservationSequence
                    || observation.previousSourceSequenceHighWater() != expectedSourceHighWater
                    || observation.logicalTick() < previousObservationTick) {
                throw new IllegalArgumentException(
                        "Career G-06 consumed-frame history is not contiguous");
            }
            expectedSourceHighWater = Math.max(expectedSourceHighWater,
                    observation.frameSourceSequenceHighWater());
            previousObservationTick = observation.logicalTick();
            expectedObservationSequence = Math.addExact(expectedObservationSequence, 1L);
        }
        if (expectedSourceHighWater != sequenceHighWater) {
            throw new IllegalArgumentException(
                    "Career G-06 consumed-frame high-water is inconsistent");
        }
    }

    public int revision() { return REVISION; }

    public OwnerKind ownerKind() { return ownerKind; }

    public String stableInstanceId() { return stableInstanceId; }

    public Capability capability() { return Capability.PRESENT; }

    public ProductionContinuity productionContinuity() {
        return ProductionContinuity.UNKNOWN_UNPROVEN;
    }

    public HistoryCoverage historyCoverage() { return HistoryCoverage.UNKNOWN; }

    public CaptureIdentity captureIdentity() { return captureIdentity; }

    public boolean enabled() { return enabled; }

    public AnonymousPlayerActivityConfig config() { return config; }

    public long sequenceHighWater() { return sequenceHighWater; }

    public long lastObservedTick() { return lastObservedTick; }

    public long lastCompletedLogicalTickProcessed() {
        return lastCompletedLogicalTickProcessed;
    }

    public List<SideCandidates> candidatesBySide() { return candidatesBySide; }

    public List<ConsumedFrameObservation> consumedFrameObservations() {
        return consumedFrameObservations;
    }
}
