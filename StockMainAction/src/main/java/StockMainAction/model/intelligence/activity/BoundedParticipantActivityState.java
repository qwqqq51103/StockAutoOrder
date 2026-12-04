package StockMainAction.model.intelligence.activity;

import StockMainAction.model.intelligence.SignalFreshness;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Tick-owned, bounded confirmation, hysteresis and retention for L2 activity. */
public final class BoundedParticipantActivityState {
    public static final int MAX_TRANSITION_HISTORY = 256;

    /** Immutable raw Career continuation copy, including candidate-window map keys. */
    public record CareerOwnerState(
            Map<ParticipantActivityType, ParticipantActivitySignal> current,
            Map<ParticipantActivityType,
                    List<ParticipantActivityEngine.ActivityObservation>> candidateWindows,
            Map<ParticipantActivityType, Long> candidateCounts,
            Map<ParticipantActivityType, Long> activationCounts,
            Map<ParticipantActivityType, Long> expiryCounts,
            Map<ParticipantActivityType, Long> coalescedCounts,
            Map<ParticipantActivityType, Long> conflictCounts,
            List<ParticipantActivitySignal> transitions,
            long lastAppliedTick, long candidateCount, long activationCount,
            long expiryCount, long coalescedObservationCount, long conflictCount) {
        public CareerOwnerState {
            current = immutableEnumMap(current);
            candidateWindows = immutableObservationWindows(candidateWindows);
            candidateCounts = immutableEnumMap(candidateCounts);
            activationCounts = immutableEnumMap(activationCounts);
            expiryCounts = immutableEnumMap(expiryCounts);
            coalescedCounts = immutableEnumMap(coalescedCounts);
            conflictCounts = immutableEnumMap(conflictCounts);
            transitions = List.copyOf(Objects.requireNonNull(transitions, "transitions"));
        }
    }

    private final EnumMap<ParticipantActivityType, ParticipantActivitySignal> current =
            new EnumMap<>(ParticipantActivityType.class);
    private final EnumMap<ParticipantActivityType, ArrayDeque<ParticipantActivityEngine.ActivityObservation>>
            candidateWindows = new EnumMap<>(ParticipantActivityType.class);
    private final EnumMap<ParticipantActivityType, Long> candidateCounts =
            new EnumMap<>(ParticipantActivityType.class);
    private final EnumMap<ParticipantActivityType, Long> activationCounts =
            new EnumMap<>(ParticipantActivityType.class);
    private final EnumMap<ParticipantActivityType, Long> expiryCounts =
            new EnumMap<>(ParticipantActivityType.class);
    private final EnumMap<ParticipantActivityType, Long> coalescedCounts =
            new EnumMap<>(ParticipantActivityType.class);
    private final EnumMap<ParticipantActivityType, Long> conflictCounts =
            new EnumMap<>(ParticipantActivityType.class);
    private final ArrayDeque<ParticipantActivitySignal> transitions = new ArrayDeque<>();
    private long lastAppliedTick = -1L;
    private long candidateCount;
    private long activationCount;
    private long expiryCount;
    private long coalescedObservationCount;
    private long conflictCount;

    public synchronized void reset() {
        current.clear();
        candidateWindows.clear();
        candidateCounts.clear();
        activationCounts.clear();
        expiryCounts.clear();
        coalescedCounts.clear();
        conflictCounts.clear();
        transitions.clear();
        lastAppliedTick = -1L;
        candidateCount = 0L;
        activationCount = 0L;
        expiryCount = 0L;
        coalescedObservationCount = 0L;
        conflictCount = 0L;
    }

