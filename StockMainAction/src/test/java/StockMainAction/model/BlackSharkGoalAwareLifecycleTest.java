package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.AgentRuntimeContext;
import StockMainAction.model.agent.BlackSharkActualGoalMutationAdapter;
import StockMainAction.model.agent.BlackSharkGoalCandidate;
import StockMainAction.model.agent.BlackSharkGoalAwareRuntime;
import StockMainAction.model.agent.BlackSharkGoalShadowTestSupport;
import StockMainAction.model.agent.GoalDecisionOperation;
import StockMainAction.model.agent.GoalDecisionReason;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.TacticalAssessment;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

/** Deterministic actual-Goal fixtures required by the Phase2D.4 gate. */
public class BlackSharkGoalAwareLifecycleTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void riskPauseFreezesEvidenceAndResolvedRiskResumesSameGoal() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            BlackSharkRuntime runtime = model.getBlackSharkRuntimeForVerification();
            BlackSharkGoalAwareRuntime aware = runtime.goalAwareRuntimeForVerification();
            createAndActivate(aware);
            AgentGoal active = aware.currentGoal().orElseThrow();
            String goalId = active.goalId();
            int activationTick = active.activatedTick();

            BlackSharkGoalAwareRuntime.Evaluation paused = evaluateAndRecord(
                    aware, 6, BlackSharkGoalShadowTestSupport.buildView(6),
                    BlackSharkGoalShadowTestSupport.bullishTactical(6),
                    BlackSharkGoalShadowTestSupport.defensiveRisk(), 1_000);
            assertEquals(GoalDecisionOperation.PAUSE, paused.decision().operation());
            assertEquals(BlackSharkActualGoalMutationAdapter.MutationKind.PAUSED,
                    paused.mutation().kind());
            assertEquals(GoalState.PAUSED, paused.actualGoal().state());
            int frozenProgressTick = paused.mutation().decisionGoal()
                    .lastMeaningfulSettledProgressTick();

            BlackSharkGoalAwareRuntime.Evaluation stillPaused = evaluateAndRecord(
                    aware, 7, BlackSharkGoalShadowTestSupport.reduceView(7),
                    BlackSharkGoalShadowTestSupport.bearishTactical(7),
                    BlackSharkGoalShadowTestSupport.defensiveRisk(), 1_000);
            assertEquals(GoalDecisionOperation.KEEP, stillPaused.decision().operation());
            assertEquals(GoalDecisionReason.RISK_PAUSE, stillPaused.decision().reason());
            assertEquals(GoalState.PAUSED, stillPaused.actualGoal().state());
            assertEquals(frozenProgressTick, stillPaused.mutation().decisionGoal()
                    .lastMeaningfulSettledProgressTick());

            BlackSharkGoalAwareRuntime.Evaluation resumed = evaluateAndRecord(
                    aware, 8, BlackSharkGoalShadowTestSupport.reduceView(8),
                    BlackSharkGoalShadowTestSupport.bearishTactical(8),
                    BlackSharkGoalShadowTestSupport.resolvedRisk(), 1_000);
            assertEquals(GoalDecisionOperation.RESUME, resumed.decision().operation());
            assertEquals(BlackSharkActualGoalMutationAdapter.MutationKind.RESUMED,
                    resumed.mutation().kind());
            assertEquals(GoalState.ACTIVE, resumed.actualGoal().state());
            assertEquals(goalId, resumed.actualGoal().goalId());
            assertEquals(activationTick, resumed.actualGoal().activatedTick());

            BlackSharkGoalAwareRuntime.Evaluation invalidation = null;
            for (int tick = 9; tick <= 24; tick++) {
                BlackSharkGoalAwareRuntime.Evaluation candidate = evaluateAndRecord(
                        aware, tick, BlackSharkGoalShadowTestSupport.reduceView(tick),
                        BlackSharkGoalShadowTestSupport.bearishTactical(tick),
                        BlackSharkGoalShadowTestSupport.normalRisk(), 1_000);
                if (candidate.decision().operation() == GoalDecisionOperation.INVALIDATE) {
                    invalidation = candidate;
                    break;
                }
            }
            assertNotNull("persistent post-recovery contradiction must invalidate", invalidation);
            assertEquals(BlackSharkActualGoalMutationAdapter.MutationKind.INVALIDATED,
                    invalidation.mutation().kind());
            assertEquals(GoalState.ABORTED, invalidation.actualGoal().state());
            assertEquals(goalId, invalidation.actualGoal().goalId());
            assertEquals(1L, aware.diagnosticsSnapshot(24).actualPauseMutations());
            assertEquals(1L, aware.diagnosticsSnapshot(24).actualResumeMutations());
            assertEquals(1L, aware.diagnosticsSnapshot(24).actualInvalidateMutations());
            assertEquals(1L, aware.diagnosticsSnapshot(24).actualAbortedMutations());
        }
    }

    @Test
    public void completionWinsOverContradictionAndWrongBeliefCreatesWrongRealGoal() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            BlackSharkGoalAwareRuntime aware = model.getBlackSharkRuntimeForVerification()
                    .goalAwareRuntimeForVerification();
            createAndActivate(aware);
            AgentGoal active = aware.currentGoal().orElseThrow();
            assertEquals(StockMainAction.model.agent.GoalType.BUILD_POSITION,
                    active.goalType());

            int targetShares = Math.toIntExact(active.targetSettledShares());
            BlackSharkGoalAwareRuntime.Evaluation completion = evaluateAndRecord(
                    aware, 6, BlackSharkGoalShadowTestSupport.buildAndDistributionContradictionView(6),
                    BlackSharkGoalShadowTestSupport.bearishTactical(6),
                    BlackSharkGoalShadowTestSupport.normalRisk(), targetShares);
            assertEquals(GoalDecisionOperation.KEEP, completion.decision().operation());
            assertEquals(GoalDecisionReason.COMPLETED, completion.decision().reason());
            assertEquals(BlackSharkActualGoalMutationAdapter.MutationKind.COMPLETED,
                    completion.mutation().kind());
            assertEquals(GoalState.COMPLETED, completion.actualGoal().state());
            assertEquals(1L, aware.diagnosticsSnapshot(6).actualCompleteMutations());
            assertEquals(0L, aware.diagnosticsSnapshot(6).actualInvalidateMutations());
        }
    }

    @Test
    public void rollbackCoversPendingCreateAndPausedActualGoalWithoutDeletion() {
        try (StockMarketModel pendingModel = new StockMarketModel(42L, CLOCK);
                StockMarketModel pausedModel = new StockMarketModel(42L, CLOCK)) {
            BlackSharkGoalAwareRuntime pending = pendingModel.getBlackSharkRuntimeForVerification()
                    .goalAwareRuntimeForVerification();
            pending.activateFresh();
            for (int tick = 0; tick <= 4; tick++) {
                evaluateAndRecord(pending, tick, BlackSharkGoalShadowTestSupport.buildView(tick),
                        BlackSharkGoalShadowTestSupport.neutralTactical(tick),
                        BlackSharkGoalShadowTestSupport.normalRisk(), 1_000);
            }
            assertEquals(GoalDecisionOperation.CREATE,
                    pending.diagnosticsSnapshot(4).trace().get(4).decision().operation());
            assertEquals(1L, pending.diagnosticsSnapshot(4).mutationAudit().pendingCreateCount());
            assertTrue(pending.handoffState().isEmpty());
            assertEquals(0L, pending.diagnosticsSnapshot(4).mutationAudit().pendingCreateCount());
            pending.deactivateAfterHandoff();

            BlackSharkRuntime pausedRuntime = pausedModel.getBlackSharkRuntimeForVerification();
            BlackSharkGoalAwareRuntime paused = pausedRuntime.goalAwareRuntimeForVerification();
            createAndActivate(paused);
            BlackSharkGoalAwareRuntime.Evaluation pause = evaluateAndRecord(
                    paused, 6, BlackSharkGoalShadowTestSupport.buildView(6),
                    BlackSharkGoalShadowTestSupport.bullishTactical(6),
                    BlackSharkGoalShadowTestSupport.defensiveRisk(), 1_000);
            String goalId = pause.actualGoal().goalId();
            BlackSharkGoalAwareRuntime.Handoff handoff = paused.handoffState().orElseThrow();
            assertEquals(goalId, handoff.goal().goalId());
            assertEquals(GoalState.PAUSED, handoff.goal().state());

            pausedRuntime.runtime().adoptExternalGoal(
                    handoff.goal(), handoff.progress(), handoff.history());
            paused.deactivateAfterHandoff();
            AgentGoal handedOff = pausedRuntime.runtime().currentGoal().orElse(null);
            assertNotNull(handedOff);
            assertEquals(goalId, handedOff.goalId());
            assertEquals(GoalState.PAUSED, handedOff.state());
        }
    }

    private static void createAndActivate(BlackSharkGoalAwareRuntime runtime) {
        runtime.activateFresh();
        for (int tick = 0; tick <= 4; tick++) {
            evaluateAndRecord(runtime, tick, BlackSharkGoalShadowTestSupport.buildView(tick),
                    BlackSharkGoalShadowTestSupport.neutralTactical(tick),
                    BlackSharkGoalShadowTestSupport.normalRisk(), 1_000);
        }
        AgentRuntimeContext activationContext = BlackSharkGoalShadowTestSupport.context(5);
        runtime.applyTickBoundary(5, activationContext.accountSnapshot());
        evaluateAndRecord(runtime, 5, BlackSharkGoalShadowTestSupport.buildView(5),
                BlackSharkGoalShadowTestSupport.bullishTactical(5),
                BlackSharkGoalShadowTestSupport.normalRisk(), 1_000);
        assertNotNull(runtime.currentGoal().orElse(null));
    }

    private static BlackSharkGoalAwareRuntime.Evaluation evaluateAndRecord(
            BlackSharkGoalAwareRuntime runtime, int tick, BeliefView view,
            TacticalAssessment tactical, RiskAssessment risk, int settledShares) {
        AgentRuntimeContext context = BlackSharkGoalShadowTestSupport.context(
                tick, 100_000_000L, settledShares);
        runtime.recordTacticalEvaluation(tick);
        runtime.recordRiskEvaluation(tick);
        var candidates = BlackSharkGoalCandidate.Candidates.from(context);
        BlackSharkGoalAwareRuntime.Evaluation evaluation = runtime.evaluateGoal(
                context, view, candidates, tactical, risk);
        ExecutionProposal proposal = ExecutionProposal.hold(
                tactical.sourceAction(), "deterministic lifecycle fixture");
        runtime.recordDecisionEvaluation(evaluation, proposal, true, true, candidates);
        return evaluation;
    }
}
