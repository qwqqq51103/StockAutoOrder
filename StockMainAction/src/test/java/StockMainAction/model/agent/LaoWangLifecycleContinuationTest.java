package StockMainAction.model.agent;

import static org.junit.Assert.assertEquals;

import StockMainAction.model.agent.policy.LaoWangGoalLifecyclePolicy;
import StockMainAction.model.agent.policy.RiskAssessment;
import java.util.Map;
import org.junit.Test;

/** Exact raw-clock and cache continuation evidence for the 3B.8D.2.1 seam. */
public class LaoWangLifecycleContinuationTest {
    @Test
    public void lifecycleRawClocksCooldownAndCacheRoundTripExactly() {
        LaoWangGoalLifecyclePolicy policy = new LaoWangGoalLifecyclePolicy();
        var evaluation = new LaoWangGoalLifecyclePolicy.Evaluation(
                11, "actor.lao_wang.goal.7", GoalType.BUILD_POSITION,
                LaoWangGoalLifecyclePolicy.Outcome.THESIS_INVALIDATED,
                GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE,
                true, false, false, false, 300, 180.5, 4, 501, 12, 420, 40);
        var state = new LaoWangGoalLifecyclePolicy.ContinuationState(
                LaoWangGoalLifecyclePolicy.ContinuationState.CURRENT_VERSION,
                "actor.lao_wang.goal.7", GoalType.BUILD_POSITION, GoalState.ACTIVE,
                300, 180.5, 3, 8, 420, 12, 11,
                GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE,
                Map.of(GoalType.BUILD_POSITION, 61), evaluation);

        policy.restoreContinuationState(state);

        assertEquals(state, policy.captureContinuationState());
    }

    @Test
    public void riskEpisodeRawTickAndCachedEvaluationRoundTripExactly() {
        RiskRecoveryPolicy policy = new RiskRecoveryPolicy();
        var evaluation = new RiskRecoveryPolicy.Evaluation(
                RiskRecoveryPolicy.State.RECOVERING, RiskRecoveryPolicy.Cause.STOP_DISTANCE,
                false, false, true, false, false, 2, 6, 0.025, "STOP_DISTANCE");
        var state = new RiskRecoveryPolicy.StateSnapshot(
                "actor.lao_wang.goal.7", 2, 11,
                RiskRecoveryPolicy.DEFAULT_REQUIRED_STABLE_TICKS,
                RiskRecoveryPolicy.DEFAULT_MAX_PAUSE_TICKS, evaluation);

        policy.restoreState(state);

        assertEquals(state, policy.captureState());
    }
}
