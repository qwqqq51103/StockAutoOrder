package StockMainAction.model.agent;

import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.Objects;

/** One bounded, actor-private Black Shark Goal Shadow characterization point. */
public record BlackSharkGoalShadowTrace(
        int tick,
        AgentGoal actualGoal,
        BlackSharkShadowGoal shadowGoal,
        BlackSharkPendingShadowCreate pendingCreate,
        BlackSharkGoalEvidenceAssessment assessment,
        GoalDecision decision,
        GoalTacticalSignal tacticalSignal,
        TacticalAssessment tacticalAssessment,
        RiskAssessment riskAssessment,
        long settledHoldings,
        BlackSharkGoalCandidate.Candidates candidates,
        BlackSharkShadowGoalMutationAdapter.MutationResult mutation,
        boolean wouldWait,
        boolean wouldHold,
        boolean wouldAllow) {

    public BlackSharkGoalShadowTrace {
        if (tick < 0 || settledHoldings < 0) {
            throw new IllegalArgumentException("invalid Black Shark shadow trace boundary");
        }
        assessment = Objects.requireNonNull(assessment, "assessment");
        decision = Objects.requireNonNull(decision, "decision");
        tacticalSignal = tacticalSignal == null
                ? GoalTacticalSignal.NO_ACTIONABLE : tacticalSignal;
        tacticalAssessment = Objects.requireNonNull(tacticalAssessment, "tacticalAssessment");
        candidates = Objects.requireNonNull(candidates, "candidates");
        mutation = Objects.requireNonNull(mutation, "mutation");
        if (decision.tick() != tick || tacticalAssessment.observedTick() != tick
                || assessment.tick() != tick || mutation.tick() != tick) {
            throw new IllegalArgumentException("shadow trace tick mismatch");
        }
        if (wouldWait && wouldHold) {
            throw new IllegalArgumentException("WAIT and HOLD cannot both be selected");
        }
        if (wouldAllow && (wouldWait || wouldHold)) {
            throw new IllegalArgumentException("ALLOW cannot overlap WAIT or HOLD");
        }
    }
}
