package StockMainAction.model.agent;

import StockMainAction.model.RestoreMutationGuard;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.CareerLaoWangBeliefOwnerSnapshot;

import StockMainAction.model.belief.ActorBeliefEngine;
import StockMainAction.model.belief.ActorObservation;
import StockMainAction.model.belief.Evidence;
import StockMainAction.model.belief.BeliefDiagnosticEntry;
import StockMainAction.model.belief.BeliefDiagnosticSnapshot;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.belief.BeliefUpdateResult;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.belief.OwnExecutionObservation;
import StockMainAction.model.belief.ObservationPhase;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Actor-local observe-only Belief runtime. It owns bounded private Belief
 * state, but never owns or mutates a Trader, account, order book, Goal, or
 * execution strategy.
 */
public final class LaoWangBeliefRuntime {
    private final RestoreMutationGuard restoreMutationGuard = new RestoreMutationGuard();
    private final String actorId;
    private final ActorBeliefEngine engine;
    private final LaoWangBeliefExtractor extractor;
    private final int maxDiagnosticEntries;
    private final Deque<OwnExecutionObservation> currentTickExecutions = new ArrayDeque<>();
    private final Deque<OwnExecutionObservation> nextTickExecutions = new ArrayDeque<>();
    private final Deque<BeliefDiagnosticEntry> trace = new ArrayDeque<>();
    private BeliefRuntimeMode requestedMode = BeliefRuntimeMode.BELIEF_OFF;
    private BeliefRuntimeMode activeMode = BeliefRuntimeMode.BELIEF_OFF;
    private boolean depthV2EverRequested;
    private boolean loadedFromV1Origin;
    private long lastObservationTick = -1;
    private List<StockMainAction.model.belief.Evidence> lastEvidence = List.of();
    private BeliefView lastView;
    private LaoWangDepthPressureShadowComparator.Result latestDepthPressureShadow;

    public LaoWangBeliefRuntime(String actorId) {
        this(actorId, 64);
    }

    public LaoWangBeliefRuntime(String actorId, int maxDiagnosticEntries) {
        this.actorId = requireNonBlank(actorId, "actorId");
        if (maxDiagnosticEntries < 1) throw new IllegalArgumentException("diagnostic bound must be positive");
        this.maxDiagnosticEntries = maxDiagnosticEntries;
        this.engine = new ActorBeliefEngine(actorId);
        this.extractor = new LaoWangBeliefExtractor();
        this.lastView = BeliefView.empty(actorId);
    }

    /** Requests a mode; application is deliberately deferred to a tick boundary. */
    public synchronized void requestMode(BeliefRuntimeMode mode) {
        BeliefRuntimeMode selected = Objects.requireNonNull(mode, "mode");
        if (selected == BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2) {
            throw new IllegalArgumentException(
                    "GOAL_AWARE_DEPTH_V2 must be selected through LaoWangRuntime");
        }
        if (depthV2EverRequested && selected != BeliefRuntimeMode.BELIEF_OFF) {
            throw new IllegalStateException(
                    "a depth V2 session can only roll back to BELIEF_OFF");
        }
        requestedMode = selected;
    }

    synchronized void requestDepthV2Mode() {
        if (loadedFromV1Origin) {
            throw new IllegalStateException(
                    "a V1-restored session cannot enter GOAL_AWARE_DEPTH_V2");
        }
        depthV2EverRequested = true;
        requestedMode = BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2;
    }

    synchronized void markLoadedFromV1Origin() {
        loadedFromV1Origin = true;
    }

    /** Applies a requested mode at the start of a simulation tick. */
    public synchronized void applyModeAtTick(long tick) {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        if (requestedMode == activeMode) return;
        resetPrivateState();
        activeMode = requestedMode;
    }

    public synchronized BeliefRuntimeMode mode() { return activeMode; }
    public synchronized BeliefRuntimeMode requestedMode() { return requestedMode; }
    public synchronized boolean hasEverRequestedDepthV2() { return depthV2EverRequested; }
    public String actorId() { return actorId; }

