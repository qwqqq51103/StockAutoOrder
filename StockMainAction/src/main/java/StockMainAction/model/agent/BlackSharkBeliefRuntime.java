package StockMainAction.model.agent;

import StockMainAction.model.BlackSharkNewsObservation;
import StockMainAction.model.CareerBlackSharkBeliefOwnerSnapshot;
import StockMainAction.model.RestoreMutationGuard;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.agent.policy.BlackSharkNewsEvidencePolicy;

import StockMainAction.model.belief.ActorBeliefEngine;
import StockMainAction.model.belief.ActorObservation;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.belief.BeliefDiagnosticEntry;
import StockMainAction.model.belief.BeliefUpdateResult;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.belief.Evidence;
import StockMainAction.model.belief.OwnExecutionKind;
import StockMainAction.model.belief.OwnExecutionObservation;
import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.ObservedOrderType;
import StockMainAction.model.belief.ObservationPhase;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Actor-local observe-only Belief runtime for Black Shark.  It reuses the
 * shared deterministic engine and keeps all state/diagnostics private to this
 * actor; it has no Goal, order, account, matching or price mutation API.
 */
public final class BlackSharkBeliefRuntime {
    private final RestoreMutationGuard restoreMutationGuard = new RestoreMutationGuard();
    public void bindRestoreMutationGuard(Runnable guard) { restoreMutationGuard.bind(guard); }
    private static final int MAX_BELIEF_ENTRIES = 50;
    private static final int MAX_CONTRIBUTORS_PER_KEY = 3;
    private static final int MAX_PENDING_EXECUTIONS = 128;
    private static final int MAX_PROCESSED_NEWS_IDS = 512;
    private final String actorId;
    private final ActorBeliefEngine engine;
    private final BlackSharkBeliefExtractor extractor;
    private final BlackSharkBeliefDiagnostics diagnostics;
    private final int maxBeliefEntries;
    private final int maxContributorsPerKey;
    private final Deque<OwnExecutionObservation> currentTickExecutions = new ArrayDeque<>();
    private final Deque<OwnExecutionObservation> nextTickExecutions = new ArrayDeque<>();
    private final Set<String> processedNewsIds = new HashSet<>();
    private BlackSharkBeliefRuntimeMode requestedMode = BlackSharkBeliefRuntimeMode.BELIEF_OFF;
    private BlackSharkBeliefRuntimeMode activeMode = BlackSharkBeliefRuntimeMode.BELIEF_OFF;
    private long lastObservationTick = -1;
    private long lastSubmissionObservationTick = -1;
    private List<Evidence> lastEvidence = List.of();
    private BeliefView lastView;

    public BlackSharkBeliefRuntime(String actorId) {
        this(actorId, BlackSharkBeliefUpdatePolicy.capacity().maxEntries(),
                BlackSharkBeliefUpdatePolicy.capacity().maxContributorsPerKey(),
                BlackSharkBeliefUpdatePolicy.capacity().maxDiagnosticEntries());
    }

    public BlackSharkBeliefRuntime(
            String actorId, int maxBeliefEntries, int maxContributorsPerKey, int maxTraceEntries) {
        this.actorId = requireNonBlank(actorId, "actorId");
        if (maxBeliefEntries < 1 || maxBeliefEntries > MAX_BELIEF_ENTRIES
                || maxContributorsPerKey < 1
                || maxContributorsPerKey > MAX_CONTRIBUTORS_PER_KEY
                || maxTraceEntries < 1 || maxTraceEntries > MAX_PENDING_EXECUTIONS) {
            throw new IllegalArgumentException(
                    "Black Shark bounds exceed the Phase2D.2 bounded contract");
        }
        this.maxBeliefEntries = maxBeliefEntries;
        this.maxContributorsPerKey = maxContributorsPerKey;
        this.engine = new ActorBeliefEngine(
                actorId,
                BlackSharkBeliefUpdatePolicy.defaults(),
                BlackSharkBeliefUpdatePolicy.decay(),
                new StockMainAction.model.belief.BeliefCapacityPolicy(
                        maxBeliefEntries, maxContributorsPerKey, maxTraceEntries));
        this.extractor = new BlackSharkBeliefExtractor();
        this.diagnostics = new BlackSharkBeliefDiagnostics(actorId, maxTraceEntries);
        this.lastView = BeliefView.empty(actorId);
    }

