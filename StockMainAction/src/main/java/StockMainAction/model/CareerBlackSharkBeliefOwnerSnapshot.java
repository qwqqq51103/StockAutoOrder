package StockMainAction.model;

import StockMainAction.model.agent.BlackSharkBeliefRuntimeMode;
import StockMainAction.model.belief.ActorBeliefEngine;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.belief.Evidence;
import StockMainAction.model.belief.OwnExecutionObservation;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Detached revisioned snapshot for the trusted Career Black Shark Belief owner. */
public final class CareerBlackSharkBeliefOwnerSnapshot {
    public static final int REVISION = 1;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";
    public static final String ACTOR_ID = "actor.black_shark_capital";
    public static final String PARTICIPANT_INSTANCE_ID = "INSTITUTIONAL:FOREIGN:1";

    public enum OwnerKind { CAREER_BLACK_SHARK_BELIEF }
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
                throw new IllegalArgumentException(
                        "Career Black Shark Belief capture stamp is invalid");
            }
            validatePhaseTick(phase, tradingTicksCompleted);
        }
    }

    /** Exact private Belief runtime values copied under its monitor. */
    public record RuntimeState(String actorId,
            BlackSharkBeliefRuntimeMode activeMode,
            BlackSharkBeliefRuntimeMode requestedMode,
            int maxBeliefEntries,
            int maxContributorsPerKey,
            long lastObservationTick,
            long lastSubmissionObservationTick,
            List<Evidence> lastEvidence,
            BeliefView lastView,
            List<OwnExecutionObservation> currentTickExecutions,
            List<OwnExecutionObservation> nextTickExecutions,
            Set<String> processedNewsIds,
            ActorBeliefEngine.ContinuationState engineState) {
        public RuntimeState {
            actorId = Objects.requireNonNull(actorId, "actorId");
            activeMode = Objects.requireNonNull(activeMode, "activeMode");
            requestedMode = Objects.requireNonNull(requestedMode, "requestedMode");
            lastEvidence = List.copyOf(Objects.requireNonNull(lastEvidence, "lastEvidence"));
            lastView = copyView(Objects.requireNonNull(lastView, "lastView"));
            currentTickExecutions = List.copyOf(Objects.requireNonNull(
                    currentTickExecutions, "currentTickExecutions"));
            nextTickExecutions = List.copyOf(Objects.requireNonNull(
                    nextTickExecutions, "nextTickExecutions"));
            processedNewsIds = Set.copyOf(Objects.requireNonNull(
                    processedNewsIds, "processedNewsIds"));
            engineState = copyEngineState(Objects.requireNonNull(engineState, "engineState"));
            if (!ACTOR_ID.equals(actorId) || maxBeliefEntries < 1
                    || maxContributorsPerKey < 1 || lastObservationTick < -1
                    || lastSubmissionObservationTick < -1
                    || !actorId.equals(lastView.ownerActorId())
                    || !actorId.equals(engineState.actorId())) {
                throw new IllegalArgumentException(
                        "Career Black Shark Belief runtime owner state is invalid");
            }
        }
    }

    private final CaptureIdentity captureIdentity;
    private final OwnerKind ownerKind = OwnerKind.CAREER_BLACK_SHARK_BELIEF;
    private final String stableInstanceId = STABLE_INSTANCE_ID;
    private final int revision = REVISION;
    private final Capability capability = Capability.PRESENT;
    private final ProductionContinuity productionContinuity =
            ProductionContinuity.UNKNOWN_UNPROVEN;
    private final StateCoverage stateCoverage = StateCoverage.INCOMPLETE;
    private final BlackSharkBeliefRuntimeMode modelCachedMode;
    private final RuntimeState runtimeState;

    CareerBlackSharkBeliefOwnerSnapshot(CaptureIdentity captureIdentity,
            BlackSharkBeliefRuntimeMode modelCachedMode, RuntimeState runtimeState) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.modelCachedMode = Objects.requireNonNull(modelCachedMode, "modelCachedMode");
        this.runtimeState = new RuntimeState(Objects.requireNonNull(runtimeState, "runtimeState").actorId(),
                runtimeState.activeMode(), runtimeState.requestedMode(),
                runtimeState.maxBeliefEntries(), runtimeState.maxContributorsPerKey(),
                runtimeState.lastObservationTick(), runtimeState.lastSubmissionObservationTick(),
                runtimeState.lastEvidence(), runtimeState.lastView(),
                runtimeState.currentTickExecutions(), runtimeState.nextTickExecutions(),
                runtimeState.processedNewsIds(), runtimeState.engineState());
        if (this.runtimeState.activeMode() != BlackSharkBeliefRuntimeMode.BELIEF_OFF
                || this.runtimeState.requestedMode() != BlackSharkBeliefRuntimeMode.BELIEF_OFF
                || modelCachedMode != BlackSharkBeliefRuntimeMode.BELIEF_OFF) {
            throw new IllegalArgumentException(
                    "Career Black Shark Belief owner only captures the disabled mode");
        }
    }

    private static ActorBeliefEngine.ContinuationState copyEngineState(
            ActorBeliefEngine.ContinuationState state) {
        List<ActorBeliefEngine.BeliefContinuation> beliefs = state.beliefs().stream()
                .map(belief -> new ActorBeliefEngine.BeliefContinuation(
                        belief.key(), belief.score(), belief.firstObservedTick(),
                        belief.lastEvidenceTick(), belief.lastContradictedTick(),
                        belief.lastEvidenceCategory(), belief.contributors()))
                .toList();
        return new ActorBeliefEngine.ContinuationState(state.version(), state.actorId(),
                state.updatePolicy(), state.decayPolicy(), state.capacityPolicy(),
                state.lastUpdateTick(), state.updateCount(), state.duplicateUpdateCount(), beliefs);
    }

    private static BeliefView copyView(BeliefView view) {
        Map<StockMainAction.model.belief.BeliefKey,
                StockMainAction.model.belief.BeliefSnapshot> snapshots =
                view.snapshots().entrySet().stream().collect(java.util.stream.Collectors.toMap(
                        Map.Entry::getKey,
                        entry -> {
                            var value = entry.getValue();
                            return new StockMainAction.model.belief.BeliefSnapshot(
                                    value.key(), value.stance(), value.confidence(),
                                    value.lifecycle(), value.firstObservedTick(),
                                    value.lastEvidenceTick(), value.lastContradictedTick(),
                                    value.lastEvidenceCategory(), value.contributors());
                        }));
        return new BeliefView(view.ownerActorId(), view.observedTick(), snapshots);
    }

    private static void validatePhaseTick(CareerTradingPhase phase, int ticks) {
        boolean valid = switch (phase) {
            case PRE_MARKET -> ticks == 0;
            case OPEN -> ticks <= 179;
            case INTRADAY -> ticks >= 180 && ticks <= 959;
            case LATE -> ticks >= 960 && ticks <= 1_199;
            case CLOSE_PENDING, AFTER_MARKET -> ticks == 1_200;
        };
        if (!valid || phase == CareerTradingPhase.CLOSE_PENDING) {
            throw new IllegalArgumentException(
                    "Career Black Shark Belief phase/tick state is not capturable");
        }
    }

    public CaptureIdentity captureIdentity() { return captureIdentity; }
    public OwnerKind ownerKind() { return ownerKind; }
    public String stableInstanceId() { return stableInstanceId; }
    public String actorId() { return ACTOR_ID; }
    public String participantInstanceId() { return PARTICIPANT_INSTANCE_ID; }
    public int revision() { return revision; }
    public Capability capability() { return capability; }
    public ProductionContinuity productionContinuity() { return productionContinuity; }
    public StateCoverage stateCoverage() { return stateCoverage; }
    public BlackSharkBeliefRuntimeMode modelCachedMode() { return modelCachedMode; }
    public RuntimeState runtimeState() { return runtimeState; }
}
