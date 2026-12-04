package StockMainAction.model.agent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.LaoWangGoalDecisionCoordinator.CandidateFeasibility;
import StockMainAction.model.agent.policy.AgentGoalPolicy;
import StockMainAction.model.agent.policy.LaoWangGoalPolicyAdapter;
import StockMainAction.model.agent.policy.LaoWangRiskPolicyAdapter;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.belief.ActorObservation;
import StockMainAction.model.belief.BeliefKey;
import StockMainAction.model.belief.BeliefLifecycle;
import StockMainAction.model.belief.BeliefSnapshot;
import StockMainAction.model.belief.BeliefStance;
import StockMainAction.model.belief.BeliefSubject;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.belief.DerivedMarketObservation;
import StockMainAction.model.belief.Evidence;
import StockMainAction.model.belief.EvidenceCategory;
import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.ObservationPhase;
import StockMainAction.model.belief.OwnAccountObservation;
import StockMainAction.model.belief.OwnOrderObservation;
import StockMainAction.model.belief.PublicEventObservation;
import StockMainAction.model.belief.PublicMarketDepthObservation;
import StockMainAction.model.belief.PublicMarketObservation;
import StockMainAction.model.belief.PublicOrderBookObservation;
import StockMainAction.model.belief.PublicTradeFlowObservation;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.model.strategy.TacticalAction;
import StockMainAction.model.strategy.TacticalAssessment;
import StockMainAction.model.strategy.TacticalBias;
import StockMainAction.model.core.OrderType;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

/** Focused Phase 3B.8C checks for Lao Wang's opt-in depth Belief policy. */
public class LaoWangDepthBeliefPolicyV2Test {
    private static final long TICK = 3;

    @Test
    public void v2ExtractsSignedDepthImbalanceAndDoesNotEmitV1Pressure() {
        LaoWangBeliefExtractor extractor = new LaoWangBeliefExtractor();
        List<Evidence> bidEvidence = extractor.extractDepthV2(observation(
                depth(TICK, 200, 100)));
        Evidence bid = pressure(bidEvidence, LaoWangBeliefVocabulary.BID_DEPTH_DOMINANT_V2);
        assertEquals(1.0 / 3.0, bid.strength(), 1e-12);
        assertEquals("order_book.depth5.bid_dominant.v2", bid.provenanceKey());
        assertFalse(has(bidEvidence, LaoWangBeliefVocabulary.BUYING_PRESSURE_STRENGTHENING));
        assertFalse(has(bidEvidence, LaoWangBeliefVocabulary.SELLING_PRESSURE_STRENGTHENING));

        List<Evidence> askEvidence = extractor.extractDepthV2(observation(
                depth(TICK, 100, 200)));
        Evidence ask = pressure(askEvidence, LaoWangBeliefVocabulary.ASK_DEPTH_DOMINANT_V2);
        assertEquals(1.0 / 3.0, ask.strength(), 1e-12);
        assertFalse(has(askEvidence, LaoWangBeliefVocabulary.BUYING_PRESSURE_STRENGTHENING));
        assertFalse(has(askEvidence, LaoWangBeliefVocabulary.SELLING_PRESSURE_STRENGTHENING));
    }

    @Test
    public void v2OmitsPressureWhenDepthIsUnavailableEmptyOrBalanced() {
        LaoWangBeliefExtractor extractor = new LaoWangBeliefExtractor();
        assertNoDepthPressure(extractor.extractDepthV2(observation(
                PublicMarketDepthObservation.unavailable(TICK))));
        assertNoDepthPressure(extractor.extractDepthV2(observation(
                depthWithEmptyBid(TICK))));
        assertNoDepthPressure(extractor.extractDepthV2(observation(
                depth(TICK, 100, 100))));
    }

    @Test
    public void runtimeUsesV2EvidenceAndInterpreterConsumesOnlyV2Corroboration() {
        LaoWangBeliefRuntime runtime = new LaoWangBeliefRuntime(LaoWangRuntime.ACTOR_ID);
        runtime.requestDepthV2Mode();
        runtime.applyModeAtTick(TICK);
        runtime.observePreDecision(observation(depth(TICK, 200, 100)));
        assertEquals(LaoWangPressurePolicy.PRICE_LEVEL_DEPTH_V2, runtime.pressurePolicy());
        assertTrue(runtime.currentView().find(new BeliefKey(BeliefSubject.market(),
                LaoWangBeliefVocabulary.BID_DEPTH_DOMINANT_V2)).isPresent());
        assertFalse(runtime.currentView().find(new BeliefKey(BeliefSubject.market(),
                LaoWangBeliefVocabulary.BUYING_PRESSURE_STRENGTHENING)).isPresent());

        BeliefView evidence = view(TICK,
                support(LaoWangBeliefVocabulary.BREAKOUT_GENUINE, .8),
                support(LaoWangBeliefVocabulary.BID_DEPTH_DOMINANT_V2, .7));
        LaoWangBeliefGoalInterpreter interpreter = new LaoWangBeliefGoalInterpreter();
        assertFalse(interpreter.assess(evidence, GoalType.REDUCE_POSITION, null, (int) TICK)
                .createEvidenceEligible());
        assertTrue(interpreter.assess(evidence, GoalType.REDUCE_POSITION, null, (int) TICK,
                LaoWangPressurePolicy.PRICE_LEVEL_DEPTH_V2).createEvidenceEligible());
    }

