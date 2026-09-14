package StockMainAction.model;

import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.KevinGoalDiagnosticsSnapshot;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.Transaction;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Explicit Phase 2B.1 fixed-seed validation suite. */
public class KevinGoalLongRunValidationTest {
    private static final long[] REQUIRED_SEEDS = {42L, 1001L, 20260911L, 987654L};

    @Test
    public void kevinGoalPathPassesFour1500TickRuns() throws Exception {
        for (long seed : REQUIRED_SEEDS) {
            RunResult result = run(seed, 1500, true);
            assertHealthyRun(result);
            printRun("ON", result);
        }
    }

    @Test
    public void kevinGoalPathPassesFiveThousandTickRun() throws Exception {
        RunResult result = run(987654L, 5000, true);
        assertHealthyRun(result);
        printRun("ON", result);
    }

    @Test
    public void legacyAndKevinRunsProvideSameSeedNumericComparison() throws Exception {
        RunResult legacy = run(42L, 1500, false);
        RunResult goal = run(42L, 1500, true);
        assertHealthyMarket(legacy);
        assertHealthyRun(goal);
        System.out.println(String.format(Locale.ROOT,
                "KEVIN_COMPARE|seed=%d|ticks=%d|legacyTx=%d|goalTx=%d|legacyVolume=%d|goalVolume=%d"
                        + "|legacyEndPrice=%.4f|goalEndPrice=%.4f|legacyOtherRetailLimitFills=%d"
                        + "|goalOtherRetailLimitFills=%d",
                legacy.seed(), legacy.ticks(), legacy.market().transactions(), goal.market().transactions(),
                legacy.market().volume(), goal.market().volume(), legacy.market().endPrice(),
                goal.market().endPrice(), legacy.market().otherRetailLimitFills(),
                goal.market().otherRetailLimitFills()));
    }

    private static RunResult run(long seed, int ticks, boolean enabled) throws Exception {
        TickClock clock = new TickClock();
        try (StockMarketModel model = new StockMarketModel(seed, clock)) {
            model.setKevinGoalStrategyMigrationEnabled(enabled);
            int initialInventory = model.calculateMarketInventory();
            double initialCash = totalCash(model);
            List<Transaction> pendingTransactions = new ArrayList<>();
            model.addTransactionListener(pendingTransactions::add);

            long maxCyclesInOneTick = 0;
            MarketAccumulator market = new MarketAccumulator(model.getRetailInvestors().get(3));
            for (int tick = 1; tick <= ticks; tick++) {
                long beforeCycles = model.getKevinGoalCoordinator().orElseThrow().decisionCycleCount();
                clock.millis += 1000L;
                model.runSimulationTick();
                long afterCycles = model.getKevinGoalCoordinator().orElseThrow().decisionCycleCount();
                long cyclesThisTick = afterCycles - beforeCycles;
                maxCyclesInOneTick = Math.max(maxCyclesInOneTick, cyclesThisTick);
                assertTrue("Kevin must not run two strategy cycles in one tick", cyclesThisTick <= 1);

                // OrderBook publication and the model's transaction notification are asynchronous.
                SwingUtilities.invokeAndWait(() -> { });
                market.accept(pendingTransactions);
                pendingTransactions.clear();

                assertEquals("Market inventory must remain conserved at tick " + tick,
                        initialInventory, model.calculateMarketInventory());
                assertEquals("Market cash must remain conserved at tick " + tick,
                        initialCash, totalCash(model), 0.01);
                assertAccountsAndOrders(model);

                var history = model.getKevinGoalCoordinator().orElseThrow().goalHistory();
                int currentTick = tick;
                var completedGoalIds = history.stream()
                        .filter(goal -> goal.state() == GoalState.COMPLETED
                                && goal.updatedTick() == currentTick)
                        .map(AgentGoal::goalId)
                        .toList();
                var createdGoalIds = history.stream()
                        .filter(goal -> goal.state() == GoalState.CREATED
                                && goal.createdTick() == currentTick)
                        .map(AgentGoal::goalId)
                        .toList();
                boolean crossGoalCompletionAndCreation = completedGoalIds.stream()
                        .anyMatch(completedId -> createdGoalIds.stream().anyMatch(createdId ->
                                !completedId.equals(createdId)));
                assertFalse("Goal completion must not create Goal B in the same tick: seed=" + seed
                        + ", tick=" + currentTick + ", history=" + history,
                        crossGoalCompletionAndCreation);
            }

            KevinGoalDiagnosticsSnapshot diagnostics = enabled
                    ? model.getKevinGoalDiagnostics()
                    : KevinGoalDiagnosticsSnapshot.empty();
            if (enabled) {
                assertEquals("Diagnostics strategy cycles must match coordinator", 
                        model.getKevinGoalCoordinator().orElseThrow().decisionCycleCount(),
                        diagnostics.strategyCycles());
                assertEquals("Every intent attempt is accepted or rejected", diagnostics.orderAttempts(),
                        diagnostics.submittedOrders() + diagnostics.rejectedOrders());
                assertTrue("Normal directional denominator must include all blocked decisions",
                        diagnostics.normalDirectionalDecisions() >= diagnostics.blockedByGoalDecisions());
                assertEquals("Diagnostics must observe every committed market transaction",
                        market.transactions(), diagnostics.marketTransactions());
                assertEquals("Diagnostics market volume must match committed transactions",
                        market.volume(), diagnostics.marketVolume());
            }
            return new RunResult(seed, ticks, enabled, diagnostics,
                    market.snapshot(model.getStock().getPrice()), maxCyclesInOneTick,
                    initialInventory, initialCash, model.getKevinGoalCoordinator().orElseThrow().goalHistory());
        }
    }

