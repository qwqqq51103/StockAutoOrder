package StockMainAction.model.agent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.agent.policy.LaoWangGoalLifecyclePolicy;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.TacticalAction;
import StockMainAction.model.strategy.TacticalAssessment;
import StockMainAction.model.strategy.TacticalBias;
import org.junit.Test;

/** Pure contract tests for Lao Wang's actor-local lifecycle evaluator. */
public class LaoWangGoalLifecyclePolicyTest {
    private static final RiskAssessment NORMAL_RISK = new RiskAssessment(
            RiskAssessment.State.NORMAL, RiskAssessment.Cause.NONE,
            false, false, false, false, false, 0, 0, 0.0, "NONE", null);

    @Test
    public void temporaryOppositeKeepsActiveGoalAndProducesWait() {
        AgentGoal goal = goal(GoalType.BUILD_POSITION, 100);
        LaoWangGoalLifecyclePolicy policy = new LaoWangGoalLifecyclePolicy();

        TacticalAssessment sell = sell(0, 0.90);
        ExecutionProposal wait = ExecutionProposal.wait(TacticalAction.SELL, "opposite");
        LaoWangGoalLifecyclePolicy.Evaluation evaluation = policy.evaluate(
                goal, progress(goal, 0), sell, NORMAL_RISK, wait, true, 0);

        assertEquals(LaoWangGoalLifecyclePolicy.Outcome.CONTINUE, evaluation.outcome());
        assertEquals(1, evaluation.oppositeEvidenceCount());
        assertEquals(0, evaluation.oppositeEvidenceAge());
        assertEquals(ExecutionProposal.Disposition.WAIT, wait.disposition());
        assertEquals(GoalState.ACTIVE, goal.state());
    }

    @Test
    public void holdGapsDoNotCutTheEvidenceStream() {
        AgentGoal goal = goal(GoalType.BUILD_POSITION, 100);
        LaoWangGoalLifecyclePolicy policy = new LaoWangGoalLifecyclePolicy();

        policy.evaluate(goal, progress(goal, 0), sell(0, 0.80), NORMAL_RISK,
                ExecutionProposal.wait(TacticalAction.SELL, "sell"), true, 0);
        LaoWangGoalLifecyclePolicy.Evaluation hold = policy.evaluate(
                goal, progress(goal, 0), hold(1), NORMAL_RISK,
                ExecutionProposal.hold(TacticalAction.HOLD, "hold"), true, 1);
        LaoWangGoalLifecyclePolicy.Evaluation secondSell = policy.evaluate(
                goal, progress(goal, 0), sell(2, 0.70), NORMAL_RISK,
                ExecutionProposal.wait(TacticalAction.SELL, "sell"), true, 2);

        assertEquals(1, hold.oppositeEvidenceCount());
        assertEquals(0.80, hold.weightedOppositePressure(), 0.000001);
        assertEquals(2, secondSell.oppositeEvidenceCount());
        assertEquals(1.50, secondSell.weightedOppositePressure(), 0.000001);
    }

    @Test
    public void holdIsNeutralAndDoesNotDecayEvidence() {
        AgentGoal goal = goal(GoalType.BUILD_POSITION, 100);
        LaoWangGoalLifecyclePolicy policy = new LaoWangGoalLifecyclePolicy();

        policy.evaluate(goal, progress(goal, 0), sell(0, 0.90), NORMAL_RISK,
                ExecutionProposal.wait(TacticalAction.SELL, "sell"), true, 0);
        LaoWangGoalLifecyclePolicy.Evaluation before = policy.evaluate(
                goal, progress(goal, 0), hold(1), NORMAL_RISK,
                ExecutionProposal.hold(TacticalAction.HOLD, "hold"), true, 1);
        LaoWangGoalLifecyclePolicy.Evaluation after = policy.evaluate(
                goal, progress(goal, 0), hold(2), NORMAL_RISK,
                ExecutionProposal.hold(TacticalAction.HOLD, "hold"), true, 2);

        assertEquals(before.oppositeEvidenceCount(), after.oppositeEvidenceCount());
        assertEquals(before.weightedOppositePressure(), after.weightedOppositePressure(), 0.000001);
        assertFalse(after.meaningfulProgress());
    }

