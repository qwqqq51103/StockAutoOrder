package StockMainAction.model.agent;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.intelligence.CareerNamedActorInferenceAccumulator;
import StockMainAction.model.intelligence.CareerNamedActorInferenceEvidenceFrame;
import StockMainAction.model.intelligence.CareerNamedActorInferencePolicy;
import java.util.Objects;

/** Kevin's private, bounded interpretation of confirmed anonymous public frames. */
public final class CareerKevinNamedActorMisreadRuntime {
    private final CareerNamedActorInferenceAccumulator accumulator;
    private long eligibleDecisionTick = -1L;
    private boolean breakoutChaseMisread;

    public CareerKevinNamedActorMisreadRuntime(long generation) {
        this.accumulator = new CareerNamedActorInferenceAccumulator(generation,
                CareerNamedActorInferencePolicy.KEVIN_SCORE_THRESHOLD,
                CareerNamedActorInferencePolicy.KEVIN_MIN_DISTINCT_TICKS,
                0);
    }

    /** Called only from the Career model's own admitted Kevin decision tick. */
    public synchronized boolean observeBeforeDecision(
            CareerNamedActorInferenceEvidenceFrame priorConfirmedFrame, long decisionTick) {
        Objects.requireNonNull(priorConfirmedFrame, "priorConfirmedFrame");
        if (decisionTick <= priorConfirmedFrame.sourceTick()) {
            breakoutChaseMisread = false;
            eligibleDecisionTick = decisionTick;
            return false;
        }
        CareerNamedActorInferenceAccumulator.Evaluation evaluation =
                accumulator.accept(priorConfirmedFrame);
        eligibleDecisionTick = decisionTick;
        breakoutChaseMisread = evaluation.available()
                && evaluation.meetsThreshold()
                && evaluation.risingPriceConfirmed();
        return breakoutChaseMisread;
    }

    /** Restores a detached owner, rebinding only its accumulator's current generation. */
    public synchronized void restoreCareerOwnerStateFromModel(
            CareerKevinNamedActorMisreadOwnerSnapshot.InitializedState restored,
            long sourceGeneration, long targetGeneration, long simulationTick) {
        Objects.requireNonNull(restored, "restored");
        if (restored.eligibleDecisionTick() < -1
                || restored.eligibleDecisionTick() > simulationTick) {
            throw new IllegalArgumentException(
                    "Career Kevin misread decision tick is invalid");
        }
        accumulator.restoreCareerKevinOwnerState(restored.accumulator(), sourceGeneration,
                targetGeneration, simulationTick);
        eligibleDecisionTick = restored.eligibleDecisionTick();
        breakoutChaseMisread = restored.breakoutChaseMisread();
        if (eligibleDecisionTick != restored.eligibleDecisionTick()
                || breakoutChaseMisread != restored.breakoutChaseMisread()) {
            throw new IllegalStateException(
                    "Career Kevin misread runtime detached readback failed");
        }
    }

    public synchronized boolean isBreakoutChaseMisreadActiveAt(long decisionTick) {
        return breakoutChaseMisread && eligibleDecisionTick == decisionTick;
    }

    /** Captures the actual null model field without constructing an empty runtime. */
    public static CareerKevinNamedActorMisreadOwnerSnapshot
            captureNotYetInitializedFromModel(
                    StockMarketModel.CareerKevinNamedActorMisreadCapturePermit permit) {
        Objects.requireNonNull(permit, "permit");
        permit.consumeForRuntime(null, null);
        return new CareerKevinNamedActorMisreadOwnerSnapshot(
                permit.captureIdentityForRuntime(null),
                new CareerKevinNamedActorMisreadOwnerSnapshot.RuntimeState(
                        CareerKevinNamedActorMisreadOwnerSnapshot.InitializationState
                                .NOT_YET_INITIALIZED,
                        null));
    }

    /** Captures raw decision markers and the accumulator under the owner lock. */
    public synchronized CareerKevinNamedActorMisreadOwnerSnapshot
            captureCareerOwnerSnapshotFromModel(
                    StockMarketModel.CareerKevinNamedActorMisreadCapturePermit permit) {
        Objects.requireNonNull(permit, "permit");
        permit.consumeForRuntime(this, accumulator);
        CareerKevinNamedActorMisreadOwnerSnapshot.AccumulatorState accumulatorState =
                accumulator.copyForCareerKevinOwner(permit, this);
        return new CareerKevinNamedActorMisreadOwnerSnapshot(
                permit.captureIdentityForRuntime(this),
                new CareerKevinNamedActorMisreadOwnerSnapshot.RuntimeState(
                        CareerKevinNamedActorMisreadOwnerSnapshot.InitializationState.INITIALIZED,
                        new CareerKevinNamedActorMisreadOwnerSnapshot.InitializedState(
                                eligibleDecisionTick, breakoutChaseMisread, accumulatorState)));
    }
}
