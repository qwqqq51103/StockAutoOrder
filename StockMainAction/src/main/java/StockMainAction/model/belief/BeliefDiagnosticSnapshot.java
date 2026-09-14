package StockMainAction.model.belief;

import java.util.List;
import java.util.Objects;

/** Bounded read-only diagnostics for tests/support; not a Career UI model. */
public record BeliefDiagnosticSnapshot(
        String actorId,
        BeliefRuntimeMode mode,
        BeliefRuntimeMode requestedMode,
        long lastObservationTick,
        long lastUpdateTick,
        long updateCount,
        long duplicateUpdateCount,
        int queuedOwnExecutionCount,
        List<Evidence> lastEvidence,
        BeliefView currentView,
        List<BeliefDiagnosticEntry> trace) {
    public BeliefDiagnosticSnapshot {
        actorId = Objects.requireNonNull(actorId, "actorId");
        mode = Objects.requireNonNull(mode, "mode");
        requestedMode = Objects.requireNonNull(requestedMode, "requestedMode");
        if (lastObservationTick < -1 || lastUpdateTick < -1 || updateCount < 0
                || duplicateUpdateCount < 0 || queuedOwnExecutionCount < 0) {
            throw new IllegalArgumentException("invalid belief diagnostic counters");
        }
        lastEvidence = lastEvidence == null ? List.of() : List.copyOf(lastEvidence);
        if (lastEvidence.size() > 16) {
            throw new IllegalArgumentException("last evidence diagnostics must be bounded");
        }
        currentView = Objects.requireNonNull(currentView, "currentView");
        trace = trace == null ? List.of() : List.copyOf(trace);
    }

    public static BeliefDiagnosticSnapshot empty(String actorId) {
        return new BeliefDiagnosticSnapshot(actorId, BeliefRuntimeMode.BELIEF_OFF,
                BeliefRuntimeMode.BELIEF_OFF, -1, -1, 0, 0, 0,
                List.of(), BeliefView.empty(actorId), List.of());
    }
}
