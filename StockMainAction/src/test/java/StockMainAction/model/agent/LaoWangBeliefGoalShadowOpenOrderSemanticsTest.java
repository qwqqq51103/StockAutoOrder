package StockMainAction.model.agent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.belief.BeliefKey;
import StockMainAction.model.belief.BeliefLifecycle;
import StockMainAction.model.belief.BeliefSnapshot;
import StockMainAction.model.belief.BeliefStance;
import StockMainAction.model.belief.BeliefSubject;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.belief.EvidenceCategory;
import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.ObservedOrderStatus;
import StockMainAction.model.belief.ObservedOrderType;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.MarketSnapshot;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

/** Phase2C.5.2 owner/status/layer reconciliation tests. */
public class LaoWangBeliefGoalShadowOpenOrderSemanticsTest {
    private static final String ACTOR = LaoWangRuntime.ACTOR_ID;

    @Test
    public void workingOwnOrderExplainsExecutionPressureButDoesNotSuppressShadowGoal() {
        LaoWangGoalShadowRuntime runtime = new LaoWangGoalShadowRuntime(ACTOR, "TEST");
        runtime.applyActiveMode(true);
        OwnerOpenOrderDiagnostic working = row(ACTOR, "own-1", ObservedOrderSide.BUY,
                ObservedOrderStatus.OPEN, 5);

        LaoWangGoalShadowRuntime.Evaluation last = null;
        for (int tick = 0; tick < 3; tick++) {
            last = runtime.evaluate(context(tick, 0, 1), supportView(tick), null,
                    BotDecision.hold("fixture"), List.of(working));
        }

        assertEquals(LaoWangGoalDecisionCoordinator.CandidateFeasibility.ELIGIBLE,
                last.candidateFeasibility());
        assertTrue(last.openOrderExecutionAssessment().hasWorkingOwnOrders());
        assertTrue(last.openOrderExecutionAssessment().legacyCandidateWouldObstruct());
        assertFalse(last.openOrderExecutionAssessment().actualRetailExecutionGateBlocked());
        assertEquals(GoalDecisionOperation.CREATE, last.decision().operation());
        assertEquals(3, runtime.diagnosticsSnapshot().openOrderReconciliation().obstructionTicks());
        assertEquals(1, runtime.diagnosticsSnapshot().openOrderReconciliation()
                .obstructionEpisodeCount());
        assertEquals(3, runtime.diagnosticsSnapshot().openOrderReconciliation()
                .maxObstructionDuration());
        assertEquals(2, runtime.diagnosticsSnapshot().openOrderReconciliation()
                .noGoalTicksOverlappingObstruction());
    }

    @Test
    public void statusAndOwnerMatrixOnlyCountsWorkingPositiveRemainingRows() {
        for (ObservedOrderStatus status : List.of(
                ObservedOrderStatus.OPEN, ObservedOrderStatus.PARTIALLY_FILLED)) {
            OpenOrderExecutionAssessment assessment = OpenOrderExecutionAssessment.from(
                    context(1, 0, 1), List.of(row(ACTOR, "working-" + status,
                            ObservedOrderSide.BUY, status,
                            status == ObservedOrderStatus.OPEN ? 5 : 2)));
            assertEquals(1, assessment.activeOwnOrderCount());
            assertTrue(assessment.legacyCandidateWouldObstruct());
        }

        for (ObservedOrderStatus status : List.of(
                ObservedOrderStatus.FILLED, ObservedOrderStatus.CANCELLED,
                ObservedOrderStatus.REJECTED)) {
            OpenOrderExecutionAssessment assessment = OpenOrderExecutionAssessment.from(
                    context(1, 0, 1), List.of(row(ACTOR, "terminal-" + status,
                            ObservedOrderSide.SELL, status, status == ObservedOrderStatus.FILLED ? 0 : 3)));
            assertEquals(0, assessment.activeOwnOrderCount());
            assertFalse(assessment.legacyCandidateWouldObstruct());
            assertEquals(1, assessment.terminalRowsObserved());
        }

        OpenOrderExecutionAssessment foreign = OpenOrderExecutionAssessment.from(
                context(1, 0, 0), List.of(row("actor.other", "foreign", ObservedOrderSide.BUY,
                        ObservedOrderStatus.OPEN, 5)));
        assertEquals(0, foreign.activeOwnOrderCount());
        assertEquals(1, foreign.foreignRowsIgnored());
        assertFalse(foreign.legacyCandidateWouldObstruct());

        OpenOrderExecutionAssessment snapshotGate = OpenOrderExecutionAssessment.from(
                context(1, 0, 3), List.of(row(ACTOR, "terminal-gate",
                        ObservedOrderSide.BUY, ObservedOrderStatus.FILLED, 0)));
        assertFalse(snapshotGate.legacyCandidateWouldObstruct());
        assertTrue(snapshotGate.actualRetailExecutionGateBlocked());
    }