    /** Requests a mode; the request is applied only at a tick boundary. */
    public synchronized void requestMode(BlackSharkBeliefRuntimeMode mode) {
        requestedMode = Objects.requireNonNull(mode, "mode");
    }

    /** Compatibility overload guarded against actor-local Goal modes. */
    public synchronized void requestMode(BeliefRuntimeMode mode) {
        BeliefRuntimeMode selected = Objects.requireNonNull(mode, "mode");
        if (selected != BeliefRuntimeMode.BELIEF_OFF
                && selected != BeliefRuntimeMode.OBSERVE_ONLY) {
            throw new IllegalArgumentException(
                    "Black Shark shared BeliefRuntimeMode supports only BELIEF_OFF and OBSERVE_ONLY");
        }
        requestMode(selected == BeliefRuntimeMode.OBSERVE_ONLY
                ? BlackSharkBeliefRuntimeMode.OBSERVE_ONLY
                : BlackSharkBeliefRuntimeMode.BELIEF_OFF);
    }

    /** Applies the requested mode before any Black Shark decision work. */
    public synchronized void applyModeAtTick(long tick) {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        if (requestedMode == activeMode) return;
        resetPrivateState();
        activeMode = requestedMode;
    }

    public synchronized BlackSharkBeliefRuntimeMode mode() { return activeMode; }
    public synchronized BlackSharkBeliefRuntimeMode requestedMode() { return requestedMode; }
    public synchronized BlackSharkBeliefRuntimeMode beliefMode() { return activeMode; }
    public synchronized BlackSharkBeliefRuntimeMode requestedBeliefMode() { return requestedMode; }
    public String actorId() { return actorId; }

    /**
     * Performs one pre-decision update.  Own executions queued during the
     * previous tick are delivered here and nowhere earlier.
     */
    public synchronized BeliefView observePreDecision(ActorObservation observation) {
        return observePreDecision(observation, null);
    }

    /** Performs one Belief update with ordinary observations and recipient-bound News. */
    public synchronized BeliefView observePreDecision(
            ActorObservation observation, BlackSharkNewsObservation newsObservation) {
        Objects.requireNonNull(observation, "observation");
        if (!actorId.equals(observation.observerActorId())) {
            throw new IllegalArgumentException("observation actor mismatch");
        }
        if (observation.phase() != ObservationPhase.PRE_DECISION) {
            throw new IllegalArgumentException("Belief update requires PRE_DECISION observation");
        }
        if (newsObservation != null
                && (!actorId.equals(newsObservation.recipient().value())
                        || newsObservation.tick() != observation.tick())) {
            throw new IllegalArgumentException("Black Shark News observation mismatch");
        }
        if (!updatesBelief()) return lastView;
        if (observation.tick() < lastObservationTick) {
            throw new IllegalArgumentException("observation tick moved backwards");
        }
        if (observation.tick() == lastObservationTick) {
            diagnostics.recordDuplicateBeliefUpdate();
            if (newsObservation == null) {
                engine.updateAtMostOnce(observation.tick(), List.of());
            } else {
                engine.updateAtMostOnceWithNewsTiming(observation.tick(), List.of());
            }
            return lastView;
        }

        List<OwnExecutionObservation> queued = new ArrayList<>(nextTickExecutions);
        nextTickExecutions.clear();
        ActorObservation delivered = observation.withOwnExecutions(queued);
        List<Evidence> evidence = new ArrayList<>(extractor.extract(delivered));
        List<String> newsIdsToCommit = new ArrayList<>();
        if (newsObservation != null) {
            for (var news : newsObservation.deliveredNews()) {
                if (processedNewsIds.contains(news.newsId())) continue;
                newsIdsToCommit.add(news.newsId());
                BlackSharkNewsEvidencePolicy.toEvidence(news).ifPresent(evidence::add);
            }
        }
        if (processedNewsIds.size() + newsIdsToCommit.size() > MAX_PROCESSED_NEWS_IDS) {
            throw new IllegalStateException("Black Shark processed News capacity exceeded");
        }
        BeliefUpdateResult result = newsObservation == null
                ? engine.updateAtMostOnce(observation.tick(), evidence)
                : engine.updateAtMostOnceWithNewsTiming(observation.tick(), evidence);
        if (!result.duplicate()) processedNewsIds.addAll(newsIdsToCommit);
        lastObservationTick = observation.tick();
        lastEvidence = List.copyOf(evidence);
        lastView = result.view();
        diagnostics.recordUpdate(observation.tick(), evidence, lastView, queued.size());
        return lastView;
    }

