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
            Comparator.comparing(BeliefKey::qualifiedId)
                    .thenComparing(key -> key.subject().kind().name())
                    .thenComparing(key -> key.subject().stableKey())
                    .thenComparing(key -> key.proposition().namespace())
                    .thenComparing(key -> key.proposition().propositionId())
                    .thenComparing(key -> key.proposition().category())
                    .thenComparingInt(key -> key.proposition().version());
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
        return updateAtMostOnce(tick, evidence, false);
    }

    /**
     * D.3 News-aware update. Only PUBLIC_NEWS scores use elapsed logical ticks
     * for decay, and delayed News keeps its delivery timestamp and age.
     */
    public synchronized BeliefUpdateResult updateAtMostOnceWithNewsTiming(
            long tick, List<Evidence> evidence) {
        return updateAtMostOnce(tick, evidence, true);
    }

    private BeliefUpdateResult updateAtMostOnce(
            long tick, List<Evidence> evidence, boolean newsTiming) {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        if (tick <= state.lastUpdateTick) {
            if (tick == state.lastUpdateTick) state.duplicateUpdateCount++;
            return new BeliefUpdateResult(tick, 0, true, currentView());
        }
        decay(tick, newsTiming);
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
            if (newsTiming && value.category() == EvidenceCategory.PUBLIC_NEWS) {
                long age = Math.max(0, tick - value.observedTick());
                if (age >= decayPolicy.staleAfterTicks()) continue;
                double timeWeight = Math.pow(
                        decayPolicy.retentionFor(EvidenceCategory.PUBLIC_NEWS), age);
                apply(value, tick, value.observedTick(), timeWeight);
            } else {
                apply(value, tick);
            }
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

    /** Captures the exact bounded mutable state needed by a future continuation. */
    public synchronized ContinuationState captureContinuationState() {
        List<BeliefContinuation> beliefs = state.beliefs.values().stream()
                .map(value -> new BeliefContinuation(value.key, value.score,
                        value.firstObservedTick, value.lastEvidenceTick,
                        value.lastContradictedTick, value.lastEvidenceCategory,
                        value.contributors))
                .sorted(Comparator.comparing(BeliefContinuation::key, KEY_ORDER))
                .toList();
        return new ContinuationState(ContinuationState.CURRENT_VERSION, state.actorId,
                updatePolicy, decayPolicy, capacityPolicy, state.lastUpdateTick,
                state.updateCount, state.duplicateUpdateCount, beliefs);
    }

    /**
     * Restores exact bounded state after validating the complete detached value.
     * No live field is changed if any part of the continuation is invalid.
     */
    public synchronized void restoreContinuationState(ContinuationState restored) {
        Objects.requireNonNull(restored, "restored");
        if (restored.version() != ContinuationState.CURRENT_VERSION
                || !state.actorId.equals(restored.actorId())
                || !updatePolicy.equals(restored.updatePolicy())
                || !decayPolicy.equals(restored.decayPolicy())
                || !capacityPolicy.equals(restored.capacityPolicy())) {
            throw new IllegalArgumentException("belief continuation owner or policy mismatch");
        }
        if (restored.lastUpdateTick() < -1 || restored.updateCount() < 0
                || restored.duplicateUpdateCount() < 0
                || restored.beliefs().size() > capacityPolicy.maxEntries()) {
            throw new IllegalArgumentException("invalid belief continuation bounds");
        }
        if (restored.lastUpdateTick() == -1
                && (restored.updateCount() != 0 || restored.duplicateUpdateCount() != 0
                || !restored.beliefs().isEmpty())) {
            throw new IllegalArgumentException("empty belief runtime has non-empty continuation state");
        }

        Map<BeliefKey, ActorBeliefState.MutableBelief> validated = new java.util.HashMap<>();
        for (BeliefContinuation belief : restored.beliefs()) {
            if (belief == null || validated.containsKey(belief.key())
                    || !Double.isFinite(belief.score())
                    || Math.abs(belief.score()) > updatePolicy.scoreCap()
                    || belief.firstObservedTick() < 0
                    || belief.firstObservedTick() > restored.lastUpdateTick()
                    || belief.lastEvidenceTick() < -1
                    || belief.lastEvidenceTick() > restored.lastUpdateTick()
                    || belief.lastContradictedTick() < -1
                    || belief.lastContradictedTick() > restored.lastUpdateTick()
                    || belief.lastContradictedTick() > belief.lastEvidenceTick()
                    || belief.lastEvidenceTick() >= 0
                    && (belief.lastEvidenceCategory() == null
                    || belief.lastEvidenceTick() < belief.firstObservedTick())
                    || belief.lastEvidenceTick() < 0 && belief.lastEvidenceCategory() != null
                    || belief.lastContradictedTick() >= 0
                    && belief.lastContradictedTick() < belief.firstObservedTick()
                    || belief.contributors().size() > capacityPolicy.maxContributorsPerKey()) {
                throw new IllegalArgumentException("invalid belief continuation entry");
            }
            for (EvidenceContributionSummary contributor : belief.contributors()) {
                if (contributor.observedTick() < belief.firstObservedTick()
                        || contributor.observedTick() > belief.lastEvidenceTick()) {
                    throw new IllegalArgumentException("invalid belief continuation contributor tick");
                }
            }
            ActorBeliefState.MutableBelief value =
                    new ActorBeliefState.MutableBelief(belief.key());
            value.score = belief.score();
            value.firstObservedTick = belief.firstObservedTick();
            value.lastEvidenceTick = belief.lastEvidenceTick();
            value.lastContradictedTick = belief.lastContradictedTick();
            value.lastEvidenceCategory = belief.lastEvidenceCategory();
            value.contributors = new ArrayList<>(belief.contributors());
            validated.put(belief.key(), value);
        }

        state.beliefs.clear();
        state.beliefs.putAll(validated);
        state.lastUpdateTick = restored.lastUpdateTick();
        state.updateCount = restored.updateCount();
        state.duplicateUpdateCount = restored.duplicateUpdateCount();
    }

    /**
     * Restore-only continuation seam.  The caller supplies the immutable
     * public view captured at a quiescent boundary; this method rebuilds the
     * private bounded state without running evidence extraction, decay, or an
     * update policy.  It therefore cannot consume gameplay RNG or create a
     * new observation.
     */
    public synchronized void restoreState(
            BeliefView restoredView,
            long restoredLastUpdateTick,
            long restoredUpdateCount,
            long restoredDuplicateUpdateCount) {
        Objects.requireNonNull(restoredView, "restoredView");
        if (!state.actorId.equals(restoredView.ownerActorId())) {
            throw new IllegalArgumentException("belief actor identity mismatch");
        }
        if (restoredLastUpdateTick < -1
                || restoredUpdateCount < 0
                || restoredDuplicateUpdateCount < 0
                || restoredView.observedTick() != restoredLastUpdateTick) {
            throw new IllegalArgumentException("invalid belief continuation state");
        }
        state.beliefs.clear();
        for (BeliefSnapshot snapshot : restoredView.entries()) {
            Objects.requireNonNull(snapshot, "belief snapshot");
            ActorBeliefState.MutableBelief restored =
                    new ActorBeliefState.MutableBelief(snapshot.key());
            restored.score = switch (snapshot.stance()) {
                case SUPPORT -> snapshot.confidence();
                case OPPOSE -> -snapshot.confidence();
                case UNKNOWN -> 0.0;
            };
            restored.firstObservedTick = snapshot.firstObservedTick();
            restored.lastEvidenceTick = snapshot.lastEvidenceTick();
            restored.lastContradictedTick = snapshot.lastContradictedTick();
            restored.lastEvidenceCategory = snapshot.lastEvidenceCategory();
            restored.contributors = new ArrayList<>(snapshot.contributors());
            state.beliefs.put(snapshot.key(), restored);
        }
        enforceCapacity();
        state.lastUpdateTick = restoredLastUpdateTick;
        state.updateCount = restoredUpdateCount;
        state.duplicateUpdateCount = restoredDuplicateUpdateCount;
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

    public record ContinuationState(
            int version,
            String actorId,
            BeliefUpdatePolicy updatePolicy,
            BeliefDecayPolicy decayPolicy,
            BeliefCapacityPolicy capacityPolicy,
            long lastUpdateTick,
            long updateCount,
            long duplicateUpdateCount,
            List<BeliefContinuation> beliefs) {
        public static final int CURRENT_VERSION = 1;

        public ContinuationState {
            actorId = requireNonBlank(actorId, "actorId");
            updatePolicy = Objects.requireNonNull(updatePolicy, "updatePolicy");
            decayPolicy = Objects.requireNonNull(decayPolicy, "decayPolicy");
            capacityPolicy = Objects.requireNonNull(capacityPolicy, "capacityPolicy");
            beliefs = List.copyOf(Objects.requireNonNull(beliefs, "beliefs"));
        }
    }

    public record BeliefContinuation(
            BeliefKey key,
            double score,
            long firstObservedTick,
            long lastEvidenceTick,
            long lastContradictedTick,
            EvidenceCategory lastEvidenceCategory,
            List<EvidenceContributionSummary> contributors) {
        public BeliefContinuation {
            key = Objects.requireNonNull(key, "key");
            contributors = List.copyOf(Objects.requireNonNull(contributors, "contributors"));
        }
    }

    private void apply(Evidence evidence, long tick) {
        apply(evidence, tick, tick, 1.0);
    }

    private void apply(Evidence evidence, long tick, long evidenceTick, double timeWeight) {
        ActorBeliefState.MutableBelief value = state.beliefs.get(evidence.target());
        if (value == null) {
            ensureCapacityForNewEntry();
            value = new ActorBeliefState.MutableBelief(evidence.target());
            state.beliefs.put(evidence.target(), value);
        }
        if (value.firstObservedTick < 0 || evidenceTick < value.firstObservedTick) {
            value.firstObservedTick = evidenceTick;
        }
        if (evidence.direction() == EvidenceDirection.NEUTRAL) return;
        double magnitude = evidence.strength() * evidence.reliability()
                * evidence.freshness() * updatePolicy.weight(evidence.category());
        double signed = evidence.direction() == EvidenceDirection.SUPPORT ? magnitude : -magnitude;
        double previous = value.score;
        double gain = signed >= 0.0 ? updatePolicy.supportGain() : updatePolicy.contradictionGain();
        double delta = signed * gain;
        double maxDelta = delta >= 0.0 ? updatePolicy.maxUpDelta() : updatePolicy.maxDownDelta();
        delta = clamp(delta, -maxDelta, maxDelta);
        delta *= timeWeight;
        double candidate = clamp(previous + delta, -updatePolicy.scoreCap(), updatePolicy.scoreCap());
        // A normal one-tick contradiction first returns to UNKNOWN instead of
        // flipping stance immediately. A sufficiently strong/repeated signal
        // can still cross the bounded hysteresis floor on a later tick.
        if (previous != 0.0 && Math.signum(previous) != Math.signum(candidate)
                && Math.abs(candidate) < 0.18) {
            candidate = 0.0;
        }
        value.score = candidate;
        if (evidenceTick >= value.lastEvidenceTick) {
            value.lastEvidenceTick = evidenceTick;
            value.lastEvidenceCategory = evidence.category();
        }
        if (previous != 0.0 && Math.signum(previous) != Math.signum(signed)) {
            value.lastContradictedTick = Math.max(value.lastContradictedTick, evidenceTick);
        }
        value.contributors.add(new EvidenceContributionSummary(
                evidence.category(), evidence.source(), evidence.provenanceKey(), evidenceTick,
                signed * timeWeight));
        value.contributors = new ArrayList<>(value.contributors.stream()
                .sorted(Comparator.comparingDouble((EvidenceContributionSummary v)
                                -> Math.abs(v.signedContribution())).reversed()
                        .thenComparingLong(EvidenceContributionSummary::observedTick).reversed()
                        .thenComparing(EvidenceContributionSummary::provenanceKey))
                .limit(capacityPolicy.maxContributorsPerKey())
                .toList());
    }

    private void decay(long tick, boolean newsTiming) {
        for (ActorBeliefState.MutableBelief value : state.beliefs.values()) {
            if (value.lastEvidenceTick >= 0 && value.lastEvidenceCategory != null) {
                long age = Math.max(0, tick - value.lastEvidenceTick);
                long elapsed = newsTiming
                        && value.lastEvidenceCategory == EvidenceCategory.PUBLIC_NEWS
                        ? Math.max(0, tick - state.lastUpdateTick)
                        : age;
                double retained = Math.pow(
                        decayPolicy.retentionFor(value.lastEvidenceCategory), elapsed);
                value.score = clamp(value.score * retained, -updatePolicy.scoreCap(), updatePolicy.scoreCap());
                if (age >= decayPolicy.retireAfterTicks()) value.score = 0.0;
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
