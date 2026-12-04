package StockMainAction.model.intelligence;

import StockMainAction.model.StockMarketModel;
import StockMainAction.application.intelligence.CareerNamedActorInferenceRuntime;
import StockMainAction.application.intelligence.CareerPlayerNamedActorInferenceOwnerSnapshot;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.model.agent.CareerKevinNamedActorMisreadOwnerSnapshot;
import StockMainAction.model.agent.CareerKevinNamedActorMisreadRuntime;
import StockMainAction.model.intelligence.activity.ParticipantActivityBias;
import StockMainAction.model.intelligence.activity.ParticipantActivityType;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Independent bounded evidence accumulator. One instance belongs to one inference owner. */
public final class CareerNamedActorInferenceAccumulator {
    private static final int MAX_PUBLIC_EVIDENCE = 64;

    private final long generation;
    private final int threshold;
    private final int minimumDistinctTicks;
    private final int minimumActivityTypes;
    private final Map<ObservationKey, EvidencePoint> points = new LinkedHashMap<>();
    private final Map<ParticipantActivityType, Long> lastCountedObservationTicks =
            new EnumMap<>(ParticipantActivityType.class);
    private long lastSourceTick = -1L;
    private long lastSupportingTick = -1L;
    private long lastRisingPriceTick = -1L;
    private boolean available;
    private Evaluation latest = Evaluation.unavailable(-1L);

    public CareerNamedActorInferenceAccumulator(long generation, int threshold,
            int minimumDistinctTicks, int minimumActivityTypes) {
        if (generation < 1 || threshold < 1 || minimumDistinctTicks < 0
                || minimumActivityTypes < 0) {
            throw new IllegalArgumentException("inference accumulator configuration is invalid");
        }
        this.generation = generation;
        this.threshold = threshold;
        this.minimumDistinctTicks = minimumDistinctTicks;
        this.minimumActivityTypes = minimumActivityTypes;
    }

    public synchronized Evaluation accept(CareerNamedActorInferenceEvidenceFrame frame) {
        Objects.requireNonNull(frame, "frame");
        if (frame.generation() != generation || frame.status() !=
                CareerNamedActorInferenceEvidenceFrame.SourceStatus.CONFIRMED) {
            clearEvidence();
            if (frame.generation() == generation && frame.sourceTick() > lastSourceTick) {
                lastSourceTick = frame.sourceTick();
            }
            available = false;
            latest = Evaluation.unavailable(Math.max(lastSourceTick, frame.sourceTick()));
            return latest;
        }
        if (frame.sourceTick() <= lastSourceTick) {
            available = false;
            latest = Evaluation.unavailable(lastSourceTick);
            return latest;
        }
        if (lastSourceTick >= 0 && frame.sourceTick() != lastSourceTick + 1L) {
            clearEvidence();
            lastSourceTick = frame.sourceTick();
            available = false;
            latest = Evaluation.unavailable(frame.sourceTick());
            return latest;
        }

        lastSourceTick = frame.sourceTick();
        available = true;
        if (frame.risingPriceTrend()) lastRisingPriceTick = frame.sourceTick();
        for (CareerNamedActorInferenceEvidenceFrame.Activity activity : frame.activities()) {
            if (!isSupportedActivity(activity)) continue;
            ObservationKey key = new ObservationKey(
                    activity.activityType(), activity.firstObservedTick());
            EvidencePoint previous = points.get(key);
            int weight = CareerNamedActorInferencePolicy.signedWeight(activity);
            if (previous != null) {
                points.put(key, new EvidencePoint(previous.sourceTick(),
                        activity.firstObservedTick(), activity.activityType(), activity.bias(),
                        activity.strength(), activity.evidenceQuality(), weight));
                continue;
            }
            long lastCounted = lastCountedObservationTicks.getOrDefault(
                    activity.activityType(), -1L);
            if (activity.firstObservedTick() <= lastCounted) continue;
            points.put(key, new EvidencePoint(frame.sourceTick(),
                    activity.firstObservedTick(), activity.activityType(), activity.bias(),
                    activity.strength(), activity.evidenceQuality(), weight));
            lastCountedObservationTicks.put(activity.activityType(), activity.firstObservedTick());
            if (weight > 0) lastSupportingTick = frame.sourceTick();
        }
        prune(frame.sourceTick());
        latest = evaluate(frame.sourceTick());
        return latest;
    }