    /** Package-private fail-closed mode/latch check for the adjacent support capture. */
    synchronized void assertCareerSupportOwnerCaptureMode() {
        if (activeMode != BeliefRuntimeMode.BELIEF_OFF
                || requestedMode != BeliefRuntimeMode.BELIEF_OFF
                || depthV2EverRequested || loadedFromV1Origin) {
            throw new IllegalStateException(
                    "Career Lao Wang support capture requires untouched BELIEF_OFF state");
        }
    }

    /**
     * Performs exactly one pre-decision Belief update for the tick. The
     * returned view is diagnostic/read-only and is not passed to execution.
     */
    public synchronized BeliefView observePreDecision(ActorObservation observation) {
        Objects.requireNonNull(observation, "observation");
        if (!actorId.equals(observation.observerActorId())) {
            throw new IllegalArgumentException("observation actor mismatch");
        }
        if (observation.phase() != ObservationPhase.PRE_DECISION) {
            throw new IllegalArgumentException("Belief update requires PRE_DECISION observation");
        }
        if (!updatesBelief(activeMode)) return lastView;
        latestDepthPressureShadow = LaoWangDepthPressureShadowComparator.compare(
                observation.tick(), observation.derivedMarket().orderBookImbalance(),
                observation.publicMarketDepth());
        List<OwnExecutionObservation> queued = new ArrayList<>(nextTickExecutions);
        nextTickExecutions.clear();
        ActorObservation delivered = observation.withOwnExecutions(queued);
        List<StockMainAction.model.belief.Evidence> evidence = pressurePolicy() ==
                LaoWangPressurePolicy.PRICE_LEVEL_DEPTH_V2
                ? extractor.extractDepthV2(delivered)
                : extractor.extract(delivered);
        BeliefUpdateResult result = engine.updateAtMostOnce(observation.tick(), evidence);
        lastObservationTick = observation.tick();
        lastEvidence = List.copyOf(evidence);
        lastView = result.view();
        appendTrace(new BeliefDiagnosticEntry(observation.tick(), result.acceptedEvidence(),
                queued.size(), lastView.fingerprint()));
        return lastView;
    }

    /** Records an own submission/fill for the next pre-decision observation. */
    public synchronized void queueOwnExecution(OwnExecutionObservation observation) {
        Objects.requireNonNull(observation, "observation");
        if (updatesBelief(activeMode)) currentTickExecutions.add(observation);
    }

    /** Moves current-tick own events to the next-tick delivery queue. */
    public synchronized void onAfterSettlement(long tick) {
        if (!updatesBelief(activeMode)) return;
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        while (!currentTickExecutions.isEmpty()) nextTickExecutions.addLast(currentTickExecutions.removeFirst());
    }

    public synchronized BeliefDiagnosticSnapshot diagnosticsSnapshot() {
        return new BeliefDiagnosticSnapshot(actorId, activeMode, requestedMode,
                lastObservationTick, engine.currentView().observedTick(), engine.updateCount(),
                engine.duplicateUpdateCount(), nextTickExecutions.size(), lastEvidence, lastView,
                List.copyOf(trace));
    }

    public synchronized BeliefView currentView() { return lastView; }

    public synchronized LaoWangPressurePolicy pressurePolicy() {
        return activeMode == BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2
                ? LaoWangPressurePolicy.PRICE_LEVEL_DEPTH_V2
                : LaoWangPressurePolicy.ORDER_VOLUME_V1;
    }

    synchronized Optional<LaoWangDepthPressureShadowComparator.Result>
            latestDepthPressureShadowForVerification() {
        return Optional.ofNullable(latestDepthPressureShadow);
    }

    /**
     * Pure continuation seam for Phase 2F.2A.  The returned value contains
     * only detached, bounded Belief data; neither queue is consumed and the
     * engine is not updated.
     */
    public synchronized RuntimeState captureState() {
        return new RuntimeState(activeMode, requestedMode, lastObservationTick,
                engine.currentView().observedTick(), engine.updateCount(),
                engine.duplicateUpdateCount(), lastView,
                List.copyOf(currentTickExecutions), List.copyOf(nextTickExecutions),
                List.copyOf(trace), depthV2EverRequested,
                engine.captureContinuationState(), lastEvidence);
    }