    public synchronized void apply(ParticipantActivityEngine.Evaluation evaluation) {
        Objects.requireNonNull(evaluation, "evaluation");
        long tick = evaluation.sourceTick();
        if (tick < lastAppliedTick) {
            throw new IllegalArgumentException("activity state cannot move backwards");
        }
        if (tick == lastAppliedTick) return;
        expire(tick);
        pruneCandidateWindows(tick);
        for (ParticipantActivityType type : evaluation.conflictedTypes()) {
            conflictCount++;
            increment(conflictCounts, type);
        }

        for (ParticipantActivityEngine.ActivityObservation observation : evaluation.observations()) {
            candidateCount++;
            increment(candidateCounts, observation.activityType());
            ArrayDeque<ParticipantActivityEngine.ActivityObservation> window =
                    candidateWindows.computeIfAbsent(observation.activityType(), ignored -> new ArrayDeque<>());
            appendCandidate(window, observation, tick);
            if (!confirmed(window, observation)) {
                refreshExistingIfSemanticallySame(observation, tick);
                continue;
            }
            ParticipantActivitySignal next = signalFor(observation, tick);
            ParticipantActivitySignal previous = current.get(observation.activityType());
            if (previous == null) {
                current.put(observation.activityType(),
                        ParticipantActivitySignal.firstSeen(observation, ParticipantActivityEngine.DEFAULT_EXPIRY_TICKS));
                activationCount++;
                increment(activationCounts, observation.activityType());
                addTransition(current.get(observation.activityType()));
            } else if (previous.semanticallyEquals(next)) {
                current.put(observation.activityType(),
                        previous.refreshed(tick, ParticipantActivityEngine.DEFAULT_EXPIRY_TICKS));
                coalescedObservationCount++;
                increment(coalescedCounts, observation.activityType());
            } else {
                current.put(observation.activityType(), next);
                addTransition(next);
            }
        }
        lastAppliedTick = tick;
    }

    public synchronized ParticipantActivityView view(
            long tick,
            List<ParticipantActivityType> insufficientEvidence,
            List<ParticipantActivityType> deferredTypes) {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        if (tick < lastAppliedTick) {
            throw new IllegalArgumentException("activity view cannot move backwards");
        }
        expire(tick);
        List<ParticipantActivitySignal> activities = current.values().stream()
                .sorted(Comparator.comparing(signal -> signal.activityType().ordinal()))
                .map(signal -> signal.withFreshness(freshnessAt(signal, tick)))
                .toList();
        return new ParticipantActivityView(
                tick, activities, List.copyOf(transitions),
                insufficientEvidence, deferredTypes, transitions.size());
    }

    public synchronized int currentSize() {
        return current.size();
    }

    public synchronized int historySize() {
        return transitions.size();
    }

    public synchronized long candidateCount() {
        return candidateCount;
    }

    public synchronized long activationCount() {
        return activationCount;
    }

    public synchronized long expiryCount() {
        return expiryCount;
    }

    public synchronized long coalescedObservationCount() {
        return coalescedObservationCount;
    }

    public synchronized long conflictCount() {
        return conflictCount;
    }

    public synchronized Map<ParticipantActivityType, Long> candidateCounts() {
        return immutableCounts(candidateCounts);
    }

    public synchronized Map<ParticipantActivityType, Long> activationCounts() {
        return immutableCounts(activationCounts);
    }

    public synchronized Map<ParticipantActivityType, Long> expiryCounts() {
        return immutableCounts(expiryCounts);
    }

    public synchronized Map<ParticipantActivityType, Long> coalescedCounts() {
        return immutableCounts(coalescedCounts);
    }

    public synchronized Map<ParticipantActivityType, Long> conflictCounts() {
        return immutableCounts(conflictCounts);
    }