    public synchronized Evaluation latest() {
        return latest;
    }

    /** Exact owner copy; the capability also binds this accumulator to Kevin's runtime. */
    public synchronized CareerKevinNamedActorMisreadOwnerSnapshot.AccumulatorState
            copyForCareerKevinOwner(
                    StockMarketModel.CareerKevinNamedActorMisreadCapturePermit permit,
                    CareerKevinNamedActorMisreadRuntime runtime) {
        Objects.requireNonNull(permit, "permit");
        permit.assertAccumulatorCopyBound(runtime, this);
        CareerKevinNamedActorMisreadOwnerSnapshot.AccumulatorState state =
                copyCareerKevinOwnerState();
        permit.assertAccumulatorCopyBound(runtime, this);
        return state;
    }

    private synchronized CareerKevinNamedActorMisreadOwnerSnapshot.AccumulatorState
            copyCareerKevinOwnerState() {
        List<CareerKevinNamedActorMisreadOwnerSnapshot.PointEntry> rawPoints = new ArrayList<>();
        for (Map.Entry<ObservationKey, EvidencePoint> entry : points.entrySet()) {
            ObservationKey key = entry.getKey();
            EvidencePoint point = entry.getValue();
            rawPoints.add(new CareerKevinNamedActorMisreadOwnerSnapshot.PointEntry(
                    new CareerKevinNamedActorMisreadOwnerSnapshot.ObservationKey(
                            key.activityType(), key.firstObservedTick()),
                    new CareerKevinNamedActorMisreadOwnerSnapshot.EvidencePoint(
                            point.sourceTick(), point.firstObservedTick(), point.activityType(),
                            point.bias(), point.strength(), point.evidenceQuality(),
                            point.signedWeight())));
        }
        List<CareerKevinNamedActorMisreadOwnerSnapshot.LastCountedObservationTick> watermarks =
                new ArrayList<>();
        for (Map.Entry<ParticipantActivityType, Long> entry
                : lastCountedObservationTicks.entrySet()) {
            watermarks.add(new CareerKevinNamedActorMisreadOwnerSnapshot.LastCountedObservationTick(
                    entry.getKey(), entry.getValue()));
        }
        List<CareerKevinNamedActorMisreadOwnerSnapshot.EvidencePoint> evidence = new ArrayList<>();
        for (Evidence item : latest.evidence()) {
            evidence.add(new CareerKevinNamedActorMisreadOwnerSnapshot.EvidencePoint(
                    item.sourceTick(), item.firstObservedTick(), item.activityType(), item.bias(),
                    item.strength(), item.evidenceQuality(), item.signedWeight()));
        }
        CareerKevinNamedActorMisreadOwnerSnapshot.EvaluationState latestCopy =
                new CareerKevinNamedActorMisreadOwnerSnapshot.EvaluationState(
                        latest.available(), latest.sourceTick(), latest.score(),
                        latest.supportingDistinctTicks(), latest.supportingActivityTypes(),
                        latest.meetsThreshold(), latest.risingPriceConfirmed(), evidence);
        return new CareerKevinNamedActorMisreadOwnerSnapshot.AccumulatorState(
                generation, threshold, minimumDistinctTicks, minimumActivityTypes, rawPoints,
                watermarks, lastSourceTick, lastSupportingTick, lastRisingPriceTick,
                available, latestCopy);
    }

