package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.agent.BlackSharkBeliefRuntimeMode;
import StockMainAction.model.agent.BlackSharkGoalDecisionMutationAudit;
import StockMainAction.model.agent.BlackSharkGoalShadowDiagnosticsSnapshot;
import StockMainAction.model.agent.BlackSharkGoalShadowTrace;
import StockMainAction.model.agent.BlackSharkNoGoalReason;
import StockMainAction.model.agent.GoalDecisionOperation;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.StrategyExecutionResult;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.Test;

/** Phase2D.3 formal Black Shark Goal Shadow characterization matrix. */
public class BlackSharkGoalShadowLongRunTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void formalSeedsAndRequiredLongRunsPassAllShadowSafetyGates() {
        runAndPrint(42L, 1_500);
        runAndPrint(1_001L, 1_500);
        runAndPrint(20_260_911L, 1_500);
        runAndPrint(987_654L, 1_500);
        runAndPrint(987_654L, 5_000);
        runAndPrint(987_654L, 10_000);
    }

    @Test
    public void sameSeedGoalShadowReplayHasExactStableFingerprint() {
        try (StockMarketModel first = new StockMarketModel(42L, CLOCK);
                StockMarketModel second = new StockMarketModel(42L, CLOCK)) {
            first.setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode.GOAL_SHADOW);
            second.setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode.GOAL_SHADOW);
            for (int tick = 0; tick < 1_500; tick++) {
                first.runSimulationTick();
                second.runSimulationTick();
                assertEquals("GOAL_SHADOW replay drift at tick " + tick,
                        replayFingerprint(first), replayFingerprint(second));
            }
            assertEquals(first.getBlackSharkBeliefDiagnostics().currentView().fingerprint(),
                    second.getBlackSharkBeliefDiagnostics().currentView().fingerprint());
            assertEquals(first.getBlackSharkGoalShadowDiagnostics().trace(),
                    second.getBlackSharkGoalShadowDiagnostics().trace());
        }
    }

    private static BlackSharkGoalShadowDiagnosticsSnapshot runAndPrint(long seed, int ticks) {
        try (StockMarketModel model = new StockMarketModel(seed, CLOCK)) {
            model.setBlackSharkBeliefRuntimeMode(BlackSharkBeliefRuntimeMode.GOAL_SHADOW);
            int initialInventory = model.calculateMarketInventory();
            for (int tick = 0; tick < ticks; tick++) {
                model.runSimulationTick();
                assertRuntimeSafety(model, initialInventory);
            }

            BlackSharkGoalShadowDiagnosticsSnapshot diagnostics =
                    model.getBlackSharkGoalShadowDiagnostics();
            assertEquals(ticks, diagnostics.evaluationCount());
            assertEquals(ticks, diagnostics.tacticalEvaluationCount());
            assertEquals(ticks, diagnostics.riskEvaluationCount());
            assertEquals(ticks, model.getBlackSharkBeliefDiagnostics().updateCount());
            assertEquals(0L, diagnostics.duplicateBeliefUpdateCount());
            assertEquals(0L, diagnostics.duplicateShadowGoalEvaluationCount());
            assertEquals(0L, diagnostics.duplicateShadowGoalMutationCount());
            assertEquals(0L, diagnostics.sameTickOppositeGoal());
            assertEquals(0L, diagnostics.antiThrashViolations());
            assertEquals(0L, diagnostics.terminalOnProposal());
            assertTrue(diagnostics.boundedState());

            BlackSharkGoalDecisionMutationAudit.Snapshot audit = diagnostics.mutationAudit();
            assertEquals(ticks, audit.decisionCount());
            assertEquals(0L, audit.totalMismatches());
            assertEquals(diagnostics.createDecisionCount(), audit.pendingCreateCount());
            assertTrue(audit.pendingCreateCount() - audit.actualCreateCount() >= 0);
            assertTrue(audit.pendingCreateCount() - audit.actualCreateCount() <= 1);
            assertEquals(diagnostics.noGoalDecisionCount(), diagnostics.noGoalReasonCounts()
                    .values().stream().mapToLong(Long::longValue).sum());
            assertEquals(diagnostics.orderIntentCount(), diagnostics.acceptedOrderCount()
                    + diagnostics.rejectedOrderCount());

            printRun(seed, ticks, diagnostics, model);
            return diagnostics;
        }
    }

    private static void assertRuntimeSafety(StockMarketModel model, int initialInventory) {
        assertEquals("market inventory must remain conserved", initialInventory,
                model.calculateMarketInventory());
        assertTrue(Double.isFinite(model.getStock().getPrice()));
        assertTrue(model.getStock().getPrice() > 0.0);
        for (StockMarketModel.TraderSnapshot snapshot : model.getTraderSnapshots()) {
            assertTrue("available funds must not be negative for " + snapshot.traderType,
                    snapshot.availableFunds >= 0.0);
            assertTrue("frozen funds must not be negative for " + snapshot.traderType,
                    snapshot.frozenFunds >= 0.0);
            assertTrue("available shares must not be negative for " + snapshot.traderType,
                    snapshot.availableStocks >= 0);
            assertTrue("frozen shares must not be negative for " + snapshot.traderType,
                    snapshot.frozenStocks >= 0);
        }
        assertOpenOrdersSafe(model.getOrderBook().getBuyOrders());
        assertOpenOrdersSafe(model.getOrderBook().getSellOrders());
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

    private static void printRun(
            long seed, int ticks, BlackSharkGoalShadowDiagnosticsSnapshot d,
            StockMarketModel model) {
        System.out.println("PHASE2D3_SHADOW_RUN|seed=" + seed + "|ticks=" + ticks
                + "|create=" + d.createDecisionCount()
                + "|complete=" + d.completedCount()
                + "|invalidate=" + d.invalidateCount()
                + "|pause=" + d.pauseCount()
                + "|resume=" + d.resumeCount()
                + "|noGoal=" + d.noGoalDecisionCount()
                + "|noGoalRatePer1000=" + d.noGoalRatePer1000()
                + "|noGoalReasons=" + noGoalReasons(d.noGoalReasonCounts())
                + "|wait=" + d.waitTicks()
                + "|hold=" + d.holdTicks()
                + "|allowed=" + d.allowedTicks()
                + "|riskPause=" + d.riskPauseTicks()
                + "|riskResume=" + d.riskResumeCount()
                + "|orderIntent=" + d.orderIntentCount()
                + "|accepted=" + d.acceptedOrderCount()
                + "|rejected=" + d.rejectedOrderCount()
                + "|fills=" + d.fillCount()
                + "|goalLifetime=" + d.goalLifetimeP50() + "/" + d.goalLifetimeP95()
                + "/" + d.goalLifetimeMax()
                + "|noGoalEpisode=" + d.noGoalEpisodeP50() + "/" + d.noGoalEpisodeP95()
                + "/" + d.noGoalEpisodeMax()
                + "|opportunity=" + d.rawOpportunityCount() + "/"
                + d.qualifyingOpportunityCount() + "/" + d.feasibleOpportunityCount()
                + "/" + d.opportunityConversionCount()
                + "|churn=" + d.createRatePer1000() + "/" + d.invalidationRatePer1000()
                + "|sameTickOpposite=" + d.sameTickOppositeGoal()
                + "|antiThrash=" + d.antiThrashViolations()
                + "|duplicate=" + d.duplicateBeliefUpdateCount() + "/"
                + d.duplicateShadowGoalEvaluationCount() + "/"
                + d.duplicateShadowGoalMutationCount()
                + "|impactSole=" + d.impactSoleCreate() + "/" + d.impactSoleInvalidate()
                + "|liquiditySole=" + d.liquiditySoleCreate() + "/"
                + d.liquiditySoleInvalidate()
                + "|terminalOnProposal=" + d.terminalOnProposal()
                + "|pauseIntervals=" + d.pauseIntervals().size()
                + "|finalPrice=" + model.getStock().getPrice()
                + "|transactions=" + model.getTransactionHistory().size()
                + "|inventory=" + model.calculateMarketInventory());
    }

    private static String noGoalReasons(Map<BlackSharkNoGoalReason, Long> values) {
        return java.util.Arrays.stream(BlackSharkNoGoalReason.values())
                .map(reason -> reason.name() + ":" + values.getOrDefault(reason, 0L))
                .filter(value -> !value.endsWith(":0"))
                .collect(Collectors.joining(","));
    }

    private static String replayFingerprint(StockMarketModel model) {
        StringBuilder value = new StringBuilder();
        value.append(actualFingerprint(model)).append('|')
                .append(model.getBlackSharkBeliefDiagnostics().currentView().fingerprint())
                .append('|');
        BlackSharkGoalShadowDiagnosticsSnapshot diagnostics =
                model.getBlackSharkGoalShadowDiagnostics();
        if (!diagnostics.trace().isEmpty()) {
            BlackSharkGoalShadowTrace point =
                    diagnostics.trace().get(diagnostics.trace().size() - 1);
            value.append(point.tick()).append('|')
                    .append(point.assessment()).append('|')
                    .append(point.decision()).append('|')
                    .append(point.tacticalAssessment()).append('|')
                    .append(point.riskAssessment()).append('|')
                    .append(point.shadowGoal()).append('|')
                    .append(point.pendingCreate()).append('|')
                    .append(point.mutation()).append('|')
                    .append(point.wouldWait()).append('|')
                    .append(point.wouldHold()).append('|')
                    .append(point.wouldAllow());
        }
        return value.toString();
    }

    private static String actualFingerprint(StockMarketModel model) {
        StringBuilder value = new StringBuilder();
        value.append(model.getTimeStep()).append('|')
                .append(Double.doubleToLongBits(model.getStock().getPrice())).append('|')
                .append(model.calculateMarketInventory()).append('|')
                .append(model.getTransactionHistory().size()).append('|')
                .append(model.getTraderSnapshots().stream()
                        .map(snapshot -> snapshot.traderType + ':' + snapshot.agentId + ':'
                                + Double.doubleToLongBits(snapshot.availableFunds) + ':'
                                + Double.doubleToLongBits(snapshot.frozenFunds) + ':'
                                + snapshot.availableStocks + ':' + snapshot.frozenStocks + ':'
                                + Double.doubleToLongBits(snapshot.totalAssets) + ':'
                                + snapshot.extra)
                        .collect(Collectors.joining(";"))).append('|');
        value.append(orderFingerprint(model.getOrderBook().getBuyOrders())).append('|')
                .append(orderFingerprint(model.getOrderBook().getSellOrders())).append('|')
                .append(model.getTransactionHistory().stream()
                        .map(transaction -> String.valueOf(transaction.getTransactionType()) + ':'
                                + Double.doubleToLongBits(transaction.getPrice()) + ':'
                                + transaction.getVolume() + ':' + transaction.getActualVolume()
                                + ':' + Double.doubleToLongBits(transaction.getAveragePrice())
                                + ':' + transaction.getBuyerName() + ':'
                                + transaction.getSellerName())
                        .collect(Collectors.joining(";")));
        return value.toString();
    }

    private static String orderFingerprint(List<Order> orders) {
        return orders.stream()
                .map(order -> order.getTrader().getTraderType() + ':' + order.getSide() + ':'
                        + order.getOrderType() + ':'
                        + Double.doubleToLongBits(order.getPrice()) + ':'
                        + order.getOriginalVolume() + ':' + order.getVolume() + ':'
                        + order.getStatus())
                .collect(Collectors.joining(","));
    }
}
