package StockMainAction.model.agent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.strategy.TacticalAssessment;
import org.junit.Test;

/** Phase2D.3 shadow lifecycle, T+1, tactical, and risk fixtures. */
public class BlackSharkGoalShadowRuntimeTest {
    @Test
    public void createIsPendingAtTAndActivatesAtTPlusOne() {
        BlackSharkGoalShadowRuntime runtime = activeRuntime();
        BlackSharkGoalShadowRuntime.Evaluation proposal = null;
        for (int tick = 0; tick <= 4; tick++) {
            proposal = evaluate(runtime, tick, BlackSharkGoalShadowTestSupport.buildView(tick),
                    BlackSharkGoalShadowTestSupport.neutralTactical(tick),
                    BlackSharkGoalShadowTestSupport.normalRisk());
            if (tick < 4) assertEquals(GoalDecisionOperation.NO_GOAL,
                    proposal.decision().operation());
        }

        assertNotNull(proposal);
        assertEquals(GoalDecisionOperation.CREATE, proposal.decision().operation());
        assertTrue(proposal.decision().executionEligibleNextTick());
        assertNull("CREATE at T cannot be active in the same tick", proposal.shadowGoal());
        assertNotNull(proposal.pendingCreate());
        assertEquals(4, proposal.pendingCreate().proposalTick());
        assertEquals(5, proposal.pendingCreate().activationTick());
        assertNull(runtime.currentShadowGoal());

        BlackSharkGoalShadowRuntime.Evaluation activated = evaluate(runtime, 5,
                BlackSharkGoalShadowTestSupport.buildView(5),
                BlackSharkGoalShadowTestSupport.bullishTactical(5),
                BlackSharkGoalShadowTestSupport.normalRisk());
        assertEquals(GoalDecisionOperation.KEEP, activated.decision().operation());
        assertEquals(BlackSharkShadowGoalMutationAdapter.MutationKind.NONE,
                activated.mutation().kind());
        assertNotNull(activated.activeShadowGoal());
        assertEquals(5, activated.activeShadowGoal().activationTick());
        assertEquals(4, activated.activeShadowGoal().proposalTick());
        assertEquals(1L, runtime.diagnosticsSnapshot().mutationAudit().actualCreateCount());
        assertEquals(0L, runtime.diagnosticsSnapshot().terminalOnProposal());
    }

    @Test
    public void meaningfulOppositeTacticalSignalWaitsButDoesNotInvalidateGoal() {
        BlackSharkGoalShadowRuntime runtime = activeRuntime();
        createAndActivate(runtime);

        BlackSharkGoalShadowRuntime.Evaluation evaluation = evaluate(runtime, 6,
                BlackSharkGoalShadowTestSupport.buildView(6),
                BlackSharkGoalShadowTestSupport.bearishTactical(6),
                BlackSharkGoalShadowTestSupport.normalRisk());
        assertEquals(GoalDecisionOperation.KEEP, evaluation.decision().operation());
        assertEquals(GoalTacticalSignal.MEANINGFUL_OPPOSITE,
                evaluation.tacticalSignal());
        assertTrue(evaluation.trace().wouldWait());
        assertFalse(evaluation.trace().wouldHold());
        assertEquals(ShadowGoalState.ACTIVE, evaluation.activeShadowGoal().state());
        assertEquals(0L, runtime.diagnosticsSnapshot().invalidateCount());
    }

    @Test
    public void noActionableNoGoalIsHoldAndNotWait() {
        BlackSharkGoalShadowRuntime runtime = activeRuntime();
        BlackSharkGoalShadowRuntime.Evaluation evaluation = evaluate(runtime, 0,
                BlackSharkGoalShadowTestSupport.unknownView(0),
                BlackSharkGoalShadowTestSupport.lowConfidenceTactical(0),
                BlackSharkGoalShadowTestSupport.normalRisk());
        assertEquals(GoalDecisionOperation.NO_GOAL, evaluation.decision().operation());
        assertTrue(evaluation.trace().wouldHold());
        assertFalse(evaluation.trace().wouldWait());
        assertEquals(0L, runtime.diagnosticsSnapshot().waitTicks());
        assertEquals(1L, runtime.diagnosticsSnapshot().holdTicks());
    }

