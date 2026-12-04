package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.BlackSharkBeliefRuntimeMode;
import StockMainAction.model.agent.BlackSharkGoalAwareDiagnosticsSnapshot;
import StockMainAction.model.agent.BlackSharkGoalAwareTrace;
import StockMainAction.model.agent.BlackSharkGoalDecisionCoordinator;
import StockMainAction.model.agent.BlackSharkGoalShadowTestSupport;
import StockMainAction.model.agent.BlackSharkNoGoalReason;
import StockMainAction.model.agent.GoalDecisionOperation;
import StockMainAction.model.agent.GoalDecisionReason;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.TacticalAction;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.Test;

/**
 * Phase2D.4 Black Shark actor-scoped GOAL_AWARE activation gate.
 *
 * <p>The long runs assert lifecycle, boundary, determinism, accounting and
 * matching invariants. They intentionally do not use P&amp;L or exact parity
 * with GOAL_SHADOW as an activation criterion.</p>
 */
public class BlackSharkGoalAwareActivationGateTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void explicitGoalAwareActivationIsActorScopedAndTickBound() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            assertEquals(BlackSharkBeliefRuntimeMode.BELIEF_OFF,
                    model.getBlackSharkBeliefRuntimeMode());
            model.setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode.GOAL_AWARE);
            assertEquals(BlackSharkBeliefRuntimeMode.BELIEF_OFF,
                    model.getBlackSharkBeliefRuntimeMode());
            assertEquals(BlackSharkBeliefRuntimeMode.GOAL_AWARE,
                    model.getBlackSharkBeliefRequestedMode());
            assertEquals(BlackSharkRuntimeMode.LEGACY, model.getBlackSharkRuntimeMode());

            model.runSimulationTick();

            assertEquals(BlackSharkBeliefRuntimeMode.GOAL_AWARE,
                    model.getBlackSharkBeliefRuntimeMode());
            assertEquals(1L, model.getBlackSharkBeliefDiagnostics().updateCount());
            assertTrue(model.getBlackSharkGoalAwareDiagnostics().active());
            assertEquals(1L, model.getBlackSharkGoalAwareDiagnostics().evaluationCount());
            assertEquals(0L, model.getBlackSharkGoalAwareDiagnostics()
                    .duplicateGoalEvaluationCount());
            assertTrue("private Goal state must not enter the formal actor projection",
                    model.getTraderSnapshots().stream()
                            .noneMatch(snapshot -> snapshot.extra.contains("Belief")
                                    || snapshot.extra.contains("Goal")));

            try {
                model.setBlackSharkBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE);
                throw new AssertionError("shared Goal mode must remain rejected");
            } catch (IllegalArgumentException expected) {
                // Actor-local Black Shark enum is the only explicit activation gate.
            }
        }
    }

    @Test
    public void sharedCoordinatorHasDecisionParityForTheSameImmutablePrefix() {
        BlackSharkGoalDecisionCoordinator shadow = new BlackSharkGoalDecisionCoordinator(
                BlackSharkGoalShadowTestSupport.ACTOR_ID,
                BlackSharkGoalShadowTestSupport.SYMBOL);
        BlackSharkGoalDecisionCoordinator aware = new BlackSharkGoalDecisionCoordinator(
                BlackSharkGoalShadowTestSupport.ACTOR_ID,
                BlackSharkGoalShadowTestSupport.SYMBOL);

        for (int tick = 0; tick < 12; tick++) {
            BlackSharkGoalDecisionCoordinator.Evaluation shadowEvaluation = shadow.evaluate(
                    BlackSharkGoalShadowTestSupport.context(tick),
                    BlackSharkGoalShadowTestSupport.unknownView(tick),
                    BlackSharkGoalShadowTestSupport.candidates(tick), null, null,
                    BlackSharkGoalShadowTestSupport.neutralTactical(tick),
                    BlackSharkGoalShadowTestSupport.normalRisk());
            BlackSharkGoalDecisionCoordinator.Evaluation awareEvaluation = aware.evaluate(
                    BlackSharkGoalShadowTestSupport.context(tick),
                    BlackSharkGoalShadowTestSupport.unknownView(tick),
                    BlackSharkGoalShadowTestSupport.candidates(tick), null, null,
                    BlackSharkGoalShadowTestSupport.neutralTactical(tick),
                    BlackSharkGoalShadowTestSupport.normalRisk());
            assertEquals("same immutable prefix must produce the same GoalDecision",
                    shadowEvaluation.decision(), awareEvaluation.decision());
        }
    }

    @Test
    public void awarePathPreservesSingleOwnerAndProductionBoundaries() {
        RunResult result = runAware(987_654L, 1_500, true);
        BlackSharkGoalAwareDiagnosticsSnapshot diagnostics = result.diagnostics();

        assertEquals(1_500L, diagnostics.evaluationCount());
        assertEquals(1_500L, diagnostics.tacticalEvaluationCount());
        assertEquals(1_500L, diagnostics.riskEvaluationCount());
        assertEquals(0L, diagnostics.duplicateBeliefUpdateCount());
        assertEquals(0L, diagnostics.duplicateGoalEvaluationCount());
        assertEquals(0L, diagnostics.duplicateGoalMutationCount());
        assertEquals(0L, diagnostics.duplicateTacticalEvaluationCount());
        assertEquals(0L, diagnostics.duplicateRiskEvaluationCount());
        assertEquals(0L, diagnostics.decisionMutationMismatches());
        assertEquals(0L, diagnostics.mutationAudit().totalMismatches());
        assertEquals(0L, diagnostics.sameTickOppositeGoal());
        assertEquals(0L, diagnostics.antiThrashViolations());
        assertEquals(0L, diagnostics.terminalOnProposal());
        assertEquals(diagnostics.noGoalDecisions(), diagnostics.noGoalReasonCounts()
                .values().stream().mapToLong(Long::longValue).sum());
        assertEquals(diagnostics.orderIntentCount(), diagnostics.acceptedOrders()
                + diagnostics.rejectedOrders());
        assertTrue("the activated path must eventually own a real Goal",
                diagnostics.actualCreateMutations() > 0);
        assertEquals(result.initialInventory(), result.finalInventory());
        assertTrue(diagnostics.boundedState());
        assertEquals(result.ticks(), result.beliefUpdates());
        assertTraceSemantics(diagnostics);
    }

    @Test
    public void createDecisionActivatesOneTickLaterAndCannotExecuteSameTick() {
        try (StockMarketModel model = new StockMarketModel(987_654L, CLOCK)) {
            model.setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode.GOAL_AWARE);
            long previousCreateDecisions = 0;
            long previousActualCreates = 0;
            int proposalTick = -1;
            int activationTick = -1;
            for (int i = 0; i < 5_000; i++) {
                model.runSimulationTick();
                BlackSharkGoalAwareDiagnosticsSnapshot d =
                        model.getBlackSharkGoalAwareDiagnostics();
                if (proposalTick < 0 && d.createDecisions() > previousCreateDecisions) {
                    proposalTick = model.getTimeStep();
                    BlackSharkGoalAwareTrace point = lastTrace(d);
                    assertEquals(GoalDecisionOperation.CREATE, point.decision().operation());
                    assertEquals(BlackSharkGoalAwareTrace.class, point.getClass());
                    assertTrue("CREATE is only a proposal at T", point.actualGoal() == null);
                    assertTrue("CREATE T must not submit a Goal-driven intent",
                            point.executionProposal().intents().isEmpty());
                }
                if (activationTick < 0 && d.actualCreateMutations() > previousActualCreates) {
                    activationTick = model.getTimeStep();
                    AgentGoal goal = d.currentGoal();
                    assertNotNull(goal);
                    assertEquals(activationTick, goal.createdTick());
                    assertEquals(activationTick, goal.activatedTick());
                }
                previousCreateDecisions = d.createDecisions();
                previousActualCreates = d.actualCreateMutations();
                if (proposalTick >= 0 && activationTick >= 0) break;
            }
            assertTrue("frozen evidence must eventually propose a Goal", proposalTick >= 0);
            assertEquals(proposalTick + 1, activationTick);
        }
    }

    @Test
    public void rollbackHandsLiveGoalBackAtTickBoundaryAndClearsPrivateCognition() {
        try (StockMarketModel model = new StockMarketModel(987_654L, CLOCK)) {
            // Candidate mode is the already-existing Phase2B owner used after
            // rollback; GOAL_AWARE itself remains an actor-scoped belief gate.
            model.setBlackSharkRuntimeMode(BlackSharkRuntimeMode.CANDIDATE);
            model.setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode.GOAL_AWARE);
            AgentGoal liveGoal = null;
            for (int i = 0; i < 5_000; i++) {
                model.runSimulationTick();
                AgentGoal candidate = model.getBlackSharkGoalAwareDiagnostics().currentGoal();
                if (candidate != null && !candidate.isTerminal()) {
                    liveGoal = candidate;
                    break;
                }
            }
            assertNotNull("rollback fixture needs a live activated Goal", liveGoal);
            String goalId = liveGoal.goalId();
            int boundary = model.getTimeStep() + 1;
            BlackSharkRuntime runtime = model.getBlackSharkRuntimeForVerification();

            model.setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode.GOAL_SHADOW);
            assertEquals(BlackSharkBeliefRuntimeMode.GOAL_AWARE,
                    model.getBlackSharkBeliefRuntimeMode());
            model.runSimulationTick();

            assertEquals(BlackSharkBeliefRuntimeMode.GOAL_SHADOW,
                    model.getBlackSharkBeliefRuntimeMode());
            AgentGoal handedOff = runtime.runtime().currentGoal().orElse(null);
            assertNotNull("rollback must not silently delete a live Goal", handedOff);
            assertEquals(goalId, handedOff.goalId());
            assertTrue(model.getTimeStep() >= boundary);
            assertFalse(model.getBlackSharkGoalAwareDiagnostics().active());
            assertTrue(model.getBlackSharkGoalShadowDiagnostics().active());

            model.setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode.OBSERVE_ONLY);
            model.runSimulationTick();
            assertEquals(BlackSharkBeliefRuntimeMode.OBSERVE_ONLY,
                    model.getBlackSharkBeliefRuntimeMode());
            assertFalse(model.getBlackSharkGoalShadowDiagnostics().active());
            assertEquals(0L, model.getBlackSharkGoalShadowDiagnostics().evaluationCount());

            model.setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode.BELIEF_OFF);
            model.runSimulationTick();
            assertEquals(BlackSharkBeliefRuntimeMode.BELIEF_OFF,
                    model.getBlackSharkBeliefRuntimeMode());
            assertEquals(0L, model.getBlackSharkBeliefDiagnostics().updateCount());
            assertTrue(model.getBlackSharkBeliefDiagnostics().currentView()
                    .snapshots().isEmpty());
            assertEquals(goalId, runtime.runtime().currentGoal()
                    .map(AgentGoal::goalId).orElse(goalId));
        }
    }

    @Test
    public void reentryStartsCleanWithoutStaleBeliefAutoCreate() {
        try (StockMarketModel model = new StockMarketModel(987_654L, CLOCK)) {
            model.setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode.GOAL_AWARE);
            AgentGoal liveGoal = null;
            for (int i = 0; i < 5_000; i++) {
                model.runSimulationTick();
                AgentGoal candidate = model.getBlackSharkGoalAwareDiagnostics().currentGoal();
                if (candidate != null && !candidate.isTerminal()) {
                    liveGoal = candidate;
                    break;
                }
            }
            assertNotNull("re-entry fixture needs a live Goal", liveGoal);
            String goalId = liveGoal.goalId();
            assertTrue(model.getBlackSharkBeliefDiagnostics().updateCount() > 0);

            model.setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode.BELIEF_OFF);
            model.runSimulationTick();
            assertEquals(BlackSharkBeliefRuntimeMode.BELIEF_OFF,
                    model.getBlackSharkBeliefRuntimeMode());
            assertEquals(0L, model.getBlackSharkBeliefDiagnostics().updateCount());
            assertTrue(model.getBlackSharkBeliefDiagnostics().currentView()
                    .snapshots().isEmpty());
            assertFalse(model.getBlackSharkGoalAwareDiagnostics().active());

            model.setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode.GOAL_AWARE);
            model.runSimulationTick();
            BlackSharkGoalAwareDiagnosticsSnapshot reentry =
                    model.getBlackSharkGoalAwareDiagnostics();
            assertEquals(BlackSharkBeliefRuntimeMode.GOAL_AWARE,
                    model.getBlackSharkBeliefRuntimeMode());
            assertEquals(1L, model.getBlackSharkBeliefDiagnostics().updateCount());
            assertEquals(1L, reentry.evaluationCount());
            assertEquals(0L, reentry.createDecisions());
            assertEquals(goalId, reentry.currentGoal().goalId());
        }
    }

    @Test
    public void formalFrozenActivationMatrixAndDeterministicReplayPass() {
        long[] seeds = {42L, 1_001L, 20_260_911L, 987_654L};
        RunResult[] formal = new RunResult[seeds.length];
        for (int i = 0; i < seeds.length; i++) {
            formal[i] = runAware(seeds[i], 1_500, false);
            assertFormalRun(formal[i]);
            printRun(formal[i]);
        }
        RunResult soak = runAware(987_654L, 5_000, false);
        RunResult stability = runAware(987_654L, 10_000, false);
        assertFormalRun(soak);
        assertFormalRun(stability);
        printRun(soak);
        printRun(stability);

        RunResult replay = runAware(42L, 1_500, false);
        assertEquals("same-seed GOAL_AWARE replay must be exact",
                formal[0].fingerprint(), replay.fingerprint());
        assertEquals(formal[0].diagnostics().evaluationCount(),
                replay.diagnostics().evaluationCount());
        assertEquals(formal[0].diagnostics().createDecisions(),
                replay.diagnostics().createDecisions());
        assertEquals(formal[0].diagnostics().invalidateDecisions(),
                replay.diagnostics().invalidateDecisions());
        System.out.println("PHASE2D4_DETERMINISM|seed=42|ticks=1500|PASS");
    }

    private static void assertFormalRun(RunResult result) {
        BlackSharkGoalAwareDiagnosticsSnapshot d = result.diagnostics();
        assertEquals(result.ticks(), d.evaluationCount());
        assertEquals(result.ticks(), d.tacticalEvaluationCount());
        assertEquals(result.ticks(), d.riskEvaluationCount());
        assertTrue("institutional source may be skipped only by its existing cadence gate",
                result.sourceEvaluations() <= result.ticks());
        assertEquals(result.ticks(), result.beliefUpdates());
        assertEquals(0L, d.duplicateBeliefUpdateCount());
        assertEquals(0L, d.duplicateGoalEvaluationCount());
        assertEquals(0L, d.duplicateGoalMutationCount());
        assertEquals(0L, d.duplicateTacticalEvaluationCount());
        assertEquals(0L, d.duplicateRiskEvaluationCount());
        assertEquals(0L, d.decisionMutationMismatches());
        assertEquals(0L, d.mutationAudit().totalMismatches());
        assertEquals(d.noGoalDecisions(), d.noGoalReasonCounts().values()
                .stream().mapToLong(Long::longValue).sum());
        assertEquals(d.orderIntentCount(), d.acceptedOrders() + d.rejectedOrders());
        assertEquals(d.actualInvalidateMutations(), d.actualAbortedMutations());
        assertEquals(0L, d.actualFailedMutations());
        assertEquals(0L, d.sameTickOppositeGoal());
        assertEquals(0L, d.antiThrashViolations());
        assertEquals(0L, d.terminalOnProposal());
        assertEquals(result.initialInventory(), result.finalInventory());
        assertTrue(d.boundedState());
        assertTrue(d.trace().size() <= 128);
        assertTrue(d.goalLifetimes().size() <= 256);
        assertTrue(d.goalLifetimesByType().values().stream()
                .allMatch(values -> values.size() <= 256));
        assertTrue(d.noGoalDurations().size() <= 256);
        for (Order order : result.lastOrders()) {
            assertTrue(order.getOriginalVolume() > 0);
            assertTrue(order.getVolume() > 0);
            assertTrue(order.getVolume() <= order.getOriginalVolume());
            assertTrue(order.getStatus() == OrderStatus.NEW
                    || order.getStatus() == OrderStatus.OPEN
                    || order.getStatus() == OrderStatus.PARTIALLY_FILLED);
        }
        assertTraceSemantics(d);
    }

    private static void assertTraceSemantics(BlackSharkGoalAwareDiagnosticsSnapshot d) {
        for (BlackSharkGoalAwareTrace trace : d.trace()) {
            ExecutionProposal proposal = trace.executionProposal();
            if (proposal.disposition() == ExecutionProposal.Disposition.WAIT) {
                assertNotNull(trace.actualGoal());
                assertEquals(GoalState.ACTIVE, trace.actualGoal().state());
                assertTrue(trace.tacticalAssessment().actionable());
                assertTrue(isOpposite(trace.actualGoal().goalType(),
                        trace.tacticalAssessment().sourceAction()));
            } else if (proposal.disposition() == ExecutionProposal.Disposition.HOLD) {
                assertTrue(proposal.intents().isEmpty());
            } else if (proposal.disposition() == ExecutionProposal.Disposition.ALLOWED) {
                assertFalse(proposal.intents().isEmpty());
            } else if (proposal.disposition() == ExecutionProposal.Disposition.RISK_OVERRIDE) {
                assertEquals(StockMainAction.model.strategy.ExecutionStyle.DEFENSIVE,
                        proposal.style());
            }
            if (trace.decision().reason() == GoalDecisionReason.COMPLETED) {
                assertEquals(GoalDecisionOperation.KEEP, trace.decision().operation());
                assertNotNull(trace.actualGoal());
                assertEquals(GoalState.COMPLETED, trace.actualGoal().state());
            }
            if (trace.decision().operation() == GoalDecisionOperation.CREATE) {
                assertEquals("CREATE T must only schedule an actual Goal",
                        StockMainAction.model.agent.BlackSharkActualGoalMutationAdapter.MutationKind
                                .CREATE_SCHEDULED,
                        trace.mutation().kind());
                assertTrue(trace.executionProposal().intents().isEmpty());
            }
        }
    }

    private static boolean isOpposite(GoalType goalType, TacticalAction action) {
        return goalType == GoalType.BUILD_POSITION && action == TacticalAction.SELL
                || goalType == GoalType.REDUCE_POSITION && action == TacticalAction.BUY;
    }

    private static RunResult runAware(long seed, int ticks, boolean assertEveryTick) {
        try (StockMarketModel model = new StockMarketModel(seed, CLOCK)) {
            model.setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode.GOAL_AWARE);
            int initialInventory = model.calculateMarketInventory();
            for (int i = 0; i < ticks; i++) {
                double previousPrice = model.getStock().getPrice();
                String previousLastTransactionId = lastTransactionId(model);
                model.runSimulationTick();
                if (Double.doubleToLongBits(previousPrice)
                        != Double.doubleToLongBits(model.getStock().getPrice())) {
                    assertTrue("price may change only when the OrderBook commits a fill: tick="
                                    + model.getTimeStep() + " previousPrice=" + previousPrice
                                    + " currentPrice=" + model.getStock().getPrice()
                                    + " previousLastTransactionId=" + previousLastTransactionId
                                    + " currentTransactions="
                                    + model.getTransactionHistory().size(),
                            !java.util.Objects.equals(previousLastTransactionId,
                                    lastTransactionId(model)));
                }
                if (assertEveryTick) assertSafety(model, initialInventory);
            }
            BlackSharkGoalAwareDiagnosticsSnapshot diagnostics =
                    model.getBlackSharkGoalAwareDiagnostics();
            assertEquals(BlackSharkBeliefRuntimeMode.GOAL_AWARE,
                    model.getBlackSharkBeliefRuntimeMode());
            return new RunResult(seed, ticks, initialInventory,
                    model.calculateMarketInventory(), model.getTransactionHistory().size(),
                    model.getBlackSharkBeliefDiagnostics().updateCount(),
                    model.getBlackSharkRuntimeDiagnostics().sourceEvaluations(),
                    model.getBlackSharkRuntimeDiagnostics().gateBlocks(),
                    model.getStock().getPrice(),
                    canonicalState(model), diagnostics, lastOrders(model));
        }
    }

    private static void assertSafety(StockMarketModel model, int initialInventory) {
        assertEquals("market inventory must remain conserved", initialInventory,
                model.calculateMarketInventory());
        assertTrue(Double.isFinite(model.getStock().getPrice()));
        assertTrue(model.getStock().getPrice() > 0.0);
        model.getRetailInvestors().forEach(investor -> assertAccountNonNegative(
                investor.getAccount().snapshot().availableCashCents(),
                investor.getAccount().snapshot().frozenCashCents(),
                investor.getAccount().snapshot().availableStocks(),
                investor.getAccount().snapshot().frozenStocks()));
        model.getInstitutionalInvestors().forEach(investor -> assertAccountNonNegative(
                investor.getAccount().snapshot().availableCashCents(),
                investor.getAccount().snapshot().frozenCashCents(),
                investor.getAccount().snapshot().availableStocks(),
                investor.getAccount().snapshot().frozenStocks()));
        assertOpenOrdersSafe(lastOrders(model));
    }

    private static void assertAccountNonNegative(
            long availableCash, long frozenCash, int availableShares, int frozenShares) {
        assertTrue(availableCash >= 0);
        assertTrue(frozenCash >= 0);
        assertTrue(availableShares >= 0);
        assertTrue(frozenShares >= 0);
    }

    private static void assertOpenOrdersSafe(List<Order> orders) {
        for (Order order : orders) {
            assertTrue(order.getOriginalVolume() > 0);
            assertTrue(order.getVolume() > 0);
            assertTrue(order.getVolume() <= order.getOriginalVolume());
            assertTrue(order.getStatus() == OrderStatus.NEW
                    || order.getStatus() == OrderStatus.OPEN
                    || order.getStatus() == OrderStatus.PARTIALLY_FILLED);
        }
    }

    private static BlackSharkGoalAwareTrace lastTrace(
            BlackSharkGoalAwareDiagnosticsSnapshot diagnostics) {
        assertFalse("GOAL_AWARE must record the decision trace", diagnostics.trace().isEmpty());
        return diagnostics.trace().get(diagnostics.trace().size() - 1);
    }

    private static List<Order> lastOrders(StockMarketModel model) {
        ArrayList<Order> result = new ArrayList<>();
        result.addAll(model.getOrderBook().getBuyOrders());
        result.addAll(model.getOrderBook().getSellOrders());
        return result;
    }

    private static String lastTransactionId(StockMarketModel model) {
        List<StockMainAction.model.core.Transaction> history = model.getTransactionHistory();
        return history.isEmpty() ? null : history.get(history.size() - 1).getId();
    }

    private static void printRun(RunResult result) {
        BlackSharkGoalAwareDiagnosticsSnapshot d = result.diagnostics();
        System.out.println("PHASE2D4_GOAL_AWARE_RUN|seed=" + result.seed()
                + "|ticks=" + result.ticks()
                + "|create=" + d.createDecisions()
                + "|actualCreate=" + d.actualCreateMutations()
                + "|complete=" + d.actualCompleteMutations()
                + "|invalidate=" + d.invalidateDecisions()
                + "|actualInvalidate=" + d.actualInvalidateMutations()
                + "|pause=" + d.pauseDecisions()
                + "|resume=" + d.resumeDecisions()
                + "|noGoal=" + d.noGoalDecisions()
                + "|noGoalRatePer1000=" + d.noGoalRatePer1000()
                + "|noGoalReasons=" + noGoalReasons(d.noGoalReasonCounts())
                + "|wait=" + d.waitDecisions()
                + "|hold=" + d.holdDecisions()
                + "|allowed=" + d.allowedDecisions()
                + "|riskOverride=" + d.riskOverrideDecisions()
                + "|orderIntent=" + d.orderIntentCount()
                + "|accepted=" + d.acceptedOrders()
                + "|rejected=" + d.rejectedOrders()
                + "|fills=" + d.fills()
                + "|goalLifetime=" + d.goalLifetimeP50() + "/" + d.goalLifetimeP95()
                + "/" + d.goalLifetimeMax()
                + "|goalLifetimeByType=" + lifetimeByType(d)
                + "|noGoalEpisode=" + d.noGoalEpisodeP50() + "/" + d.noGoalEpisodeP95()
                + "/" + d.noGoalEpisodeMax()
                + "|opportunityMetrics=" + d.rawEvidenceTicks() + "/"
                + d.qualifyingEvidenceTicks() + "/" + d.feasibleCandidateTicks() + "/"
                + d.createEligibleTicks() + "/" + d.actualCreateMutations()
                + "|sourceEvaluations=" + result.sourceEvaluations()
                + "|cadenceGateBlocks=" + result.cadenceGateBlocks()
                + "|churn=" + d.createRatePer1000() + "/" + d.invalidationRatePer1000()
                + "/" + d.directionReversalRatePer1000()
                + "|sameTickOpposite=" + d.sameTickOppositeGoal()
                + "|antiThrash=" + d.antiThrashViolations()
                + "|terminalOnProposal=" + d.terminalOnProposal()
                + "|duplicate=" + d.duplicateBeliefUpdateCount() + "/"
                + d.duplicateTacticalEvaluationCount() + "/"
                + d.duplicateRiskEvaluationCount() + "/"
                + d.duplicateGoalEvaluationCount() + "/"
                + d.duplicateGoalMutationCount()
                + "|tx=" + result.transactions()
                + "|finalPrice=" + result.finalPrice()
                + "|inventory=" + result.finalInventory());
    }

    private static String noGoalReasons(Map<BlackSharkNoGoalReason, Long> values) {
        return java.util.Arrays.stream(BlackSharkNoGoalReason.values())
                .map(reason -> reason.name() + ":" + values.getOrDefault(reason, 0L))
                .filter(value -> !value.endsWith(":0"))
                .collect(Collectors.joining(","));
    }

    private static String lifetimeByType(BlackSharkGoalAwareDiagnosticsSnapshot d) {
        return java.util.Arrays.stream(GoalType.values())
                .map(type -> type.name() + "=" + d.goalLifetimes(type).size() + "/"
                        + d.goalLifetimeP50(type) + "/" + d.goalLifetimeP95(type)
                        + "/" + d.goalLifetimeMax(type))
                .collect(Collectors.joining(","));
    }

    private static String canonicalState(StockMarketModel model) {
        StringBuilder value = new StringBuilder()
                .append(model.getTimeStep()).append('|')
                .append(Double.doubleToLongBits(model.getStock().getPrice())).append('|')
                .append(model.getTransactionHistory().size()).append('|')
                .append(model.calculateMarketInventory()).append('|');
        model.getTraderSnapshots().forEach(snapshot -> value
                .append(snapshot.traderType).append(':').append(snapshot.agentId).append(':')
                .append(Double.doubleToLongBits(snapshot.availableFunds)).append(':')
                .append(Double.doubleToLongBits(snapshot.frozenFunds)).append(':')
                .append(snapshot.availableStocks).append(':').append(snapshot.frozenStocks).append(':')
                .append(Double.doubleToLongBits(snapshot.totalAssets)).append(':')
                .append(snapshot.extra).append(';'));
        value.append('|').append(orderFingerprint(model.getOrderBook().getBuyOrders())).append('|')
                .append(orderFingerprint(model.getOrderBook().getSellOrders())).append('|')
                .append(model.getTransactionHistory().stream()
                        .map(transaction -> String.valueOf(transaction.getTransactionType()) + ':'
                                + Double.doubleToLongBits(transaction.getPrice()) + ':'
                                + transaction.getVolume() + ':' + transaction.getActualVolume()
                                + ':' + Double.doubleToLongBits(transaction.getAveragePrice())
                                + ':' + transaction.getBuyerName() + ':'
                                + transaction.getSellerName())
                        .collect(Collectors.joining(";"))).append('|');
        value.append(model.getBlackSharkBeliefDiagnostics().currentView().fingerprint()).append('|');
        BlackSharkGoalAwareDiagnosticsSnapshot d = model.getBlackSharkGoalAwareDiagnostics();
        value.append(d.operationCounts()).append('|').append(d.noGoalReasonCounts()).append('|')
                .append(d.currentGoal()).append('|').append(d.lastTerminalGoal()).append('|')
                .append(d.mutationAudit()).append('|').append(d.trace());
        return value.toString();
    }

    private static String orderFingerprint(List<Order> orders) {
        return orders.stream().sorted(Comparator
                        .comparing((Order order) -> order.getTrader().getTraderType())
                        .thenComparing(order -> order.getSide().name())
                        .thenComparing(order -> order.getOrderType().name())
                        .thenComparingDouble(Order::getPrice)
                        .thenComparingInt(Order::getVolume))
                .map(order -> order.getTrader().getTraderType() + ':' + order.getSide() + ':'
                        + order.getOrderType() + ':' + Double.doubleToLongBits(order.getPrice()) + ':'
                        + order.getOriginalVolume() + ':' + order.getVolume() + ':'
                        + order.getStatus())
                .collect(Collectors.joining(","));
    }

    private record RunResult(
            long seed,
            int ticks,
            int initialInventory,
            int finalInventory,
            int transactions,
            long beliefUpdates,
            long sourceEvaluations,
            long cadenceGateBlocks,
            double finalPrice,
            String fingerprint,
            BlackSharkGoalAwareDiagnosticsSnapshot diagnostics,
            List<Order> lastOrders) {
    }
}