    /** Restores captured Kevin state while rebinding only the target accumulator generation. */
    public synchronized void restoreCareerKevinOwnerState(
            CareerKevinNamedActorMisreadOwnerSnapshot.AccumulatorState restored,
            long sourceGeneration, long targetGeneration, long simulationTick) {
        Objects.requireNonNull(restored, "restored");
        if (sourceGeneration <= 0 || targetGeneration != generation
                || targetGeneration <= sourceGeneration || simulationTick < 0
                || restored.generation() != sourceGeneration
                || restored.threshold() != threshold
                || restored.minimumDistinctTicks() != minimumDistinctTicks
                || restored.minimumActivityTypes() != minimumActivityTypes
                || restored.lastSourceTick() < -1
                || restored.lastSourceTick() > simulationTick
                || restored.lastSupportingTick() < -1
                || restored.lastSupportingTick() > restored.lastSourceTick()
                || restored.lastRisingPriceTick() < -1
                || restored.lastRisingPriceTick() > restored.lastSourceTick()
                || restored.latest().sourceTick() < -1
                || restored.latest().sourceTick() > simulationTick
                || restored.latest().sourceTick() < restored.lastSourceTick()
                || restored.available() != restored.latest().available()
                || restored.latest().available()
                        && restored.latest().sourceTick() != restored.lastSourceTick()) {
            throw new IllegalArgumentException(
                    "Career Kevin inference source/target state is invalid");
        }

        LinkedHashMap<ObservationKey, EvidencePoint> restoredPoints = new LinkedHashMap<>();
        for (CareerKevinNamedActorMisreadOwnerSnapshot.PointEntry entry : restored.points()) {
            CareerKevinNamedActorMisreadOwnerSnapshot.ObservationKey key = entry.key();
            CareerKevinNamedActorMisreadOwnerSnapshot.EvidencePoint value = entry.point();
            if (key.firstObservedTick() < 0 || key.firstObservedTick() > simulationTick
                    || value.sourceTick() < key.firstObservedTick()
                    || value.sourceTick() > simulationTick
                    || key.firstObservedTick() != value.firstObservedTick()
                    || key.activityType() != value.activityType()) {
                throw new IllegalArgumentException(
                        "Career Kevin inference point key/value is invalid");
            }
            ObservationKey targetKey = new ObservationKey(
                    key.activityType(), key.firstObservedTick());
            EvidencePoint targetValue = new EvidencePoint(value.sourceTick(),
                    value.firstObservedTick(), value.activityType(), value.bias(),
                    value.strength(), value.evidenceQuality(), value.signedWeight());
            if (restoredPoints.putIfAbsent(targetKey, targetValue) != null) {
                throw new IllegalArgumentException("Career Kevin inference key is duplicated");
            }
        }

        EnumMap<ParticipantActivityType, Long> restoredWatermarks =
                new EnumMap<>(ParticipantActivityType.class);
        int previousActivityOrdinal = -1;
        for (CareerKevinNamedActorMisreadOwnerSnapshot.LastCountedObservationTick item
                : restored.lastCountedObservationTicks()) {
            long tick = item.tick();
            if (item.activityType().ordinal() <= previousActivityOrdinal
                    || tick < 0 || tick > simulationTick
                    || restoredWatermarks.putIfAbsent(item.activityType(), tick) != null) {
                throw new IllegalArgumentException(
                        "Career Kevin inference watermark order/value is invalid");
            }
            previousActivityOrdinal = item.activityType().ordinal();
        }

        CareerKevinNamedActorMisreadOwnerSnapshot.EvaluationState evaluation =
                restored.latest();
        List<Evidence> restoredEvidence = evaluation.evidence().stream()
                .map(item -> new Evidence(item.sourceTick(), item.firstObservedTick(),
                        item.activityType(), item.bias(), item.strength(),
                        item.evidenceQuality(), item.signedWeight()))
                .toList();
        for (Evidence item : restoredEvidence) {
            if (item.sourceTick() < item.firstObservedTick()
                    || item.firstObservedTick() < 0 || item.sourceTick() > simulationTick) {
                throw new IllegalArgumentException(
                        "Career Kevin inference evaluation evidence is invalid");
            }
        }
        Evaluation restoredEvaluation = new Evaluation(evaluation.available(),
                evaluation.sourceTick(), evaluation.score(),
                evaluation.supportingDistinctTicks(), evaluation.supportingActivityTypes(),
                evaluation.meetsThreshold(), evaluation.risingPriceConfirmed(), restoredEvidence);

        points.clear();
        points.putAll(restoredPoints);
        lastCountedObservationTicks.clear();
        lastCountedObservationTicks.putAll(restoredWatermarks);
        lastSourceTick = restored.lastSourceTick();
        lastSupportingTick = restored.lastSupportingTick();
        lastRisingPriceTick = restored.lastRisingPriceTick();
        available = restored.available();
        latest = restoredEvaluation;
        CareerKevinNamedActorMisreadOwnerSnapshot.AccumulatorState expectedTarget =
                new CareerKevinNamedActorMisreadOwnerSnapshot.AccumulatorState(
                        targetGeneration, restored.threshold(), restored.minimumDistinctTicks(),
                        restored.minimumActivityTypes(), restored.points(),
                        restored.lastCountedObservationTicks(), restored.lastSourceTick(),
                        restored.lastSupportingTick(), restored.lastRisingPriceTick(),
                        restored.available(), restored.latest());
        if (!copyCareerKevinOwnerState().equals(expectedTarget)) {
            throw new IllegalStateException(
                    "Career Kevin inference accumulator detached readback failed");
        }
    }