    private static void assertHealthyRun(RunResult result) {
        assertHealthyMarket(result);
        KevinGoalDiagnosticsSnapshot d = result.diagnostics();
        assertTrue("Kevin must create at least one Goal", d.goalsCreated() > 0);
        assertTrue("Kevin strategy must be called in an enabled run", d.strategyCycles() > 0);
        assertTrue("Kevin decision cycles must not exceed ticks", d.strategyCycles() <= result.ticks());
        assertTrue("Kevin decision cycles must not double in a tick", result.maxCyclesInOneTick() <= 1);
        assertTrue("Ending price must be finite and positive", d.endingPrice() > 0.0);
        assertTrue("Ending assets must be finite and non-negative", Double.isFinite(d.endingAssets())
                && d.endingAssets() >= 0.0);
        assertTrue("Peak assets must be finite and non-negative", Double.isFinite(d.peakAssets())
                && d.peakAssets() >= 0.0);
        assertTrue("Drawdown must be bounded", d.maxDrawdown() >= 0.0 && d.maxDrawdown() <= 1.0);
        assertTrue("Goal history must be runtime-bounded by the run length",
                d.goalHistorySize() <= result.ticks() * 2 + 4);
        assertTrue("Goal history must remain bounded for long-running sessions",
                d.goalHistorySize() <= 512);
    }

    private static void assertHealthyMarket(RunResult result) {
        assertTrue("Market must produce transactions", result.market().transactions() > 0);
        assertTrue("Market must produce positive volume", result.market().volume() > 0);
        assertTrue("Market minimum price must be positive", result.market().minPrice() > 0.0);
        assertTrue("Market maximum price must be finite", Double.isFinite(result.market().maxPrice()));
        assertTrue("Market end price must be finite and positive", result.market().endPrice() > 0.0);
    }

    private static void assertAccountsAndOrders(StockMarketModel model) {
        model.getTraderSnapshots().forEach(snapshot -> {
            assertTrue("available cash must not be negative", snapshot.availableFunds >= -0.01);
            assertTrue("frozen cash must not be negative", snapshot.frozenFunds >= -0.01);
            assertTrue("available stocks must not be negative", snapshot.availableStocks >= 0);
            assertTrue("frozen stocks must not be negative", snapshot.frozenStocks >= 0);
        });
        List<Order> orders = new ArrayList<>(model.getOrderBook().getBuyOrders());
        orders.addAll(model.getOrderBook().getSellOrders());
        orders.forEach(order -> {
            assertTrue("open order volume must be positive", order.getVolume() > 0);
            assertTrue("open order price must be finite", Double.isFinite(order.getPrice())
                    && order.getPrice() > 0.0);
        });
    }

    private static double totalCash(StockMarketModel model) {
        return model.getTraderSnapshots().stream()
                .mapToDouble(snapshot -> snapshot.availableFunds + snapshot.frozenFunds)
                .sum();
    }

