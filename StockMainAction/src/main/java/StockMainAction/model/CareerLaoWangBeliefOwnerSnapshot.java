package StockMainAction.model;

import StockMainAction.model.belief.ActorBeliefEngine;
import StockMainAction.model.belief.BeliefDiagnosticEntry;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.belief.Evidence;
import StockMainAction.model.belief.OwnExecutionObservation;
import StockMainAction.model.agent.LaoWangRuntimeMode;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** Detached revisioned Career owner copy for Lao Wang's exact Belief state only. */
public final class CareerLaoWangBeliefOwnerSnapshot {
    public static final int REVISION = 1;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";
    public static final String ACTOR_ID = "actor.lao_wang";
    public static final String PARTICIPANT_INSTANCE_ID = "RETAIL_INVESTOR:3";

    public enum OwnerKind { CAREER_LAO_WANG_BELIEF }
    public enum Capability { PRESENT }
    public enum ProductionContinuity { UNKNOWN_UNPROVEN }
    public enum StateCoverage { INCOMPLETE }
    public enum Origin { TRUSTED_FACTORY }

    public record CaptureIdentity(CareerId careerId, long generation, Origin origin,
            int day, CareerTradingPhase phase, int tradingTicksCompleted, long phaseEpoch,
            int simulationTick, String symbol) {
        public CaptureIdentity {
            Objects.requireNonNull(careerId, "careerId");
            Objects.requireNonNull(origin, "origin");
            Objects.requireNonNull(phase, "phase");
            symbol = Objects.requireNonNull(symbol, "symbol");
            if (generation <= 0 || day <= 0 || tradingTicksCompleted < 0
                    || tradingTicksCompleted > 1_200 || phaseEpoch < 0
                    || simulationTick < 0 || symbol.isBlank()) {
                throw new IllegalArgumentException("Career Lao Wang Belief capture stamp is invalid");
            }
            boolean validPhaseTick = switch (phase) {
                case PRE_MARKET -> tradingTicksCompleted == 0;
                case OPEN -> tradingTicksCompleted <= 179;
                case INTRADAY -> tradingTicksCompleted >= 180
                        && tradingTicksCompleted <= 959;
                case LATE -> tradingTicksCompleted >= 960
                        && tradingTicksCompleted <= 1_199;
                case AFTER_MARKET -> tradingTicksCompleted == 1_200;
                case CLOSE_PENDING -> false;
            };
            if (!validPhaseTick) {
                throw new IllegalArgumentException("Career Lao Wang Belief phase stamp is invalid");
            }
        }
    }

    /** Raw detached fields owned by the Belief runtime, wrapper, and model caches. */
    public record RuntimeState(
            LaoWangRuntimeMode modelRuntimeMode,
            BeliefRuntimeMode modelCachedBeliefMode,
            boolean modelDepthV2EverEnabled,
            boolean modelLoadedFromV1Origin,
            LaoWangRuntimeMode wrapperRuntimeMode,
            boolean compatibilityGoalHandoffActive,
            boolean wrapperLoadedFromV1Origin,
            BeliefRuntimeMode activeMode,
            BeliefRuntimeMode requestedMode,
            boolean depthV2EverRequested,
            boolean beliefRuntimeLoadedFromV1Origin,
            int maxDiagnosticEntries,
            long lastObservationTick,
            long lastUpdateTick,
            long updateCount,
            long duplicateUpdateCount,
            BeliefView currentView,
            List<OwnExecutionObservation> currentTickQueue,
            List<OwnExecutionObservation> nextTickQueue,
            List<BeliefDiagnosticEntry> trace,
            ActorBeliefEngine.ContinuationState engineState,
            List<Evidence> lastEvidence) {
        public RuntimeState {
            modelRuntimeMode = Objects.requireNonNull(modelRuntimeMode, "modelRuntimeMode");
            modelCachedBeliefMode = Objects.requireNonNull(
                    modelCachedBeliefMode, "modelCachedBeliefMode");
            wrapperRuntimeMode = Objects.requireNonNull(wrapperRuntimeMode, "wrapperRuntimeMode");
            activeMode = Objects.requireNonNull(activeMode, "activeMode");
            requestedMode = Objects.requireNonNull(requestedMode, "requestedMode");
            currentView = copyView(Objects.requireNonNull(currentView, "currentView"));
            currentTickQueue = List.copyOf(Objects.requireNonNull(
                    currentTickQueue, "currentTickQueue"));
            nextTickQueue = List.copyOf(Objects.requireNonNull(
                    nextTickQueue, "nextTickQueue"));
            trace = List.copyOf(Objects.requireNonNull(trace, "trace"));
            engineState = copyEngineState(Objects.requireNonNull(engineState, "engineState"));
            lastEvidence = List.copyOf(Objects.requireNonNull(lastEvidence, "lastEvidence"));
            if (modelRuntimeMode != LaoWangRuntimeMode.LEGACY
                    || wrapperRuntimeMode != LaoWangRuntimeMode.LEGACY
                    || modelCachedBeliefMode != BeliefRuntimeMode.BELIEF_OFF
                    || activeMode != BeliefRuntimeMode.BELIEF_OFF
                    || requestedMode != BeliefRuntimeMode.BELIEF_OFF
                    || modelDepthV2EverEnabled || depthV2EverRequested
                    || modelLoadedFromV1Origin || wrapperLoadedFromV1Origin
                    || beliefRuntimeLoadedFromV1Origin || compatibilityGoalHandoffActive
                    || maxDiagnosticEntries < 1
                    || lastObservationTick < -1 || lastUpdateTick < -1
                    || lastObservationTick < lastUpdateTick || updateCount < 0
                    || duplicateUpdateCount < 0
                    || !ACTOR_ID.equals(currentView.ownerActorId())
                    || !ACTOR_ID.equals(engineState.actorId())
                    || engineState.lastUpdateTick() != lastUpdateTick
                    || engineState.updateCount() != updateCount
                    || engineState.duplicateUpdateCount() != duplicateUpdateCount
                    || currentTickQueue.size() > 4_096 || nextTickQueue.size() > 4_096
                    || trace.size() > 4_096 || lastEvidence.size() > 4_096
                    || trace.size() > maxDiagnosticEntries) {
                throw new IllegalArgumentException("Career Lao Wang Belief state is unsupported");
            }
        }
    }

