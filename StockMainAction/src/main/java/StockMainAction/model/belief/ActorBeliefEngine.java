package StockMainAction.model.belief;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Pure deterministic bounded evidence-to-belief engine. */
public final class ActorBeliefEngine {
    private static final Comparator<BeliefKey> KEY_ORDER =
            Comparator.comparing(BeliefKey::qualifiedId);
    private final ActorBeliefState state;
    private final BeliefUpdatePolicy updatePolicy;
    private final BeliefDecayPolicy decayPolicy;
    private final BeliefCapacityPolicy capacityPolicy;

    public ActorBeliefEngine(String actorId) {
        this(actorId, BeliefUpdatePolicy.defaults(), BeliefDecayPolicy.defaults(),
                BeliefCapacityPolicy.defaults());
    }

    public ActorBeliefEngine(String actorId, BeliefUpdatePolicy updatePolicy,
            BeliefDecayPolicy decayPolicy, BeliefCapacityPolicy capacityPolicy) {
        this.state = new ActorBeliefState(requireNonBlank(actorId, "actorId"));
        this.updatePolicy = Objects.requireNonNull(updatePolicy, "updatePolicy");
        this.decayPolicy = Objects.requireNonNull(decayPolicy, "decayPolicy");
        this.capacityPolicy = Objects.requireNonNull(capacityPolicy, "capacityPolicy");
    }

    public synchronized BeliefUpdateResult updateAtMostOnce(long tick, List<Evidence> evidence) {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        if (tick <= state.lastUpdateTick) {
            if (tick == state.lastUpdateTick) state.duplicateUpdateCount++;
            return new BeliefUpdateResult(tick, 0, true, currentView());
        }
        decay(tick);
        List<Evidence> ordered = evidence == null ? List.of() : evidence.stream()
                .filter(Objects::nonNull)
                .filter(value -> value.validAt(tick))
                .sorted(Comparator
                        .comparing((Evidence value) -> value.target().qualifiedId())
                        .thenComparing(value -> value.category().name())
                        .thenComparing(value -> value.source().name())
                        .thenComparing(value -> value.direction().name())
                        .thenComparing(Evidence::provenanceKey))
                .toList();
        Set<String> seen = new HashSet<>();
        int accepted = 0;
        for (Evidence value : ordered) {
            String signature = evidenceSignature(value);
            if (!seen.add(signature)) continue;
            apply(value, tick);
            accepted++;
        }
        state.lastUpdateTick = tick;
        state.updateCount++;
        enforceCapacity();
        return new BeliefUpdateResult(tick, accepted, false, currentView());
    }

    public synchronized BeliefView currentView() {
        Map<BeliefKey, BeliefSnapshot> snapshots = state.beliefs.values().stream()
                .collect(Collectors.toMap(value -> value.key, this::snapshot));
        return new BeliefView(state.actorId, state.lastUpdateTick, snapshots);
    }

    public synchronized void reset() {
        state.beliefs.clear();
        state.lastUpdateTick = -1;
        state.updateCount = 0;
        state.duplicateUpdateCount = 0;
    }

    public String actorId() { return state.actorId; }
    public synchronized long updateCount() { return state.updateCount; }
    public synchronized long duplicateUpdateCount() { return state.duplicateUpdateCount; }
    public BeliefUpdatePolicy updatePolicy() { return updatePolicy; }
    public BeliefDecayPolicy decayPolicy() { return decayPolicy; }
    public BeliefCapacityPolicy capacityPolicy() { return capacityPolicy; }

