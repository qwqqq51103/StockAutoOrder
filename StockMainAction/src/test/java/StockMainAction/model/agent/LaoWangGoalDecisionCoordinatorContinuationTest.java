package StockMainAction.model.agent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.fail;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.LaoWangGoalDecisionCoordinator.CandidateFeasibility;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.model.strategy.TacticalAction;
import StockMainAction.model.strategy.TacticalAssessment;
import StockMainAction.model.strategy.TacticalBias;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class LaoWangGoalDecisionCoordinatorContinuationTest {
    private static final String ACTOR = LaoWangRuntime.ACTOR_ID;
    private static final String SYMBOL = "TEST";

    @Test
    public void exactRestorePreservesWindowOrderAndBothDirectionCooldowns() {
        var firstOrder = state(List.of(
                sample(1, true, false), sample(2, false, true),
                sample(3, false, false), sample(4, true, true)));
        var differentOrder = state(List.of(
                sample(1, false, true), sample(2, true, false),
                sample(3, false, false), sample(4, true, true)));

        LaoWangGoalDecisionCoordinator restored = new LaoWangGoalDecisionCoordinator(ACTOR, SYMBOL);
        restored.restoreExactContinuationState(firstOrder);
        assertEquals(firstOrder, restored.captureExactContinuationState());
        assertNotEquals(firstOrder, differentOrder);

        LaoWangGoalDecisionCoordinator other = new LaoWangGoalDecisionCoordinator(ACTOR, SYMBOL);
        other.restoreExactContinuationState(differentOrder);
        assertEquals(differentOrder, other.captureExactContinuationState());
        assertNotEquals(restored.captureExactContinuationState(), other.captureExactContinuationState());
    }

    @Test
    public void sameTickDuplicateUsesCapturedEvaluationAndInvalidRestoreIsAtomic() {
        LaoWangGoalDecisionCoordinator source = new LaoWangGoalDecisionCoordinator(ACTOR, SYMBOL);
        var original = source.evaluate(context(5), new BeliefView(ACTOR, 5, Map.of()),
                null, CandidateFeasibility.NO_ACCOUNT_CANDIDATE,
                tactical(5), normalRisk());
        var captured = source.captureExactContinuationState();

        LaoWangGoalDecisionCoordinator restored = new LaoWangGoalDecisionCoordinator(ACTOR, SYMBOL);
        restored.restoreExactContinuationState(captured);
        assertEquals(captured, restored.captureExactContinuationState());
        var duplicate = restored.evaluate(context(5), new BeliefView(ACTOR, 5, Map.of()),
                null, CandidateFeasibility.ELIGIBLE, tactical(5), normalRisk());
        assertEquals(original, duplicate);
        assertEquals(1L, restored.duplicateGoalEvaluationCount());
        assertEquals(captured.evidenceWindow().size(),
                restored.captureExactContinuationState().evidenceWindow().size());

        var beforeInvalidRestore = restored.captureExactContinuationState();
        var cachedDecision = captured.lastEvaluation().decision();
        var mismatchedCachedDecision = new GoalDecision(cachedDecision.tick(),
                cachedDecision.operation(), cachedDecision.reason(), cachedDecision.reasonCode(),
                cachedDecision.shadowGoalId(), GoalType.BUILD_POSITION,
                cachedDecision.currentGoalType(), cachedDecision.assessment(),
                cachedDecision.evidenceState(), cachedDecision.tacticalSignal(),
                cachedDecision.riskAssessment(), cachedDecision.executionEligibleNextTick(),
                cachedDecision.sameTickOppositeGoal());
        var mismatchedCachedEvaluation = new LaoWangGoalDecisionCoordinator.Evaluation(
                mismatchedCachedDecision, captured.lastEvaluation().shadowGoal(),
                captured.lastEvaluation().lastTerminalGoal(),
                captured.lastEvaluation().evidenceState());
        var invalidCachedEvaluation = new LaoWangGoalDecisionCoordinator.ContinuationState(
                captured.version(), captured.actorId(), captured.symbol(), captured.shadowGoal(),
                captured.lastTerminalGoal(), captured.evidenceWindow(),
                captured.sameDirectionCooldownUntil(), captured.lastDirectionCandidate(),
                captured.supportStreak(), captured.contradictionStreak(),
                captured.firstQualifyingTick(), captured.lastQualifyingTick(),
                captured.crossDirectionStabilizationCount(), captured.conflictCount(),
                captured.uncertaintyCount(), captured.lastEvaluatedTick(),
                captured.nextGoalSequence(), captured.duplicateGoalEvaluationCount(),
                mismatchedCachedEvaluation);
        try {
            restored.restoreExactContinuationState(invalidCachedEvaluation);
            fail("mismatched cached Goal type should be rejected");
        } catch (IllegalArgumentException expected) {
            assertEquals(beforeInvalidRestore, restored.captureExactContinuationState());
        }

        var wrongOwner = new LaoWangGoalDecisionCoordinator.ContinuationState(
                captured.version(), "actor.other", captured.symbol(), captured.shadowGoal(),
                captured.lastTerminalGoal(), captured.evidenceWindow(),
                captured.sameDirectionCooldownUntil(), captured.lastDirectionCandidate(),
                captured.supportStreak(), captured.contradictionStreak(),
                captured.firstQualifyingTick(), captured.lastQualifyingTick(),
                captured.crossDirectionStabilizationCount(), captured.conflictCount(),
                captured.uncertaintyCount(), captured.lastEvaluatedTick(),
                captured.nextGoalSequence(), captured.duplicateGoalEvaluationCount(),
                captured.lastEvaluation());
        try {
            restored.restoreExactContinuationState(wrongOwner);
            fail("wrong coordinator owner should be rejected");
        } catch (IllegalArgumentException expected) {
            assertEquals(beforeInvalidRestore, restored.captureExactContinuationState());
        }
    }

    @Test
    public void futureShadowGoalClockIsRejectedButNextTickHandoffRemainsValid() {
        LaoWangGoalDecisionCoordinator target = new LaoWangGoalDecisionCoordinator(ACTOR, SYMBOL);
        target.evaluate(context(0), new BeliefView(ACTOR, 0, Map.of()), null,
                CandidateFeasibility.NO_ACCOUNT_CANDIDATE, tactical(0), normalRisk());
        var before = target.captureExactContinuationState();

        ShadowGoal futureGoal = ShadowGoal.create("goal-future", ACTOR, SYMBOL,
                GoalType.BUILD_POSITION, 0, 10, 0).advanceSettledProgress(1, 50, false);
        var invalidFutureClock = new LaoWangGoalDecisionCoordinator.ContinuationState(
                LaoWangGoalDecisionCoordinator.ContinuationState.CURRENT_VERSION,
                ACTOR, SYMBOL, futureGoal, null, List.of(), Map.of(), null,
                0, 0, -1, -1, 0, 0, 0, 0, 1, 0L, null);
        try {
            target.restoreExactContinuationState(invalidFutureClock);
            fail("future ShadowGoal clock should be rejected");
        } catch (IllegalArgumentException expected) {
            assertEquals(before, target.captureExactContinuationState());
        }

        ShadowGoal baseGoal = ShadowGoal.create("goal-future-progress", ACTOR, SYMBOL,
                GoalType.BUILD_POSITION, 0, 10, 0);
        ShadowGoal futureProgressGoal = new ShadowGoal(baseGoal.goalId(), baseGoal.ownerAgentId(),
                baseGoal.symbol(), baseGoal.thesis(), baseGoal.goalType(),
                baseGoal.baselineSettledShares(), baseGoal.targetDeltaShares(), baseGoal.state(),
                baseGoal.createdTick(), baseGoal.updatedTick(), baseGoal.pausedSinceTick(),
                1, baseGoal.lastMeaningfulProgressShares());
        var invalidFutureProgress = new LaoWangGoalDecisionCoordinator.ContinuationState(
                LaoWangGoalDecisionCoordinator.ContinuationState.CURRENT_VERSION,
                ACTOR, SYMBOL, futureProgressGoal, null, List.of(), Map.of(), null,
                0, 0, -1, -1, 0, 0, 0, 0, 1, 0L, null);
        try {
            target.restoreExactContinuationState(invalidFutureProgress);
            fail("future ShadowGoal progress clock should be rejected");
        } catch (IllegalArgumentException expected) {
            assertEquals(before, target.captureExactContinuationState());
        }

        ShadowGoal futurePauseGoal = new ShadowGoal(baseGoal.goalId(), baseGoal.ownerAgentId(),
                baseGoal.symbol(), baseGoal.thesis(), baseGoal.goalType(),
                baseGoal.baselineSettledShares(), baseGoal.targetDeltaShares(), baseGoal.state(),
                baseGoal.createdTick(), baseGoal.updatedTick(), 1,
                baseGoal.lastMeaningfulSettledProgressTick(), baseGoal.lastMeaningfulProgressShares());
        var invalidFuturePause = new LaoWangGoalDecisionCoordinator.ContinuationState(
                LaoWangGoalDecisionCoordinator.ContinuationState.CURRENT_VERSION,
                ACTOR, SYMBOL, futurePauseGoal, null, List.of(), Map.of(), null,
                0, 0, -1, -1, 0, 0, 0, 0, 1, 0L, null);
        try {
            target.restoreExactContinuationState(invalidFuturePause);
            fail("future ShadowGoal pause clock should be rejected");
        } catch (IllegalArgumentException expected) {
            assertEquals(before, target.captureExactContinuationState());
        }

        ShadowGoal nextTickGoal = ShadowGoal.create("goal-next-tick", ACTOR, SYMBOL,
                GoalType.BUILD_POSITION, 0, 10, 1);
        var validHandoff = new LaoWangGoalDecisionCoordinator.ContinuationState(
                LaoWangGoalDecisionCoordinator.ContinuationState.CURRENT_VERSION,
                ACTOR, SYMBOL, nextTickGoal, null, List.of(), Map.of(), null,
                0, 0, -1, -1, 0, 0, 0, 0, 1, 0L, null);
        target.restoreExactContinuationState(validHandoff);
        target.evaluate(context(1), new BeliefView(ACTOR, 1, Map.of()), null,
                CandidateFeasibility.NO_ACCOUNT_CANDIDATE, tactical(1), normalRisk());
        assertEquals(1, target.captureExactContinuationState().lastEvaluatedTick());
    }

    private static LaoWangGoalDecisionCoordinator.ContinuationState state(
            List<LaoWangGoalDecisionCoordinator.EvidenceWindowSample> samples) {
        return new LaoWangGoalDecisionCoordinator.ContinuationState(
                LaoWangGoalDecisionCoordinator.ContinuationState.CURRENT_VERSION,
                ACTOR, SYMBOL, null, null, samples,
                Map.of(GoalType.BUILD_POSITION, 70, GoalType.REDUCE_POSITION, 100),
                GoalType.REDUCE_POSITION, 1, 1, 1, 4, 2, 1, 3,
                4, 9, 3L, null);
    }

    private static LaoWangGoalDecisionCoordinator.EvidenceWindowSample sample(
            int tick, boolean support, boolean contradiction) {
        return new LaoWangGoalDecisionCoordinator.EvidenceWindowSample(
                tick, support, contradiction);
    }

    private static AgentRuntimeContext context(int tick) {
        MarketSnapshot market = new MarketSnapshot(tick, 10.0, 10.0, 50.0, .1, 0.0,
                9.9, 10.1, 100, 100, 1_000.0, 0,
                1_000.0, 0, 10.0, 0, 0.0, 50.0, 10.0, 100.0, 100,
                0.0, "fixture");
        AccountSnapshot account = new AccountSnapshot(100_000, 0, 0, 0);
        AgentIdentity identity = new AgentIdentity(ACTOR, "Lao Wang", "RETAIL",
                "RetailInvestor3", "RETAIL_INVESTOR", true, "fixture");
        return AgentRuntimeContext.observation(identity, market, account,
                MarketEventDefinition.Effect.none(), 0, 0);
    }

    private static TacticalAssessment tactical(int tick) {
        return new TacticalAssessment(TacticalBias.BULLISH, true, .8,
                TacticalAction.BUY, "fixture", tick);
    }

    private static RiskAssessment normalRisk() {
        return new RiskAssessment(RiskAssessment.State.NORMAL, RiskAssessment.Cause.NONE,
                false, false, true, true, false, 0, 0, 0.0, "NORMAL", null);
    }
}
