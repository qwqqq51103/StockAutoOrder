package StockMainAction.model.agent;

import StockMainAction.model.belief.ActorBeliefEngine;
import StockMainAction.model.belief.ActorObservation;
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

/**
 * Actor-local observe-only Belief runtime. It owns bounded private Belief
 * state, but never owns or mutates a Trader, account, order book, Goal, or
 * execution strategy.
 */
public final class LaoWangBeliefRuntime {
    private final String actorId;
    private final ActorBeliefEngine engine;
    private final LaoWangBeliefExtractor extractor;
    private final int maxDiagnosticEntries;
    private final Deque<OwnExecutionObservation> currentTickExecutions = new ArrayDeque<>();
    private final Deque<OwnExecutionObservation> nextTickExecutions = new ArrayDeque<>();
    private final Deque<BeliefDiagnosticEntry> trace = new ArrayDeque<>();
    private BeliefRuntimeMode requestedMode = BeliefRuntimeMode.BELIEF_OFF;
    private BeliefRuntimeMode activeMode = BeliefRuntimeMode.BELIEF_OFF;
    private long lastObservationTick = -1;
    private List<StockMainAction.model.belief.Evidence> lastEvidence = List.of();
    private BeliefView lastView;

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
        requestedMode = selected;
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
    public String actorId() { return actorId; }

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
        List<OwnExecutionObservation> queued = new ArrayList<>(nextTickExecutions);
        nextTickExecutions.clear();
        ActorObservation delivered = observation.withOwnExecutions(queued);
        List<StockMainAction.model.belief.Evidence> evidence = extractor.extract(delivered);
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
    }

    private static boolean updatesBelief(BeliefRuntimeMode mode) {
        return mode == BeliefRuntimeMode.OBSERVE_ONLY
                || mode == BeliefRuntimeMode.GOAL_SHADOW
                || mode == BeliefRuntimeMode.GOAL_AWARE;
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
