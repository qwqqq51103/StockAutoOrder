package StockMainAction.model.agent;

import StockMainAction.model.belief.BeliefDiagnosticEntry;
import StockMainAction.model.belief.BeliefKey;
import StockMainAction.model.belief.BeliefLifecycle;
import StockMainAction.model.belief.BeliefProposition;
import StockMainAction.model.belief.BeliefSnapshot;
import StockMainAction.model.belief.BeliefStance;
import StockMainAction.model.belief.BeliefSubject;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.belief.Evidence;
import StockMainAction.model.belief.EvidenceDirection;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Bounded, actor-private characterization diagnostics for Black Shark.
 * Nothing here is part of the formal UI projection or execution input.
 */
public final class BlackSharkBeliefDiagnostics {
    private static final int MAX_EVIDENCE = 64;
    private final String actorId;
    private final int maxTraceEntries;
    private final List<BeliefProposition> propositions = BlackSharkBeliefVocabulary.all();
    private final Map<BeliefProposition, MutableMetrics> metrics = new LinkedHashMap<>();
    private final ArrayDeque<BeliefDiagnosticEntry> trace = new ArrayDeque<>();
    private BeliefView currentView;
    private List<Evidence> lastEvidence = List.of();
    private long lastObservationTick = -1;
    private long lastUpdateTick = -1;
    private long observationCount;
    private long extractionCount;
    private long updateCount;
    private long duplicateBeliefUpdateCount;
    private long duplicateOwnExecutionObservationCount;
    private long duplicateDiagnosticAppendCount;
    private long droppedOwnExecutionObservationCount;
    private long ownExecutionObservationCount;
    private long activePropositionSamples;
    private long competingPropositionSamples;

    public BlackSharkBeliefDiagnostics(String actorId) {
        this(actorId, BlackSharkBeliefUpdatePolicy.capacity().maxDiagnosticEntries());
    }

    public BlackSharkBeliefDiagnostics(String actorId, int maxTraceEntries) {
        this.actorId = requireNonBlank(actorId, "actorId");
        if (maxTraceEntries < 1 || maxTraceEntries > 128) {
            throw new IllegalArgumentException("diagnostic bound must be 1..128");
        }
        this.maxTraceEntries = maxTraceEntries;
        for (BeliefProposition proposition : propositions) {
            metrics.put(proposition, new MutableMetrics(proposition));
        }
        currentView = BeliefView.empty(actorId);
    }

    public synchronized void recordUpdate(
            long tick, List<Evidence> evidence, BeliefView view, int ownExecutionCount) {
        if (tick < 0 || ownExecutionCount < 0) {
            throw new IllegalArgumentException("invalid Black Shark diagnostic tick");
        }
        Objects.requireNonNull(view, "view");
        if (tick <= lastObservationTick) {
            duplicateDiagnosticAppendCount++;
            return;
        }
        List<Evidence> bounded = evidence == null ? List.of()
                : evidence.stream().filter(Objects::nonNull).limit(MAX_EVIDENCE).toList();
        observationCount++;
        extractionCount++;
        updateCount++;
        lastObservationTick = tick;
        lastUpdateTick = view.observedTick();
        lastEvidence = List.copyOf(bounded);
        currentView = view;
        ownExecutionObservationCount += ownExecutionCount;
        int active = 0;
        int supported = 0;
        for (BeliefProposition proposition : propositions) {
            BeliefKey key = new BeliefKey(BeliefSubject.market(), proposition);
            BeliefSnapshot snapshot = view.find(key).orElse(null);
            MutableMetrics metric = metrics.get(proposition);
            metric.record(snapshot, bounded);
            if (snapshot != null && snapshot.lifecycle() == BeliefLifecycle.ACTIVE) active++;
            if (bounded.stream().anyMatch(value -> value.target().proposition().equals(proposition)
                    && value.direction() == EvidenceDirection.SUPPORT)) supported++;
        }
        activePropositionSamples += active;
        if (supported > 0 && bounded.stream().anyMatch(value ->
                value.direction() == EvidenceDirection.CONTRADICT)) {
            competingPropositionSamples++;
        }
        trace.addLast(new BeliefDiagnosticEntry(tick, bounded.size(), ownExecutionCount,
                view.fingerprint()));
        while (trace.size() > maxTraceEntries) trace.removeFirst();
    }

    public synchronized void recordDuplicateBeliefUpdate() {
        duplicateBeliefUpdateCount++;
    }

    public synchronized void recordDuplicateOwnExecutionObservation() {
        duplicateOwnExecutionObservationCount++;
    }

    public synchronized void recordDroppedOwnExecutionObservation() {
        droppedOwnExecutionObservationCount++;
    }