    /** Copies raw maps/deques without pruning candidate windows or running expiry. */
    public synchronized CareerOwnerState captureCareerOwnerState() {
        EnumMap<ParticipantActivityType, List<ParticipantActivityEngine.ActivityObservation>>
                windows = new EnumMap<>(ParticipantActivityType.class);
        for (Map.Entry<ParticipantActivityType,
                ArrayDeque<ParticipantActivityEngine.ActivityObservation>> entry
                : candidateWindows.entrySet()) {
            windows.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        return new CareerOwnerState(current, windows, candidateCounts, activationCounts,
                expiryCounts, coalescedCounts, conflictCounts, List.copyOf(transitions),
                lastAppliedTick, candidateCount, activationCount, expiryCount,
                coalescedObservationCount, conflictCount);
    }

    /** Creates a detached state while retaining exact enum-map keys and window order. */
    public static BoundedParticipantActivityState restoreCareerOwnerState(
            CareerOwnerState restored) {
        Objects.requireNonNull(restored, "restored");
        if (restored.transitions().size() > MAX_TRANSITION_HISTORY
                || restored.lastAppliedTick() < -1L || restored.candidateCount() < 0L
                || restored.activationCount() < 0L || restored.expiryCount() < 0L
                || restored.coalescedObservationCount() < 0L || restored.conflictCount() < 0L) {
            throw new IllegalArgumentException("Career L2 owner state is outside its bounds");
        }
        BoundedParticipantActivityState target = new BoundedParticipantActivityState();
        copySignals(restored.current(), target.current);
        copyCounts(restored.candidateCounts(), target.candidateCounts);
        copyCounts(restored.activationCounts(), target.activationCounts);
        copyCounts(restored.expiryCounts(), target.expiryCounts);
        copyCounts(restored.coalescedCounts(), target.coalescedCounts);
        copyCounts(restored.conflictCounts(), target.conflictCounts);
        for (Map.Entry<ParticipantActivityType,
                List<ParticipantActivityEngine.ActivityObservation>> entry
                : restored.candidateWindows().entrySet()) {
            ParticipantActivityType type = Objects.requireNonNull(entry.getKey(), "window type");
            List<ParticipantActivityEngine.ActivityObservation> observations =
                    Objects.requireNonNull(entry.getValue(), "candidate window");
            if (observations.size() > ParticipantActivityEngine.CONFIRMATION_WINDOW_TICKS) {
                throw new IllegalArgumentException("Career L2 candidate window is over capacity");
            }
            ArrayDeque<ParticipantActivityEngine.ActivityObservation> window = new ArrayDeque<>();
            long previousTick = -1L;
            for (ParticipantActivityEngine.ActivityObservation observation : observations) {
                Objects.requireNonNull(observation, "candidate observation");
                if (observation.activityType() != type || observation.observedTick() <= previousTick
                        || observation.observedTick() > restored.lastAppliedTick()) {
                    throw new IllegalArgumentException("Career L2 candidate window is invalid");
                }
                window.addLast(observation);
                previousTick = observation.observedTick();
            }
            target.candidateWindows.put(type, window);
        }
        for (ParticipantActivitySignal transition : restored.transitions()) {
            Objects.requireNonNull(transition, "L2 transition");
            target.transitions.addLast(transition);
        }
        target.lastAppliedTick = restored.lastAppliedTick();
        target.candidateCount = restored.candidateCount();
        target.activationCount = restored.activationCount();
        target.expiryCount = restored.expiryCount();
        target.coalescedObservationCount = restored.coalescedObservationCount();
        target.conflictCount = restored.conflictCount();
        return target;
    }

    private static void copySignals(
            Map<ParticipantActivityType, ParticipantActivitySignal> source,
            EnumMap<ParticipantActivityType, ParticipantActivitySignal> target) {
        for (Map.Entry<ParticipantActivityType, ParticipantActivitySignal> entry
                : source.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null
                    || entry.getKey() != entry.getValue().activityType()) {
                throw new IllegalArgumentException("Career L2 current signal map is invalid");
            }
            target.put(entry.getKey(), entry.getValue());
        }
    }