    private void apply(Evidence evidence, long tick) {
        ActorBeliefState.MutableBelief value = state.beliefs.get(evidence.target());
        if (value == null) {
            ensureCapacityForNewEntry();
            value = new ActorBeliefState.MutableBelief(evidence.target());
            state.beliefs.put(evidence.target(), value);
        }
        if (value.firstObservedTick < 0) value.firstObservedTick = tick;
        if (evidence.direction() == EvidenceDirection.NEUTRAL) return;
        double magnitude = evidence.strength() * evidence.reliability()
                * evidence.freshness() * updatePolicy.weight(evidence.category());
        double signed = evidence.direction() == EvidenceDirection.SUPPORT ? magnitude : -magnitude;
        double previous = value.score;
        double gain = signed >= 0.0 ? updatePolicy.supportGain() : updatePolicy.contradictionGain();
        double delta = signed * gain;
        double maxDelta = delta >= 0.0 ? updatePolicy.maxUpDelta() : updatePolicy.maxDownDelta();
        delta = clamp(delta, -maxDelta, maxDelta);
        double candidate = clamp(previous + delta, -updatePolicy.scoreCap(), updatePolicy.scoreCap());
        // A normal one-tick contradiction first returns to UNKNOWN instead of
        // flipping stance immediately. A sufficiently strong/repeated signal
        // can still cross the bounded hysteresis floor on a later tick.
        if (previous != 0.0 && Math.signum(previous) != Math.signum(candidate)
                && Math.abs(candidate) < 0.18) {
            candidate = 0.0;
        }
        value.score = candidate;
        value.lastEvidenceTick = tick;
        value.lastEvidenceCategory = evidence.category();
        if (previous != 0.0 && Math.signum(previous) != Math.signum(signed)) {
            value.lastContradictedTick = tick;
        }
        value.contributors.add(new EvidenceContributionSummary(
                evidence.category(), evidence.source(), evidence.provenanceKey(), tick, signed));
        value.contributors = new ArrayList<>(value.contributors.stream()
                .sorted(Comparator.comparingDouble((EvidenceContributionSummary v)
                                -> Math.abs(v.signedContribution())).reversed()
                        .thenComparingLong(EvidenceContributionSummary::observedTick).reversed()
                        .thenComparing(EvidenceContributionSummary::provenanceKey))
                .limit(capacityPolicy.maxContributorsPerKey())
                .toList());
    }

    private void decay(long tick) {
        for (ActorBeliefState.MutableBelief value : state.beliefs.values()) {
            if (value.lastEvidenceTick >= 0 && value.lastEvidenceCategory != null) {
                long elapsed = Math.max(0, tick - value.lastEvidenceTick);
                double retained = Math.pow(decayPolicy.retentionFor(value.lastEvidenceCategory), elapsed);
                value.score = clamp(value.score * retained, -updatePolicy.scoreCap(), updatePolicy.scoreCap());
                if (elapsed >= decayPolicy.retireAfterTicks()) value.score = 0.0;
            }
        }
    }

    private BeliefSnapshot snapshot(ActorBeliefState.MutableBelief value) {
        long age = state.lastUpdateTick < 0 || value.lastEvidenceTick < 0
                ? 0 : state.lastUpdateTick - value.lastEvidenceTick;
        BeliefLifecycle lifecycle;
        if (age >= decayPolicy.retireAfterTicks()) lifecycle = BeliefLifecycle.RETIRED;
        else if (age >= decayPolicy.staleAfterTicks()) lifecycle = BeliefLifecycle.STALE;
        else if (Math.abs(value.score) < updatePolicy.unknownFloor()
                || value.lastEvidenceTick < 0) lifecycle = BeliefLifecycle.UNKNOWN;
        else lifecycle = BeliefLifecycle.ACTIVE;
        double confidence = clamp(Math.abs(value.score), 0.0, 1.0);
        BeliefStance stance = confidence < updatePolicy.unknownFloor()
                ? BeliefStance.UNKNOWN : value.score > 0.0 ? BeliefStance.SUPPORT : BeliefStance.OPPOSE;
        return new BeliefSnapshot(value.key, stance, confidence, lifecycle,
                value.firstObservedTick, value.lastEvidenceTick, value.lastContradictedTick,
                value.lastEvidenceCategory, value.contributors);
    }

    private void ensureCapacityForNewEntry() {
        if (state.beliefs.size() < capacityPolicy.maxEntries()) return;
        state.beliefs.entrySet().stream()
                .min(Comparator.comparingInt((Map.Entry<BeliefKey, ActorBeliefState.MutableBelief> entry)
                                -> lifecycleRank(entry.getValue()))
                        .thenComparingDouble(entry -> Math.abs(entry.getValue().score))
                        .thenComparing(entry -> entry.getKey().qualifiedId()))
                .ifPresent(entry -> state.beliefs.remove(entry.getKey()));
    }

    private void enforceCapacity() {
        while (state.beliefs.size() > capacityPolicy.maxEntries()) ensureCapacityForNewEntry();
    }

    private int lifecycleRank(ActorBeliefState.MutableBelief value) {
        BeliefSnapshot snapshot = snapshot(value);
        return switch (snapshot.lifecycle()) {
            case RETIRED -> 0;
            case STALE -> 1;
            case UNKNOWN -> 2;
            case ACTIVE -> 3;
        };
    }

    private static String evidenceSignature(Evidence value) {
        return value.target().qualifiedId() + '|' + value.category() + '|' + value.source()
                + '|' + value.direction() + '|' + value.provenanceKey();
    }

    private static double clamp(double value, double low, double high) {
        return Math.max(low, Math.min(high, value));
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