    /** Restores the player's detached candidate state into its next-generation root owner. */
    public synchronized void restoreCareerPlayerOwnerState(
            CareerPlayerNamedActorInferenceOwnerSnapshot.AccumulatorState restored,
            long sourceGeneration, long targetGeneration, long simulationTick,
            CareerPlayerNamedActorInferenceOwnerSnapshot snapshot,
            GameSessionRuntime.CareerPlayerNamedActorInferenceOwnerRestorePermit permit,
            CareerNamedActorInferenceRuntime runtime) {
        Objects.requireNonNull(restored, "restored");
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(permit, "permit");
        Objects.requireNonNull(runtime, "runtime");

        CareerKevinNamedActorMisreadOwnerSnapshot.AccumulatorState compatibleState =
                asKevinAccumulatorState(restored);
        CareerNamedActorInferenceAccumulator preflight =
                new CareerNamedActorInferenceAccumulator(targetGeneration, threshold,
                        minimumDistinctTicks, minimumActivityTypes);
        preflight.restoreCareerKevinOwnerState(compatibleState, sourceGeneration,
                targetGeneration, simulationTick);

        permit.consumeFor(runtime, snapshot);
        restoreCareerKevinOwnerState(compatibleState, sourceGeneration,
                targetGeneration, simulationTick);
        CareerPlayerNamedActorInferenceOwnerSnapshot.AccumulatorState expectedTarget =
                new CareerPlayerNamedActorInferenceOwnerSnapshot.AccumulatorState(
                        targetGeneration, restored.threshold(), restored.minimumDistinctTicks(),
                        restored.minimumActivityTypes(), restored.points(),
                        restored.lastCountedObservationTicks(), restored.lastSourceTick(),
                        restored.lastSupportingTick(), restored.lastRisingPriceTick(),
                        restored.available(), restored.latest());
        if (!copyCareerPlayerOwnerState().equals(expectedTarget)) {
            throw new IllegalStateException(
                    "Career player-inference accumulator detached readback failed");
        }
    }

    private static CareerKevinNamedActorMisreadOwnerSnapshot.AccumulatorState
            asKevinAccumulatorState(
                    CareerPlayerNamedActorInferenceOwnerSnapshot.AccumulatorState source) {
        List<CareerKevinNamedActorMisreadOwnerSnapshot.PointEntry> points = source.points().stream()
                .map(entry -> new CareerKevinNamedActorMisreadOwnerSnapshot.PointEntry(
                        new CareerKevinNamedActorMisreadOwnerSnapshot.ObservationKey(
                                entry.key().activityType(), entry.key().firstObservedTick()),
                        asKevinEvidencePoint(entry.point())))
                .toList();
        List<CareerKevinNamedActorMisreadOwnerSnapshot.LastCountedObservationTick> watermarks =
                source.lastCountedObservationTicks().stream()
                        .map(item -> new CareerKevinNamedActorMisreadOwnerSnapshot
                                .LastCountedObservationTick(item.activityType(), item.tick()))
                        .toList();
        CareerPlayerNamedActorInferenceOwnerSnapshot.EvaluationState latest = source.latest();
        List<CareerKevinNamedActorMisreadOwnerSnapshot.EvidencePoint> evidence =
                latest.evidence().stream()
                        .map(CareerNamedActorInferenceAccumulator::asKevinEvidencePoint)
                        .toList();
        CareerKevinNamedActorMisreadOwnerSnapshot.EvaluationState compatibleLatest =
                new CareerKevinNamedActorMisreadOwnerSnapshot.EvaluationState(
                        latest.available(), latest.sourceTick(), latest.score(),
                        latest.supportingDistinctTicks(), latest.supportingActivityTypes(),
                        latest.meetsThreshold(), latest.risingPriceConfirmed(), evidence);
        return new CareerKevinNamedActorMisreadOwnerSnapshot.AccumulatorState(
                source.generation(), source.threshold(), source.minimumDistinctTicks(),
                source.minimumActivityTypes(), points, watermarks, source.lastSourceTick(),
                source.lastSupportingTick(), source.lastRisingPriceTick(), source.available(),
                compatibleLatest);
    }

