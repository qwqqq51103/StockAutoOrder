package StockMainAction.model.agent;

import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.ObservedOrderType;

/**
 * One bounded, deterministic summary of a working own-order episode.
 *
 * <p>The candidate/evidence/Goal fields are the episode-start shadow
 * snapshot. The order fields describe the representative working order; the
 * record is not a second order history or a Goal-to-order ownership link.</p>
 */
public record OpenOrderObstructionEpisode(
        int startTick,
        int endTick,
        int duration,
        GoalType candidateGoalType,
        LaoWangGoalDecisionCoordinator.CandidateFeasibility candidateFeasibility,
        GoalEvidenceAvailability primaryAvailability,
        GoalEvidenceAvailability corroboratingAvailability,
        boolean createEvidenceEligible,
        boolean invalidateEvidenceEligible,
        GoalDecisionOperation shadowDecision,
        GoalDecisionReason shadowDecisionReason,
        ShadowGoalState shadowGoalState,
        ObservedOrderSide representativeSide,
        ObservedOrderType representativeType,
        double representativePrice,
        int initialRemainingQuantity,
        int finalRemainingQuantity,
        int partialFillQuantity,
        int partialFillEvents,
        OpenOrderEpisodeEndReason endReason,
        boolean openAtSnapshot) {

    public OpenOrderObstructionEpisode {
        if (startTick < 0 || endTick < startTick || duration < 1
                || !Double.isFinite(representativePrice) || representativePrice < 0.0
                || initialRemainingQuantity < 0 || finalRemainingQuantity < 0
                || partialFillQuantity < 0 || partialFillEvents < 0
                || candidateFeasibility == null || primaryAvailability == null
                || corroboratingAvailability == null || shadowDecision == null
                || shadowDecisionReason == null || representativeSide == null
                || representativeType == null || endReason == null) {
            throw new IllegalArgumentException("invalid open-order obstruction episode");
        }
        if (duration != endTick - startTick + 1) {
            throw new IllegalArgumentException("open-order duration must be inclusive");
        }
    }

    /** Compatibility constructor for the original order-only episode shape. */
    public OpenOrderObstructionEpisode(
            int startTick,
            int endTick,
            int duration,
            GoalType candidateGoalType,
            ObservedOrderSide representativeSide,
            ObservedOrderType representativeType,
            double representativePrice,
            int initialRemainingQuantity,
            int finalRemainingQuantity,
            int partialFillQuantity,
            int partialFillEvents,
            OpenOrderEpisodeEndReason endReason,
            boolean openAtSnapshot) {
        this(startTick, endTick, duration, candidateGoalType,
                LaoWangGoalDecisionCoordinator.CandidateFeasibility.ELIGIBLE,
                GoalEvidenceAvailability.ABSENT, GoalEvidenceAvailability.ABSENT,
                false, false, GoalDecisionOperation.NO_GOAL,
                GoalDecisionReason.NO_ACCOUNT_CANDIDATE, null,
                representativeSide, representativeType, representativePrice,
                initialRemainingQuantity, finalRemainingQuantity, partialFillQuantity,
                partialFillEvents, endReason, openAtSnapshot);
    }
}