    /** Records one submission outcome for delivery at the next observation. */
    public synchronized void recordOwnSubmission(
            long tick, ObservedOrderSide side, ObservedOrderType type, double price,
            int volume, boolean accepted, String reason) {
        if (!updatesBelief()) return;
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        if (lastSubmissionObservationTick == tick) {
            diagnostics.recordDuplicateOwnExecutionObservation();
            return;
        }
        lastSubmissionObservationTick = tick;
        queueInternal(new OwnExecutionObservation(tick,
                accepted ? OwnExecutionKind.ACCEPTED : OwnExecutionKind.REJECTED,
                Objects.requireNonNull(side, "side"), Objects.requireNonNull(type, "type"),
                price, volume, accepted, reason));
    }

    /** Records a committed fill; settlement remains owned by OrderBook/account code. */
    public synchronized void recordSettledFill(
            long tick, ObservedOrderSide side, ObservedOrderType type, double price, int volume) {
        if (!updatesBelief()) return;
        queueInternal(new OwnExecutionObservation(tick, OwnExecutionKind.SETTLED_FILL,
                Objects.requireNonNull(side, "side"), Objects.requireNonNull(type, "type"),
                price, volume, true, "settled fill observed on next tick"));
    }

    /** Public/test seam for already-formed own execution projections. */
    public synchronized void queueOwnExecution(OwnExecutionObservation observation) {
        Objects.requireNonNull(observation, "observation");
        if (updatesBelief()) queueInternal(observation);
    }

    /** Moves all current-tick own execution observations to the next-tick queue. */
    public synchronized void onAfterSettlement(long tick) {
        if (!updatesBelief()) return;
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        while (!currentTickExecutions.isEmpty()) {
            nextTickExecutions.addLast(currentTickExecutions.removeFirst());
        }
        trimQueue(nextTickExecutions);
    }

    public synchronized BlackSharkBeliefDiagnostics.Snapshot diagnosticsSnapshot() {
        return diagnostics.snapshot(activeMode, requestedMode,
                currentTickExecutions.size() + nextTickExecutions.size(),
                maxBeliefEntries, maxContributorsPerKey);
    }

    public synchronized BeliefView currentView() { return lastView; }

    /** Pure, bounded continuation seam; it never consumes pending observations. */
    public synchronized RuntimeState captureState() {
        return new RuntimeState(activeMode, requestedMode, lastObservationTick,
                engine.currentView().observedTick(), engine.updateCount(),
                engine.duplicateUpdateCount(), lastView,
                List.copyOf(currentTickExecutions), List.copyOf(nextTickExecutions),
                diagnostics.snapshot(activeMode, requestedMode,
                        currentTickExecutions.size() + nextTickExecutions.size(),
                        maxBeliefEntries, maxContributorsPerKey).trace().stream()
                        .map(BeliefDiagnosticEntry::beliefFingerprint)
                        .toList());
    }

    /** Exact detached Career owner copy; this seam is reachable only with a model permit. */
    public synchronized CareerBlackSharkBeliefOwnerSnapshot.RuntimeState
            captureCareerOwnerState(StockMarketModel.CareerBlackSharkBeliefRuntimeCapturePermit permit) {
        Objects.requireNonNull(permit, "permit").consumeFor(this);
        return new CareerBlackSharkBeliefOwnerSnapshot.RuntimeState(actorId,
                activeMode, requestedMode, maxBeliefEntries, maxContributorsPerKey,
                lastObservationTick, lastSubmissionObservationTick, lastEvidence, lastView,
                List.copyOf(currentTickExecutions), List.copyOf(nextTickExecutions),
                Set.copyOf(processedNewsIds), engine.captureContinuationState());
    }