    @Test
    public void lowLevelBeliefRuntimeCannotBypassDepthV2SessionGate() {
        LaoWangBeliefRuntime runtime = new LaoWangBeliefRuntime(LaoWangRuntime.ACTOR_ID);
        try {
            runtime.requestMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            throw new AssertionError("V2 must be requested through the owning runtime");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("LaoWangRuntime"));
        }
    }

    @Test
    public void v2EvidenceReachesActualGoalMutationAtTheExistingBoundary() {
        AgentIdentity identity = new AgentIdentity(LaoWangRuntime.ACTOR_ID, "Lao Wang", "RETAIL",
                "RetailInvestor3", "RETAIL_INVESTOR", true, "fixture");
        LaoWangGoalAwareRuntime runtime = new LaoWangGoalAwareRuntime(
                identity, "TEST", new LaoWangGoalPolicyAdapter(), new LaoWangRiskPolicyAdapter());
        runtime.activateFresh();
        AgentGoalPolicy.GoalProposal reduce = new AgentGoalPolicy.GoalProposal(
                GoalType.REDUCE_POSITION, 10, "depth-v2-fixture");
        LaoWangGoalAwareRuntime.Evaluation evaluation = null;

        for (int tick = 0; tick <= 3; tick++) {
            AgentRuntimeContext context = runtimeContext(tick);
            runtime.applyTickBoundary(tick, context.accountSnapshot());
            evaluation = runtime.evaluateGoal(context, view(tick,
                            support(LaoWangBeliefVocabulary.BREAKOUT_GENUINE, .8, tick),
                            support(LaoWangBeliefVocabulary.BID_DEPTH_DOMINANT_V2, .7, tick)),
                    reduce, CandidateFeasibility.ELIGIBLE, tactical(tick), normalRisk(),
                    LaoWangPressurePolicy.PRICE_LEVEL_DEPTH_V2);
            if (tick == 2) {
                assertEquals(GoalDecisionOperation.CREATE, evaluation.decision().operation());
                assertEquals(GoalType.REDUCE_POSITION, evaluation.decision().candidateGoalType());
            }
        }

        assertNotNull(evaluation);
        assertNotNull(evaluation.actualGoal());
        assertEquals(GoalType.REDUCE_POSITION, evaluation.actualGoal().goalType());
        assertEquals(GoalState.ACTIVE, evaluation.actualGoal().state());
    }

    @Test
    public void continuationKeepsPreSettlementEvaluationSeparateFromSettledProgress() {
        AgentIdentity identity = new AgentIdentity(LaoWangRuntime.ACTOR_ID, "Lao Wang", "RETAIL",
                "RetailInvestor3", "RETAIL_INVESTOR", true, "fixture");
        LaoWangGoalAwareRuntime source = new LaoWangGoalAwareRuntime(
                identity, "TEST", new LaoWangGoalPolicyAdapter(), new LaoWangRiskPolicyAdapter());
        source.activateFresh();
        AgentGoalPolicy.GoalProposal reduce = new AgentGoalPolicy.GoalProposal(
                GoalType.REDUCE_POSITION, 10, "depth-v2-settlement-fixture");
        LaoWangGoalAwareRuntime.Evaluation evaluated = null;
        for (int tick = 0; tick <= 3; tick++) {
            AgentRuntimeContext context = runtimeContext(tick);
            source.applyTickBoundary(tick, context.accountSnapshot());
            evaluated = source.evaluateGoal(context, view(tick,
                            support(LaoWangBeliefVocabulary.BREAKOUT_GENUINE, .8, tick),
                            support(LaoWangBeliefVocabulary.BID_DEPTH_DOMINANT_V2, .7, tick)),
                    reduce, CandidateFeasibility.ELIGIBLE, tactical(tick), normalRisk(),
                    LaoWangPressurePolicy.PRICE_LEVEL_DEPTH_V2);
        }

        GoalProgress settled = source.onAfterSettlement(
                new AccountSnapshot(100_000, 0, 90, 0), 3).orElseThrow();
        var captured = source.captureExactContinuationState();
        assertNotEquals(captured.lastEvaluation().progress(), captured.lastProgress());
        assertEquals(settled, captured.lastProgress());

        LaoWangGoalAwareRuntime restored = new LaoWangGoalAwareRuntime(
                identity, "TEST", new LaoWangGoalPolicyAdapter(), new LaoWangRiskPolicyAdapter());
        restored.restoreExactContinuationState(captured);
        var sameTick = restored.evaluateGoal(runtimeContext(3), view(3), reduce,
                CandidateFeasibility.NO_ACCOUNT_CANDIDATE, tactical(3), normalRisk(),
                LaoWangPressurePolicy.ORDER_VOLUME_V1);
        assertEquals(evaluated, sameTick);
        assertEquals(settled, restored.lastProgress().orElseThrow());
    }

    private static Evidence pressure(List<Evidence> evidence,
            StockMainAction.model.belief.BeliefProposition proposition) {
        return evidence.stream()
                .filter(value -> value.target().proposition().equals(proposition))
                .findFirst().orElseThrow();
    }

    private static boolean has(List<Evidence> evidence,
            StockMainAction.model.belief.BeliefProposition proposition) {
        return evidence.stream().anyMatch(
                value -> value.target().proposition().equals(proposition));
    }

    private static void assertNoDepthPressure(List<Evidence> evidence) {
        assertFalse(has(evidence, LaoWangBeliefVocabulary.BID_DEPTH_DOMINANT_V2));
        assertFalse(has(evidence, LaoWangBeliefVocabulary.ASK_DEPTH_DOMINANT_V2));
    }

    private static PublicMarketDepthObservation depth(long tick, long bid, long ask) {
        return new PublicMarketDepthObservation(tick,
                PublicMarketDepthObservation.SideDepth.available(ObservedOrderSide.BUY,
                        List.of(new PublicMarketDepthObservation.Level(10.0, bid))),
                PublicMarketDepthObservation.SideDepth.available(ObservedOrderSide.SELL,
                        List.of(new PublicMarketDepthObservation.Level(10.1, ask))));
    }

    private static PublicMarketDepthObservation depthWithEmptyBid(long tick) {
        return new PublicMarketDepthObservation(tick,
                PublicMarketDepthObservation.SideDepth.available(ObservedOrderSide.BUY, List.of()),
                PublicMarketDepthObservation.SideDepth.available(ObservedOrderSide.SELL,
                        List.of(new PublicMarketDepthObservation.Level(10.1, 100))));
    }

    private static ActorObservation observation(PublicMarketDepthObservation depth) {
        long tick = depth.tick();
        return new ActorObservation(LaoWangRuntime.ACTOR_ID, tick, ObservationPhase.PRE_DECISION,
                new PublicMarketObservation(tick, 10.0, 10.0, 50.0, .05, .3,
                        0, 50, 10, 100, 5, 0, ""),
                new PublicOrderBookObservation(tick, 9.9, 10.1, 120, 30, List.of()),
                new PublicTradeFlowObservation(tick, 5, 0.0),
                new OwnAccountObservation(tick, 100_000, 0, 10, 0),
                new OwnOrderObservation(tick, List.of()), List.of(),
                new PublicEventObservation(tick, "", "NONE", false, ""),
                new DerivedMarketObservation(tick, 0.02, 0.60), depth);
    }

    private static BeliefView view(long tick, BeliefSnapshot... snapshots) {
        Map<BeliefKey, BeliefSnapshot> values = new HashMap<>();
        for (BeliefSnapshot snapshot : snapshots) values.put(snapshot.key(), snapshot);
        return new BeliefView(LaoWangRuntime.ACTOR_ID, tick, values);
    }

    private static BeliefSnapshot support(
            StockMainAction.model.belief.BeliefProposition proposition, double confidence) {
        return support(proposition, confidence, TICK);
    }

    private static BeliefSnapshot support(
            StockMainAction.model.belief.BeliefProposition proposition,
            double confidence, long tick) {
        return new BeliefSnapshot(new BeliefKey(BeliefSubject.market(), proposition),
                BeliefStance.SUPPORT, confidence, BeliefLifecycle.ACTIVE, 0,
                tick, -1, EvidenceCategory.PRICE_ACTION, List.of());
    }

    private static AgentRuntimeContext runtimeContext(int tick) {
        long availableCash = 100_000;
        int settledShares = 100;
        AccountSnapshot account = new AccountSnapshot(availableCash, 0, settledShares, 0);
        MarketSnapshot market = new MarketSnapshot(tick, 10.0, 10.0, 50.0, .1, 0.0,
                9.9, 10.1, 100, 100, availableCash / 100.0, settledShares,
                availableCash / 100.0, settledShares, 10.0, 0,
                0.0, 50.0, 10.0, 100.0, 100, 0.0, "fixture");
        return AgentRuntimeContext.observation(new AgentIdentity(LaoWangRuntime.ACTOR_ID,
                        "Lao Wang", "RETAIL", "RetailInvestor3", "RETAIL_INVESTOR", true, "fixture"),
                market, account, MarketEventDefinition.Effect.none(), 0, 0);
    }

    private static TacticalAssessment tactical(int tick) {
        return new TacticalAssessment(TacticalBias.BEARISH, true, .8, TacticalAction.SELL,
                "fixture", OrderType.LIMIT, .1, 0, tick);
    }

    private static RiskAssessment normalRisk() {
        return new RiskAssessment(RiskAssessment.State.NORMAL, RiskAssessment.Cause.NONE,
                false, false, true, true, false, 0, 0, 0.0, "NORMAL", null);
    }
}