    /** Pure bounded validation for the player's decoded Career inference continuation. */
    public static void validateCareerPlayerOwnerContinuation(
            CareerPlayerNamedActorInferenceOwnerSnapshot.AccumulatorState restored,
            long sourceGeneration, long targetGeneration, long simulationTick) {
        Objects.requireNonNull(restored, "restored");
        if (sourceGeneration <= 0 || sourceGeneration == Long.MAX_VALUE
                || targetGeneration != sourceGeneration + 1L || simulationTick < 0
                || restored.threshold() != CareerNamedActorInferencePolicy.LIN_SCORE_THRESHOLD
                || restored.minimumDistinctTicks()
                        != CareerNamedActorInferencePolicy.LIN_MIN_DISTINCT_TICKS
                || restored.minimumActivityTypes()
                        != CareerNamedActorInferencePolicy.LIN_MIN_ACTIVITY_TYPES) {
            throw new IllegalArgumentException(
                    "Career player inference policy or generation is unsupported");
        }
        CareerNamedActorInferenceAccumulator preflight =
                new CareerNamedActorInferenceAccumulator(targetGeneration,
                        CareerNamedActorInferencePolicy.LIN_SCORE_THRESHOLD,
                        CareerNamedActorInferencePolicy.LIN_MIN_DISTINCT_TICKS,
                        CareerNamedActorInferencePolicy.LIN_MIN_ACTIVITY_TYPES);
        preflight.restoreCareerKevinOwnerState(asKevinAccumulatorState(restored),
                sourceGeneration, targetGeneration, simulationTick);
    }

    private static CareerKevinNamedActorMisreadOwnerSnapshot.EvidencePoint asKevinEvidencePoint(
            CareerPlayerNamedActorInferenceOwnerSnapshot.EvidencePoint source) {
        return new CareerKevinNamedActorMisreadOwnerSnapshot.EvidencePoint(
                source.sourceTick(), source.firstObservedTick(), source.activityType(),
                source.bias(), source.strength(), source.evidenceQuality(), source.signedWeight());
    }

