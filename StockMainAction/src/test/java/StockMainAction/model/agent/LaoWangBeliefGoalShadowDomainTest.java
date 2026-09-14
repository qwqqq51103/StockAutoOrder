package StockMainAction.model.agent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.LaoWangGoalDecisionCoordinator.CandidateFeasibility;
import StockMainAction.model.agent.policy.AgentGoalPolicy;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.belief.BeliefKey;
import StockMainAction.model.belief.BeliefLifecycle;
import StockMainAction.model.belief.BeliefSnapshot;
import StockMainAction.model.belief.BeliefStance;
import StockMainAction.model.belief.BeliefSubject;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.belief.EvidenceCategory;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.model.strategy.TacticalAction;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;

/** Pure Phase2C.5 fixtures for the Belief→Goal shadow boundary. */
public class LaoWangBeliefGoalShadowDomainTest {
    private static final String ACTOR = LaoWangRuntime.ACTOR_ID;

    @Test
    public void mapsPrimaryAndCorroboratingEvidenceWithoutSingleScore() {
        LaoWangBeliefGoalInterpreter interpreter = new LaoWangBeliefGoalInterpreter();
        GoalEvidenceAssessment build = interpreter.assess(view(3,
                support(LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED, .82, 3),
                support(LaoWangBeliefVocabulary.SELLING_PRESSURE_STRENGTHENING, .71, 3)),
                GoalType.BUILD_POSITION, null, 3);
        assertEquals(GoalEvidenceSupport.STRONG, build.supportLevel());
        assertTrue(build.primarySupport());
        assertTrue(build.corroboratingSupport());
        assertTrue(build.createEvidenceEligible());
        assertEquals(0, build.primaryContributors().stream()
                .filter(value -> value.contains("breakout_genuine")).count());

        GoalEvidenceAssessment reduce = interpreter.assess(view(4,
                support(LaoWangBeliefVocabulary.BREAKOUT_GENUINE, .84, 4),
                support(LaoWangBeliefVocabulary.BUYING_PRESSURE_STRENGTHENING, .99, 4)),
                GoalType.REDUCE_POSITION, null, 4);
        assertTrue(reduce.createEvidenceEligible());
        assertTrue(reduce.saturatedBuyingPressure());
        assertTrue(reduce.corroboratingContributors().stream()
                .anyMatch(value -> value.contains("buying_pressure_strengthening")));
    }

    @Test
    public void unknownStaleRetiredAndConflictNeverBecomeOppositeOrSafe() {
        LaoWangBeliefGoalInterpreter interpreter = new LaoWangBeliefGoalInterpreter();
        GoalEvidenceAssessment unknown = interpreter.assess(view(1,
                snapshot(LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED,
                        BeliefStance.UNKNOWN, 0.0, BeliefLifecycle.UNKNOWN, 1)),
                GoalType.BUILD_POSITION, null, 1);
        assertTrue(unknown.uncertainty());
        assertFalse(unknown.primaryContradiction());
        assertFalse(unknown.createEvidenceEligible());

        GoalEvidenceAssessment stale = interpreter.assess(view(2,
                snapshot(LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED,
                        BeliefStance.SUPPORT, .9, BeliefLifecycle.STALE, 2)),
                GoalType.BUILD_POSITION, null, 2);
        assertTrue(stale.staleOnly());
        assertFalse(stale.createEvidenceEligible());

        GoalEvidenceAssessment retired = interpreter.assess(view(3,
                snapshot(LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED,
                        BeliefStance.SUPPORT, .9, BeliefLifecycle.RETIRED, 3)),
                GoalType.BUILD_POSITION, null, 3);
        assertTrue(retired.retiredOnly());
        assertFalse(retired.primarySupport());

        GoalEvidenceAssessment conflict = interpreter.assess(view(4,
                support(LaoWangBeliefVocabulary.BREAKOUT_GENUINE, .9, 4),
                support(LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED, .9, 4)),
                GoalType.BUILD_POSITION, null, 4);
        assertEquals(GoalConflictState.GENUINE_AND_EXHAUSTED, conflict.conflictState());
        assertFalse(conflict.createEvidenceEligible());
    }