    @Test
    public void primaryGateInvalidatesOnlyWhenAllBoundariesAreMet() {
        AgentGoal goal = goal(GoalType.BUILD_POSITION, 100);
        LaoWangGoalLifecyclePolicy policy = new LaoWangGoalLifecyclePolicy();
        for (int tick = 0; tick < 300; tick++) {
            policy.evaluate(goal, progress(goal, 0), sell(tick, 0.60), NORMAL_RISK,
                    ExecutionProposal.wait(TacticalAction.SELL, "sell"), true, tick);
        }

        LaoWangGoalLifecyclePolicy.Evaluation evaluation = policy.evaluate(
                goal, progress(goal, 0), hold(500), NORMAL_RISK,
                ExecutionProposal.hold(TacticalAction.HOLD, "hold"), true, 500);

        assertEquals(LaoWangGoalLifecyclePolicy.Outcome.THESIS_INVALIDATED,
                evaluation.outcome());
        assertEquals(GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE,
                evaluation.terminationReason());
        assertFalse(policy.allowsGoalProposal(GoalType.BUILD_POSITION, 549));
        assertTrue(policy.allowsGoalProposal(GoalType.BUILD_POSITION, 550));
    }

    @Test
    public void eachPrimaryBoundaryBelowThresholdDoesNotInvalidate() {
        assertEquals(299, evaluateAtBoundary(299, 0.60, 500).oppositeEvidenceCount());
        assertEquals(179.99, evaluateAtBoundary(300, 0.5999666667, 500)
                .weightedOppositePressure(), 0.00001);
        assertEquals(499, evaluateAtBoundary(300, 0.60, 499).oppositeEvidenceAge());

        AgentGoal goal = goal(GoalType.BUILD_POSITION, 100);
        LaoWangGoalLifecyclePolicy policy = new LaoWangGoalLifecyclePolicy();
        for (int tick = 0; tick < 300; tick++) {
            policy.evaluate(goal, progress(goal, 0), sell(tick, 0.60), NORMAL_RISK,
                    ExecutionProposal.wait(TacticalAction.SELL, "sell"), true, tick);
        }
        LaoWangGoalLifecyclePolicy.Evaluation belowNoProgress = policy.evaluate(
                goal, progress(goal, 0), hold(499), NORMAL_RISK,
                ExecutionProposal.hold(TacticalAction.HOLD, "hold"), true, 499);
        assertEquals(LaoWangGoalLifecyclePolicy.Outcome.CONTINUE, belowNoProgress.outcome());
        assertEquals(499, belowNoProgress.ticksSinceMeaningfulProgress());
    }

    @Test
    public void compatibleAllowedHalvesPressureWithoutResettingCount() {
        AgentGoal goal = goal(GoalType.BUILD_POSITION, 100);
        LaoWangGoalLifecyclePolicy policy = new LaoWangGoalLifecyclePolicy();
        policy.evaluate(goal, progress(goal, 0), sell(0, 0.80), NORMAL_RISK,
                ExecutionProposal.wait(TacticalAction.SELL, "sell"), true, 0);
        policy.evaluate(goal, progress(goal, 0), sell(1, 0.80), NORMAL_RISK,
                ExecutionProposal.wait(TacticalAction.SELL, "sell"), true, 1);

        ExecutionProposal allowed = ExecutionProposal.allowed(
                OrderIntent.limit(OrderSide.BUY, 1, 100.0, "buy"),
                TacticalAction.BUY, "compatible");
        LaoWangGoalLifecyclePolicy.Evaluation evaluation = policy.evaluate(
                goal, progress(goal, 0), buy(2, 0.90), NORMAL_RISK, allowed, true, 2);

        assertTrue(evaluation.compatibleAllowed());
        assertEquals(2, evaluation.oppositeEvidenceCount());
        assertEquals(0.80, evaluation.weightedOppositePressure(), 0.000001);
    }

    @Test
    public void blockedCompatibleDecisionDoesNotPretendRecoveryHappened() {
        AgentGoal goal = goal(GoalType.BUILD_POSITION, 100);
        LaoWangGoalLifecyclePolicy policy = new LaoWangGoalLifecyclePolicy();
        policy.evaluate(goal, progress(goal, 0), sell(0, 0.80), NORMAL_RISK,
                ExecutionProposal.wait(TacticalAction.SELL, "sell"), true, 0);
        ExecutionProposal allowed = ExecutionProposal.allowed(
                OrderIntent.limit(OrderSide.BUY, 1, 100.0, "buy"),
                TacticalAction.BUY, "compatible");

        LaoWangGoalLifecyclePolicy.Evaluation evaluation = policy.evaluate(
                goal, progress(goal, 0), buy(1, 0.90), NORMAL_RISK, allowed, false, 1);

        assertFalse(evaluation.compatibleAllowed());
        assertEquals(0.80, evaluation.weightedOppositePressure(), 0.000001);
    }

