package StockMainAction.model.agent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Phase2D.3 pure domain and Belief-to-Goal boundary fixtures. */
public class BlackSharkGoalShadowDomainTest {
    @Test
    public void institutionalEvidenceMapsToBuildAndReduceWithoutExecutionAuthority() {
        BlackSharkGoalEvidenceAssessment build = new BlackSharkBeliefGoalInterpreter()
                .assess(BlackSharkGoalShadowTestSupport.buildView(4), 4);
        assertEquals(GoalType.BUILD_POSITION, build.candidateGoalType());
        assertEquals(BlackSharkGoalEvidenceRole.PRIMARY, build.entryEvidenceRole());
        assertTrue(build.primarySupport());
        assertTrue(build.corroboratingSupport());
        assertTrue(build.createEvidenceEligible());
        assertTrue(build.contextSupport());
        assertTrue(build.impactUncertain());
        assertFalse(build.toGenericAssessment().liquidityUncertain());

        BlackSharkGoalEvidenceAssessment reduce = new BlackSharkBeliefGoalInterpreter()
                .assess(BlackSharkGoalShadowTestSupport.reduceView(4), 4);
        assertEquals(GoalType.REDUCE_POSITION, reduce.candidateGoalType());
        assertEquals(BlackSharkGoalEvidenceRole.PRIMARY, reduce.entryEvidenceRole());
        assertTrue(reduce.primarySupport());
        assertTrue(reduce.corroboratingSupport());
        assertTrue(reduce.createEvidenceEligible());
        assertFalse(reduce.primaryContradiction());
        assertNotNull(reduce.toGenericAssessment());
    }

    @Test
    public void sparseOptionalEvidenceDoesNotBecomeAFalseSoleAuthority() {
        BlackSharkGoalEvidenceAssessment assessment = new BlackSharkBeliefGoalInterpreter()
                .assess(BlackSharkGoalShadowTestSupport.buildView(0), 0);
        assertTrue("impact may be uncertain as context", assessment.impactUncertain());
        assertTrue("liquidity is present and corroborating", assessment.corroboratingSupport());
        assertTrue("primary and corroborating evidence still qualify",
                assessment.createEvidenceEligible());
        assertTrue("optional context cannot block an otherwise valid Goal",
                assessment.primarySupport());
    }

    @Test
    public void unknownLiquidityDoesNotGloballyBlockAnOtherwiseQualifiedBuildGoal() {
        BlackSharkGoalEvidenceAssessment assessment = new BlackSharkBeliefGoalInterpreter()
                .assess(BlackSharkGoalShadowTestSupport.buildViewWithLiquidityUnknown(0), 0);
        assertEquals(GoalType.BUILD_POSITION, assessment.candidateGoalType());
        assertTrue(assessment.createEvidenceEligible());
        assertTrue(assessment.liquidityUncertain());
        assertTrue("liquidity uncertainty must not replace primary Goal evidence",
                assessment.primarySupport());
    }

    @Test
    public void unknownStaleAndRetiredEvidenceNeverCreatesAGoal() {
        BlackSharkBeliefGoalInterpreter interpreter = new BlackSharkBeliefGoalInterpreter();

        BlackSharkGoalEvidenceAssessment unknown = interpreter.assess(
                BlackSharkGoalShadowTestSupport.unknownView(1), 1);
        assertFalse(unknown.createEvidenceEligible());
        assertEquals(BlackSharkNoGoalReason.CONFLICT, unknown.noGoalReason());

        BlackSharkGoalEvidenceAssessment stale = interpreter.assess(
                BlackSharkGoalShadowTestSupport.staleView(1), 1);
        assertFalse(stale.createEvidenceEligible());
        assertEquals(BlackSharkNoGoalReason.STALE_ONLY, stale.noGoalReason());

        BlackSharkGoalEvidenceAssessment retired = interpreter.assess(
                BlackSharkGoalShadowTestSupport.retiredView(1), 1);
        assertFalse(retired.createEvidenceEligible());
        assertEquals(BlackSharkNoGoalReason.RETIRED_ONLY, retired.noGoalReason());
    }

    @Test
    public void plausibleWrongBeliefCanFormAnOppositeShadowCandidateWithoutHindsight() {
        BlackSharkGoalEvidenceAssessment assessment = new BlackSharkBeliefGoalInterpreter()
                .assess(BlackSharkGoalShadowTestSupport.reduceView(1), 1);
        assertEquals(GoalType.REDUCE_POSITION, assessment.candidateGoalType());
        assertTrue(assessment.createEvidenceEligible());
        assertEquals(BlackSharkGoalEvidenceRole.PRIMARY, assessment.entryEvidenceRole());
        // The interpreter only maps the supplied BeliefView; it has no future/truth input
        // with which to correct a deliberately wrong but plausible proposition.
    }

    @Test
    public void accountCandidatesUseSettledAndAvailableSnapshotsOnly() {
        AgentRuntimeContext context = BlackSharkGoalShadowTestSupport.context(0, 100_000_000L, 1_000);
        BlackSharkGoalCandidate.Candidates candidates =
                BlackSharkGoalCandidate.Candidates.from(context);
        assertTrue(candidates.build().eligible());
        assertTrue(candidates.reduce().eligible());
        assertTrue(candidates.build().targetDeltaShares()
                <= BlackSharkGoalCandidate.MAX_TARGET_DELTA_SHARES);
        assertTrue(candidates.reduce().targetDeltaShares() <= 1_000);

        AgentRuntimeContext noShares = BlackSharkGoalShadowTestSupport.context(0, 100_000_000L, 0);
        BlackSharkGoalCandidate.Candidates noShareCandidates =
                BlackSharkGoalCandidate.Candidates.from(noShares);
        assertFalse(noShareCandidates.reduce().eligible());
        assertEquals(BlackSharkGoalCandidate.Feasibility.NO_SETTLED_SHARES,
                noShareCandidates.reduce().feasibility());
    }

    @Test
    public void thesisAndShadowGoalPreserveIdentityAndSettledProgress() {
        BlackSharkShadowGoal goal = BlackSharkShadowGoal.active(
                ACTOR_GOAL_ID, BlackSharkGoalThesis.ACTOR_ID,
                BlackSharkGoalShadowTestSupport.SYMBOL, GoalType.BUILD_POSITION,
                1_000, 500, 4, 5);
        assertEquals(4, goal.proposalTick());
        assertEquals(5, goal.activationTick());
        assertEquals(0L, goal.progressShares(1_000));
        assertEquals(100L, goal.progressShares(1_100));
        assertTrue(goal.completed(1_500));
        assertEquals(5, goal.advanceSettledProgress(1_000, 8, false).activationTick());
        assertEquals(4, goal.advanceSettledProgress(1_000, 8, false).proposalTick());
    }

    private static final String ACTOR_GOAL_ID =
            BlackSharkGoalThesis.ACTOR_ID + ".shadow.goal.fixture";
}
