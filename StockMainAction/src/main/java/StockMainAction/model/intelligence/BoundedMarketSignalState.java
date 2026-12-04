package StockMainAction.model.intelligence;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Bounded tick-owned retention and coalescing for public signals. */
public final class BoundedMarketSignalState {
    public static final int MAX_TRANSITION_HISTORY = 256;

    /** Immutable raw Career continuation copy of this bounded L1 owner. */
    public record CareerOwnerState(Map<MarketSignalType, MarketSignal> current,
            List<MarketSignal> transitions, long coalescedObservationCount,
            long expiredSignalCount) {
        public CareerOwnerState {
            EnumMap<MarketSignalType, MarketSignal> currentCopy =
                    new EnumMap<>(MarketSignalType.class);
            currentCopy.putAll(Objects.requireNonNull(current, "current"));
            current = Collections.unmodifiableMap(currentCopy);
            transitions = List.copyOf(Objects.requireNonNull(transitions, "transitions"));
        }
    }

    private final EnumMap<MarketSignalType, MarketSignal> current =
            new EnumMap<>(MarketSignalType.class);
    private final ArrayDeque<MarketSignal> transitions = new ArrayDeque<>();
    private long coalescedObservationCount;
    private long expiredSignalCount;

    public synchronized void reset() {
        current.clear();
        transitions.clear();
        coalescedObservationCount = 0L;
        expiredSignalCount = 0L;
    }

    public synchronized void apply(PublicMarketSignalEngine.Evaluation evaluation) {
        Objects.requireNonNull(evaluation, "evaluation");
        long tick = evaluation.sourceTick();

        Set<MarketSignalType> insufficient = evaluation.insufficientDataSignals().isEmpty()
                ? EnumSet.noneOf(MarketSignalType.class)
                : EnumSet.copyOf(evaluation.insufficientDataSignals());
        expireAndRemoveUnavailable(tick, insufficient);

        for (PublicMarketSignalEngine.SignalObservation observation : evaluation.observations()) {
            MarketSignal previous = current.get(observation.type());
            if (previous != null && previous.semanticallyEquals(toSignal(previous, observation))) {
                current.put(observation.type(),
                        previous.refreshed(tick, PublicMarketSignalEngine.DEFAULT_EXPIRY_TICKS));
                coalescedObservationCount++;
                continue;
            }
            MarketSignal next = previous == null
                    ? MarketSignal.firstSeen(observation, PublicMarketSignalEngine.DEFAULT_EXPIRY_TICKS)
                    : replace(previous, observation);
            current.put(observation.type(), next);
            addTransition(next);
        }
    }

    public synchronized PublicMarketIntelligenceView view(
            long tick,
            String symbol,
            List<MarketSignalType> insufficient,
            List<MarketSignalType> deferred) {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        expireAndRemoveUnavailable(tick, Set.of());
        List<MarketSignal> currentSignals = current.values().stream()
                .sorted(Comparator.comparing(signal -> signal.type().ordinal()))
                .map(signal -> signal.withFreshness(freshnessAt(signal, tick)))
                .toList();
        return new PublicMarketIntelligenceView(
                tick, symbol, currentSignals, List.copyOf(transitions),
                insufficient, deferred, transitions.size());
    }

    public synchronized int currentSize() {
        return current.size();
    }

    public synchronized int historySize() {
        return transitions.size();
    }

    public synchronized long coalescedObservationCount() {
        return coalescedObservationCount;
    }

    public synchronized long expiredSignalCount() {
        return expiredSignalCount;
    }

    /** Copies raw maps/deques without running expiry or producing a view. */
    public synchronized CareerOwnerState captureCareerOwnerState() {
        return new CareerOwnerState(current, List.copyOf(transitions),
                coalescedObservationCount, expiredSignalCount);
    }

    /** Creates a detached state from its exact raw Career owner copy. */
    public static BoundedMarketSignalState restoreCareerOwnerState(CareerOwnerState restored) {
        Objects.requireNonNull(restored, "restored");
        if (restored.transitions().size() > MAX_TRANSITION_HISTORY
                || restored.coalescedObservationCount() < 0L
                || restored.expiredSignalCount() < 0L) {
            throw new IllegalArgumentException("Career L1 owner state is outside its bounds");
        }
        BoundedMarketSignalState target = new BoundedMarketSignalState();
        for (Map.Entry<MarketSignalType, MarketSignal> entry : restored.current().entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null
                    || entry.getKey() != entry.getValue().type()) {
                throw new IllegalArgumentException("Career L1 current signal map is invalid");
            }
            target.current.put(entry.getKey(), entry.getValue());
        }
        for (MarketSignal transition : restored.transitions()) {
            Objects.requireNonNull(transition, "L1 transition");
            target.transitions.addLast(transition);
        }
        target.coalescedObservationCount = restored.coalescedObservationCount();
        target.expiredSignalCount = restored.expiredSignalCount();
        return target;
    }

    private void expireAndRemoveUnavailable(long tick, Set<MarketSignalType> unavailable) {
        List<MarketSignalType> remove = new ArrayList<>();
        for (Map.Entry<MarketSignalType, MarketSignal> entry : current.entrySet()) {
            MarketSignal signal = entry.getValue();
            if (tick > signal.expiresTick()) {
                expiredSignalCount++;
                remove.add(entry.getKey());
            } else if (unavailable.contains(entry.getKey())) {
                remove.add(entry.getKey());
            }
        }
        for (MarketSignalType type : remove) current.remove(type);
    }

    private static SignalFreshness freshnessAt(MarketSignal signal, long tick) {
        if (tick > signal.expiresTick()) return SignalFreshness.EXPIRED;
        if (tick == signal.expiresTick()) return SignalFreshness.AGING;
        return SignalFreshness.CURRENT;
    }

    private static MarketSignal toSignal(
            MarketSignal previous,
            PublicMarketSignalEngine.SignalObservation observation) {
        return new MarketSignal(
                previous.type(), previous.observedTick(), observation.observedTick(),
                previous.lastChangedTick(), observation.expiresTick(),
                SignalFreshness.CURRENT, observation.bias(), observation.condition(),
                observation.strength(), observation.evidenceQuality(),
                observation.explanationKey(), observation.evidence());
    }

    private static MarketSignal replace(
            MarketSignal previous,
            PublicMarketSignalEngine.SignalObservation observation) {
        return new MarketSignal(
                observation.type(), observation.observedTick(), observation.observedTick(),
                observation.observedTick(), observation.expiresTick(),
                SignalFreshness.CURRENT, observation.bias(), observation.condition(),
                observation.strength(), observation.evidenceQuality(),
                observation.explanationKey(), observation.evidence());
    }

    private void addTransition(MarketSignal signal) {
        transitions.addLast(signal);
        while (transitions.size() > MAX_TRANSITION_HISTORY) transitions.removeFirst();
    }
}