    @Test
    public void sideDoesNotInventGoalOrderAttribution() {
        for (ObservedOrderSide side : List.of(ObservedOrderSide.BUY, ObservedOrderSide.SELL)) {
            OwnerOpenOrderDiagnostic row = row(ACTOR, "side-" + side, side,
                    ObservedOrderStatus.PARTIALLY_FILLED, 2);
            OpenOrderExecutionAssessment assessment = OpenOrderExecutionAssessment.from(
                    context(1, 100, 1), List.of(row));
            assertEquals(1, assessment.activeOwnOrderCount());
            assertEquals(side == ObservedOrderSide.BUY ? 1 : 0,
                    assessment.activeBuyOrderCount());
            assertEquals(side == ObservedOrderSide.SELL ? 1 : 0,
                    assessment.activeSellOrderCount());
        }
        // There is intentionally no Goal ID or thesis field in the order
        // assessment: side is execution evidence, not Goal ownership.
    }

    @Test
    public void terminalObservationClosesEpisodeWithoutTerminalObstruction() {
        LaoWangGoalShadowRuntime runtime = new LaoWangGoalShadowRuntime(ACTOR, "TEST");
        runtime.applyActiveMode(true);
        runtime.evaluate(context(0, 0, 1), supportView(0), null,
                BotDecision.hold("fixture"), List.of(row(ACTOR, "terminal-episode",
                        ObservedOrderSide.BUY, ObservedOrderStatus.OPEN, 5)));
        runtime.evaluate(context(1, 0, 1), supportView(1), null,
                BotDecision.hold("fixture"), List.of(row(ACTOR, "terminal-episode",
                        ObservedOrderSide.BUY, ObservedOrderStatus.PARTIALLY_FILLED, 3)));
        runtime.evaluate(context(2, 0, 1), supportView(2), null,
                BotDecision.hold("fixture"), List.of(row(ACTOR, "terminal-episode",
                        ObservedOrderSide.BUY, ObservedOrderStatus.FILLED, 0)));

        OpenOrderReconciliationSnapshot snapshot = runtime.diagnosticsSnapshot()
                .openOrderReconciliation();
        assertEquals(2, snapshot.obstructionTicks());
        assertEquals(1, snapshot.obstructionEpisodeCount());
        assertEquals(1, snapshot.terminalRowsObserved());
        assertEquals(1, snapshot.zeroRemainingRowsObserved());
        assertEquals(0, snapshot.terminalRowsCountedAsObstruction());
        assertEquals(0, snapshot.zeroRemainingRowsCountedAsObstruction());
        assertEquals(OpenOrderEpisodeEndReason.FILLED,
                snapshot.obstructionEpisodes().get(0).endReason());
        assertEquals(2, snapshot.obstructionEpisodes().get(0).duration());
        assertEquals(1, snapshot.obstructionEpisodes().get(0).partialFillEvents());
    }

    private static OwnerOpenOrderDiagnostic row(
            String owner, String id, ObservedOrderSide side,
            ObservedOrderStatus status, int remaining) {
        return new OwnerOpenOrderDiagnostic(owner, id, side, ObservedOrderType.LIMIT,
                10.0, 5, remaining, status);
    }

    private static AgentRuntimeContext context(int tick, long shares, int openOrders) {
        long cash = 100_000;
        MarketSnapshot market = new MarketSnapshot(tick, 10.0, 10.0, 50.0, .1, 0.0,
                9.9, 10.1, 100, 100, cash / 100.0, (int) shares,
                cash / 100.0, (int) shares, shares > 0 ? 10.0 : 0.0, openOrders,
                0.0, 50.0, 10.0, 100.0, 100, 0.0, "fixture");
        AccountSnapshot account = new AccountSnapshot(cash, 0, (int) shares, 0);
        AgentIdentity identity = new AgentIdentity(ACTOR, "Lao Wang", "RETAIL",
                "RetailInvestor3", "RETAIL_INVESTOR", true, "fixture");
        return AgentRuntimeContext.observation(identity, market, account,
                StockMainAction.model.game.MarketEventDefinition.Effect.none(), 0, 0);
    }

    private static BeliefView supportView(int tick) {
        Map<BeliefKey, BeliefSnapshot> values = new HashMap<>();
        values.put(new BeliefKey(BeliefSubject.market(),
                        LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED),
                support(LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED, tick, .8));
        values.put(new BeliefKey(BeliefSubject.market(),
                        LaoWangBeliefVocabulary.SELLING_PRESSURE_STRENGTHENING),
                support(LaoWangBeliefVocabulary.SELLING_PRESSURE_STRENGTHENING, tick, .7));
        return new BeliefView(ACTOR, tick, values);
    }

    private static BeliefSnapshot support(
            StockMainAction.model.belief.BeliefProposition proposition,
            long tick, double confidence) {
        return new BeliefSnapshot(new BeliefKey(BeliefSubject.market(), proposition),
                BeliefStance.SUPPORT, confidence, BeliefLifecycle.ACTIVE,
                0, tick, -1, EvidenceCategory.PRICE_ACTION, List.of());
    }
}