    private static void printRun(String mode, RunResult result) {
        KevinGoalDiagnosticsSnapshot d = result.diagnostics();
        System.out.println(String.format(Locale.ROOT,
                "KEVIN_RUN|mode=%s|seed=%d|ticks=%d|goals=%d|build=%d|reduce=%d|completed=%d"
                        + "|aborted=%d|paused=%d|resumed=%d|failed=%d|b2r=%d|r2b=%d"
                        + "|maxGoal=%d|avgCompleted=%.2f|decisions=%d|strategy=%d|buy=%d|sell=%d|hold=%d"
                        + "|normalDir=%d|blocked=%d|blockRate=%.4f|allowed=%d|intents=%d|riskOverride=%d|attempts=%d"
                        + "|submitted=%d|rejected=%d|cancelled=%d|immediateFills=%d|partial=%d|submittedTicks=%d|fillTicks=%d"
                        + "|kevinTx=%d|kevinBuyVol=%d|kevinSellVol=%d|marketTx=%d|marketVol=%d"
                        + "|minPrice=%.4f|maxPrice=%.4f|endPrice=%.4f|cash=%.2f|shares=%d|assets=%.2f"
                        + "|peakAssets=%.2f|drawdown=%.4f|maxNoProgress=%d|endNoProgress=%d|dead=%d|stalled=%d"
                        + "|riskPauses=%d|resumes=%d|longestPause=%d|pausedEnd=%s|pauseEndTicks=%d"
                        + "|pauseChecks=%d|pauseResolved=%d|resolvedStillPaused=%d|resolvedToResumeMax=%d"
                        + "|resolvedAtEnd=%s"
                        + "|activeEnd=%s|endGoal=%s|endGoalId=%s|longestGoalId=%s|deadGoalId=%s|stalledGoalId=%s"
                        + "|history=%d|otherRetailLimitFills=%d",
                mode, result.seed(), result.ticks(), d.goalsCreated(), d.buildGoalsCreated(),
                d.reduceGoalsCreated(), d.completedGoals(), d.abortedGoals(), d.pausedGoals(),
                d.resumedGoals(), d.failedGoals(), d.buildToReduceTransitions(),
                d.reduceToBuildTransitions(), d.maxGoalDurationTicks(), d.averageCompletedGoalDurationTicks(),
                d.decisionTicks(), d.strategyCycles(), d.buyDecisions(), d.sellDecisions(), d.holdDecisions(),
                d.normalDirectionalDecisions(), d.blockedByGoalDecisions(), blockRate(d), d.allowedProposals(),
                d.allowedIntents(), d.riskOverrideDecisions(), d.orderAttempts(), d.submittedOrders(),
                d.rejectedOrders(), d.cancelledOrders(), d.immediateFilledOrders(), d.partialFills(),
                d.submittedTicks(), d.fillTicks(),
                d.committedKevinTransactions(), d.kevinBuyVolume(), d.kevinSellVolume(), d.marketTransactions(),
                d.marketVolume(), d.marketMinPrice(), d.marketMaxPrice(), d.endingPrice(),
                d.endingTotalCash(), d.endingShares(), d.endingAssets(), d.peakAssets(), d.maxDrawdown(),
                d.maxActiveNoProgressTicks(), d.activeNoProgressTicksAtEnd(), d.deadGoalWarnings(),
                d.stalledGoalWarnings(), d.riskPauseCount(), d.resumedGoals(), d.longestPausedTicks(),
                d.pausedAtEnd(), d.pausedTicksAtEnd(), d.pauseConditionChecks(), d.pauseResolvedChecks(),
                d.resolvedPauseStillPausedTicks(), d.longestResolvedToResumeTicks(),
                d.pauseConditionResolvedAtEnd(), d.activeGoalAtEnd(), d.endingGoalState(),
                d.endingGoalId(), d.longestGoalId(), d.deadGoalId(), d.stalledGoalId(),
                d.goalHistorySize(), result.market().otherRetailLimitFills()));
        if (d.deadGoalWarnings() > 0 || d.stalledGoalWarnings() > 0) {
            result.goalHistory().stream()
                    .filter(goal -> goal.goalId().equals(d.deadGoalId())
                            || goal.goalId().equals(d.stalledGoalId()))
                    .forEach(goal -> System.out.println("KEVIN_GOAL_TRACE|" + goal));
        }
    }

    private static double blockRate(KevinGoalDiagnosticsSnapshot d) {
        return d.normalDirectionalDecisions() == 0 ? 0.0
                : (double) d.blockedByGoalDecisions() / d.normalDirectionalDecisions();
    }

    private record RunResult(
            long seed,
            int ticks,
            boolean enabled,
            KevinGoalDiagnosticsSnapshot diagnostics,
            MarketSummary market,
            long maxCyclesInOneTick,
            int initialInventory,
            double initialCash,
            List<AgentGoal> goalHistory) { }

    private record MarketSummary(
            long transactions,
            long volume,
            double minPrice,
            double maxPrice,
            double endPrice,
            long otherRetailLimitFills) { }

    private static final class MarketAccumulator {
        private final RetailInvestorAI kevin;
        private long transactions;
        private long volume;
        private double minPrice = Double.NaN;
        private double maxPrice = Double.NaN;
        private long otherRetailLimitFills;

        private MarketAccumulator(RetailInvestorAI kevin) {
            this.kevin = kevin;
        }

        private void accept(List<Transaction> fills) {
            for (Transaction transaction : fills) {
                int tradeVolume = transaction.isMarketOrder()
                        ? transaction.getActualVolume() : transaction.getVolume();
                if (tradeVolume <= 0) continue;
                transactions++;
                volume += tradeVolume;
                minPrice = Double.isNaN(minPrice) ? transaction.getPrice()
                        : Math.min(minPrice, transaction.getPrice());
                maxPrice = Double.isNaN(maxPrice) ? transaction.getPrice()
                        : Math.max(maxPrice, transaction.getPrice());
                if (!transaction.isMarketOrder()
                        && ((transaction.getBuyer() instanceof RetailInvestorAI buyer && buyer != kevin)
                        || (transaction.getSeller() instanceof RetailInvestorAI seller && seller != kevin))) {
                    otherRetailLimitFills++;
                }
            }
        }

        private MarketSummary snapshot(double endPrice) {
            return new MarketSummary(transactions, volume, minPrice, maxPrice,
                    endPrice, otherRetailLimitFills);
        }

        private long transactions() { return transactions; }
        private long volume() { return volume; }
    }

    private static final class TickClock extends Clock {
        private long millis = Instant.parse("2026-01-01T00:00:00Z").toEpochMilli();

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(millis); }
        @Override public long millis() { return millis; }
    }
}