    /** Exact detached Career owner copy; the private model permit is consumed before reading. */
    public synchronized CareerLaoWangBeliefOwnerSnapshot.RuntimeState
            captureCareerOwnerState(StockMarketModel.CareerLaoWangBeliefRuntimeCapturePermit permit,
                    LaoWangRuntimeMode modelRuntimeMode,
                    BeliefRuntimeMode modelCachedBeliefMode,
                    boolean modelDepthV2EverEnabled, boolean modelLoadedFromV1Origin,
                    LaoWangRuntimeMode wrapperRuntimeMode,
                    boolean compatibilityGoalHandoffActive,
                    boolean wrapperLoadedFromV1Origin) {
        Objects.requireNonNull(permit, "permit").consumeFor(this);
        RuntimeState belief = captureState();
        return new CareerLaoWangBeliefOwnerSnapshot.RuntimeState(
                modelRuntimeMode, modelCachedBeliefMode, modelDepthV2EverEnabled,
                modelLoadedFromV1Origin, wrapperRuntimeMode,
                compatibilityGoalHandoffActive, wrapperLoadedFromV1Origin,
                belief.activeMode(), belief.requestedMode(), belief.depthV2EverRequested(),
                loadedFromV1Origin, maxDiagnosticEntries,
                belief.lastObservationTick(), belief.lastUpdateTick(), belief.updateCount(),
                belief.duplicateUpdateCount(), belief.currentView(), belief.currentTickQueue(),
                belief.nextTickQueue(), belief.trace(), belief.engineContinuation(),
                belief.lastEvidence());
    }

    /** Restore-only continuation seam; no mode-boundary reset or observation is run. */
    public synchronized void restoreContinuationState(RuntimeState restored) {
        restoreMutationGuard.assertAllowed();
        validateContinuationState(restored);
        if (restored.engineContinuation() == null) {
            engine.restoreState(restored.currentView(), restored.lastUpdateTick(),
                    restored.updateCount(), restored.duplicateUpdateCount());
        } else {
            engine.restoreContinuationState(restored.engineContinuation());
        }
        activeMode = restored.activeMode();
        requestedMode = restored.requestedMode();
        depthV2EverRequested = restored.depthV2EverRequested();
        lastObservationTick = restored.lastObservationTick();
        lastView = restored.currentView();
        currentTickExecutions.clear();
        currentTickExecutions.addAll(restored.currentTickQueue());
        nextTickExecutions.clear();
        nextTickExecutions.addAll(restored.nextTickQueue());
        trace.clear();
        trace.addAll(restored.trace());
        lastEvidence = restored.lastEvidence();
        latestDepthPressureShadow = null;
    }

    public void bindRestoreMutationGuard(Runnable guard) { restoreMutationGuard.bind(guard); }

    public int maxDiagnosticEntries() { return maxDiagnosticEntries; }

    public synchronized boolean loadedFromV1Origin() { return loadedFromV1Origin; }

    public synchronized void validateContinuationState(RuntimeState restored) {
        Objects.requireNonNull(restored, "restored");
        if (depthV2EverRequested && !restored.depthV2EverRequested()) {
            throw new IllegalStateException("a depth V2 session cannot clear its actor latch");
        }
        boolean v2State = restored.activeMode() == BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2
                || restored.requestedMode() == BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2
                || restored.depthV2EverRequested();
        if (v2State && (!restored.depthV2EverRequested()
                || restored.engineContinuation() == null)) {
            throw new IllegalArgumentException("V2 continuation requires exact actor belief state");
        }
        if (loadedFromV1Origin && v2State) {
            throw new IllegalStateException("a V1-restored session cannot restore V2 state");
        }
        if (!actorId.equals(restored.currentView().ownerActorId())
                || restored.lastObservationTick() < -1
                || restored.lastUpdateTick() < -1
                || restored.lastObservationTick() < restored.lastUpdateTick()
                || restored.updateCount() < 0
                || restored.duplicateUpdateCount() < 0
                || restored.engineContinuation() != null
                && (!actorId.equals(restored.engineContinuation().actorId())
                || restored.engineContinuation().lastUpdateTick() != restored.lastUpdateTick()
                || restored.engineContinuation().updateCount() != restored.updateCount()
                || restored.engineContinuation().duplicateUpdateCount()
                        != restored.duplicateUpdateCount())) {
            throw new IllegalArgumentException("invalid Lao Wang belief continuation state");
        }
        if (restored.engineContinuation() == null) {
            if (v2State) {
                throw new IllegalArgumentException("V2 state requires an exact engine continuation");
            }
        } else {
            ActorBeliefEngine validated = new ActorBeliefEngine(actorId);
            validated.restoreContinuationState(restored.engineContinuation());
            BeliefView validatedView = validated.currentView();
            if (validatedView.observedTick() != restored.currentView().observedTick()
                    || !validatedView.snapshots().equals(restored.currentView().snapshots())) {
                throw new IllegalArgumentException("exact belief state does not match its view");
            }
        }
        if (restored.trace().size() > maxDiagnosticEntries) {
            throw new IllegalArgumentException("belief trace exceeds configured bound");
        }
    }

