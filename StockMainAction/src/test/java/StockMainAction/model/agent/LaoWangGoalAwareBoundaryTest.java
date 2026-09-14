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
import StockMainAction.model.core.OrderType;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.model.strategy.TacticalAction;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;

/** Pure boundary tests for the Phase2C.6 shared-decision/actual-mutation seam. */
public class LaoWangGoalAwareBoundaryTest {
    private static final String ACTOR = LaoWangRuntime.ACTOR_ID;
    private static final String SYMBOL = "TEST";

    @Test
    public void shadowAndAwareUseOneDecisionEngineForTheSameImmutablePrefix() {
        LaoWangGoalDecisionCoordinator shadow = new LaoWangGoalDecisionCoordinator(ACTOR, SYMBOL);
        LaoWangGoalDecisionCoordinator aware = new LaoWangGoalDecisionCoordinator(ACTOR, SYMBOL);
        AgentGoalPolicy.GoalProposal candidate = new AgentGoalPolicy.GoalProposal(
                GoalType.BUILD_POSITION, 10, "fixture");

        for (int tick = 0; tick < 2; tick++) {
            var shadowEvaluation = shadow.evaluate(
                    context(tick, 0, 100_000), evidence(tick), candidate,
                    CandidateFeasibility.ELIGIBLE, tactical(tick, TacticalAction.BUY), normalRisk());
            var awareEvaluation = aware.evaluate(
                    context(tick, 0, 100_000), evidence(tick), candidate,
                    CandidateFeasibility.ELIGIBLE, tactical(tick, TacticalAction.BUY), normalRisk());
            assertEquals("same immutable prefix must produce the same GoalDecision",
                    shadowEvaluation.decision(), awareEvaluation.decision());
            assertEquals(shadowEvaluation.shadowGoal(), awareEvaluation.shadowGoal());
        }
        var shadowCreate = shadow.evaluate(
                context(2, 0, 100_000), evidence(2), candidate,
                CandidateFeasibility.ELIGIBLE, tactical(2, TacticalAction.BUY), normalRisk());
        var awareCreate = aware.evaluate(
                context(2, 0, 100_000), evidence(2), candidate,
                CandidateFeasibility.ELIGIBLE, tactical(2, TacticalAction.BUY), normalRisk());
        assertEquals(shadowCreate.decision(), awareCreate.decision());
        assertEquals(GoalDecisionOperation.CREATE, awareCreate.decision().operation());
    }

    @Test
    public void actualMutationAdapterSchedulesCreateAndActivatesAtTPlus1() {
        LaoWangGoalDecisionCoordinator coordinator =
                new LaoWangGoalDecisionCoordinator(ACTOR, SYMBOL);
        AgentGoalPolicy.GoalProposal candidate = new AgentGoalPolicy.GoalProposal(
                GoalType.BUILD_POSITION, 10, "fixture");
        LaoWangGoalDecisionCoordinator.Evaluation decision = null;
        for (int tick = 0; tick < 2; tick++) {
            decision = coordinator.evaluate(
                    context(tick, 0, 100_000), evidence(tick), candidate,
                    CandidateFeasibility.ELIGIBLE, tactical(tick, TacticalAction.BUY), normalRisk());
        }
        decision = coordinator.evaluate(
                context(2, 0, 100_000), evidence(2), candidate,
                CandidateFeasibility.ELIGIBLE, tactical(2, TacticalAction.BUY), normalRisk());
        assertEquals(GoalDecisionOperation.CREATE, decision.decision().operation());

        LaoWangActualGoalMutationAdapter adapter =
                new LaoWangActualGoalMutationAdapter(ACTOR);
        var scheduled = adapter.apply(decision.decision(), decision.shadowGoal(),
                null, null, 1, 2);
        assertEquals(LaoWangActualGoalMutationAdapter.MutationKind.CREATE_SCHEDULED,
                scheduled.kind());
        assertEquals(2, scheduled.pendingCreate().proposalTick());
        assertEquals(3, scheduled.pendingCreate().activationTick());
        assertTrue(scheduled.actualGoal() == null);

        var activated = adapter.activatePending(scheduled.pendingCreate(), 3);
        assertEquals(LaoWangActualGoalMutationAdapter.MutationKind.CREATED, activated.kind());
        assertNotNull(activated.actualGoal());
        assertEquals(GoalState.ACTIVE, activated.actualGoal().state());
        assertEquals(3, activated.actualGoal().createdTick());
        assertEquals(3, activated.actualGoal().activatedTick());
        assertEquals(1, activated.actualGoal().targetDeltaShares() > 0 ? 1 : 0);
    }