    private static void copyCounts(Map<ParticipantActivityType, Long> source,
            EnumMap<ParticipantActivityType, Long> target) {
        for (Map.Entry<ParticipantActivityType, Long> entry : source.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null || entry.getValue() < 0L) {
                throw new IllegalArgumentException("Career L2 counter map is invalid");
            }
            target.put(entry.getKey(), entry.getValue());
        }
    }

    private void expire(long tick) {
        List<ParticipantActivityType> removed = new ArrayList<>();
        for (Map.Entry<ParticipantActivityType, ParticipantActivitySignal> entry : current.entrySet()) {
            if (tick > entry.getValue().expiresTick()) {
                expiryCount++;
                increment(expiryCounts, entry.getKey());
                removed.add(entry.getKey());
            }
        }
        for (ParticipantActivityType type : removed) current.remove(type);
    }

    private void pruneCandidateWindows(long tick) {
        long minimumTick = Math.max(0L,
                tick - ParticipantActivityEngine.CONFIRMATION_WINDOW_TICKS + 1L);
        for (ArrayDeque<ParticipantActivityEngine.ActivityObservation> window : candidateWindows.values()) {
            while (!window.isEmpty() && window.peekFirst().observedTick() < minimumTick) {
                window.removeFirst();
            }
        }
    }

    private static void appendCandidate(
            ArrayDeque<ParticipantActivityEngine.ActivityObservation> window,
            ParticipantActivityEngine.ActivityObservation observation,
            long tick) {
        if (!window.isEmpty() && window.peekLast().observedTick() == tick) {
            window.removeLast();
        }
        window.addLast(observation);
        while (window.size() > ParticipantActivityEngine.CONFIRMATION_WINDOW_TICKS) {
            window.removeFirst();
        }
    }

    private static boolean confirmed(
            ArrayDeque<ParticipantActivityEngine.ActivityObservation> window,
            ParticipantActivityEngine.ActivityObservation latest) {
        int sameBias = 0;
        for (ParticipantActivityEngine.ActivityObservation observation : window) {
            if (observation.bias() == latest.bias()) sameBias++;
        }
        return sameBias >= ParticipantActivityEngine.MIN_CONFIRMATIONS;
    }

    private void refreshExistingIfSemanticallySame(
            ParticipantActivityEngine.ActivityObservation observation, long tick) {
        ParticipantActivitySignal previous = current.get(observation.activityType());
        if (previous == null) return;
        ParticipantActivitySignal next = signalFor(observation, tick);
        if (previous.semanticallyEquals(next)) {
            current.put(observation.activityType(),
                    previous.refreshed(tick, ParticipantActivityEngine.DEFAULT_EXPIRY_TICKS));
            coalescedObservationCount++;
            increment(coalescedCounts, observation.activityType());
        }
    }

    private static void increment(
            EnumMap<ParticipantActivityType, Long> values,
            ParticipantActivityType type) {
        values.merge(type, 1L, Long::sum);
    }

    private static Map<ParticipantActivityType, Long> immutableCounts(
            EnumMap<ParticipantActivityType, Long> values) {
        return Collections.unmodifiableMap(new EnumMap<>(values));
    }

    private static <V> Map<ParticipantActivityType, V> immutableEnumMap(
            Map<ParticipantActivityType, V> values) {
        EnumMap<ParticipantActivityType, V> copy =
                new EnumMap<>(ParticipantActivityType.class);
        copy.putAll(Objects.requireNonNull(values, "values"));
        return Collections.unmodifiableMap(copy);
    }

    private static Map<ParticipantActivityType,
            List<ParticipantActivityEngine.ActivityObservation>> immutableObservationWindows(
                    Map<ParticipantActivityType,
                            List<ParticipantActivityEngine.ActivityObservation>> values) {
        EnumMap<ParticipantActivityType,
                List<ParticipantActivityEngine.ActivityObservation>> copy =
                        new EnumMap<>(ParticipantActivityType.class);
        for (Map.Entry<ParticipantActivityType,
                List<ParticipantActivityEngine.ActivityObservation>> entry
                : Objects.requireNonNull(values, "candidateWindows").entrySet()) {
            copy.put(Objects.requireNonNull(entry.getKey(), "candidate window type"),
                    List.copyOf(Objects.requireNonNull(entry.getValue(), "candidate window")));
        }
        return Collections.unmodifiableMap(copy);
    }

    private static ParticipantActivitySignal signalFor(
            ParticipantActivityEngine.ActivityObservation observation, long tick) {
        return new ParticipantActivitySignal(
                observation.activityType(), observation.bias(), observation.strength(),
                observation.evidenceQuality(), observation.attributionLevel(),
                observation.observedTick(), tick,
                tick + ParticipantActivityEngine.DEFAULT_EXPIRY_TICKS,
                SignalFreshness.CURRENT, observation.evidenceRefs(), observation.explanationKey());
    }

    private static SignalFreshness freshnessAt(ParticipantActivitySignal signal, long tick) {
        if (tick > signal.expiresTick()) return SignalFreshness.EXPIRED;
        if (tick == signal.expiresTick()) return SignalFreshness.AGING;
        return SignalFreshness.CURRENT;
    }

    private void addTransition(ParticipantActivitySignal signal) {
        transitions.addLast(signal);
        while (transitions.size() > MAX_TRANSITION_HISTORY) transitions.removeFirst();
    }
}