    @Test
    public void meaningfulSettledProgressDecaysPressureAndRefreshesTimer() {
        AgentGoal goal = goal(GoalType.BUILD_POSITION, 100);
        LaoWangGoalLifecyclePolicy policy = new LaoWangGoalLifecyclePolicy();
        policy.evaluate(goal, progress(goal, 0), sell(0, 0.80), NORMAL_RISK,
                ExecutionProposal.wait(TacticalAction.SELL, "sell"), true, 0);
        policy.evaluate(goal, progress(goal, 0), sell(1, 0.80), NORMAL_RISK,
                ExecutionProposal.wait(TacticalAction.SELL, "sell"), true, 1);

        LaoWangGoalLifecyclePolicy.Evaluation evaluation = policy.evaluate(
                goal, progress(goal, 1), hold(2), NORMAL_RISK,
                ExecutionProposal.hold(TacticalAction.HOLD, "hold"), true, 2);

        assertTrue(evaluation.meaningfulProgress());
        assertEquals(1.20, evaluation.weightedOppositePressure(), 0.000001);
        assertEquals(0, evaluation.ticksSinceMeaningfulProgress());
        assertEquals(1, evaluation.lastMeaningfulProgressShares());
    }

    @Test
    public void oneShareDoesNotRefreshLargeGoalProgressTimer() {
        AgentGoal goal = goal(GoalType.BUILD_POSITION, 1_000);
        LaoWangGoalLifecyclePolicy policy = new LaoWangGoalLifecyclePolicy();
        policy.evaluate(goal, progress(goal, 0), sell(0, 0.80), NORMAL_RISK,
                ExecutionProposal.wait(TacticalAction.SELL, "sell"), true, 0);
        LaoWangGoalLifecyclePolicy.Evaluation evaluation = policy.evaluate(
                goal, progress(goal, 1), hold(1), NORMAL_RISK,
                ExecutionProposal.hold(TacticalAction.HOLD, "hold"), true, 1);

        assertFalse(evaluation.meaningfulProgress());
        assertEquals(1, evaluation.ticksSinceMeaningfulProgress());
        assertEquals(0, evaluation.lastMeaningfulProgressShares());
    }

    @Test
    public void completionOutcomeWinsOverAReadyGate() {
        AgentGoal goal = goal(GoalType.BUILD_POSITION, 100);
        LaoWangGoalLifecyclePolicy policy = new LaoWangGoalLifecyclePolicy();
        for (int tick = 0; tick < 300; tick++) {
            policy.evaluate(goal, progress(goal, 0), sell(tick, 0.60), NORMAL_RISK,
                    ExecutionProposal.wait(TacticalAction.SELL, "sell"), true, tick);
        }

        LaoWangGoalLifecyclePolicy.Evaluation evaluation = policy.evaluate(
                goal, progress(goal, 100), sell(500, 0.90), NORMAL_RISK,
                ExecutionProposal.wait(TacticalAction.SELL, "opposite"), true, 500);

        assertEquals(LaoWangGoalLifecyclePolicy.Outcome.TARGET_REACHED, evaluation.outcome());
        assertEquals(GoalTerminationReason.TARGET_REACHED, evaluation.terminationReason());
    }

    @Test
    public void activeAgeExpiresWithoutThesisEvidence() {
        AgentGoal goal = goal(GoalType.BUILD_POSITION, 100);
        LaoWangGoalLifecyclePolicy policy = new LaoWangGoalLifecyclePolicy();
        LaoWangGoalLifecyclePolicy.Evaluation evaluation = null;
        for (int tick = 0; tick <= LaoWangGoalLifecyclePolicy.MAX_ACTIVE_GOAL_AGE; tick++) {
            evaluation = policy.evaluate(goal, progress(goal, 0), hold(tick), NORMAL_RISK,
                    ExecutionProposal.hold(TacticalAction.HOLD, "hold"), true, tick);
        }

        assertEquals(LaoWangGoalLifecyclePolicy.Outcome.EXPIRED, evaluation.outcome());
        assertEquals(GoalTerminationReason.GOAL_EXPIRED, evaluation.terminationReason());
    }