    public record RuntimeState(
            BeliefRuntimeMode activeMode,
            BeliefRuntimeMode requestedMode,
            long lastObservationTick,
            long lastUpdateTick,
            long updateCount,
            long duplicateUpdateCount,
            BeliefView currentView,
            List<OwnExecutionObservation> currentTickQueue,
            List<OwnExecutionObservation> nextTickQueue,
            List<BeliefDiagnosticEntry> trace,
            boolean depthV2EverRequested,
            ActorBeliefEngine.ContinuationState engineContinuation,
            List<Evidence> lastEvidence) {
        public RuntimeState(
                BeliefRuntimeMode activeMode,
                BeliefRuntimeMode requestedMode,
                long lastObservationTick,
                long lastUpdateTick,
                long updateCount,
                long duplicateUpdateCount,
                BeliefView currentView,
                List<OwnExecutionObservation> currentTickQueue,
                List<OwnExecutionObservation> nextTickQueue,
                List<BeliefDiagnosticEntry> trace) {
            this(activeMode, requestedMode, lastObservationTick, lastUpdateTick,
                    updateCount, duplicateUpdateCount, currentView, currentTickQueue,
                    nextTickQueue, trace, false, null, List.of());
        }

        public RuntimeState {
            activeMode = Objects.requireNonNull(activeMode, "activeMode");
            requestedMode = Objects.requireNonNull(requestedMode, "requestedMode");
            currentView = Objects.requireNonNull(currentView, "currentView");
            currentTickQueue = List.copyOf(currentTickQueue);
            nextTickQueue = List.copyOf(nextTickQueue);
            trace = List.copyOf(trace);
            lastEvidence = List.copyOf(lastEvidence);
            if (currentTickQueue.size() > MAX_QUEUED_EXECUTIONS
                    || nextTickQueue.size() > MAX_QUEUED_EXECUTIONS
                    || trace.size() > MAX_CAPTURED_TRACE_ENTRIES
                    || lastEvidence.size() > MAX_CAPTURED_EVIDENCE_ENTRIES) {
                throw new IllegalArgumentException("Lao Wang belief continuation exceeds bounds");
            }
        }
    }

    private static final int MAX_QUEUED_EXECUTIONS = 4096;
    private static final int MAX_CAPTURED_TRACE_ENTRIES = 4096;
    private static final int MAX_CAPTURED_EVIDENCE_ENTRIES = 4096;

    private void appendTrace(BeliefDiagnosticEntry entry) {
        trace.addLast(entry);
        while (trace.size() > maxDiagnosticEntries) trace.removeFirst();
    }

    private void resetPrivateState() {
        engine.reset();
        currentTickExecutions.clear();
        nextTickExecutions.clear();
        trace.clear();
        lastObservationTick = -1;
        lastEvidence = List.of();
        lastView = BeliefView.empty(actorId);
        latestDepthPressureShadow = null;
    }

    private static boolean updatesBelief(BeliefRuntimeMode mode) {
        return mode == BeliefRuntimeMode.OBSERVE_ONLY
                || mode == BeliefRuntimeMode.GOAL_SHADOW
                || mode == BeliefRuntimeMode.GOAL_AWARE
                || mode == BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2;
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
