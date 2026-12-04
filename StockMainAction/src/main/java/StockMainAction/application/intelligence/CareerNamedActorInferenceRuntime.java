package StockMainAction.application.intelligence;

import StockMainAction.model.intelligence.CareerNamedActorInferenceAccumulator;
import StockMainAction.model.intelligence.CareerNamedActorInferenceEvidenceFrame;
import StockMainAction.model.intelligence.CareerNamedActorInferencePolicy;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.util.List;
import java.util.Objects;

/** Root-owned player-side candidate state; never shares its accumulator with Kevin. */
public final class CareerNamedActorInferenceRuntime {
    private final long generation;
    private final CareerNamedActorInferenceAccumulator accumulator;

    public CareerNamedActorInferenceRuntime(long generation) {
        if (generation < 1) throw new IllegalArgumentException("generation must be positive");
        this.generation = generation;
        this.accumulator = new CareerNamedActorInferenceAccumulator(generation,
                CareerNamedActorInferencePolicy.LIN_SCORE_THRESHOLD,
                CareerNamedActorInferencePolicy.LIN_MIN_DISTINCT_TICKS,
                CareerNamedActorInferencePolicy.LIN_MIN_ACTIVITY_TYPES);
    }

    public long generation() { return generation; }

    public synchronized void acceptFrame(CareerNamedActorInferenceEvidenceFrame frame) {
        Objects.requireNonNull(frame, "frame");
        accumulator.accept(frame);
    }

    public synchronized CareerNamedActorInferenceCandidateView snapshot(long currentTick) {
        CareerNamedActorInferenceAccumulator.Evaluation result = accumulator.latest();
        if (!result.available()) {
            return new CareerNamedActorInferenceCandidateView(generation,
                    Math.max(0L, Math.max(currentTick, result.sourceTick())),
                    CareerNamedActorInferenceCandidateView.CandidateStatus.UNAVAILABLE,
                    null, 0, List.of(), List.of());
        }
        CareerNamedActorInferenceCandidateView.CandidateStatus status =
                candidateStatus(result);
        List<CareerNamedActorInferenceCandidateView.Evidence> evidence = result.evidence().stream()
                .map(item -> new CareerNamedActorInferenceCandidateView.Evidence(
                        item.sourceTick(), item.firstObservedTick(), item.activityType(),
                        item.bias(), item.strength(), item.evidenceQuality(), item.signedWeight()))
                .toList();
        return new CareerNamedActorInferenceCandidateView(generation, result.sourceTick(), status,
                result.score(), result.supportingDistinctTicks(),
                result.supportingActivityTypes(), evidence);
    }

    /** Captures the actual root-owned accumulator under its runtime monitor. */
    public synchronized CareerPlayerNamedActorInferenceOwnerSnapshot
            captureCareerOwnerSnapshotFromRoot(
                    GameSessionRuntime.CareerPlayerNamedActorInferenceOwnerCapturePermit permit) {
        Objects.requireNonNull(permit, "permit");
        permit.consumeForRuntime(this, accumulator, generation);
        CareerPlayerNamedActorInferenceOwnerSnapshot.AccumulatorState state =
                accumulator.copyForCareerPlayerOwner(permit, this);
        return new CareerPlayerNamedActorInferenceOwnerSnapshot(
                permit.captureIdentityForRuntime(this, accumulator), generation, state);
    }

    /** Rebuilds this detached root owner from a trusted same-cut Career snapshot. */
    public synchronized void restoreCareerOwnerSnapshotFromDetached(
            CareerPlayerNamedActorInferenceOwnerSnapshot snapshot,
            GameSessionRuntime.CareerPlayerNamedActorInferenceOwnerRestorePermit permit) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(permit, "permit");
        long targetGeneration = permit.targetGenerationFor(this, snapshot);
        CareerPlayerNamedActorInferenceOwnerSnapshot decodedSnapshot =
                CareerPlayerNamedActorInferenceOwnerBinaryCodec.roundTrip(snapshot);
        if (!CareerPlayerNamedActorInferenceOwnerBinaryCodec.hasSameEncoding(
                snapshot, decodedSnapshot)) {
            throw new IllegalStateException(
                    "Career player-inference binary round-trip changed the source owner");
        }
        permit.bindDecodedSnapshotForRestore(decodedSnapshot);
        CareerPlayerNamedActorInferenceOwnerSnapshot.CaptureIdentity identity =
                decodedSnapshot.identity();
        CareerPlayerNamedActorInferenceOwnerSnapshot.AccumulatorState state =
                decodedSnapshot.accumulator();
        long expectedTargetGeneration;
        try {
            expectedTargetGeneration = Math.addExact(identity.generation(), 1L);
        } catch (ArithmeticException overflow) {
            throw new IllegalArgumentException(
                    "Career player inference source generation cannot be advanced", overflow);
        }
        if (decodedSnapshot.ownerKind()
                        != CareerPlayerNamedActorInferenceOwnerSnapshot.OwnerKind
                                .CAREER_PLAYER_NAMED_ACTOR_INFERENCE
                || decodedSnapshot.revision()
                        != CareerPlayerNamedActorInferenceOwnerSnapshot.REVISION
                || !CareerPlayerNamedActorInferenceOwnerSnapshot.STABLE_INSTANCE_ID
                        .equals(decodedSnapshot.stableInstanceId())
                || decodedSnapshot.capability()
                        != CareerPlayerNamedActorInferenceOwnerSnapshot.Capability.PRESENT
                || decodedSnapshot.productionContinuity()
                        != CareerPlayerNamedActorInferenceOwnerSnapshot.ProductionContinuity
                                .UNKNOWN_UNPROVEN
                || decodedSnapshot.stateCoverage()
                        != CareerPlayerNamedActorInferenceOwnerSnapshot.StateCoverage.INCOMPLETE
                || identity.origin()
                        != CareerPlayerNamedActorInferenceOwnerSnapshot.Origin.TRUSTED_FACTORY
                || identity.phase() != CareerTradingPhase.AFTER_MARKET
                || identity.tradingTicksCompleted() != 1_200
                || identity.journalGeneration() != identity.generation()
                || decodedSnapshot.runtimeGeneration() != identity.generation()
                || state.generation() != identity.generation()
                || targetGeneration != expectedTargetGeneration
                || generation != targetGeneration) {
            throw new IllegalArgumentException(
                    "Career player inference detached owner identity is invalid");
        }
        accumulator.restoreCareerPlayerOwnerState(state, identity.generation(),
                targetGeneration, identity.simulationTick(), decodedSnapshot, permit, this);
    }

    private static CareerNamedActorInferenceCandidateView.CandidateStatus candidateStatus(
            CareerNamedActorInferenceAccumulator.Evaluation result) {
        if (!result.meetsThreshold()) {
            return CareerNamedActorInferenceCandidateView.CandidateStatus.INSUFFICIENT;
        }
        if (result.score() >= CareerNamedActorInferencePolicy.STRONG_SCORE_BAND) {
            return CareerNamedActorInferenceCandidateView.CandidateStatus.STRONG_PUBLIC_EVIDENCE;
        }
        if (result.score() >= CareerNamedActorInferencePolicy.MEDIUM_SCORE_BAND) {
            return CareerNamedActorInferenceCandidateView.CandidateStatus.MEDIUM_PUBLIC_EVIDENCE;
        }
        return CareerNamedActorInferenceCandidateView.CandidateStatus.POSSIBLE_PATTERN;
    }
}