    /**
     * Replays detached Kevin PRE_TICK inputs into a fresh accumulator and compares the complete
     * lazy runtime state. Null inputs preserve the model's uninitialized/no-observation behavior.
     */
    public static boolean replayMatchesCareerKevinOwner(
            CareerKevinNamedActorMisreadOwnerSnapshot.RuntimeState expected,
            List<CareerNamedActorInferenceEvidenceFrame> preTickFrames,
            List<Long> consumerTicks) {
        if (expected == null || preTickFrames == null || consumerTicks == null) return false;
        try {
            List<CareerNamedActorInferenceEvidenceFrame> frames =
                    new ArrayList<>(preTickFrames);
            List<Long> ticks = List.copyOf(consumerTicks);
            if (frames.size() != ticks.size()) return false;
            boolean hasFrame = false;
            for (int index = 0; index < frames.size(); index++) {
                Long tick = Objects.requireNonNull(ticks.get(index), "consumerTick");
                if (tick < 0 || (index > 0 && tick <= ticks.get(index - 1))) return false;
                CareerNamedActorInferenceEvidenceFrame frame = frames.get(index);
                if (frame != null) {
                    hasFrame = true;
                    if (tick <= frame.sourceTick()) return false;
                }
            }
            if (!hasFrame) {
                return expected.initializationState()
                                == CareerKevinNamedActorMisreadOwnerSnapshot.InitializationState
                                        .NOT_YET_INITIALIZED
                        && expected.initialized() == null;
            }
            if (expected.initializationState()
                            != CareerKevinNamedActorMisreadOwnerSnapshot.InitializationState
                                    .INITIALIZED
                    || expected.initialized() == null) {
                return false;
            }
            CareerKevinNamedActorMisreadOwnerSnapshot.AccumulatorState expectedAccumulator =
                    expected.initialized().accumulator();
            if (expectedAccumulator.threshold()
                            != CareerNamedActorInferencePolicy.KEVIN_SCORE_THRESHOLD
                    || expectedAccumulator.minimumDistinctTicks()
                            != CareerNamedActorInferencePolicy.KEVIN_MIN_DISTINCT_TICKS
                    || expectedAccumulator.minimumActivityTypes() != 0) {
                return false;
            }
            CareerNamedActorInferenceAccumulator replay =
                    new CareerNamedActorInferenceAccumulator(expectedAccumulator.generation(),
                            CareerNamedActorInferencePolicy.KEVIN_SCORE_THRESHOLD,
                            CareerNamedActorInferencePolicy.KEVIN_MIN_DISTINCT_TICKS, 0);
            long eligibleDecisionTick = -1L;
            boolean breakoutChaseMisread = false;
            for (int index = 0; index < frames.size(); index++) {
                CareerNamedActorInferenceEvidenceFrame frame = frames.get(index);
                if (frame == null) continue;
                if (frame.generation() != expectedAccumulator.generation()) return false;
                Evaluation evaluation = replay.accept(frame);
                eligibleDecisionTick = ticks.get(index);
                breakoutChaseMisread = evaluation.available()
                        && evaluation.meetsThreshold()
                        && evaluation.risingPriceConfirmed();
            }
            CareerKevinNamedActorMisreadOwnerSnapshot.InitializedState replayInitialized =
                    new CareerKevinNamedActorMisreadOwnerSnapshot.InitializedState(
                            eligibleDecisionTick, breakoutChaseMisread,
                            replay.copyCareerKevinOwnerState());
            return replayInitialized.equals(expected.initialized());
        } catch (RuntimeException invalidReplay) {
            return false;
        }
    }

    /** Exact raw copy of the trusted Career player's candidate accumulator. */
    public synchronized CareerPlayerNamedActorInferenceOwnerSnapshot.AccumulatorState
            copyForCareerPlayerOwner(
                    GameSessionRuntime.CareerPlayerNamedActorInferenceOwnerCapturePermit permit,
                    CareerNamedActorInferenceRuntime runtime) {
        Objects.requireNonNull(permit, "permit");
        permit.assertAccumulatorCopyBound(runtime, this);
        CareerPlayerNamedActorInferenceOwnerSnapshot.AccumulatorState state =
                copyCareerPlayerOwnerState();
        permit.assertAccumulatorCopyBound(runtime, this);
        return state;
    }

    /**
     * Replays immutable POST_PASS inputs into a fresh accumulator and compares its complete raw
     * state to a detached trusted Career player owner. This helper never receives a live runtime.
     */
    public static boolean replayMatchesCareerPlayerOwner(
            CareerPlayerNamedActorInferenceOwnerSnapshot.AccumulatorState expected,
            List<CareerNamedActorInferenceEvidenceFrame> postPassFrames) {
        Objects.requireNonNull(expected, "expected");
        List<CareerNamedActorInferenceEvidenceFrame> frames =
                List.copyOf(Objects.requireNonNull(postPassFrames, "postPassFrames"));
        if (expected.threshold() != CareerNamedActorInferencePolicy.LIN_SCORE_THRESHOLD
                || expected.minimumDistinctTicks()
                        != CareerNamedActorInferencePolicy.LIN_MIN_DISTINCT_TICKS
                || expected.minimumActivityTypes()
                        != CareerNamedActorInferencePolicy.LIN_MIN_ACTIVITY_TYPES) {
            return false;
        }
        try {
            CareerNamedActorInferenceAccumulator replay =
                    new CareerNamedActorInferenceAccumulator(expected.generation(),
                            expected.threshold(), expected.minimumDistinctTicks(),
                            expected.minimumActivityTypes());
            for (CareerNamedActorInferenceEvidenceFrame frame : frames) {
                replay.accept(Objects.requireNonNull(frame, "postPassFrame"));
            }
            return replay.copyCareerPlayerOwnerState().equals(expected);
        } catch (RuntimeException invalidReplay) {
            return false;
        }
    }