    @Test
    public void riskPauseFreezesGoalEvidenceAndResumeKeepsGoalIdentity() {
        BlackSharkGoalShadowRuntime runtime = activeRuntime();
        createAndActivate(runtime);
        String goalId = runtime.currentShadowGoal().goalId();
        int activationTick = runtime.currentShadowGoal().activationTick();

        BlackSharkGoalShadowRuntime.Evaluation paused = evaluate(runtime, 6,
                BlackSharkGoalShadowTestSupport.buildView(6),
                BlackSharkGoalShadowTestSupport.bullishTactical(6),
                BlackSharkGoalShadowTestSupport.defensiveRisk());
        assertEquals(GoalDecisionOperation.PAUSE, paused.decision().operation());
        assertEquals(BlackSharkShadowGoalMutationAdapter.MutationKind.PAUSED,
                paused.mutation().kind());
        assertEquals(ShadowGoalState.PAUSED, paused.activeShadowGoal().state());
        int frozenSupportStreak = paused.decision().evidenceState().supportStreak();
        int frozenProgressTick = paused.activeShadowGoal().lastMeaningfulSettledProgressTick();

        BlackSharkGoalShadowRuntime.Evaluation stillPaused = evaluate(runtime, 7,
                BlackSharkGoalShadowTestSupport.reduceView(7),
                BlackSharkGoalShadowTestSupport.bearishTactical(7),
                BlackSharkGoalShadowTestSupport.defensiveRisk());
        assertEquals(GoalDecisionOperation.KEEP, stillPaused.decision().operation());
        assertEquals(ShadowGoalState.PAUSED, stillPaused.activeShadowGoal().state());
        assertEquals(frozenSupportStreak, stillPaused.decision().evidenceState().supportStreak());
        assertEquals(frozenProgressTick,
                stillPaused.activeShadowGoal().lastMeaningfulSettledProgressTick());

        BlackSharkGoalShadowRuntime.Evaluation resumed = evaluate(runtime, 8,
                BlackSharkGoalShadowTestSupport.reduceView(8),
                BlackSharkGoalShadowTestSupport.bearishTactical(8),
                BlackSharkGoalShadowTestSupport.resolvedRisk());
        assertEquals(GoalDecisionOperation.RESUME, resumed.decision().operation());
        assertEquals(BlackSharkShadowGoalMutationAdapter.MutationKind.RESUMED,
                resumed.mutation().kind());
        assertEquals(goalId, resumed.activeShadowGoal().goalId());
        assertEquals(activationTick, resumed.activeShadowGoal().activationTick());
        assertEquals(4, resumed.activeShadowGoal().proposalTick());
        assertEquals(0L, runtime.diagnosticsSnapshot().duplicateShadowGoalEvaluationCount());
    }

    @Test
    public void persistentContradictionInvalidatesThenOppositeGoalWaitsForSeparation() {
        BlackSharkGoalShadowRuntime runtime = activeRuntime();
        createAndActivate(runtime);

        BlackSharkGoalShadowRuntime.Evaluation invalidation = null;
        for (int tick = 6; tick <= 12; tick++) {
            BlackSharkGoalShadowRuntime.Evaluation evaluation = evaluate(runtime, tick,
                    BlackSharkGoalShadowTestSupport.reduceView(tick),
                    BlackSharkGoalShadowTestSupport.bearishTactical(tick),
                    BlackSharkGoalShadowTestSupport.normalRisk());
            if (evaluation.decision().operation() == GoalDecisionOperation.INVALIDATE) {
                invalidation = evaluation;
                break;
            }
        }
        assertNotNull("persistent contradiction must invalidate after no-progress envelope",
                invalidation);
        assertEquals(BlackSharkShadowGoalMutationAdapter.MutationKind.INVALIDATED,
                invalidation.mutation().kind());
        assertFalse(invalidation.decision().sameTickOppositeGoal());
        assertEquals(ShadowGoalState.INVALIDATED, invalidation.shadowGoal().state());
        int invalidationTick = invalidation.decision().tick();
        assertEquals(1L, runtime.diagnosticsSnapshot().invalidateCount());

        BlackSharkGoalShadowRuntime.Evaluation oppositeCreate = null;
        for (int tick = invalidationTick + 1; tick <= invalidationTick + 10; tick++) {
            BlackSharkGoalShadowRuntime.Evaluation evaluation = evaluate(runtime, tick,
                    BlackSharkGoalShadowTestSupport.reduceView(tick),
                    BlackSharkGoalShadowTestSupport.bearishTactical(tick),
                    BlackSharkGoalShadowTestSupport.normalRisk());
            assertFalse("opposite Goal cannot be created on invalidation tick",
                    evaluation.decision().tick() == invalidationTick
                            && evaluation.decision().operation() == GoalDecisionOperation.CREATE);
            if (evaluation.decision().operation() == GoalDecisionOperation.CREATE) {
                oppositeCreate = evaluation;
                break;
            }
        }
        assertNotNull("opposite Goal must eventually pass cross-direction stabilization",
                oppositeCreate);
        assertEquals(GoalType.REDUCE_POSITION, oppositeCreate.decision().candidateGoalType());
        assertEquals(ShadowGoalState.INVALIDATED,
                oppositeCreate.lastTerminalGoal().state());
        assertNotNull(oppositeCreate.pendingCreate());
        assertEquals(2L, runtime.diagnosticsSnapshot().mutationAudit().pendingCreateCount());
        assertEquals(0L, runtime.diagnosticsSnapshot().sameTickOppositeGoal());
    }