    public synchronized Snapshot snapshot(
            BlackSharkBeliefRuntimeMode mode,
            BlackSharkBeliefRuntimeMode requestedMode,
            int queuedOwnExecutionCount,
            int maxBeliefEntries,
            int maxContributorsPerKey) {
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(requestedMode, "requestedMode");
        Map<String, PropositionMetrics> copy = new LinkedHashMap<>();
        for (MutableMetrics metric : metrics.values()) copy.put(
                metric.proposition.qualifiedId(), metric.snapshot());
        return new Snapshot(
                actorId, mode, requestedMode, lastObservationTick, lastUpdateTick,
                observationCount, extractionCount, updateCount, duplicateBeliefUpdateCount,
                duplicateOwnExecutionObservationCount, duplicateDiagnosticAppendCount,
                droppedOwnExecutionObservationCount, queuedOwnExecutionCount,
                ownExecutionObservationCount,
                activePropositionSamples, competingPropositionSamples,
                maxBeliefEntries, maxContributorsPerKey, maxTraceEntries,
                lastEvidence, currentView, copy, List.copyOf(trace));
    }

    public synchronized void reset() {
        for (MutableMetrics metric : metrics.values()) metric.reset();
        trace.clear();
        currentView = BeliefView.empty(actorId);
        lastEvidence = List.of();
        lastObservationTick = -1;
        lastUpdateTick = -1;
        observationCount = 0;
        extractionCount = 0;
        updateCount = 0;
        duplicateBeliefUpdateCount = 0;
        duplicateOwnExecutionObservationCount = 0;
        duplicateDiagnosticAppendCount = 0;
        droppedOwnExecutionObservationCount = 0;
        ownExecutionObservationCount = 0;
        activePropositionSamples = 0;
        competingPropositionSamples = 0;
    }

    /** Rehydrates only the bounded diagnostic trace; it does not infer metrics or beliefs. */
    public synchronized void restoreTrace(
            List<String> fingerprints, long restoredObservationTick,
            long restoredUpdateTick, BeliefView restoredView) {
        Objects.requireNonNull(fingerprints, "fingerprints");
        Objects.requireNonNull(restoredView, "restoredView");
        if (!actorId.equals(restoredView.ownerActorId())
                || restoredObservationTick < -1 || restoredUpdateTick < -1) {
            throw new IllegalArgumentException("invalid Black Shark diagnostic continuation state");
        }
        reset();
        currentView = restoredView;
        lastObservationTick = restoredObservationTick;
        lastUpdateTick = restoredUpdateTick;
        long traceTick = restoredObservationTick < 0 ? 0 : restoredObservationTick;
        for (String fingerprint : fingerprints) {
            if (fingerprint == null || fingerprint.isBlank()) {
                throw new IllegalArgumentException("diagnostic fingerprint must not be blank");
            }
            trace.addLast(new BeliefDiagnosticEntry(traceTick, 0, 0, fingerprint));
        }
        while (trace.size() > maxTraceEntries) trace.removeFirst();
    }

    private static final class MutableMetrics {
        private final BeliefProposition proposition;
        private BeliefLifecycle previousLifecycle;
        private long samples;
        private long activeSamples;
        private long unknownSamples;
        private long staleSamples;
        private long retiredSamples;
        private long supportEvents;
        private long contradictionEvents;
        private long lifecycleTransitions;
        private long cappedSamples;
        private double confidenceSum;
        private final long[] confidenceHistogram = new long[21];

        private MutableMetrics(BeliefProposition proposition) {
            this.proposition = proposition;
        }

        private void record(BeliefSnapshot snapshot, List<Evidence> evidence) {
            BeliefLifecycle lifecycle = snapshot == null
                    ? BeliefLifecycle.UNKNOWN : snapshot.lifecycle();
            double confidence = snapshot == null ? 0.0 : snapshot.confidence();
            samples++;
            switch (lifecycle) {
                case ACTIVE -> activeSamples++;
                case UNKNOWN -> unknownSamples++;
                case STALE -> staleSamples++;
                case RETIRED -> retiredSamples++;
            }
            if (previousLifecycle != null && previousLifecycle != lifecycle) lifecycleTransitions++;
            previousLifecycle = lifecycle;
            if (confidence >= 0.999999) cappedSamples++;
            confidenceSum += confidence;
            int bucket = Math.min(20, Math.max(0, (int) Math.floor(confidence * 20.0)));
            confidenceHistogram[bucket]++;
            for (Evidence value : evidence) {
                if (!value.target().proposition().equals(proposition)) continue;
                if (value.direction() == EvidenceDirection.SUPPORT) supportEvents++;
                if (value.direction() == EvidenceDirection.CONTRADICT) contradictionEvents++;
            }
        }

        private PropositionMetrics snapshot() {
            return new PropositionMetrics(
                    proposition.qualifiedId(), samples, activeSamples, unknownSamples,
                    staleSamples, retiredSamples, supportEvents, contradictionEvents,
                    lifecycleTransitions, cappedSamples, confidenceSum / Math.max(1L, samples),
                    quantile(0.50), quantile(0.95));
        }