    @Test
    public void createUsesBoundedEnvelopeAndInvalidateWaitsForContradictionEnvelope() {
        LaoWangGoalDecisionCoordinator coordinator = new LaoWangGoalDecisionCoordinator(ACTOR, "TEST");
        AgentGoalPolicy.GoalProposal build = new AgentGoalPolicy.GoalProposal(
                GoalType.BUILD_POSITION, 10, "fixture");
        for (int tick = 0; tick < 2; tick++) {
            LaoWangGoalDecisionCoordinator.Evaluation evaluation = coordinator.evaluate(
                    context(tick, 100, 100_000, 0),
                    view(tick, support(LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED, .8, tick),
                            support(LaoWangBeliefVocabulary.SELLING_PRESSURE_STRENGTHENING, .7, tick)),
                    build, CandidateFeasibility.ELIGIBLE, tactical(tick, TacticalAction.BUY), normalRisk());
            assertEquals(GoalDecisionOperation.NO_GOAL, evaluation.decision().operation());
        }
        LaoWangGoalDecisionCoordinator.Evaluation created = coordinator.evaluate(
                context(2, 100, 100_000, 0),
                view(2, support(LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED, .8, 2),
                        support(LaoWangBeliefVocabulary.SELLING_PRESSURE_STRENGTHENING, .7, 2)),
                build, CandidateFeasibility.ELIGIBLE, tactical(2, TacticalAction.BUY), normalRisk());
        assertEquals(GoalDecisionOperation.CREATE, created.decision().operation());
        assertEquals(3, created.shadowGoal().createdTick());

        AgentGoalPolicy.GoalProposal stillBuild = build;
        for (int tick = 3; tick < 5; tick++) {
            LaoWangGoalDecisionCoordinator.Evaluation evaluation = coordinator.evaluate(
                    context(tick, 100, 100_000, 0),
                    view(tick, support(LaoWangBeliefVocabulary.BREAKOUT_GENUINE, .9, tick)),
                    stillBuild, CandidateFeasibility.ELIGIBLE,
                    tactical(tick, TacticalAction.SELL), normalRisk());
            assertEquals(GoalDecisionOperation.KEEP, evaluation.decision().operation());
        }
        LaoWangGoalDecisionCoordinator.Evaluation invalidated = coordinator.evaluate(
                context(5, 100, 100_000, 0),
                view(5, support(LaoWangBeliefVocabulary.BREAKOUT_GENUINE, .9, 5)),
                stillBuild, CandidateFeasibility.ELIGIBLE,
                tactical(5, TacticalAction.SELL), normalRisk());
        assertEquals(GoalDecisionOperation.INVALIDATE, invalidated.decision().operation());
        assertEquals(0, invalidated.decision().sameTickOppositeGoal() ? 1 : 0);
    }

    @Test
    public void wrongBeliefFixtureIsDeterministicAndDoesNotReadTruth() {
        LaoWangBeliefGoalInterpreter interpreter = new LaoWangBeliefGoalInterpreter();
        BeliefView wrongButPlausible = view(9,
                support(LaoWangBeliefVocabulary.BREAKOUT_GENUINE, .8, 9),
                support(LaoWangBeliefVocabulary.BUYING_PRESSURE_STRENGTHENING, .7, 9));
        GoalEvidenceAssessment first = interpreter.assess(
                wrongButPlausible, GoalType.REDUCE_POSITION, null, 9);
        GoalEvidenceAssessment second = interpreter.assess(
                wrongButPlausible, GoalType.REDUCE_POSITION, null, 9);
        assertEquals(first, second);
        assertTrue(first.createEvidenceEligible());
    }

    @Test
    public void accountAndOpenOrderFeasibilityCannotConjureShadowCandidates() {
        LaoWangGoalShadowRuntime runtime = new LaoWangGoalShadowRuntime(ACTOR, "TEST");
        runtime.applyActiveMode(true);

        LaoWangGoalShadowRuntime.Evaluation noCash = runtime.evaluate(
                contextWithAccount(0, 0, 100_000, 0, 0, 0),
                BeliefView.empty(ACTOR), null, BotDecision.hold("fixture"));
        assertEquals(CandidateFeasibility.NO_CASH_CAPACITY, noCash.candidateFeasibility());
        assertEquals(GoalDecisionOperation.NO_GOAL, noCash.decision().operation());

        LaoWangGoalShadowRuntime.Evaluation noShares = runtime.evaluate(
                contextWithAccount(1, 100_000, 0, 0, 100, 0),
                BeliefView.empty(ACTOR), null, BotDecision.hold("fixture"));
        assertEquals(CandidateFeasibility.NO_SETTLED_SHARES, noShares.candidateFeasibility());
        assertEquals(GoalDecisionOperation.NO_GOAL, noShares.decision().operation());

        LaoWangGoalShadowRuntime.Evaluation openOrder = runtime.evaluate(
                contextWithAccount(2, 100_000, 0, 0, 0, 1),
                BeliefView.empty(ACTOR), null, BotDecision.hold("fixture"));
        assertEquals(CandidateFeasibility.ELIGIBLE, openOrder.candidateFeasibility());
        assertTrue(openOrder.openOrderExecutionAssessment().legacyCandidateWouldObstruct());
        assertFalse(openOrder.openOrderExecutionAssessment().actualRetailExecutionGateBlocked());
        assertEquals(GoalDecisionOperation.NO_GOAL, openOrder.decision().operation());
    }