    @Test
    public void pausedGoalFreezesLifecycleClockAndEvidence() {
        AgentGoal active = goal(GoalType.BUILD_POSITION, 100);
        LaoWangGoalLifecyclePolicy policy = new LaoWangGoalLifecyclePolicy();
        policy.evaluate(active, progress(active, 0), sell(0, 0.80), NORMAL_RISK,
                ExecutionProposal.wait(TacticalAction.SELL, "sell"), true, 0);
        policy.evaluate(active, progress(active, 0), hold(2), NORMAL_RISK,
                ExecutionProposal.hold(TacticalAction.HOLD, "hold"), true, 2);
        AgentGoal paused = active.pause(3);
        LaoWangGoalLifecyclePolicy.Evaluation duringPause = policy.evaluate(
                paused, progress(paused, 0), hold(100), NORMAL_RISK,
                ExecutionProposal.riskOverride(null, TacticalAction.HOLD, "paused"), true, 100);
        AgentGoal resumed = paused.resume(101);
        LaoWangGoalLifecyclePolicy.Evaluation afterResume = policy.evaluate(
                resumed, progress(resumed, 0), hold(101), NORMAL_RISK,
                ExecutionProposal.hold(TacticalAction.HOLD, "resume"), true, 101);

        assertEquals(2, duringPause.activeGoalAge());
        assertEquals(1, duringPause.oppositeEvidenceCount());
        assertEquals(2, afterResume.activeGoalAge());
        assertEquals(2, afterResume.ticksSinceMeaningfulProgress());
    }

    @Test
    public void evidenceIsGoalScopedAndTerminalGoalCannotRevive() {
        AgentGoal first = goal(GoalType.BUILD_POSITION, 100);
        LaoWangGoalLifecyclePolicy policy = new LaoWangGoalLifecyclePolicy();
        for (int tick = 0; tick < 300; tick++) {
            policy.evaluate(first, progress(first, 0), sell(tick, 0.60), NORMAL_RISK,
                    ExecutionProposal.wait(TacticalAction.SELL, "sell"), true, tick);
        }
        LaoWangGoalLifecyclePolicy.Evaluation terminal = policy.evaluate(
                first, progress(first, 0), hold(500), NORMAL_RISK,
                ExecutionProposal.hold(TacticalAction.HOLD, "hold"), true, 500);
        assertEquals(LaoWangGoalLifecyclePolicy.Outcome.THESIS_INVALIDATED, terminal.outcome());

        AgentGoal second = goalWithId("actor.lao_wang.goal.2", GoalType.BUILD_POSITION, 100);
        LaoWangGoalLifecyclePolicy.Evaluation fresh = policy.evaluate(
                second, progress(second, 0), hold(501), NORMAL_RISK,
                ExecutionProposal.hold(TacticalAction.HOLD, "hold"), true, 501);
        assertEquals(0, fresh.oppositeEvidenceCount());
        assertEquals(0.0, fresh.weightedOppositePressure(), 0.000001);
        assertFalse(policy.allowsGoalProposal(GoalType.BUILD_POSITION, 501));
        assertTrue(policy.allowsGoalProposal(GoalType.BUILD_POSITION, 550));
    }

    private LaoWangGoalLifecyclePolicy.Evaluation evaluateAtBoundary(
            int count, double confidence, int finalTick) {
        AgentGoal goal = goal(GoalType.BUILD_POSITION, 100);
        LaoWangGoalLifecyclePolicy policy = new LaoWangGoalLifecyclePolicy();
        for (int tick = 0; tick < count; tick++) {
            policy.evaluate(goal, progress(goal, 0), sell(tick, confidence), NORMAL_RISK,
                    ExecutionProposal.wait(TacticalAction.SELL, "sell"), true, tick);
        }
        return policy.evaluate(goal, progress(goal, 0), hold(finalTick), NORMAL_RISK,
                ExecutionProposal.hold(TacticalAction.HOLD, "hold"), true, finalTick);
    }

    private static AgentGoal goal(GoalType type, int target) {
        return goalWithId("actor.lao_wang.goal.1", type, target);
    }

    private static AgentGoal goalWithId(String id, GoalType type, int target) {
        return AgentGoal.created(id, "actor.lao_wang", "TEST", type,
                100, target, 0, "test").activate(0);
    }

    private static GoalProgress progress(AgentGoal goal, long shares) {
        long current = goal.goalType() == GoalType.BUILD_POSITION
                ? goal.baselineSettledShares() + shares
                : Math.max(0L, goal.baselineSettledShares() - shares);
        return new GoalProgress(current, shares,
                Math.max(0L, goal.targetDeltaShares() - shares),
                goal.targetDeltaShares(), shares >= goal.targetDeltaShares());
    }

    private static TacticalAssessment sell(int tick, double confidence) {
        return new TacticalAssessment(TacticalBias.BEARISH, true, confidence,
                TacticalAction.SELL, "sell", tick);
    }

    private static TacticalAssessment buy(int tick, double confidence) {
        return new TacticalAssessment(TacticalBias.BULLISH, true, confidence,
                TacticalAction.BUY, "buy", tick);
    }

    private static TacticalAssessment hold(int tick) {
        return TacticalAssessment.neutral(tick);
    }
}