        private double quantile(double quantile) {
            long target = Math.max(1L, (long) Math.ceil(samples * quantile));
            long seen = 0;
            for (int i = 0; i < confidenceHistogram.length; i++) {
                seen += confidenceHistogram[i];
                if (seen >= target) return i / 20.0;
            }
            return 1.0;
        }

        private void reset() {
            previousLifecycle = null;
            samples = 0;
            activeSamples = 0;
            unknownSamples = 0;
            staleSamples = 0;
            retiredSamples = 0;
            supportEvents = 0;
            contradictionEvents = 0;
            lifecycleTransitions = 0;
            cappedSamples = 0;
            confidenceSum = 0.0;
            java.util.Arrays.fill(confidenceHistogram, 0L);
        }
    }

    public record PropositionMetrics(
            String proposition,
            long samples,
            long activeSamples,
            long unknownSamples,
            long staleSamples,
            long retiredSamples,
            long supportEvents,
            long contradictionEvents,
            long lifecycleTransitions,
            long cappedSamples,
            double confidenceMean,
            double confidenceP50,
            double confidenceP95) {
        public PropositionMetrics {
            proposition = requireNonBlank(proposition, "proposition");
            if (samples < 0 || activeSamples < 0 || unknownSamples < 0 || staleSamples < 0
                    || retiredSamples < 0 || supportEvents < 0 || contradictionEvents < 0
                    || lifecycleTransitions < 0 || cappedSamples < 0
                    || !Double.isFinite(confidenceMean) || !Double.isFinite(confidenceP50)
                    || !Double.isFinite(confidenceP95)) {
                throw new IllegalArgumentException("invalid proposition metrics");
            }
        }

        public double activeRate() { return rate(activeSamples, samples); }
        public double unknownRate() { return rate(unknownSamples, samples); }
        public double staleRate() { return rate(staleSamples, samples); }
        public double retiredRate() { return rate(retiredSamples, samples); }
        public double saturationRate() { return rate(cappedSamples, samples); }

        private static double rate(long count, long total) {
            return total == 0 ? 0.0 : count / (double) total;
        }
    }

    public record Snapshot(
            String actorId,
            BlackSharkBeliefRuntimeMode mode,
            BlackSharkBeliefRuntimeMode requestedMode,
            long lastObservationTick,
            long lastUpdateTick,
            long observationCount,
            long extractionCount,
            long updateCount,
            long duplicateBeliefUpdateCount,
            long duplicateOwnExecutionObservationCount,
            long duplicateDiagnosticAppendCount,
            long droppedOwnExecutionObservationCount,
            int queuedOwnExecutionCount,
            long ownExecutionObservationCount,
            long activePropositionSamples,
            long competingPropositionSamples,
            int maxBeliefEntries,
            int maxContributorsPerKey,
            int maxDiagnosticEntries,
            List<Evidence> lastEvidence,
            BeliefView currentView,
            Map<String, PropositionMetrics> propositionMetrics,
            List<BeliefDiagnosticEntry> trace) {
        public Snapshot {
            actorId = requireNonBlank(actorId, "actorId");
            mode = Objects.requireNonNull(mode, "mode");
            requestedMode = Objects.requireNonNull(requestedMode, "requestedMode");
            if (lastObservationTick < -1 || lastUpdateTick < -1 || observationCount < 0
                    || extractionCount < 0 || updateCount < 0 || duplicateBeliefUpdateCount < 0
                    || duplicateOwnExecutionObservationCount < 0 || duplicateDiagnosticAppendCount < 0
                    || droppedOwnExecutionObservationCount < 0 || queuedOwnExecutionCount < 0
                    || ownExecutionObservationCount < 0
                    || maxBeliefEntries < 1 || maxContributorsPerKey < 1
                    || maxDiagnosticEntries < 1) {
                throw new IllegalArgumentException("invalid Black Shark diagnostic snapshot");
            }
            lastEvidence = lastEvidence == null ? List.of() : List.copyOf(lastEvidence);
            currentView = Objects.requireNonNull(currentView, "currentView");
            propositionMetrics = propositionMetrics == null
                    ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(propositionMetrics));
            trace = trace == null ? List.of() : List.copyOf(trace);
        }

        public static Snapshot empty(String actorId) {
            return new Snapshot(actorId, BlackSharkBeliefRuntimeMode.BELIEF_OFF,
                    BlackSharkBeliefRuntimeMode.BELIEF_OFF, -1, -1, 0, 0, 0, 0, 0, 0, 0,
                    0, 0, 0, 0, 8, 3, 128, List.of(), BeliefView.empty(actorId), Map.of(), List.of());
        }
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