    private final CaptureIdentity captureIdentity;
    private final RuntimeState runtimeState;

    CareerLaoWangBeliefOwnerSnapshot(CaptureIdentity captureIdentity, RuntimeState runtimeState) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        RuntimeState source = Objects.requireNonNull(runtimeState, "runtimeState");
        this.runtimeState = new RuntimeState(source.modelRuntimeMode(),
                source.modelCachedBeliefMode(), source.modelDepthV2EverEnabled(),
                source.modelLoadedFromV1Origin(), source.wrapperRuntimeMode(),
                source.compatibilityGoalHandoffActive(), source.wrapperLoadedFromV1Origin(),
                source.activeMode(), source.requestedMode(), source.depthV2EverRequested(),
                source.beliefRuntimeLoadedFromV1Origin(), source.maxDiagnosticEntries(),
                source.lastObservationTick(), source.lastUpdateTick(), source.updateCount(),
                source.duplicateUpdateCount(), source.currentView(), source.currentTickQueue(),
                source.nextTickQueue(), source.trace(), source.engineState(), source.lastEvidence());
    }

    public CaptureIdentity captureIdentity() { return captureIdentity; }
    public OwnerKind ownerKind() { return OwnerKind.CAREER_LAO_WANG_BELIEF; }
    public String stableInstanceId() { return STABLE_INSTANCE_ID; }
    public int revision() { return REVISION; }
    public Capability capability() { return Capability.PRESENT; }
    public ProductionContinuity productionContinuity() {
        return ProductionContinuity.UNKNOWN_UNPROVEN;
    }
    public StateCoverage stateCoverage() { return StateCoverage.INCOMPLETE; }
    public String actorId() { return ACTOR_ID; }
    public String participantInstanceId() { return PARTICIPANT_INSTANCE_ID; }
    public RuntimeState runtimeState() { return runtimeState; }

    private static ActorBeliefEngine.ContinuationState copyEngineState(
            ActorBeliefEngine.ContinuationState state) {
        List<ActorBeliefEngine.BeliefContinuation> beliefs = state.beliefs().stream()
                .map(value -> new ActorBeliefEngine.BeliefContinuation(value.key(), value.score(),
                        value.firstObservedTick(), value.lastEvidenceTick(),
                        value.lastContradictedTick(), value.lastEvidenceCategory(),
                        value.contributors().stream()
                                .map(contributor -> new StockMainAction.model.belief
                                        .EvidenceContributionSummary(contributor.category(),
                                                contributor.source(), contributor.provenanceKey(),
                                                contributor.observedTick(),
                                                contributor.signedContribution()))
                                .toList()))
                .toList();
        return new ActorBeliefEngine.ContinuationState(state.version(), state.actorId(),
                state.updatePolicy(), state.decayPolicy(), state.capacityPolicy(),
                state.lastUpdateTick(), state.updateCount(), state.duplicateUpdateCount(), beliefs);
    }

    private static BeliefView copyView(BeliefView view) {
        Map<StockMainAction.model.belief.BeliefKey,
                StockMainAction.model.belief.BeliefSnapshot> snapshots = view.snapshots().entrySet()
                .stream().collect(Collectors.toMap(Map.Entry::getKey,
                        entry -> new StockMainAction.model.belief.BeliefSnapshot(
                                entry.getValue().key(), entry.getValue().stance(),
                                entry.getValue().confidence(), entry.getValue().lifecycle(),
                                entry.getValue().firstObservedTick(),
                                entry.getValue().lastEvidenceTick(),
                                entry.getValue().lastContradictedTick(),
                                entry.getValue().lastEvidenceCategory(),
                                entry.getValue().contributors())));
        return new BeliefView(view.ownerActorId(), view.observedTick(), snapshots);
    }
}