    @Test
    public void riskPauseFreezesShadowEvidenceAndOnlyResolvedRiskResumes() {
        LaoWangGoalDecisionCoordinator coordinator = new LaoWangGoalDecisionCoordinator(ACTOR, "TEST");
        AgentGoalPolicy.GoalProposal build = new AgentGoalPolicy.GoalProposal(
                GoalType.BUILD_POSITION, 10, "fixture");
        for (int tick = 0; tick < 3; tick++) {
            coordinator.evaluate(context(tick, 100, 100_000, 0),
                    view(tick, support(LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED, .8, tick),
                            support(LaoWangBeliefVocabulary.SELLING_PRESSURE_STRENGTHENING, .7, tick)),
                    build, CandidateFeasibility.ELIGIBLE, tactical(tick, TacticalAction.BUY), normalRisk());
        }
        LaoWangGoalDecisionCoordinator.Evaluation paused = coordinator.evaluate(
                context(3, 100, 100_000, 0),
                view(3, support(LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED, .8, 3)),
                build, CandidateFeasibility.ELIGIBLE, tactical(3, TacticalAction.BUY),
                risk(true, false, false, RiskAssessment.State.DEFENSIVE));
        assertEquals(GoalDecisionOperation.PAUSE, paused.decision().operation());
        int frozenSupportStreak = paused.evidenceState().supportStreak();

        LaoWangGoalDecisionCoordinator.Evaluation recovering = coordinator.evaluate(
                context(4, 100, 100_000, 0),
                view(4, support(LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED, .8, 4)),
                build, CandidateFeasibility.ELIGIBLE, tactical(4, TacticalAction.BUY),
                risk(false, false, false, RiskAssessment.State.RECOVERING));
        assertEquals(GoalDecisionOperation.KEEP, recovering.decision().operation());
        assertEquals(frozenSupportStreak, recovering.evidenceState().supportStreak());

        LaoWangGoalDecisionCoordinator.Evaluation resumed = coordinator.evaluate(
                context(5, 100, 100_000, 0),
                view(5, support(LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED, .8, 5)),
                build, CandidateFeasibility.ELIGIBLE, tactical(5, TacticalAction.BUY),
                risk(false, false, true, RiskAssessment.State.RESOLVED));
        assertEquals(GoalDecisionOperation.RESUME, resumed.decision().operation());
        assertEquals(ShadowGoalState.ACTIVE, resumed.shadowGoal().state());
    }

    private static RiskAssessment normalRisk() {
        return new RiskAssessment(RiskAssessment.State.NORMAL, RiskAssessment.Cause.NONE,
                false, false, true, true, false, 0, 0, 0.0, "NORMAL", null);
    }

    private static RiskAssessment risk(
            boolean active, boolean defensive, boolean resolved, RiskAssessment.State state) {
        return new RiskAssessment(state,
                active ? RiskAssessment.Cause.STOP_DISTANCE : RiskAssessment.Cause.NONE,
                active, defensive, resolved, resolved, false, 0, 0, .02,
                state.name(), null);
    }

    private static TacticalAssessment tactical(int tick, TacticalAction action) {
        return new TacticalAssessment(
                action == TacticalAction.BUY ? StockMainAction.model.strategy.TacticalBias.BULLISH
                        : StockMainAction.model.strategy.TacticalBias.BEARISH,
                true, .8, action, "fixture", tick);
    }

    private static AgentRuntimeContext context(int tick, long shares, long availableCash, int openOrders) {
        return contextWithAccount(tick, availableCash, 0, shares, 0, openOrders);
    }

    private static AgentRuntimeContext contextWithAccount(
            int tick, long availableCash, long frozenCash,
            long availableShares, long frozenShares, int openOrders) {
        MarketSnapshot market = new MarketSnapshot(tick, 10.0, 10.0, 50.0, .1, 0.0,
                9.9, 10.1, 100, 100, availableCash / 100.0, (int) availableShares,
                (availableCash + frozenCash) / 100.0, (int) (availableShares + frozenShares),
                10.0, openOrders,
                0.0, 50.0, 10.0, 100.0, 100, 0.0, "fixture");
        AccountSnapshot account = new AccountSnapshot(
                availableCash, frozenCash, (int) availableShares, (int) frozenShares);
        AgentIdentity identity = new AgentIdentity(ACTOR, "Lao Wang", "RETAIL",
                "RetailInvestor3", "RETAIL_INVESTOR", true, "fixture");
        return AgentRuntimeContext.observation(identity, market, account,
                MarketEventDefinition.Effect.none(), 0, 0);
    }

    private static BeliefView view(int tick, BeliefSnapshot... snapshots) {
        Map<BeliefKey, BeliefSnapshot> values = new HashMap<>();
        for (BeliefSnapshot snapshot : snapshots) values.put(snapshot.key(), snapshot);
        return new BeliefView(ACTOR, tick, values);
    }

    private static BeliefSnapshot support(
            StockMainAction.model.belief.BeliefProposition proposition,
            double confidence, long tick) {
        return snapshot(proposition, BeliefStance.SUPPORT, confidence,
                BeliefLifecycle.ACTIVE, tick);
    }

    private static BeliefSnapshot snapshot(
            StockMainAction.model.belief.BeliefProposition proposition,
            BeliefStance stance, double confidence, BeliefLifecycle lifecycle, long tick) {
        return new BeliefSnapshot(new BeliefKey(BeliefSubject.market(), proposition), stance,
                confidence, lifecycle, 0, tick, -1, EvidenceCategory.PRICE_ACTION, java.util.List.of());
    }
}