    private synchronized CareerPlayerNamedActorInferenceOwnerSnapshot.AccumulatorState
            copyCareerPlayerOwnerState() {
        List<CareerPlayerNamedActorInferenceOwnerSnapshot.PointEntry> rawPoints =
                new ArrayList<>();
        for (Map.Entry<ObservationKey, EvidencePoint> entry : points.entrySet()) {
            ObservationKey key = entry.getKey();
            EvidencePoint point = entry.getValue();
            rawPoints.add(new CareerPlayerNamedActorInferenceOwnerSnapshot.PointEntry(
                    new CareerPlayerNamedActorInferenceOwnerSnapshot.ObservationKey(
                            key.activityType(), key.firstObservedTick()),
                    new CareerPlayerNamedActorInferenceOwnerSnapshot.EvidencePoint(
                            point.sourceTick(), point.firstObservedTick(), point.activityType(),
                            point.bias(), point.strength(), point.evidenceQuality(),
                            point.signedWeight())));
        }
        List<CareerPlayerNamedActorInferenceOwnerSnapshot.LastCountedObservationTick> watermarks =
                new ArrayList<>();
        for (Map.Entry<ParticipantActivityType, Long> entry
                : lastCountedObservationTicks.entrySet()) {
            watermarks.add(
                    new CareerPlayerNamedActorInferenceOwnerSnapshot.LastCountedObservationTick(
                            entry.getKey(), entry.getValue()));
        }
        List<CareerPlayerNamedActorInferenceOwnerSnapshot.EvidencePoint> evidence =
                new ArrayList<>();
        for (Evidence item : latest.evidence()) {
            evidence.add(new CareerPlayerNamedActorInferenceOwnerSnapshot.EvidencePoint(
                    item.sourceTick(), item.firstObservedTick(), item.activityType(),
                    item.bias(), item.strength(), item.evidenceQuality(), item.signedWeight()));
        }
        CareerPlayerNamedActorInferenceOwnerSnapshot.EvaluationState latestCopy =
                new CareerPlayerNamedActorInferenceOwnerSnapshot.EvaluationState(
                        latest.available(), latest.sourceTick(), latest.score(),
                        latest.supportingDistinctTicks(), latest.supportingActivityTypes(),
                        latest.meetsThreshold(), latest.risingPriceConfirmed(), evidence);
        return new CareerPlayerNamedActorInferenceOwnerSnapshot.AccumulatorState(
                generation, threshold, minimumDistinctTicks, minimumActivityTypes, rawPoints,
                watermarks, lastSourceTick, lastSupportingTick, lastRisingPriceTick,
                available, latestCopy);
    }

