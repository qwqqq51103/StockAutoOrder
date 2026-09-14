package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalDecisionOperation;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.LaoWangGoalAwareDiagnosticsSnapshot;
import StockMainAction.model.agent.LaoWangRuntime;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.TacticalAction;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

/**
 * Phase2C.6 actor-scoped production activation gate for Lao Wang.
 *
 * <p>The formal long-run matrix is intentionally kept in this test so the
 * activation report is backed by reproducible Maven evidence.  It measures
 * bounded/coherent behavior and invariants; it does not use P&amp;L as a gate.</p>
 */
public class LaoWangGoalAwareActivationGateTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-12T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void explicitGoalAwareActivationIsActorScopedAndTickBound() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            assertEquals(BeliefRuntimeMode.BELIEF_OFF,
                    model.getLaoWangBeliefRuntimeMode());
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE);
            assertEquals(BeliefRuntimeMode.BELIEF_OFF,
                    model.getLaoWangBeliefRuntimeMode());
            assertEquals(BeliefRuntimeMode.GOAL_AWARE,
                    model.getLaoWangBeliefRequestedMode());

            model.runSimulationTick();

            assertEquals(BeliefRuntimeMode.GOAL_AWARE,
                    model.getLaoWangBeliefRuntimeMode());
            assertTrue(model.getLaoWangBeliefDiagnostics().updateCount() == 1);
            assertTrue(model.getLaoWangGoalAwareDiagnostics().active());
            assertTrue(model.getLaoWangGoalAwareDiagnostics().evaluationCount() == 1);
            assertEquals(0L, model.getLaoWangGoalAwareDiagnostics()
                    .duplicateGoalEvaluationCount());
        }
    }

    @Test
    public void awarePathPreservesSingleOwnerAndProductionBoundaries() {
        RunResult result = runAware(42L, 1_500, true);
        LaoWangGoalAwareDiagnosticsSnapshot diagnostics = result.diagnostics();

        assertEquals(1_500L, diagnostics.evaluationCount());
        assertEquals(1_500L, diagnostics.tacticalEvaluationCount());
        assertEquals(1_500L, diagnostics.riskEvaluationCount());
        assertEquals(0L, diagnostics.duplicateGoalEvaluationCount());
        assertEquals(0L, diagnostics.duplicateTacticalEvaluationCount());
        assertEquals(0L, diagnostics.duplicateRiskEvaluationCount());
        assertEquals(0L, diagnostics.duplicateGoalMutationCount());
        assertEquals(0L, diagnostics.decisionMutationMismatches());
        assertEquals(0L, diagnostics.sameTickOppositeGoal());
        assertEquals(0L, diagnostics.antiThrashViolations());
        assertEquals(0L, diagnostics.mutationAudit().totalMismatches());
        assertTrue("a real Goal decision must eventually become real",
                diagnostics.actualCreateMutations() > 0);
        assertTrue("the production path must observe the source exactly once",
                result.sourceEvaluations() == 1_500L);
        assertTrue("the aware run must produce a bounded lifecycle trace",
                diagnostics.trace().size() <= 128);
        assertTrue("GOAL_AWARE must retain the one-account identity",
                result.initialInventory() == result.finalInventory());
    }

    @Test
    public void createDecisionActivatesOneTickLaterAndCannotExecuteSameTick() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE);
            long previousCreateDecisions = 0;
            long previousActualCreates = 0;
            int proposalTick = -1;
            int activationTick = -1;
            for (int i = 0; i < 1_500; i++) {
                model.runSimulationTick();
                LaoWangGoalAwareDiagnosticsSnapshot d =
                        model.getLaoWangGoalAwareDiagnostics();
                if (proposalTick < 0 && d.createDecisions() > previousCreateDecisions) {
                    int candidateProposalTick = model.getTimeStep();
                    proposalTick = candidateProposalTick;
                    assertTrue(d.trace().stream()
                            .anyMatch(trace -> trace.tick() == candidateProposalTick
                                    && trace.decision().operation() == GoalDecisionOperation.CREATE
                                    && trace.actualGoal() == null));
                }
                if (activationTick < 0 && d.actualCreateMutations() > previousActualCreates) {
                    activationTick = model.getTimeStep();
                    AgentGoal goal = model.getLaoWangRuntime().actualGoal().orElse(null);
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
    public void rollbackHandsLiveGoalBackAtTickBoundaryWithoutDeletion() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE);
            AgentGoal liveGoal = null;
            for (int i = 0; i < 1_500; i++) {
                model.runSimulationTick();
                liveGoal = model.getLaoWangRuntime().actualGoal().orElse(null);
                if (liveGoal != null && !liveGoal.isTerminal()) break;
            }
            assertNotNull("the rollback fixture needs a live actual Goal", liveGoal);
            String goalId = liveGoal.goalId();
            int boundary = model.getTimeStep() + 1;

            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_SHADOW);
            assertEquals(BeliefRuntimeMode.GOAL_AWARE,
                    model.getLaoWangBeliefRuntimeMode());
            model.runSimulationTick();

            assertEquals(BeliefRuntimeMode.GOAL_SHADOW,
                    model.getLaoWangBeliefRuntimeMode());
            AgentGoal handedOff = model.getLaoWangRuntime().actualGoal().orElse(null);
            assertNotNull("rollback must not silently delete the live Goal", handedOff);
            assertEquals(goalId, handedOff.goalId());
            assertTrue("mode transition must occur at the requested tick boundary",
                    model.getTimeStep() >= boundary);

            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.OBSERVE_ONLY);
            model.runSimulationTick();
            assertEquals(BeliefRuntimeMode.OBSERVE_ONLY,
                    model.getLaoWangBeliefRuntimeMode());

            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.BELIEF_OFF);
            model.runSimulationTick();
            assertEquals(BeliefRuntimeMode.BELIEF_OFF,
                    model.getLaoWangBeliefRuntimeMode());
            assertEquals(0L, model.getLaoWangBeliefDiagnostics().updateCount());
            assertEquals(BeliefRuntimeMode.BELIEF_OFF,
                    model.getLaoWangBeliefRequestedMode());

            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE);
            model.runSimulationTick();
            assertEquals(BeliefRuntimeMode.GOAL_AWARE,
                    model.getLaoWangBeliefRuntimeMode());
            assertEquals(1L, model.getLaoWangBeliefDiagnostics().updateCount());
            assertEquals(0L, model.getLaoWangGoalAwareDiagnostics().createDecisions());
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
        System.out.println("PHASE2C6_DETERMINISM|seed=42|ticks=1500|PASS");
    }

    private static void assertFormalRun(RunResult result) {
        LaoWangGoalAwareDiagnosticsSnapshot d = result.diagnostics();
        assertEquals(result.ticks(), d.evaluationCount());
        assertEquals(result.ticks(), d.tacticalEvaluationCount());
        assertEquals(result.ticks(), d.riskEvaluationCount());
        assertEquals(0L, d.duplicateGoalEvaluationCount());
        assertEquals(0L, d.duplicateTacticalEvaluationCount());
        assertEquals(0L, d.duplicateRiskEvaluationCount());
        assertEquals(0L, d.duplicateGoalMutationCount());
        assertEquals(0L, d.decisionMutationMismatches());
        assertEquals(0L, d.mutationAudit().totalMismatches());
        assertEquals("every V1 invalidation is an explicit typed ABORTED state",
                d.actualInvalidateMutations(), d.actualAbortedMutations());
        assertEquals("GOAL_AWARE V1 has no implicit FAILED transition",
                0L, d.actualFailedMutations());
        assertEquals(0L, d.sameTickOppositeGoal());
        assertEquals(0L, d.antiThrashViolations());
        assertEquals(result.initialInventory(), result.finalInventory());
        assertEquals(result.ticks(), result.sourceEvaluations());
        assertTrue(d.actualCreateMutations() >= 0);
        assertTrue(d.trace().size() <= 128);
        assertTrue(d.goalLifetimes().size() <= 256);
        assertTrue(d.noGoalDurations().size() <= 256);
        for (Order order : result.lastOrders()) {
            assertTrue(order.getVolume() > 0);
            assertTrue(order.getStatus() == OrderStatus.NEW
                    || order.getStatus() == OrderStatus.OPEN
                    || order.getStatus() == OrderStatus.PARTIALLY_FILLED);
        }
        assertTraceSemantics(d);
    }

    private static void assertTraceSemantics(LaoWangGoalAwareDiagnosticsSnapshot d) {
        for (var trace : d.trace()) {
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
        }
    }

    private static boolean isOpposite(GoalType goalType, TacticalAction action) {
        return goalType == GoalType.BUILD_POSITION && action == TacticalAction.SELL
                || goalType == GoalType.REDUCE_POSITION && action == TacticalAction.BUY;
    }

    private static RunResult runAware(long seed, int ticks, boolean assertEveryTick) {
        try (StockMarketModel model = new StockMarketModel(seed, CLOCK)) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE);
            int initialInventory = model.calculateMarketInventory();
            double previousPrice = model.getStock().getPrice();
            int previousTransactions = model.getTransactionHistory().size();
            StringBuilder fingerprint = new StringBuilder();
            for (int i = 0; i < ticks; i++) {
                model.runSimulationTick();
                if (assertEveryTick) assertSafety(model, initialInventory,
                        previousPrice, previousTransactions);
                double currentPrice = model.getStock().getPrice();
                int currentTransactions = model.getTransactionHistory().size();
                previousPrice = currentPrice;
                previousTransactions = currentTransactions;
                fingerprint.append(canonicalState(model)).append('\n');
            }
            LaoWangGoalAwareDiagnosticsSnapshot diagnostics =
                    model.getLaoWangGoalAwareDiagnostics();
            assertEquals(BeliefRuntimeMode.GOAL_AWARE,
                    model.getLaoWangBeliefRuntimeMode());
            return new RunResult(seed, ticks, initialInventory,
                    model.calculateMarketInventory(), model.getTransactionHistory().size(),
                    model.getLaoWangRuntime().tacticalPolicy().sourceEvaluationCount(),
                    fingerprint.toString(), diagnostics, lastOrders(model));
        }
    }

    private static void assertSafety(
            StockMarketModel model, int initialInventory,
            double previousPrice, int previousTransactions) {
        assertEquals(initialInventory, model.calculateMarketInventory());
        assertTrue(model.getStock().getPrice() > 0.0);
        assertTrue(Double.isFinite(model.getStock().getPrice()));
        assertTrue(model.getTransactionHistory().size() >= previousTransactions);
        model.getRetailInvestors().forEach(investor -> {
            var snapshot = investor.getAccount().snapshot();
            assertTrue(snapshot.availableCashCents() >= 0);
            assertTrue(snapshot.frozenCashCents() >= 0);
            assertTrue(snapshot.availableStocks() >= 0);
            assertTrue(snapshot.frozenStocks() >= 0);
        });
        model.getInstitutionalInvestors().forEach(investor -> {
            var snapshot = investor.getAccount().snapshot();
            assertTrue(snapshot.availableCashCents() >= 0);
            assertTrue(snapshot.frozenCashCents() >= 0);
            assertTrue(snapshot.availableStocks() >= 0);
            assertTrue(snapshot.frozenStocks() >= 0);
        });
        var mainForce = model.getMainForce().getAccount().snapshot();
        assertTrue(mainForce.availableCashCents() >= 0);
        assertTrue(mainForce.frozenCashCents() >= 0);
        assertTrue(mainForce.availableStocks() >= 0);
        assertTrue(mainForce.frozenStocks() >= 0);
        for (Order order : lastOrders(model)) {
            assertTrue(order.getVolume() > 0);
            assertTrue(order.getStatus() == OrderStatus.NEW
                    || order.getStatus() == OrderStatus.OPEN
                    || order.getStatus() == OrderStatus.PARTIALLY_FILLED);
        }
    }

    private static java.util.List<Order> lastOrders(StockMarketModel model) {
        java.util.ArrayList<Order> result = new java.util.ArrayList<>();
        result.addAll(model.getOrderBook().getBuyOrders());
        result.addAll(model.getOrderBook().getSellOrders());
        return result;
    }

    private static void printRun(RunResult result) {
        LaoWangGoalAwareDiagnosticsSnapshot d = result.diagnostics();
        System.out.println("PHASE2C6_AWARE_RUN|seed=" + result.seed()
                + "|ticks=" + result.ticks()
                + "|ops=" + d.operationCounts()
                + "|create=" + d.createDecisions()
                + "|actualCreate=" + d.actualCreateMutations()
                + "|complete=" + d.actualCompleteMutations()
                + "|invalidate=" + d.invalidateDecisions()
                + "|actualInvalidate=" + d.actualInvalidateMutations()
                + "|pause=" + d.pauseDecisions()
                + "|actualPause=" + d.actualPauseMutations()
                + "|resume=" + d.resumeDecisions()
                + "|actualResume=" + d.actualResumeMutations()
                + "|wait=" + d.waitDecisions()
                + "|hold=" + d.holdDecisions()
                + "|allowed=" + d.allowedDecisions()
                + "|riskOverride=" + d.riskOverrideDecisions()
                + "|intents=" + d.orderIntentCount()
                + "|accepted=" + d.acceptedOrders()
                + "|rejected=" + d.rejectedOrders()
                + "|fills=" + d.fills()
                + "|lifetimeP50=" + percentile(d.goalLifetimes(), .50)
                + "|lifetimeP95=" + percentile(d.goalLifetimes(), .95)
                + "|lifetimeMax=" + max(d.goalLifetimes())
                + "|noGoalOpen=" + d.openNoGoalDuration()
                + "|noGoalP50=" + percentile(d.noGoalDurations(), .50)
                + "|noGoalP95=" + percentile(d.noGoalDurations(), .95)
                + "|noGoalMax=" + max(d.noGoalDurations())
                + "|pauseIntervals=" + d.pauseIntervals().size()
                + "|sameTickOpposite=" + d.sameTickOppositeGoal()
                + "|antiThrash=" + d.antiThrashViolations()
                + "|duplicates=" + (d.duplicateGoalEvaluationCount()
                + d.duplicateTacticalEvaluationCount() + d.duplicateRiskEvaluationCount()
                + d.duplicateGoalMutationCount())
                + "|tx=" + result.transactions()
                + "|inventory=" + result.finalInventory());
    }

    private static int percentile(java.util.List<Integer> values, double quantile) {
        if (values == null || values.isEmpty()) return 0;
        java.util.ArrayList<Integer> sorted = new java.util.ArrayList<>(values);
        sorted.sort(Integer::compareTo);
        int index = (int) Math.ceil(quantile * sorted.size()) - 1;
        return sorted.get(Math.max(0, Math.min(sorted.size() - 1, index)));
    }

    private static int max(java.util.List<Integer> values) {
        return values == null || values.isEmpty() ? 0
                : values.stream().mapToInt(Integer::intValue).max().orElse(0);
    }

    private static String canonicalState(StockMarketModel model) {
        StringBuilder value = new StringBuilder()
                .append(model.getTimeStep()).append('|')
                .append(Double.doubleToLongBits(model.getStock().getPrice())).append('|')
                .append(model.getTransactionHistory().size()).append('|')
                .append(model.calculateMarketInventory()).append('|');
        model.getRetailInvestors().forEach(investor ->
                value.append(investor.getAccount().snapshot()).append(';'));
        model.getInstitutionalInvestors().forEach(investor ->
                value.append(investor.getAccount().snapshot()).append(';'));
        value.append(model.getMainForce().getAccount().snapshot()).append('|');
        lastOrders(model).stream()
                .sorted(java.util.Comparator
                        .comparing((Order order) -> order.getTrader().getDisplayName())
                        .thenComparing(order -> order.getSide().name())
                        .thenComparing(order -> order.getOrderType().name())
                        .thenComparingDouble(Order::getPrice)
                        .thenComparingInt(Order::getVolume))
                .forEach(order -> value.append(order.getTrader().getDisplayName())
                        .append(':').append(order.getSide()).append(':')
                        .append(order.getOrderType()).append(':').append(order.getPrice())
                        .append(':').append(order.getVolume()).append(':')
                        .append(order.getStatus()).append(';'));
        return value.toString();
    }

    private record RunResult(
            long seed,
            int ticks,
            int initialInventory,
            int finalInventory,
            int transactions,
            long sourceEvaluations,
            String fingerprint,
            LaoWangGoalAwareDiagnosticsSnapshot diagnostics,
            java.util.List<Order> lastOrders) { }
}
