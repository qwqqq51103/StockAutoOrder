package StockMainAction.model.strategy;

import StockMainAction.model.StockMarketModel;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/** Tracks live strategy orders against an injectable time source. */
public final class OrderAgeTracker {
    private final Clock clock;
    private final Map<String, Long> creationTimes = new HashMap<>();

    public OrderAgeTracker(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public void track(String orderId) {
        if (orderId != null) creationTimes.put(orderId, clock.millis());
    }

    public boolean isOlderThan(String orderId, long maximumAgeMillis) {
        if (maximumAgeMillis < 0) {
            throw new IllegalArgumentException("maximumAgeMillis must not be negative");
        }
        Long creationTime = creationTimes.get(orderId);
        return creationTime != null && clock.millis() - creationTime > maximumAgeMillis;
    }

    public void remove(String orderId) {
        creationTimes.remove(orderId);
    }

    public void retain(Set<String> activeOrderIds) {
        creationTimes.keySet().retainAll(Objects.requireNonNull(activeOrderIds, "activeOrderIds"));
    }

    public int size() {
        return creationTimes.size();
    }

    /**
     * Captures the tracker as detached relative ages.  The absolute creation
     * timestamp is deliberately not exposed: a future restore can re-anchor
     * these ages to the restore clock without turning downtime into gameplay.
     */
    public Map<String, Long> captureAgesAt(long nowMillis) {
        TreeMap<String, Long> result = new TreeMap<>();
        for (Map.Entry<String, Long> entry : creationTimes.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) continue;
            result.put(entry.getKey(), elapsedMillis(nowMillis, entry.getValue()));
        }
        return Map.copyOf(result);
    }

    /**
     * Copies raw owner state only while a model-issued Career capture permit is
     * active. The caller must already hold the owning model lifecycle boundary.
     */
    public Map<String, Long> copyCreationTimesForCareerOwner(
            StockMarketModel.CareerActorOrderAgeTrackerCopyPermit permit, Object owner) {
        Objects.requireNonNull(permit, "permit").consumeFor(owner, this);
        return Map.copyOf(creationTimes);
    }

    /** Re-anchors captured relative ages to the restore clock. */
    public void restoreAgesAt(long nowMillis, Map<String, Long> ages) {
        Objects.requireNonNull(ages, "ages");
        Map<String, Long> copy = new TreeMap<>();
        for (Map.Entry<String, Long> entry : ages.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()
                    || entry.getValue() == null || entry.getValue() < 0) {
                throw new IllegalArgumentException("invalid relative order age");
            }
            long age = entry.getValue();
            long creation = nowMillis < age ? Long.MIN_VALUE : nowMillis - age;
            copy.put(entry.getKey(), creation);
        }
        creationTimes.clear();
        creationTimes.putAll(copy);
    }

    private static long elapsedMillis(long nowMillis, long creationMillis) {
        if (nowMillis <= creationMillis) return 0L;
        long elapsed = nowMillis - creationMillis;
        return elapsed < 0L ? Long.MAX_VALUE : elapsed;
    }
}