    /** Restore-only continuation seam; it never extracts evidence or consumes a queue. */
    public synchronized void restoreContinuationState(RuntimeState restored) {
        restoreMutationGuard.assertAllowed();
        Objects.requireNonNull(restored, "restored");
        if (!actorId.equals(restored.currentView().ownerActorId())
                || restored.lastObservationTick() < -1
                || restored.lastUpdateTick() < -1
                || restored.lastObservationTick() < restored.lastUpdateTick()
                || restored.updateCount() < 0
                || restored.duplicateUpdateCount() < 0) {
            throw new IllegalArgumentException("invalid Black Shark belief continuation state");
        }
        engine.restoreState(restored.currentView(), restored.lastUpdateTick(),
                restored.updateCount(), restored.duplicateUpdateCount());
        activeMode = restored.activeMode();
        requestedMode = restored.requestedMode();
        lastObservationTick = restored.lastObservationTick();
        lastSubmissionObservationTick = -1;
        lastView = restored.currentView();
        currentTickExecutions.clear();
        currentTickExecutions.addAll(restored.currentTickQueue());
        nextTickExecutions.clear();
        nextTickExecutions.addAll(restored.nextTickQueue());
        processedNewsIds.clear();
        diagnostics.restoreTrace(restored.traceFingerprints(),
                restored.lastObservationTick(), restored.lastUpdateTick(), restored.currentView());
        lastEvidence = List.of();
    }

    /** Restores the exact Career Belief owner state through model-issued authority. */
    public synchronized void restoreCareerOwnerStateFromModel(
            CareerBlackSharkBeliefOwnerSnapshot snapshot,
            StockMarketModel.CareerBlackSharkBeliefRuntimeRestorePermit permit) {
        restoreCareerOwnerStateFromModel(snapshot, snapshot, permit);
    }

    /** Restores decoded values while the one-use permit remains bound to the source snapshot. */
    public synchronized void restoreCareerOwnerStateFromModel(
            CareerBlackSharkBeliefOwnerSnapshot sourceSnapshot,
            CareerBlackSharkBeliefOwnerSnapshot decodedSnapshot,
            StockMarketModel.CareerBlackSharkBeliefRuntimeRestorePermit permit) {
        Objects.requireNonNull(sourceSnapshot, "sourceSnapshot");
        Objects.requireNonNull(decodedSnapshot, "decodedSnapshot");
        CareerBlackSharkBeliefOwnerSnapshot.RuntimeState sourceState =
                sourceSnapshot.runtimeState();
        CareerBlackSharkBeliefOwnerSnapshot.RuntimeState restored =
                decodedSnapshot.runtimeState();
        Objects.requireNonNull(restored, "restored");
        Objects.requireNonNull(permit, "permit").consumeFor(this, sourceSnapshot, sourceState);
        restoreMutationGuard.assertAllowed();
        ActorBeliefEngine.ContinuationState engineState = restored.engineState();
        if (!actorId.equals(restored.actorId())
                || restored.activeMode() != BlackSharkBeliefRuntimeMode.BELIEF_OFF
                || restored.requestedMode() != BlackSharkBeliefRuntimeMode.BELIEF_OFF
                || restored.maxBeliefEntries() != maxBeliefEntries
                || restored.maxContributorsPerKey() != maxContributorsPerKey
                || restored.lastObservationTick() < -1
                || restored.lastSubmissionObservationTick() < -1
                || restored.currentTickExecutions().size()
                        + restored.nextTickExecutions().size() > MAX_PENDING_EXECUTIONS
                || restored.processedNewsIds().size() > MAX_PROCESSED_NEWS_IDS) {
            throw new IllegalArgumentException(
                    "invalid Career Black Shark Belief owner state");
        }

        engine.restoreContinuationState(engineState);
        activeMode = restored.activeMode();
        requestedMode = restored.requestedMode();
        lastObservationTick = restored.lastObservationTick();
        lastSubmissionObservationTick = restored.lastSubmissionObservationTick();
        lastEvidence = restored.lastEvidence();
        lastView = restored.lastView();
        currentTickExecutions.clear();
        currentTickExecutions.addAll(restored.currentTickExecutions());
        nextTickExecutions.clear();
        nextTickExecutions.addAll(restored.nextTickExecutions());
        processedNewsIds.clear();
        processedNewsIds.addAll(restored.processedNewsIds());
        diagnostics.restoreTrace(List.of(), lastObservationTick,
                engineState.lastUpdateTick(), lastView);
        if (!matchesCareerOwnerStateForOwner(restored)) {
            throw new IllegalStateException(
                    "Career Black Shark Belief detached readback failed");
        }
    }