    @Test
    public void completionIsAppliedBeforeContradictoryEvidenceAndNeverReinvalidated() {
        LaoWangGoalDecisionCoordinator coordinator =
                new LaoWangGoalDecisionCoordinator(ACTOR, SYMBOL);
        AgentGoalPolicy.GoalProposal candidate = new AgentGoalPolicy.GoalProposal(
                GoalType.BUILD_POSITION, 10, "fixture");
        for (int tick = 0; tick < 3; tick++) {
            coordinator.evaluate(
                    context(tick, 0, 100_000), evidence(tick), candidate,
                    CandidateFeasibility.ELIGIBLE, tactical(tick, TacticalAction.BUY), normalRisk());
        }
        var completed = coordinator.evaluate(
                context(3, 10, 100_000), contradictoryEvidence(3), candidate,
                CandidateFeasibility.ELIGIBLE, tactical(3, TacticalAction.SELL), normalRisk());
        assertEquals(GoalDecisionOperation.KEEP, completed.decision().operation());
        assertEquals(GoalDecisionReason.COMPLETED, completed.decision().reason());
        assertEquals(ShadowGoalState.COMPLETED, completed.shadowGoal().state());
    }

    @Test
    public void executionSourceCannotImportBeliefDomain() throws Exception {
        java.nio.file.Path source = java.nio.file.Path.of(
                "src/main/java/StockMainAction/model/strategy");
        try (var paths = java.nio.file.Files.walk(source)) {
            assertFalse(paths.filter(path -> path.toString().endsWith(".java"))
                    .flatMap(path -> {
                        try {
                            return java.nio.file.Files.readAllLines(path).stream();
                        } catch (java.io.IOException exception) {
                            throw new java.io.UncheckedIOException(exception);
                        }
                    })
                    .anyMatch(line -> line.contains("model.belief")
                            || line.contains("BeliefView")
                            || line.contains("BeliefSnapshot")
                            || line.contains("BeliefKey")));
        }
    }

    private static RiskAssessment normalRisk() {
        return new RiskAssessment(RiskAssessment.State.NORMAL, RiskAssessment.Cause.NONE,
                false, false, true, true, false, 0, 0, 0.0, "NORMAL", null);
    }

    private static TacticalAssessment tactical(int tick, TacticalAction action) {
        return new TacticalAssessment(
                action == TacticalAction.BUY
                        ? StockMainAction.model.strategy.TacticalBias.BULLISH
                        : StockMainAction.model.strategy.TacticalBias.BEARISH,
                true, .8, action, "fixture", OrderType.LIMIT, .1, 0, tick);
    }

    private static AgentRuntimeContext context(int tick, long shares, long availableCash) {
        MarketSnapshot market = new MarketSnapshot(tick, 10.0, 10.0, 50.0, .1, 0.0,
                9.9, 10.1, 100, 100, availableCash / 100.0, (int) shares,
                availableCash / 100.0, (int) shares, 10.0, 0,
                0.0, 50.0, 10.0, 100.0, 100, 0.0, "fixture");
        AccountSnapshot account = new AccountSnapshot(
                availableCash, 0, (int) shares, 0);
        AgentIdentity identity = new AgentIdentity(ACTOR, "Lao Wang", "RETAIL",
                "RetailInvestor3", "RETAIL_INVESTOR", true, "fixture");
        return AgentRuntimeContext.observation(identity, market, account,
                MarketEventDefinition.Effect.none(), 0, 0);
    }

    private static BeliefView evidence(int tick) {
        return view(tick,
                support(LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED, .8, tick),
                support(LaoWangBeliefVocabulary.SELLING_PRESSURE_STRENGTHENING, .7, tick));
    }

    private static BeliefView contradictoryEvidence(int tick) {
        return view(tick,
                support(LaoWangBeliefVocabulary.BREAKOUT_GENUINE, .9, tick));
    }

    private static BeliefView view(int tick, BeliefSnapshot... snapshots) {
        Map<BeliefKey, BeliefSnapshot> values = new HashMap<>();
        for (BeliefSnapshot snapshot : snapshots) values.put(snapshot.key(), snapshot);
        return new BeliefView(ACTOR, tick, values);
    }

    private static BeliefSnapshot support(
            StockMainAction.model.belief.BeliefProposition proposition,
            double confidence, long tick) {
        return new BeliefSnapshot(new BeliefKey(BeliefSubject.market(), proposition),
                BeliefStance.SUPPORT, confidence, BeliefLifecycle.ACTIVE, 0,
                tick, -1, EvidenceCategory.PRICE_ACTION, java.util.List.of());
    }
}