    @Test
    public void completionWinsOverContradictoryBeliefAndTerminalizesOnce() {
        BlackSharkGoalShadowRuntime runtime = activeRuntime();
        createAndActivate(runtime);
        BlackSharkShadowGoal active = runtime.currentShadowGoal();
        int completedShares = active.baselineSettledShares() + active.targetDeltaShares();
        BlackSharkGoalShadowRuntime.Evaluation completion = evaluate(runtime, 6,
                BlackSharkGoalShadowTestSupport.buildAndDistributionContradictionView(6),
                BlackSharkGoalShadowTestSupport.bearishTactical(6),
                BlackSharkGoalShadowTestSupport.normalRisk(), completedShares);
        assertEquals(GoalDecisionOperation.KEEP, completion.decision().operation());
        assertEquals(GoalDecisionReason.COMPLETED, completion.decision().reason());
        assertEquals(BlackSharkShadowGoalMutationAdapter.MutationKind.COMPLETED,
                completion.mutation().kind());
        assertEquals(ShadowGoalState.COMPLETED, completion.shadowGoal().state());
        assertEquals(1L, runtime.diagnosticsSnapshot().completedCount());
        assertEquals(0L, runtime.diagnosticsSnapshot().invalidateCount());
    }

    @Test
    public void duplicateGoalEvaluationIsIdempotentAndAudited() {
        BlackSharkGoalShadowRuntime runtime = activeRuntime();
        BlackSharkGoalShadowRuntime.Evaluation first = evaluate(runtime, 0,
                BlackSharkGoalShadowTestSupport.unknownView(0),
                BlackSharkGoalShadowTestSupport.neutralTactical(0),
                BlackSharkGoalShadowTestSupport.normalRisk());
        BlackSharkGoalShadowRuntime.Evaluation second = evaluate(runtime, 0,
                BlackSharkGoalShadowTestSupport.unknownView(0),
                BlackSharkGoalShadowTestSupport.neutralTactical(0),
                BlackSharkGoalShadowTestSupport.normalRisk());
        assertEquals(first, second);
        assertEquals(1L, runtime.diagnosticsSnapshot().evaluationCount());
        assertEquals(1L, runtime.diagnosticsSnapshot().duplicateShadowGoalEvaluationCount());
        assertEquals(1L, runtime.diagnosticsSnapshot().mutationAudit().decisionCount());
        assertEquals(0L, runtime.diagnosticsSnapshot().duplicateShadowGoalMutationCount());
    }

    private static BlackSharkGoalShadowRuntime activeRuntime() {
        BlackSharkGoalShadowRuntime runtime = new BlackSharkGoalShadowRuntime(
                BlackSharkGoalShadowTestSupport.ACTOR_ID,
                BlackSharkGoalShadowTestSupport.SYMBOL);
        runtime.applyActiveMode(true);
        return runtime;
    }

    private static void createAndActivate(BlackSharkGoalShadowRuntime runtime) {
        for (int tick = 0; tick <= 4; tick++) {
            evaluate(runtime, tick, BlackSharkGoalShadowTestSupport.buildView(tick),
                    BlackSharkGoalShadowTestSupport.neutralTactical(tick),
                    BlackSharkGoalShadowTestSupport.normalRisk());
        }
        evaluate(runtime, 5, BlackSharkGoalShadowTestSupport.buildView(5),
                BlackSharkGoalShadowTestSupport.bullishTactical(5),
                BlackSharkGoalShadowTestSupport.normalRisk());
        assertNotNull(runtime.currentShadowGoal());
    }

    private static BlackSharkGoalShadowRuntime.Evaluation evaluate(
            BlackSharkGoalShadowRuntime runtime, int tick,
            BeliefView view, TacticalAssessment tactical, RiskAssessment risk) {
        return evaluate(runtime, tick, view, tactical, risk, 1_000);
    }

    private static BlackSharkGoalShadowRuntime.Evaluation evaluate(
            BlackSharkGoalShadowRuntime runtime, int tick,
            BeliefView view, TacticalAssessment tactical, RiskAssessment risk,
            int settledShares) {
        AgentRuntimeContext context = BlackSharkGoalShadowTestSupport.context(tick,
                100_000_000L, settledShares);
        return runtime.evaluate(context, view,
                BlackSharkGoalCandidate.Candidates.from(context), null, tactical, risk);
    }
}