    /** Compares the restored private Career owner without exporting mutable state. */
    private boolean matchesCareerOwnerStateForOwner(
            CareerBlackSharkBeliefOwnerSnapshot.RuntimeState expected) {
        Objects.requireNonNull(expected, "expected");
        return actorId.equals(expected.actorId())
                && activeMode == expected.activeMode()
                && requestedMode == expected.requestedMode()
                && maxBeliefEntries == expected.maxBeliefEntries()
                && maxContributorsPerKey == expected.maxContributorsPerKey()
                && lastObservationTick == expected.lastObservationTick()
                && lastSubmissionObservationTick
                        == expected.lastSubmissionObservationTick()
                && lastEvidence.equals(expected.lastEvidence())
                && lastView.equals(expected.lastView())
                && List.copyOf(currentTickExecutions)
                        .equals(expected.currentTickExecutions())
                && List.copyOf(nextTickExecutions)
                        .equals(expected.nextTickExecutions())
                && Set.copyOf(processedNewsIds).equals(expected.processedNewsIds())
                && engine.captureContinuationState().equals(expected.engineState());
    }

    public record RuntimeState(
            BlackSharkBeliefRuntimeMode activeMode,
            BlackSharkBeliefRuntimeMode requestedMode,
            long lastObservationTick,
            long lastUpdateTick,
            long updateCount,
            long duplicateUpdateCount,
            BeliefView currentView,
            List<OwnExecutionObservation> currentTickQueue,
            List<OwnExecutionObservation> nextTickQueue,
            List<String> traceFingerprints) {
        public RuntimeState {
            activeMode = Objects.requireNonNull(activeMode, "activeMode");
            requestedMode = Objects.requireNonNull(requestedMode, "requestedMode");
            currentView = Objects.requireNonNull(currentView, "currentView");
            currentTickQueue = List.copyOf(currentTickQueue);
            nextTickQueue = List.copyOf(nextTickQueue);
            traceFingerprints = List.copyOf(traceFingerprints);
        }
    }

    private void queueInternal(OwnExecutionObservation observation) {
        currentTickExecutions.addLast(observation);
        trimQueue(currentTickExecutions);
    }

    private void trimQueue(Deque<OwnExecutionObservation> queue) {
        while (currentTickExecutions.size() + nextTickExecutions.size()
                > MAX_PENDING_EXECUTIONS) {
            if (!nextTickExecutions.isEmpty()) nextTickExecutions.removeFirst();
            else if (!currentTickExecutions.isEmpty()) currentTickExecutions.removeFirst();
            diagnostics.recordDroppedOwnExecutionObservation();
        }
    }

    private void resetPrivateState() {
        engine.reset();
        diagnostics.reset();
        currentTickExecutions.clear();
        nextTickExecutions.clear();
        lastObservationTick = -1;
        lastSubmissionObservationTick = -1;
        lastEvidence = List.of();
        lastView = BeliefView.empty(actorId);
    }

    private boolean updatesBelief() {
        return activeMode == BlackSharkBeliefRuntimeMode.OBSERVE_ONLY
                || activeMode == BlackSharkBeliefRuntimeMode.GOAL_SHADOW
                || activeMode == BlackSharkBeliefRuntimeMode.GOAL_AWARE;
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