    private Evaluation evaluate(long sourceTick) {
        long windowStart = Math.max(0L,
                sourceTick - CareerNamedActorInferencePolicy.WINDOW_TICKS + 1L);
        int score = 0;
        EnumSet<ParticipantActivityType> supportingTypes =
                EnumSet.noneOf(ParticipantActivityType.class);
        List<Evidence> evidence = new ArrayList<>();
        java.util.Set<Long> supportingTicks = new java.util.HashSet<>();
        for (EvidencePoint point : points.values()) {
            if (point.sourceTick() < windowStart) continue;
            score = Math.addExact(score, point.signedWeight());
            if (point.signedWeight() > 0) {
                supportingTicks.add(point.sourceTick());
                supportingTypes.add(point.activityType());
            }
            if (point.signedWeight() != 0 && evidence.size() < MAX_PUBLIC_EVIDENCE) {
                evidence.add(new Evidence(point.sourceTick(), point.firstObservedTick(),
                        point.activityType(), point.bias(), point.strength(),
                        point.evidenceQuality(), point.signedWeight()));
            }
        }
        if (lastSupportingTick >= 0 && sourceTick - lastSupportingTick
                > CareerNamedActorInferencePolicy.NO_SUPPORT_DECAY_DELAY_TICKS) {
            long elapsedAfterDelay = sourceTick - lastSupportingTick
                    - CareerNamedActorInferencePolicy.NO_SUPPORT_DECAY_DELAY_TICKS;
            long decay = elapsedAfterDelay
                    / CareerNamedActorInferencePolicy.SCORE_DECAY_INTERVAL_TICKS;
            score = Math.toIntExact(score > 0
                    ? Math.max(0L, (long) score - decay)
                    : Math.min(0L, (long) score + decay));
        }
        boolean enough = supportingTicks.size() >= minimumDistinctTicks
                && supportingTypes.size() >= minimumActivityTypes;
        boolean risingPriceConfirmed = lastRisingPriceTick >= 0
                && sourceTick >= lastRisingPriceTick
                && sourceTick - lastRisingPriceTick
                        <= CareerNamedActorInferencePolicy.KEVIN_RISING_PRICE_WINDOW_TICKS;
        return new Evaluation(true, sourceTick, score, supportingTicks.size(),
                List.copyOf(supportingTypes), enough && score >= threshold,
                risingPriceConfirmed, List.copyOf(evidence));
    }

    private void prune(long sourceTick) {
        long minimumTick = Math.max(0L,
                sourceTick - CareerNamedActorInferencePolicy.WINDOW_TICKS + 1L);
        Iterator<Map.Entry<ObservationKey, EvidencePoint>> iterator = points.entrySet().iterator();
        while (iterator.hasNext()) {
            if (iterator.next().getValue().sourceTick() < minimumTick) iterator.remove();
        }
    }

    private void clearEvidence() {
        points.clear();
        lastSupportingTick = -1L;
        lastRisingPriceTick = -1L;
    }

    private static boolean isSupportedActivity(
            CareerNamedActorInferenceEvidenceFrame.Activity activity) {
        return activity.activityType() == ParticipantActivityType.ABSORPTION_ACTIVITY
                || activity.activityType() == ParticipantActivityType.LIQUIDITY_PROVISION_ACTIVITY
                || activity.activityType() == ParticipantActivityType.CONCENTRATED_SELLING_ACTIVITY;
    }

    private record ObservationKey(ParticipantActivityType activityType, long firstObservedTick) { }

    private record EvidencePoint(long sourceTick, long firstObservedTick,
            ParticipantActivityType activityType,
            ParticipantActivityBias bias, SignalStrength strength,
            SignalEvidenceQuality evidenceQuality, int signedWeight) { }

    public record Evidence(long sourceTick, long firstObservedTick,
            ParticipantActivityType activityType,
            ParticipantActivityBias bias, SignalStrength strength,
            SignalEvidenceQuality evidenceQuality, int signedWeight) { }

    public record Evaluation(boolean available, long sourceTick, int score,
            int supportingDistinctTicks, List<ParticipantActivityType> supportingActivityTypes,
            boolean meetsThreshold, boolean risingPriceConfirmed, List<Evidence> evidence) {
        public Evaluation {
            if (sourceTick < -1 || supportingDistinctTicks < 0) {
                throw new IllegalArgumentException("inference evaluation is invalid");
            }
            supportingActivityTypes = supportingActivityTypes == null
                    ? List.of() : List.copyOf(supportingActivityTypes);
            evidence = evidence == null ? List.of() : List.copyOf(evidence);
            if (!available && (!supportingActivityTypes.isEmpty() || !evidence.isEmpty()
                    || meetsThreshold || risingPriceConfirmed)) {
                throw new IllegalArgumentException("unavailable inference cannot expose evidence");
            }
        }

        private static Evaluation unavailable(long sourceTick) {
            return new Evaluation(false, sourceTick, 0, 0, List.of(), false, false, List.of());
        }
    }
}
