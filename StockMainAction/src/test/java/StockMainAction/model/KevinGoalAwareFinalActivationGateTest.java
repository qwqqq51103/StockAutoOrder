package StockMainAction.model;

import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.KevinActionabilityTrace;
import StockMainAction.model.agent.KevinAcceptedOrderTrace;
import StockMainAction.model.agent.KevinCadencePolicy;
import StockMainAction.model.agent.KevinCadenceProfile;
import StockMainAction.model.agent.KevinCadenceTrace;
import StockMainAction.model.agent.KevinGoalCoordinator;
import StockMainAction.model.agent.KevinGoalDiagnosticsSnapshot;
import StockMainAction.model.agent.KevinGoalStrategyMode;
import StockMainAction.model.agent.KevinReentryAttributionTrace;
import StockMainAction.model.agent.KevinReentryDelayCause;
import StockMainAction.model.agent.KevinRiskTrace;
import StockMainAction.model.agent.NamedAgentAdapter;
import StockMainAction.model.agent.RiskPauseInterval;
import StockMainAction.model.bot.RetailActivityConfig;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.core.Trader;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.TacticalBias;
import StockMainAction.model.user.UserAccount;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Phase 2B.3.3 Kevin-only final activation gate.
 *
 * <p>This test is deliberately a validation harness. It does not change the
 * product default, does not tune a cadence value, and does not activate the
 * candidate. Every run constructs a fresh {@link StockMarketModel}.</p>
 */
public final class KevinGoalAwareFinalActivationGateTest {
    private static final long[] FORMAL_SEEDS = {42L, 1001L, 20260911L, 987654L};
    private static final int FORMAL_TICKS = 1_500;
    private static final int SOAK_TICKS = 5_000;
    private static final int LONG_RUN_TICKS = 10_000;
    private static final int KEVIN_INDEX = 3;
    private static final int MAX_GOAL_HISTORY = 512;
    private static final int MAX_PAUSE_INTERVALS = 512;
    private static final int MAX_DECISION_TRACES = 10_000;
    private static final int MAX_RISK_TRACES = 10_000;
    private static final int MAX_ACTIONABILITY_TRACES = 10_000;
    private static final int MAX_CADENCE_TRACES = 10_000;
    private static final int MAX_REENTRY_TRACES = 10_000;
    private static final int MAX_ACCEPTED_ORDER_TRACES = 4_096;

    private enum Variant {
        B0(false, 0),
        V6(true, 6),
        V4(true, 4),
        V2(true, 2);

        private final boolean candidate;
        private final int interval;

        Variant(boolean candidate, int interval) {
            this.candidate = candidate;
            this.interval = interval;
        }

        private KevinCadenceProfile profile() {
            return candidate
                    ? KevinCadenceProfile.experimentalCandidate(interval)
                    : KevinCadenceProfile.disabled();
        }
    }

    private enum RepeatClass {
        CONTINUATION_VALID,
        REQUOTE_VALID,
        PARTIAL_EXECUTION_CONTINUATION,
        NEW_MARKET_CONTEXT,
        REDUNDANT_REPEAT,
        UNKNOWN
    }

    @Test
    public void finalActivationGateProducesMatrixDeterminismAndBoundedEvidence() throws Exception {
        EnumMap<Variant, List<RunResult>> formal = new EnumMap<>(Variant.class);
        EnumMap<Variant, RunResult> soak = new EnumMap<>(Variant.class);
        EnumMap<Variant, RunResult> longRuns = new EnumMap<>(Variant.class);

        for (Variant variant : List.of(Variant.V2, Variant.V4)) {
            List<RunResult> formalRuns = new ArrayList<>();
            for (long seed : FORMAL_SEEDS) {
                RunResult result = run(seed, FORMAL_TICKS, variant);
                assertGateCorrectness(result);
                formalRuns.add(result);
                printRun("FORMAL", result);
            }
            formal.put(variant, List.copyOf(formalRuns));

            RunResult soakRun = run(987654L, SOAK_TICKS, variant);
            assertGateCorrectness(soakRun);
            soak.put(variant, soakRun);
            printRun("SOAK", soakRun);

            RunResult longRun = run(987654L, LONG_RUN_TICKS, variant);
            assertGateCorrectness(longRun);
            assertLongRunStability(longRun);
            longRuns.put(variant, longRun);
            printRun("LONG", longRun);
            printCheckpoints(longRun);
        }

        DeterminismResult d1 = compareDeterminism(
                formal.get(Variant.V2).get(0), run(42L, FORMAL_TICKS, Variant.V2));
        DeterminismResult d2 = compareDeterminism(
                formal.get(Variant.V4).get(0), run(42L, FORMAL_TICKS, Variant.V4));
        DeterminismResult d3 = compareDeterminism(
                soak.get(Variant.V2), run(987654L, SOAK_TICKS, Variant.V2));
        assertTrue("V2 seed42 determinism failed: " + d1, d1.pass());
        assertTrue("V4 seed42 determinism failed: " + d2, d2.pass());
        assertTrue("V2 seed987654 soak determinism failed: " + d3, d3.pass());
        System.out.println("PHASE2B33_DETERMINISM|V2_42x1500=" + d1.pass()
                + "|V4_42x1500=" + d2.pass()
                + "|V2_987654x5000=" + d3.pass()
                + "|transaction/state/lifecycle/ending="
                + (d1.pass() && d2.pass() && d3.pass()));

        assertRollbackModesRemainAvailable();
        printMatrix(formal, soak, longRuns);
        printFinalDecision(formal, soak, longRuns);
    }

    private static RunResult run(long seed, int ticks, Variant variant) throws Exception {
        TickClock clock = new TickClock();
        try (StockMarketModel model = new StockMarketModel(seed, clock)) {
            String defaultMode = model.getKevinGoalStrategyMode().name();
            model.setKevinGoalStrategyMode(KevinGoalStrategyMode.PHASE2B2_GOAL_AWARE);
            model.setKevinCadenceProfile(variant.profile());

            RetailInvestorAI kevin = model.getRetailInvestors().get(KEVIN_INDEX);
            IdentityShape identity = identityShape(model);
            List<TransactionObservation> transactions = new ArrayList<>();
            List<String> stateSequence = new ArrayList<>();
            List<GoalProgressObservation> progress = new ArrayList<>();
            Map<String, Long> previousProgressByGoal = new HashMap<>();
            List<String> violations = new ArrayList<>();
            Map<Integer, GrowthPoint> checkpoints = new LinkedHashMap<>();
            List<Transaction> pendingTransactions = new ArrayList<>();
            model.addTransactionListener(pendingTransactions::add);
            int initialInventory = model.calculateMarketInventory();
            double initialCash = totalCash(model);
            double initialPrice = model.getStock().getPrice();
            double previousPrice = initialPrice;
            long maxCyclesInOneTick = 0;

            checkIdentity(model, kevin, identity, violations, 0);
            for (int tick = 1; tick <= ticks; tick++) {
                KevinGoalCoordinator coordinator = model.getKevinGoalCoordinator().orElseThrow();
                long beforeCycles = coordinator.decisionCycleCount();
                clock.millis += 1_000L;
                model.runSimulationTick();
                SwingUtilities.invokeAndWait(() -> { });
                long cyclesThisTick = coordinator.decisionCycleCount() - beforeCycles;
                maxCyclesInOneTick = Math.max(maxCyclesInOneTick, cyclesThisTick);
                if (cyclesThisTick > 1) {
                    violations.add("multiple Kevin strategy cycles at tick " + tick);
                }

                int positiveTransactionsThisTick = 0;
                List<Transaction> committedThisTick = new ArrayList<>(pendingTransactions);
                pendingTransactions.clear();
                for (Transaction transaction : committedThisTick) {
                    int volume = positiveVolume(transaction);
                    if (transaction == null || volume <= 0) continue;
                    positiveTransactionsThisTick++;
                    boolean kevinBuyer = transaction.getBuyer() == kevin;
                    boolean kevinSeller = transaction.getSeller() == kevin;
                    boolean otherRetail = !transaction.isMarketOrder()
                            && ((transaction.getBuyer() instanceof RetailInvestorAI buyer
                                    && buyer != kevin)
                            || (transaction.getSeller() instanceof RetailInvestorAI seller
                                    && seller != kevin));
                    transactions.add(new TransactionObservation(
                            tick, volume, transaction.getBuyerName(), transaction.getSellerName(),
                            transaction.isMarketOrder(), transaction.getOrderType(),
                            transaction.isBuyerInitiated(), kevinBuyer, kevinSeller, otherRetail,
                            transaction.getPrice()));
                }

                double currentPrice = model.getStock().getPrice();
                if (Math.abs(currentPrice - previousPrice) > 1.0e-9
                        && positiveTransactionsThisTick == 0) {
                    violations.add("price changed without a positive committed transaction at tick " + tick);
                }
                previousPrice = currentPrice;

                if (model.calculateMarketInventory() != initialInventory) {
                    violations.add("market inventory changed at tick " + tick);
                }
                if (Math.abs(totalCash(model) - initialCash) > 0.01) {
                    violations.add("total cash changed at tick " + tick);
                }
                checkIdentity(model, kevin, identity, violations, tick);
                checkAccountsAndOrders(model, violations, tick);

                int observationTick = tick;
                coordinator.currentGoal().ifPresent(goal -> coordinator.lastProgress().ifPresent(value -> {
                    progress.add(new GoalProgressObservation(observationTick, goal.goalId(),
                            value.currentSettledShares(), value.progressShares(), value.completed()));
                    long expectedRaw = goal.goalType() == GoalType.BUILD_POSITION
                            ? value.currentSettledShares() - goal.baselineSettledShares()
                            : goal.baselineSettledShares() - value.currentSettledShares();
                    long expectedProgress = Math.max(0L, expectedRaw);
                    if (value.progressShares() != expectedProgress
                            || value.remainingShares() != Math.max(0L,
                                    goal.targetDeltaShares() - expectedProgress)
                            || value.completed() != (expectedProgress >= goal.targetDeltaShares())) {
                        violations.add("Goal progress arithmetic mismatch at tick " + observationTick
                                + " goal=" + goal.goalId());
                    }
                    long previous = previousProgressByGoal.getOrDefault(
                            goal.goalId(), value.progressShares());
                    boolean kevinSettlement = transactions.stream().anyMatch(transaction ->
                            transaction.tick() == observationTick
                                    && (transaction.kevinBuyer() || transaction.kevinSeller()));
                    if (value.progressShares() > previous && !kevinSettlement) {
                        violations.add("Goal progress changed without a Kevin settled transaction at tick "
                                + observationTick);
                    }
                    previousProgressByGoal.put(goal.goalId(), value.progressShares());
                }));
                stateSequence.add(canonicalState(model, tick));

                if (tick % 1_000 == 0 || tick == ticks) {
                    KevinGoalDiagnosticsSnapshot snapshot = model.getKevinGoalDiagnostics();
                    checkpoints.put(tick, growthPoint(tick, snapshot));
                }
            }

            KevinGoalDiagnosticsSnapshot diagnostics = model.getKevinGoalDiagnostics();
            KevinGoalCoordinator coordinator = model.getKevinGoalCoordinator().orElseThrow();
            RunResult result = new RunResult(seed, ticks, variant, defaultMode, diagnostics,
                    List.copyOf(transactions), List.copyOf(stateSequence), List.copyOf(progress),
                    new ArrayList<>(violations), maxCyclesInOneTick, coordinator.decisionCycleCount(),
                    initialInventory, initialCash, initialPrice, model.getStock().getPrice(), totalCash(model),
                    kevin.getAccount().getStockInventory(), coordinator.goalHistory(),
                    new LinkedHashMap<>(checkpoints), identity);
            checkPauseAndFallbackSemantics(result);
            return result;
        }
    }

    private static void assertGateCorrectness(RunResult result) {
        assertTrue("hard invariant failure: " + result.violations(), result.violations().isEmpty());
        assertEquals("product default must remain LEGACY", "LEGACY", result.defaultMode());
        assertTrue("market must produce positive transactions", result.transactions().size() > 0);
        assertTrue("market must produce positive volume", result.transactions().stream()
                .mapToInt(TransactionObservation::volume).sum() > 0);
        assertTrue("ending price must be finite and positive",
                Double.isFinite(result.endingPrice()) && result.endingPrice() > 0.0);
        assertTrue("Kevin must create at least one Goal", result.diagnostics().goalsCreated() > 0);
        assertEquals("one coordinator decision observation per tick", result.ticks(),
                result.diagnostics().decisionTicks());
        assertEquals("coordinator cycles must match diagnostics", result.coordinatorCycles(),
                result.diagnostics().strategyCycles());
        assertEquals("one actionability trace per tick", result.ticks(),
                result.diagnostics().actionabilityTrace().size());
        assertEquals("source trace count must match coordinator strategy cycles",
                result.coordinatorCycles(), result.diagnostics().actionabilityTrace().stream()
                        .filter(KevinActionabilityTrace::sourceEvaluated).count());
        assertTrue("no tick may contain more than one Kevin cycle", result.maxCyclesInOneTick() <= 1);
        assertTrue("Goal history must remain bounded",
                result.diagnostics().goalHistorySize() <= MAX_GOAL_HISTORY);
        assertTrue("canonical pause intervals must be bounded",
                result.diagnostics().pauseIntervals().size() <= MAX_PAUSE_INTERVALS + 1);
        assertTrue("canonical pause intervals must be well formed",
                result.diagnostics().pauseIntervals().stream().allMatch(interval ->
                        interval.startTick() >= 0 && interval.endTick() >= interval.startTick()
                                && interval.durationTicks() >= 0));
        assertTrue("ending cash must remain finite and non-negative",
                Double.isFinite(result.endingCash()) && result.endingCash() >= -0.01);
        assertTrue("ending Kevin shares must remain non-negative", result.endingKevinShares() >= 0);

        KevinGoalDiagnosticsSnapshot d = result.diagnostics();
        List<KevinActionabilityTrace> actionability = d.actionabilityTrace();
        assertTrue("WAIT must emit zero intent and must not execute", actionability.stream()
                .filter(trace -> trace.disposition() == ExecutionProposal.Disposition.WAIT)
                .allMatch(trace -> trace.intentCount() == 0 && trace.intentQuantity() == 0
                        && !trace.executionAttempted()));
        long sourceEvaluations = actionability.stream()
                .filter(KevinActionabilityTrace::sourceEvaluated).count();
        assertEquals("source evaluation must be at most once per tick", sourceEvaluations,
                actionability.stream().filter(KevinActionabilityTrace::sourceEvaluated)
                        .map(KevinActionabilityTrace::tick).distinct().count());
        assertTrue("Goal-aware path must not use BLOCKED_BY_GOAL as normal engine",
                actionability.stream().noneMatch(trace ->
                        trace.disposition() == ExecutionProposal.Disposition.BLOCKED_BY_GOAL));

        if (result.variant().candidate) {
            assertEquals("candidate source evaluations must match strategy cycles",
                    d.strategyCycles(), d.sourceEvaluations());
            assertEquals("candidate source evaluation count must match cadence trace",
                    d.sourceEvaluations(), d.cadenceTrace().stream()
                            .filter(KevinCadenceTrace::sourceEvaluated).count());
            assertEquals("candidate cadence skip counter must match trace", d.sourceSkippedByCadence(),
                    d.cadenceTrace().stream().filter(trace -> !trace.sourceAllowed()
                            && trace.gate() == KevinCadencePolicy.Gate.TACTICAL_RECHECK_DELAY).count());
            assertEquals("candidate trade skip counter must match trace", d.sourceSkippedByTradeCooldown(),
                    d.cadenceTrace().stream().filter(trace -> !trace.sourceAllowed()
                            && trace.gate() == KevinCadencePolicy.Gate.TRADE_COOLDOWN).count());
            assertTrue("candidate must emit cadence evidence", d.cadenceTrace().size() > 0);
            assertTrue("accepted ALLOWED intent must carry a trade cooldown",
                    d.reentryAttributionTrace().stream()
                            .filter(KevinReentryAttributionTrace::executionAccepted)
                            .filter(trace -> trace.disposition() == ExecutionProposal.Disposition.ALLOWED)
                            .allMatch(trace -> trace.tradeCooldownUntilTick() >= trace.tick()));
        } else {
            assertEquals("B0 must not emit candidate cadence traces", 0, d.cadenceTrace().size());
            assertEquals("B0 cadence counters must remain zero", 0, d.sourceEvaluations());
        }

        assertTrue("1489 unresolved risk-pause regression",
                d.pauseIntervals().stream().noneMatch(interval ->
                        !interval.closed() && interval.durationTicks() >= 1_000));
        assertBoundedGrowth(result);
    }

    private static void assertLongRunStability(RunResult result) {
        assertEquals("long run must end at requested horizon", LONG_RUN_TICKS, result.ticks());
        assertTrue("long run must not retain an unresolved 1000-tick pause",
                result.diagnostics().pauseIntervals().stream().noneMatch(interval ->
                        !interval.closed() && interval.durationTicks() >= 1_000));
        assertTrue("long run must not grow trace containers past caps",
                result.checkpoints().values().stream().allMatch(KevinGoalAwareFinalActivationGateTest::withinCaps));
        assertTrue("long run must keep market price valid",
                Double.isFinite(result.diagnostics().endingPrice())
                        && result.diagnostics().endingPrice() > 0.0);
    }

    private static void checkIdentity(StockMarketModel model, RetailInvestorAI kevin,
            IdentityShape baseline, List<String> violations, int tick) {
        NamedAgentAdapter adapter = model.getActorIdentityResolver().findAdapter("actor.kevin").orElse(null);
        if (adapter == null || adapter.getDelegate() != kevin) {
            violations.add("actor.kevin delegate changed at tick " + tick);
        }
        if (model.getRetailInvestors().size() != baseline.retailCount()
                || model.getRetailInvestors().get(KEVIN_INDEX) != kevin) {
            violations.add("retail Trader identity/count changed at tick " + tick);
        }
        IdentityShape current = identityShape(model);
        if (!current.equals(baseline)) {
            violations.add("Trader/Account identity cardinality changed at tick " + tick
                    + ": " + baseline + " -> " + current);
        }
    }

    private static IdentityShape identityShape(StockMarketModel model) {
        List<Trader> traders = new ArrayList<>();
        traders.addAll(model.getRetailInvestors());
        traders.add(model.getMainForce());
        traders.add(model.getUserInvestor());
        traders.addAll(model.getMarketMakers());
        traders.addAll(model.getInstitutionalInvestors());
        traders.addAll(model.getNoiseTraders());
        IdentityHashMap<Object, Boolean> uniqueTraders = new IdentityHashMap<>();
        IdentityHashMap<Object, Boolean> uniqueAccounts = new IdentityHashMap<>();
        for (Trader trader : traders) {
            if (trader == null) continue;
            uniqueTraders.put(trader, Boolean.TRUE);
            if (trader.getAccount() != null) uniqueAccounts.put(trader.getAccount(), Boolean.TRUE);
        }
        return new IdentityShape(model.getRetailInvestors().size(), uniqueTraders.size(), uniqueAccounts.size());
    }

    private static void checkAccountsAndOrders(StockMarketModel model,
            List<String> violations, int tick) {
        for (StockMarketModel.TraderSnapshot snapshot : model.getTraderSnapshots()) {
            if (snapshot.availableFunds < -0.01 || snapshot.frozenFunds < -0.01
                    || snapshot.availableStocks < 0 || snapshot.frozenStocks < 0) {
                violations.add("negative account state at tick " + tick + ": " + snapshot.traderType);
            }
        }
        List<Order> orders = new ArrayList<>(model.getOrderBook().getBuyOrders());
        orders.addAll(model.getOrderBook().getSellOrders());
        for (Order order : orders) {
            if (order.getVolume() <= 0 || !Double.isFinite(order.getPrice()) || order.getPrice() <= 0.0) {
                violations.add("invalid open order at tick " + tick);
            }
        }
    }

    private static void checkPauseAndFallbackSemantics(RunResult result) {
        List<AgentGoal> history = result.goalHistory();
        List<String> violations = new ArrayList<>(result.violations());
        for (int index = 0; index < history.size(); index++) {
            AgentGoal paused = history.get(index);
            if (paused.state() != GoalState.PAUSED) continue;
            boolean resolvedResume = false;
            for (int nextIndex = index + 1; nextIndex < history.size(); nextIndex++) {
                AgentGoal next = history.get(nextIndex);
                if (!paused.goalId().equals(next.goalId())) {
                    violations.add("paused Goal was replaced before recovery: " + paused.goalId());
                    break;
                }
                if (next.state() == GoalState.ACTIVE) {
                    resolvedResume = true;
                    int resumeTick = next.updatedTick();
                    boolean evidence = result.diagnostics().riskTrace().stream()
                            .filter(trace -> trace.tick() == resumeTick)
                            .anyMatch(trace -> trace.resolved() && !trace.fallbackActive());
                    if (!evidence) {
                        violations.add("Goal resumed without resolved non-fallback risk evidence at tick "
                                + resumeTick);
                    }
                    break;
                }
                if (next.isTerminal()) break;
            }
            if (!resolvedResume && index == history.size() - 1) {
                // An open pause is the expected bounded fallback/recovery state;
                // it must not be interpreted as an automatic resume.
                continue;
            }
        }
        result.violations().clear();
        result.violations().addAll(violations);
    }

    private static void assertBoundedGrowth(RunResult result) {
        assertTrue("checkpoint trace growth exceeded a cap",
                result.checkpoints().values().stream().allMatch(
                        KevinGoalAwareFinalActivationGateTest::withinCaps));
    }

    private static boolean withinCaps(GrowthPoint point) {
        return point.goalHistorySize() <= MAX_GOAL_HISTORY
                && point.pauseIntervalsSize() <= MAX_PAUSE_INTERVALS + 1
                && point.decisionTraceSize() <= MAX_DECISION_TRACES
                && point.riskTraceSize() <= MAX_RISK_TRACES
                && point.actionabilityTraceSize() <= MAX_ACTIONABILITY_TRACES
                && point.cadenceTraceSize() <= MAX_CADENCE_TRACES
                && point.reentryTraceSize() <= MAX_REENTRY_TRACES
                && point.acceptedOrderTraceSize() <= MAX_ACCEPTED_ORDER_TRACES;
    }

    private static GrowthPoint growthPoint(int tick, KevinGoalDiagnosticsSnapshot d) {
        return new GrowthPoint(tick, d.goalHistorySize(), d.pauseIntervals().size(),
                d.decisionTrace().size(), d.riskTrace().size(), d.actionabilityTrace().size(),
                d.cadenceTrace().size(), d.reentryAttributionTrace().size(),
                d.acceptedOrderTrace().size(), d.sourceEvaluations(), d.waitDecisions(),
                d.allowedProposals(), d.orderAttempts(), d.kevinBuyVolume() + d.kevinSellVolume(),
                d.goalsCreated(), d.pausedGoals(), d.riskFallbackDecisions(),
                d.marketTransactions(), d.endingPrice(),
                longStats(d.actionabilityTrace().stream()
                        .map(trace -> (long) trace.openOrderCount()).toList()).p95());
    }

    private static RepeatSummary repeatSummary(RunResult result) {
        KevinGoalDiagnosticsSnapshot d = result.diagnostics();
        Map<String, List<KevinActionabilityTrace>> sourceGroups = new LinkedHashMap<>();
        List<KevinActionabilityTrace> sources = d.actionabilityTrace().stream()
                .filter(KevinActionabilityTrace::sourceEvaluated)
                .sorted(Comparator.comparingInt(KevinActionabilityTrace::tick)).toList();
        for (KevinActionabilityTrace trace : sources) {
            sourceGroups.computeIfAbsent(fingerprintKey(trace), ignored -> new ArrayList<>()).add(trace);
        }
        int sameFingerprintEvaluations = 0;
        for (List<KevinActionabilityTrace> group : sourceGroups.values()) {
            sameFingerprintEvaluations += Math.max(0, group.size() - 1);
        }

        Map<String, List<KevinActionabilityTrace>> attemptGroups = new LinkedHashMap<>();
        List<KevinActionabilityTrace> attempts = d.actionabilityTrace().stream()
                .filter(trace -> trace.executionAttempted() && trace.intentQuantity() > 0)
                .sorted(Comparator.comparingInt(KevinActionabilityTrace::tick)).toList();
        for (KevinActionabilityTrace trace : attempts) {
            attemptGroups.computeIfAbsent(fingerprintKey(trace), ignored -> new ArrayList<>()).add(trace);
        }
        EnumMap<RepeatClass, Integer> classes = new EnumMap<>(RepeatClass.class);
        EnumMap<Outcome, Integer> outcomes = new EnumMap<>(Outcome.class);
        List<Long> allGaps = new ArrayList<>();
        List<Long> validGaps = new ArrayList<>();
        List<Long> redundantGaps = new ArrayList<>();
        for (List<KevinActionabilityTrace> group : attemptGroups.values()) {
            for (int index = 1; index < group.size(); index++) {
                KevinActionabilityTrace previous = group.get(index - 1);
                KevinActionabilityTrace current = group.get(index);
                long gap = Math.max(0L, (long) current.tick() - previous.tick());
                allGaps.add(gap);
                RepeatClass classification = classifyRepeat(previous, current, result.variant(), d);
                classes.merge(classification, 1, Integer::sum);
                if (classification == RepeatClass.REDUNDANT_REPEAT) redundantGaps.add(gap);
                else validGaps.add(gap);
                outcomes.merge(outcome(current, result.diagnostics()), 1, Integer::sum);
            }
        }
        int repeatedAttempts = allGaps.size();
        int redundant = classes.getOrDefault(RepeatClass.REDUNDANT_REPEAT, 0);
        return new RepeatSummary(sources.size(), attempts.size(), sameFingerprintEvaluations,
                repeatedAttempts, redundant, ratio(sameFingerprintEvaluations, sources.size()),
                ratio(repeatedAttempts, attempts.size()), ratio(redundant, repeatedAttempts),
                Map.copyOf(classes), Map.copyOf(outcomes), longStats(allGaps), longStats(validGaps),
                longStats(redundantGaps));
    }

    private static RepeatClass classifyRepeat(KevinActionabilityTrace previous,
            KevinActionabilityTrace current, Variant variant,
            KevinGoalDiagnosticsSnapshot diagnostics) {
        KevinAcceptedOrderTrace priorOrder = findAcceptedOrder(previous.submittedOrderId(),
                diagnostics);
        boolean previousAccepted = previous.executionAccepted();
        boolean previousFilled = previous.immediateFilled() || previous.committedFillVolume() > 0;
        if (previousFilled && previous.committedFillVolume() < previous.intentQuantity()) {
            return RepeatClass.PARTIAL_EXECUTION_CONTINUATION;
        }
        if (previousAccepted) {
            if (priorOrder != null && "CANCELLED".equals(priorOrder.terminalState())
                    && !sameIntent(previous, current)) {
                return RepeatClass.REQUOTE_VALID;
            }
            return RepeatClass.CONTINUATION_VALID;
        }
        if (previous.cancelledAfterSubmission()) {
            return sameIntent(previous, current)
                    ? RepeatClass.CONTINUATION_VALID : RepeatClass.REQUOTE_VALID;
        }
        if (!sameMarketContext(previous, current)) return RepeatClass.NEW_MARKET_CONTEXT;
        int rapidGap = Math.max(1, variant.candidate ? variant.interval : 1);
        if (sameIntent(previous, current)
                && current.tick() - previous.tick() <= rapidGap) {
            return RepeatClass.REDUNDANT_REPEAT;
        }
        return RepeatClass.UNKNOWN;
    }

    /* The overload keeps classification independent from mutable model state. */
    private static KevinAcceptedOrderTrace findAcceptedOrder(String orderId,
            KevinGoalDiagnosticsSnapshot diagnostics) {
        if (diagnostics == null || orderId == null || orderId.isBlank()) return null;
        return diagnostics.acceptedOrderTrace().stream()
                .filter(trace -> orderId.equals(trace.orderId())).findFirst().orElse(null);
    }

    private static Outcome outcome(KevinActionabilityTrace trace,
            KevinGoalDiagnosticsSnapshot diagnostics) {
        if (!trace.executionAccepted()) return Outcome.REJECTED;
        KevinAcceptedOrderTrace order = findAcceptedOrder(trace.submittedOrderId(), diagnostics);
        if (trace.committedFillVolume() >= trace.intentQuantity()
                || (trace.immediateFilled() && trace.immediateFilledVolume() >= trace.intentQuantity())) {
            return Outcome.FILLED;
        }
        if (trace.committedFillVolume() > 0 || trace.immediateFilled()) return Outcome.PARTIAL;
        if (order != null && "CANCELLED".equals(order.terminalState())) return Outcome.CANCELLED;
        return Outcome.STILL_PENDING;
    }

    private enum Outcome { ACCEPTED, REJECTED, FILLED, PARTIAL, CANCELLED, STILL_PENDING }

    private static String fingerprintKey(KevinActionabilityTrace trace) {
        KevinCadencePolicy.Fingerprint fingerprint = KevinCadencePolicy.fingerprint(trace, trace.goalId());
        return trace.goalId() + "|" + fingerprint.hash();
    }

    private static boolean sameIntent(KevinActionabilityTrace left,
            KevinActionabilityTrace right) {
        return left.intentSide() == right.intentSide()
                && left.intentType() == right.intentType()
                && left.intentQuantity() == right.intentQuantity()
                && Double.compare(left.intentPrice(), right.intentPrice()) == 0;
    }

    private static boolean sameMarketContext(KevinActionabilityTrace left,
            KevinActionabilityTrace right) {
        return sameDouble(left.price(), right.price())
                && sameDouble(left.bestBid(), right.bestBid())
                && sameDouble(left.bestAsk(), right.bestAsk())
                && left.bidVolume() == right.bidVolume()
                && left.askVolume() == right.askVolume()
                && sameDouble(left.spreadRatio(), right.spreadRatio())
                && sameDouble(left.volatility(), right.volatility())
                && sameDouble(left.relativeVolatility(), right.relativeVolatility())
                && left.eventActive() == right.eventActive()
                && left.eventLabel().equals(right.eventLabel())
                && sameDouble(left.eventDirection(), right.eventDirection())
                && sameDouble(left.eventActivity(), right.eventActivity())
                && sameDouble(left.eventVolumeMultiplier(), right.eventVolumeMultiplier());
    }

    private static boolean sameDouble(double left, double right) {
        if (Double.isNaN(left) && Double.isNaN(right)) return true;
        return Double.compare(left, right) == 0;
    }

    private static CancellationSummary cadenceInducedCancellations(RunResult result) {
        KevinGoalDiagnosticsSnapshot d = result.diagnostics();
        List<KevinAcceptedOrderTrace> cancelled = d.acceptedOrderTrace().stream()
                .filter(trace -> trace.orderType() == OrderType.LIMIT)
                .filter(trace -> "CANCELLED".equals(trace.terminalState())).toList();
        List<KevinActionabilityTrace> attempts = d.actionabilityTrace().stream()
                .filter(trace -> trace.sourceEvaluated() && trace.executionAttempted()
                        && trace.intentQuantity() > 0)
                .sorted(Comparator.comparingInt(KevinActionabilityTrace::tick)).toList();
        int count = 0;
        for (KevinAcceptedOrderTrace order : cancelled) {
            KevinActionabilityTrace prior = d.actionabilityTrace().stream()
                    .filter(trace -> order.orderId().equals(trace.submittedOrderId()))
                    .findFirst().orElse(null);
            if (prior == null || prior.committedFillVolume() > 0) continue;
            int age = order.terminalTick() - order.acceptedTick();
            if (age < 0 || age >= RetailActivityConfig.defaults().orderLifetimeTicks()) continue;
            for (KevinActionabilityTrace next : attempts) {
                if (next.tick() <= order.terminalTick()) continue;
                if (next.tick() - order.terminalTick() > 1) break;
                if (!order.goalId().equals(next.goalId())) continue;
                if (!sameIntent(prior, next)) continue;
                if (!fingerprintKey(prior).equals(fingerprintKey(next))) continue;
                count++;
                break;
            }
        }
        return new CancellationSummary(cancelled.size(), count, ratio(count, cancelled.size()));
    }

    private static PauseOscillation pauseOscillation(RunResult result) {
        List<Long> all = new ArrayList<>();
        for (int index = 0; index < result.goalHistory().size(); index++) {
            AgentGoal paused = result.goalHistory().get(index);
            if (paused.state() != GoalState.PAUSED) continue;
            for (int resumeIndex = index + 1; resumeIndex < result.goalHistory().size(); resumeIndex++) {
                AgentGoal resumed = result.goalHistory().get(resumeIndex);
                if (!paused.goalId().equals(resumed.goalId())) break;
                if (resumed.state() != GoalState.ACTIVE) {
                    if (resumed.isTerminal()) break;
                    continue;
                }
                for (int repauseIndex = resumeIndex + 1;
                        repauseIndex < result.goalHistory().size(); repauseIndex++) {
                    AgentGoal repaused = result.goalHistory().get(repauseIndex);
                    if (!paused.goalId().equals(repaused.goalId())) break;
                    if (repaused.state() == GoalState.PAUSED) {
                        all.add(Math.max(0L, (long) repaused.updatedTick() - resumed.updatedTick()));
                        break;
                    }
                    if (repaused.isTerminal()) break;
                }
                break;
            }
        }
        long shortCount = all.stream().filter(value -> value <= 2).count();
        return new PauseOscillation(longStats(all), shortCount);
    }

    private static GateMetrics metrics(RunResult result) {
        KevinGoalDiagnosticsSnapshot d = result.diagnostics();
        List<KevinActionabilityTrace> sources = d.actionabilityTrace().stream()
                .filter(KevinActionabilityTrace::sourceEvaluated).toList();
        RepeatSummary repeat = repeatSummary(result);
        List<WaitEpisode> waits = waitEpisodes(result);
        List<Long> reentry = waits.stream().map(WaitEpisode::latency)
                .filter(value -> value >= 0).toList();
        List<Double> spread = sources.stream().map(KevinActionabilityTrace::spreadRatio)
                .filter(Double::isFinite).toList();
        List<Long> depth = sources.stream().map(trace -> (long) trace.bidVolume() + trace.askVolume()).toList();
        List<Long> openOrders = d.actionabilityTrace().stream()
                .map(trace -> (long) trace.openOrderCount()).toList();
        List<Long> orderLifetimes = d.acceptedOrderTrace().stream()
                .filter(trace -> trace.terminalTick() >= trace.acceptedTick())
                .map(trace -> (long) trace.terminalTick() - trace.acceptedTick()).toList();
        List<Long> goalDurations = goalDurations(result);
        List<Long> pauseDurations = d.pauseIntervals().stream()
                .map(RiskPauseInterval::durationTicks).toList();
        List<Long> attemptsByTick = countsByTick(d.actionabilityTrace(),
                KevinActionabilityTrace::executionAttempted, result.ticks());
        long acceptedLimit = d.acceptedOrderTrace().stream()
                .filter(trace -> trace.orderType() == OrderType.LIMIT).count();
        long cancelledLimit = d.acceptedOrderTrace().stream()
                .filter(trace -> trace.orderType() == OrderType.LIMIT
                        && "CANCELLED".equals(trace.terminalState())).count();
        long sourceCooldownLongerThanOrder = d.acceptedOrderTrace().stream()
                .filter(trace -> trace.sourceSuggestedCooldownTicks()
                        > RetailActivityConfig.defaults().orderLifetimeTicks()).count();
        long fallbackCooldown = d.acceptedOrderTrace().stream()
                .filter(KevinAcceptedOrderTrace::fallbackCooldownUsed).count();
        CancellationSummary cadenceCancel = cadenceInducedCancellations(result);
        PauseOscillation oscillation = pauseOscillation(result);
        return new GateMetrics(
                d.sourceEvaluations() > 0 ? d.sourceEvaluations() : sources.size(),
                ratio(sources.size(), result.ticks()) * 100.0,
                longStats(reentry), doubleStats(spread), longStats(depth), longStats(openOrders),
                longStats(orderLifetimes), longStats(goalDurations), longStats(pauseDurations),
                d.waitDecisions(), d.holdDecisions(), d.allowedProposals(),
                d.orderAttempts(), d.submittedOrders(), d.committedKevinTransactions(),
                d.orderAttempts() * 1000.0 / Math.max(1, result.ticks()),
                d.submittedOrders() * 1000.0 / Math.max(1, result.ticks()),
                d.committedKevinTransactions() * 1000.0 / Math.max(1, result.ticks()),
                rollingMax(attemptsByTick, 10), rollingMax(attemptsByTick, 20),
                acceptedLimit, cancelledLimit, ratio(cancelledLimit, acceptedLimit),
                sourceCooldownLongerThanOrder, fallbackCooldown, cadenceCancel,
                repeat, d.goalsCreated(), d.completedGoals(), d.abortedGoals(), d.failedGoals(),
                d.pausedGoals(), d.resumedGoals(), d.maxActiveNoProgressTicks(),
                countZeroProgressGoals(result), d.stalledGoalWarnings(), d.deadGoalWarnings(), d.riskPauseCount(),
                d.resumedGoals(), d.riskFallbackDecisions(), d.defensiveOrders(), d.defensiveFills(),
                countOpenPauses(d.pauseIntervals()), countOpenLongPauses(d.pauseIntervals()), oscillation,
                d.marketTransactions(), d.marketVolume(),
                d.marketMinPrice(), d.marketMaxPrice(), d.endingPrice(),
                average(spread), percentile(spread, .95), averageLong(depth), percentileLong(depth, .95),
                result.transactions().stream().filter(TransactionObservation::otherRetail).count(),
                d.endingTotalCash(), d.endingAssets(), d.endingShares(), d.maxDrawdown());
    }

    private static long countOpenPauses(List<RiskPauseInterval> intervals) {
        return intervals.stream().filter(interval -> !interval.closed()).count();
    }

    private static long countOpenLongPauses(List<RiskPauseInterval> intervals) {
        return intervals.stream().filter(interval -> !interval.closed())
                .filter(interval -> interval.durationTicks() >= 1_000).count();
    }

    private static long countZeroProgressGoals(RunResult result) {
        Map<String, Long> maxProgressByGoal = new LinkedHashMap<>();
        for (AgentGoal goal : result.goalHistory()) {
            maxProgressByGoal.putIfAbsent(goal.goalId(), 0L);
        }
        for (GoalProgressObservation observation : result.progressObservations()) {
            maxProgressByGoal.merge(observation.goalId(), observation.progressShares(), Math::max);
        }
        return maxProgressByGoal.values().stream().filter(progress -> progress <= 0L).count();
    }

    private static List<Long> countsByTick(List<KevinActionabilityTrace> traces,
            Function<KevinActionabilityTrace, Boolean> predicate, int ticks) {
        List<Long> values = new ArrayList<>();
        for (int i = 0; i <= ticks; i++) values.add(0L);
        for (KevinActionabilityTrace trace : traces) {
            if (trace.tick() >= 0 && trace.tick() <= ticks && predicate.apply(trace)) {
                values.set(trace.tick(), values.get(trace.tick()) + 1L);
            }
        }
        return values;
    }

    private static List<Long> goalDurations(RunResult result) {
        Map<String, List<AgentGoal>> grouped = result.goalHistory().stream()
                .collect(Collectors.groupingBy(AgentGoal::goalId, LinkedHashMap::new, Collectors.toList()));
        List<Long> durations = new ArrayList<>();
        for (List<AgentGoal> goals : grouped.values()) {
            AgentGoal active = goals.stream().filter(goal -> goal.state() == GoalState.ACTIVE)
                    .findFirst().orElse(null);
            if (active == null) continue;
            AgentGoal terminal = goals.stream().filter(AgentGoal::isTerminal)
                    .max(Comparator.comparingInt(AgentGoal::updatedTick)).orElse(null);
            int end = terminal == null ? result.ticks() : terminal.updatedTick();
            durations.add(Math.max(0L, (long) end - active.activatedTick()));
        }
        return durations;
    }

    private static List<WaitEpisode> waitEpisodes(RunResult result) {
        List<KevinReentryAttributionTrace> traces = result.diagnostics().reentryAttributionTrace().stream()
                .sorted(Comparator.comparingInt(KevinReentryAttributionTrace::tick)).toList();
        List<WaitEpisode> episodes = new ArrayList<>();
        for (int index = 0; index < traces.size(); index++) {
            KevinReentryAttributionTrace start = traces.get(index);
            if (start.disposition() != ExecutionProposal.Disposition.WAIT
                    || start.goalState() != GoalState.ACTIVE || !start.sourceEvaluated()) continue;
            int endIndex = index;
            int firstAllowed = -1;
            for (int next = index + 1; next < traces.size(); next++) {
                KevinReentryAttributionTrace trace = traces.get(next);
                if (!start.goalId().equals(trace.goalId()) || trace.goalState() == GoalState.PAUSED) break;
                endIndex = next;
                if (trace.disposition() == ExecutionProposal.Disposition.ALLOWED) {
                    firstAllowed = trace.tick();
                    break;
                }
                if (trace.goalTerminalTick() >= 0 && trace.tick() >= trace.goalTerminalTick()) break;
            }
            episodes.add(new WaitEpisode(start.tick(), firstAllowed < 0
                    ? -1 : firstAllowed - start.tick()));
            index = endIndex;
        }
        return episodes;
    }

    private static void printRun(String kind, RunResult result) {
        GateMetrics m = metrics(result);
        RepeatSummary r = m.repeat();
        System.out.println(String.format(Locale.ROOT,
                "PHASE2B33_RUN|kind=%s|variant=%s|seed=%d|ticks=%d|source=%d|density=%.4f"
                        + "|reentry=%s|wait=%d|hold=%d|allowed=%d|attempts=%d|accepted=%d|fills=%d"
                        + "|attemptsPer1000=%.3f|acceptedPer1000=%.3f|fillsPer1000=%.3f"
                        + "|rolling10=%d|rolling20=%d|openMean=%.3f|openP95=%d|openMax=%d|lifetime=%s"
                        + "|cancel=%d/%d/%.4f|cadenceCancel=%d/%d/%.4f"
                        + "|rawSameEval=%.4f|rawSameAttempt=%.4f|redundant=%.4f"
                        + "|class=%s|gapAll=%s|gapValid=%s|gapRedundant=%s"
                        + "|goals=%d/%d/%d/%d|paused=%d|resumed=%d|stall=%d|dead=%d|zeroProgress=%d"
                        + "|riskPause=%d|riskOpen=%d|riskOpenLong=%d|riskFallback=%d|defensive=%d/%d|riskDuration=%s|goalDuration=%s"
                        + "|oscillation=%s|oscillationShort=%d|cooldownMismatch=%d|fallbackCooldown=%d"
                        + "|marketTx=%d|marketVol=%d|price=%.6f->%.6f"
                        + "|marketRange=%.6f..%.6f|spread=%.8f/p95%.8f|depth=%.2f/p95%d"
                        + "|maxDD=%.6f|endingCash=%.2f|endingAssets=%.2f|endingShares=%d"
                        + "|otherRetail=%d|state=%s",
                kind, result.variant(), result.seed(), result.ticks(), m.sourceEvaluations(),
                m.sourceDensity(), compact(m.reentry()), m.waitDecisions(), m.holdDecisions(),
                m.allowedProposals(), m.attempts(), m.accepted(), m.fills(), m.attemptsPer1000(),
                m.acceptedPer1000(), m.fillsPer1000(), m.rolling10Attempts(), m.rolling20Attempts(),
                m.openOrders().mean(), m.openOrders().p95(), m.openOrders().max(), compact(m.orderLifetimes()),
                m.cancelled(),
                m.acceptedLimit(), m.cancelRatio(), m.cadenceCancellation().count(),
                m.cadenceCancellation().cancelled(), m.cadenceCancellation().ratio(),
                r.rawSameFingerprintEvaluationRatio() * 100.0,
                r.rawSameFingerprintAttemptRatio() * 100.0,
                r.redundantRatio() * 100.0, compactMap(r.classes()), compact(r.allGaps()), compact(r.validGaps()),
                compact(r.redundantGaps()), m.goalsCreated(), m.completedGoals(), m.abortedGoals(),
                m.failedGoals(), m.pausedGoals(), m.resumedGoals(), m.stallWarnings(), m.deadWarnings(),
                m.zeroProgressGoals(), m.riskPauses(), m.openPauses(), m.openLongPauses(), m.riskFallbacks(),
                m.defensiveOrders(), m.defensiveFills(),
                compact(m.pauseDurations()), compact(m.goalDurations()), compact(m.oscillation().latencies()),
                m.oscillation().shortCount(), m.sourceCooldownLongerThanOrder(), m.fallbackCooldown(),
                m.marketTransactions(), m.marketVolume(), result.initialPrice(), result.endingPrice(),
                m.marketMinPrice(), m.marketMaxPrice(), m.averageSpread(), m.spread().p95(),
                m.averageDepth(), m.depth().p95(), m.maxDrawdown(), m.endingCash(), m.endingAssets(),
                m.endingShares(), m.otherRetailFills(),
                digest(String.join("\n", result.stateSequence()))));
        System.out.println("PHASE2B33_OUTCOME|variant=" + result.variant() + "|seed=" + result.seed()
                + "|ticks=" + result.ticks() + "|repeated=" + r.repeatedAttempts()
                + "|outcomes=" + compactMap(r.outcomes()) + "|riskHealth=" + riskHealth(m)
                + "|goalHealth=" + goalHealth(m));
    }

    private static void printCheckpoints(RunResult result) {
        for (GrowthPoint point : result.checkpoints().values()) {
            System.out.println(String.format(Locale.ROOT,
                    "PHASE2B33_CHECKPOINT|variant=%s|seed=%d|tick=%d|source=%d|wait=%d|allowed=%d"
                            + "|attempts=%d|committedFillVolume=%d|goals=%d|pausedGoals=%d"
                            + "|riskFallback=%d|openOrdersP95=%d|marketTx=%d|price=%.6f"
                            + "|containers=%s",
                    result.variant(), result.seed(), point.tick(), point.sourceEvaluations(),
                    point.waitDecisions(), point.allowedProposals(), point.attempts(),
                    point.committedFillVolume(), point.goalsCreated(), point.pausedGoals(),
                    point.riskFallbackDecisions(), point.openOrdersP95(), point.marketTransactions(),
                    point.endingPrice(), point));
        }
    }

    private static void printMatrix(EnumMap<Variant, List<RunResult>> formal,
            EnumMap<Variant, RunResult> soak, EnumMap<Variant, RunResult> longRuns) {
        for (Variant variant : List.of(Variant.V2, Variant.V4)) {
            List<GateMetrics> formalMetrics = formal.get(variant).stream().map(
                    KevinGoalAwareFinalActivationGateTest::metrics).toList();
            GateMetrics soakMetrics = metrics(soak.get(variant));
            GateMetrics longMetrics = metrics(longRuns.get(variant));
            LongStats p50 = longStats(formalMetrics.stream().map(m -> m.reentry().p50()).toList());
            LongStats p95 = longStats(formalMetrics.stream().map(m -> m.reentry().p95()).toList());
            DoubleStats density = doubleStats(formalMetrics.stream().map(GateMetrics::sourceDensity).toList());
            System.out.println(String.format(Locale.ROOT,
                    "PHASE2B33_MATRIX|variant=%s|formalP50=%s|formalP95=%s|formalDensity=%s"
                            + "|soakP50=%d|soakP95=%d|soakDensity=%.4f|longP50=%d|longP95=%d"
                            + "|longDensity=%.4f|crossSeed=%s|goal=%s|risk=%s|cooldownRisk=%s"
                            + "|bounded=%s|determinism=PASS",
                    variant, compact(p50), compact(p95), compact(density), soakMetrics.reentry().p50(),
                    soakMetrics.reentry().p95(), soakMetrics.sourceDensity(), longMetrics.reentry().p50(),
                    longMetrics.reentry().p95(), longMetrics.sourceDensity(),
                    crossSeedBand(p50, p95, density), goalHealth(soakMetrics), riskHealth(soakMetrics),
                    cooldownRisk(soakMetrics), longRuns.get(variant).checkpoints().values().stream()
                            .allMatch(KevinGoalAwareFinalActivationGateTest::withinCaps)));
        }
        System.out.println("PHASE2B33_CONTROLS|B0=HISTORICAL_PHASE2B32D_987654x5000"
                + "|V6=HISTORICAL_PHASE2B32D_987654x5000|B0Density=97.04|V6Density=56.18"
                + "|B0P50=12|B0P95=39|V6P50=30|V6P95=42|B0SameAttempt=65.51%"
                + "|V6SameAttempt=76.02%|reused=true");
    }

    private static void printFinalDecision(EnumMap<Variant, List<RunResult>> formal,
            EnumMap<Variant, RunResult> soak, EnumMap<Variant, RunResult> longRuns) {
        GateMetrics v2 = metrics(soak.get(Variant.V2));
        GateMetrics v4 = metrics(soak.get(Variant.V4));
        boolean hardPass = formal.values().stream().flatMap(List::stream)
                .allMatch(result -> result.violations().isEmpty())
                && longRuns.values().stream().allMatch(result -> result.violations().isEmpty());
        boolean v2Response = band(v2.reentry()) && band(metrics(longRuns.get(Variant.V2)).reentry())
                && crossSeedAcceptable(formal.get(Variant.V2));
        boolean v4Response = band(v4.reentry()) && band(metrics(longRuns.get(Variant.V4)).reentry())
                && crossSeedAcceptable(formal.get(Variant.V4));
        boolean v2Preferred = hardPass && v2Response
                && v2.cadenceCancellation().count() == 0
                && v2.repeat().redundantRatio() <= 0.10;
        String verdict = !hardPass ? "FAIL"
                : v2Preferred ? "CONDITIONAL_PASS" : "REVIEW";
        String candidate = v2Preferred ? "V2" : (hardPass && v4Response ? "V4" : "NONE");
        System.out.println("PHASE2B33_FINAL|verdict=" + verdict + "|preferred=" + candidate
                + "|V2Gate=" + candidateGate(v2, v2Response, hardPass)
                + "|V4Gate=" + candidateGate(v4, v4Response, hardPass)
                + "|activationReady=" + ("CONDITIONAL_PASS".equals(verdict) ? "CONDITIONAL" : "NO")
                + "|default=LEGACY|Phase2C=NOT_STARTED|next=Phase2B.3.2E_IF_BOTH_FAIL");
    }

    private static String candidateGate(GateMetrics metrics, boolean response, boolean hardPass) {
        if (!hardPass) return "FAIL";
        if (!response || metrics.cadenceCancellation().count() > 0) return "REVIEW";
        if (metrics.repeat().redundantRatio() > 0.10 || !"GREEN".equals(goalHealth(metrics))
                || !"GREEN".equals(riskHealth(metrics)) || !"LOW".equals(cooldownRisk(metrics))) {
            return "CONDITIONAL_PASS";
        }
        return "PASS";
    }

    private static void assertRollbackModesRemainAvailable() throws Exception {
        TickClock clock = new TickClock();
        try (StockMarketModel model = new StockMarketModel(42L, clock)) {
            assertEquals("LEGACY", model.getKevinGoalStrategyMode().name());
            model.setKevinGoalStrategyMode(KevinGoalStrategyMode.PHASE2B_COMPATIBILITY);
            assertEquals("PHASE2B_COMPATIBILITY", model.getKevinGoalStrategyMode().name());
            model.setKevinGoalStrategyMode(KevinGoalStrategyMode.PHASE2B2_GOAL_AWARE);
            model.setKevinCadenceProfile(KevinCadenceProfile.experimentalCandidate(2));
            assertTrue(model.isKevinGoalStrategyMigrationEnabled());
            assertEquals(2, model.getKevinCadenceProfile().tacticalRecheckIntervalTicks());
            model.setKevinCadenceProfile(KevinCadenceProfile.disabled());
            model.setKevinGoalStrategyMode(KevinGoalStrategyMode.PHASE2B_COMPATIBILITY);
            assertEquals("PHASE2B_COMPATIBILITY", model.getKevinGoalStrategyMode().name());
            model.setKevinGoalStrategyMode(KevinGoalStrategyMode.LEGACY);
            assertFalse(model.isKevinGoalStrategyMigrationEnabled());
            assertEquals("LEGACY", model.getKevinGoalStrategyMode().name());
            assertTrue("GoalDirectionCompatibility must remain loadable",
                    Class.forName("StockMainAction.model.agent.GoalDirectionCompatibility") != null);
        }
        System.out.println("PHASE2B33_ROLLBACK|candidateToPhase2B2=PASS|phase2B2ToCompatibility=PASS"
                + "|compatibilityToLegacy=PASS|defaultChange=NO");
    }

    private static boolean crossSeedAcceptable(List<RunResult> runs) {
        List<GateMetrics> values = runs.stream().map(
                KevinGoalAwareFinalActivationGateTest::metrics).toList();
        LongStats p95 = longStats(values.stream().map(value -> value.reentry().p95()).toList());
        DoubleStats density = doubleStats(values.stream().map(GateMetrics::sourceDensity).toList());
        return p95.max() <= 60 && density.min() >= 55.0 && density.max() <= 80.0;
    }

    private static String crossSeedBand(LongStats p50, LongStats p95, DoubleStats density) {
        if (p50.count() == 0) return "NA";
        boolean inBand = p50.min() >= 12 && p50.max() <= 24
                && p95.max() <= 42 && density.min() >= 60.0 && density.max() <= 75.0;
        if (inBand) return "ROBUST";
        boolean acceptable = p95.max() <= 60 && density.min() >= 55.0 && density.max() <= 80.0;
        return acceptable ? "REGIME_SENSITIVE_ACCEPTABLE" : "REGIME_SENSITIVE_HIGH_RISK";
    }

    private static boolean band(LongStats value) {
        return value.count() > 0 && value.p50() >= 12 && value.p50() <= 24 && value.p95() <= 42;
    }

    private static String goalHealth(GateMetrics m) {
        if (m.failedGoals() > 0 || m.deadWarnings() > 0 || m.maxNoProgress() >= 1_000) return "HIGH_RISK";
        if (m.stallWarnings() > 0 || m.zeroProgressGoals() > m.goalsCreated() / 2) return "REVIEW";
        return "GREEN";
    }

    private static String riskHealth(GateMetrics m) {
        if (m.longUnresolvedPauses() > 0) return "HIGH_RISK";
        if (m.openPauses() > 0 || m.riskFallbacks() > 0 || m.oscillation().shortCount() > 0) return "REVIEW";
        return "GREEN";
    }

    private static String cooldownRisk(GateMetrics m) {
        if (m.acceptedLimit() == 0) return "LOW";
        double mismatch = (double) m.sourceCooldownLongerThanOrder() / m.acceptedLimit();
        if (mismatch > 0.50) return "HIGH";
        if (mismatch > 0.25 || m.fallbackCooldown() > 0) return "MEDIUM";
        return "LOW";
    }

    private static DeterminismResult compareDeterminism(RunResult first, RunResult second) {
        String transaction = digest(transactionFingerprint(first));
        String transaction2 = digest(transactionFingerprint(second));
        String state = digest(String.join("\n", first.stateSequence()));
        String state2 = digest(String.join("\n", second.stateSequence()));
        String lifecycle = digest(canonicalLifecycle(first));
        String lifecycle2 = digest(canonicalLifecycle(second));
        String ending = endingFingerprint(first);
        String ending2 = endingFingerprint(second);
        return new DeterminismResult(transaction.equals(transaction2), state.equals(state2),
                lifecycle.equals(lifecycle2), ending.equals(ending2), transaction, state, lifecycle);
    }

    private static String endingFingerprint(RunResult result) {
        KevinGoalDiagnosticsSnapshot d = result.diagnostics();
        return String.join("|", Integer.toString(result.ticks()),
                formatDouble(d.endingPrice()), formatDouble(d.endingTotalCash()),
                Integer.toString(d.endingShares()), formatDouble(d.endingAssets()),
                d.endingGoalState(), d.endingGoalId(), Boolean.toString(d.pausedAtEnd()));
    }

    private static String canonicalLifecycle(RunResult result) {
        StringBuilder value = new StringBuilder();
        for (KevinActionabilityTrace trace : result.diagnostics().actionabilityTrace()) {
            value.append("A|").append(trace.tick()).append('|').append(trace.goalId()).append('|')
                    .append(trace.sourceEvaluated()).append('|').append(trace.sourceAction()).append('|')
                    .append(trace.tacticalBias()).append('|').append(trace.tacticalActionable()).append('|')
                    .append(formatDouble(trace.tacticalConfidence())).append('|').append(trace.riskState())
                    .append('|').append(trace.riskCause()).append('|').append(trace.disposition()).append('|')
                    .append(trace.urgency()).append('|').append(trace.style()).append('|').append(trace.reasonCode())
                    .append('|').append(trace.intentType()).append('|').append(trace.intentQuantity()).append('|')
                    .append(formatDouble(trace.intentPrice())).append('|').append(trace.executionAttempted())
                    .append('|').append(trace.executionAccepted()).append('|').append(trace.immediateFilledVolume())
                    .append('|').append(trace.committedFillVolume()).append('|').append(trace.cancelledAfterSubmission())
                    .append('\n');
        }
        for (KevinReentryAttributionTrace trace : result.diagnostics().reentryAttributionTrace()) {
            value.append("R|").append(trace.tick()).append('|').append(trace.goalId()).append('|')
                    .append(trace.sourceEligible()).append('|').append(trace.sourceEvaluated()).append('|')
                    .append(trace.sourceAction()).append('|').append(trace.tacticalBias()).append('|')
                    .append(trace.disposition()).append('|').append(trace.cadenceGate()).append('|')
                    .append(trace.primaryDelayCause()).append('|').append(trace.recheckNotBeforeTick()).append('|')
                    .append(trace.tradeCooldownUntilTick()).append('|').append(trace.rejectionBackoffUntilTick())
                    .append('|').append(trace.executionAttempted()).append('|').append(trace.executionAccepted())
                    .append('|').append(trace.committedFillVolume()).append('|').append(trace.goalTerminalTick())
                    .append('\n');
        }
        for (KevinCadenceTrace trace : result.diagnostics().cadenceTrace()) {
            value.append("C|").append(trace.tick()).append('|').append(trace.goalId()).append('|')
                    .append(trace.gate()).append('|').append(trace.sourceAllowed()).append('|')
                    .append(trace.sourceEvaluated()).append('|').append(trace.recheckNotBeforeTick()).append('|')
                    .append(trace.tradeCooldownUntilTick()).append('|').append(trace.rejectionBackoffUntilTick())
                    .append('|').append(trace.proposalDisposition()).append('|').append(trace.executionOutcome())
                    .append('\n');
        }
        for (KevinRiskTrace trace : result.diagnostics().riskTrace()) {
            value.append("K|").append(trace.tick()).append('|').append(trace.goalId()).append('|')
                    .append(trace.goalState()).append('|').append(trace.state()).append('|').append(trace.cause())
                    .append('|').append(trace.riskActive()).append('|').append(trace.defensiveRequired()).append('|')
                    .append(trace.recoverySafe()).append('|').append(trace.resolved()).append('|')
                    .append(trace.fallbackActive()).append('|').append(trace.stableTicks()).append('|')
                    .append(trace.pauseAgeTicks()).append('|').append(trace.totalStocks()).append('|')
                    .append(trace.openOrderCount()).append('\n');
        }
        for (RiskPauseInterval interval : result.diagnostics().pauseIntervals()) {
            value.append("P|").append(interval.goalId()).append('|').append(interval.startTick()).append('|')
                    .append(interval.endTick()).append('|').append(interval.riskCause()).append('|')
                    .append(interval.closed()).append('|').append(interval.fallbackActive()).append('\n');
        }
        for (KevinAcceptedOrderTrace trace : result.diagnostics().acceptedOrderTrace()) {
            value.append("O|").append(trace.acceptedTick()).append('|').append(trace.goalId()).append('|')
                    .append(trace.goalType()).append('|').append(trace.side()).append('|').append(trace.orderType())
                    .append('|').append(trace.requestedQuantity()).append('|').append(formatDouble(trace.requestedPrice()))
                    .append('|').append(trace.urgency()).append('|').append(trace.style()).append('|')
                    .append(trace.disposition()).append('|').append(trace.sourceSuggestedCooldownTicks()).append('|')
                    .append(trace.committedCooldownUntilTick()).append('|').append(trace.fallbackCooldownUsed())
                    .append('|').append(trace.firstFillTick()).append('|').append(trace.committedFillVolume())
                    .append('|').append(trace.terminalTick()).append('|').append(trace.terminalState()).append('\n');
        }
        for (AgentGoal goal : result.goalHistory()) {
            value.append("G|").append(goal.goalId()).append('|').append(goal.goalType()).append('|')
                    .append(goal.state()).append('|').append(goal.createdTick()).append('|')
                    .append(goal.activatedTick()).append('|').append(goal.updatedTick()).append('\n');
        }
        for (GoalProgressObservation observation : result.progressObservations()) {
            value.append("Q|").append(observation.tick()).append('|').append(observation.goalId()).append('|')
                    .append(observation.currentSettledShares()).append('|').append(observation.progressShares())
                    .append('|').append(observation.completed()).append('\n');
        }
        return value.toString();
    }

    private static String transactionFingerprint(RunResult result) {
        return result.transactions().stream().map(transaction -> transaction.tick() + "|"
                + transaction.buyerName() + "|" + transaction.sellerName() + "|"
                + formatDouble(transaction.price()) + "|" + transaction.volume() + "|"
                + transaction.marketOrder() + "|" + transaction.orderType() + "|"
                + transaction.buyerInitiated()).collect(Collectors.joining("\n"));
    }

    private static String canonicalState(StockMarketModel model, int tick) {
        StringBuilder value = new StringBuilder();
        value.append(tick).append('|').append(formatDouble(model.getStock().getPrice()));
        for (StockMarketModel.TraderSnapshot snapshot : model.getTraderSnapshots()) {
            value.append('|').append(snapshot.agentId == null ? snapshot.traderType : snapshot.agentId)
                    .append(':').append(String.format(Locale.ROOT, "%.4f:%.4f",
                            snapshot.availableFunds, snapshot.frozenFunds))
                    .append(':').append(snapshot.availableStocks).append(':').append(snapshot.frozenStocks);
        }
        List<String> orders = new ArrayList<>();
        model.getOrderBook().getBuyOrders().forEach(order -> orders.add(canonicalOrder(order)));
        model.getOrderBook().getSellOrders().forEach(order -> orders.add(canonicalOrder(order)));
        orders.sort(Comparator.naturalOrder());
        orders.forEach(order -> value.append('|').append(order));
        return value.toString();
    }

    private static String canonicalOrder(Order order) {
        return order.getSide() + ":" + formatDouble(order.getPrice()) + ":" + order.getVolume() + ":"
                + (order.getTrader() == null ? "-" : order.getTrader().getDisplayName());
    }

    private static int positiveVolume(Transaction transaction) {
        if (transaction == null) return 0;
        return transaction.isMarketOrder() ? transaction.getActualVolume() : transaction.getVolume();
    }

    private static double totalCash(StockMarketModel model) {
        return model.getTraderSnapshots().stream()
                .mapToDouble(snapshot -> snapshot.availableFunds + snapshot.frozenFunds).sum();
    }

    private static LongStats longStats(List<Long> values) {
        List<Long> sorted = values == null ? List.of() : values.stream().sorted().toList();
        return new LongStats(sorted);
    }

    private static DoubleStats doubleStats(List<Double> values) {
        List<Double> sorted = values == null ? List.of() : values.stream()
                .filter(Double::isFinite).sorted().toList();
        return new DoubleStats(sorted);
    }

    private static double average(List<Double> values) {
        return values == null ? 0.0 : values.stream().filter(Double::isFinite)
                .mapToDouble(Double::doubleValue).average().orElse(0.0);
    }

    private static double averageLong(List<Long> values) {
        return values == null ? 0.0 : values.stream().mapToLong(Long::longValue)
                .average().orElse(0.0);
    }

    private static long percentile(List<Double> values, double percentile) {
        if (values == null || values.isEmpty()) return 0;
        List<Double> sorted = values.stream().filter(Double::isFinite).sorted().toList();
        if (sorted.isEmpty()) return 0;
        int index = Math.max(0, Math.min(sorted.size() - 1,
                (int) Math.ceil(percentile * sorted.size()) - 1));
        return Math.round(sorted.get(index));
    }

    private static long percentileLong(List<Long> values, double percentile) {
        if (values == null || values.isEmpty()) return 0;
        List<Long> sorted = values.stream().sorted().toList();
        int index = Math.max(0, Math.min(sorted.size() - 1,
                (int) Math.ceil(percentile * sorted.size()) - 1));
        return sorted.get(index);
    }

    private static long rollingMax(List<Long> values, int window) {
        long max = 0;
        long sum = 0;
        for (int index = 0; index < values.size(); index++) {
            sum += values.get(index);
            if (index >= window) sum -= values.get(index - window);
            max = Math.max(max, sum);
        }
        return max;
    }

    private static double ratio(long numerator, long denominator) {
        return denominator <= 0 ? 0.0 : (double) numerator / denominator;
    }

    private static String compact(LongStats value) {
        return String.format(Locale.ROOT, "%d/%.2f/%d/%d/%d/%d/%d/%d",
                value.count(), value.mean(), value.p50(), value.p75(), value.p90(),
                value.p95(), value.max(), value.min());
    }

    private static String compact(DoubleStats value) {
        return String.format(Locale.ROOT, "%d/%.4f/%.4f/%.4f/%.4f/%.4f/%.4f/%.4f",
                value.count(), value.mean(), value.p50(), value.p75(), value.p90(),
                value.p95(), value.max(), value.min());
    }

    private static String compactMap(Map<?, ?> values) {
        return values.entrySet().stream().sorted(Comparator.comparing(entry -> entry.getKey().toString()))
                .map(entry -> entry.getKey() + ":" + entry.getValue()).collect(Collectors.joining(","));
    }

    private static String formatDouble(double value) {
        return Double.isFinite(value) ? String.format(Locale.ROOT, "%.10f", value) : "NaN";
    }

    private static String digest(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : bytes) hex.append(String.format(Locale.ROOT, "%02x", b));
            return hex.substring(0, 16);
        } catch (NoSuchAlgorithmException exception) {
            throw new AssertionError(exception);
        }
    }

    private record RunResult(
            long seed,
            int ticks,
            Variant variant,
            String defaultMode,
            KevinGoalDiagnosticsSnapshot diagnostics,
            List<TransactionObservation> transactions,
            List<String> stateSequence,
            List<GoalProgressObservation> progressObservations,
            List<String> violations,
            long maxCyclesInOneTick,
            long coordinatorCycles,
            int initialInventory,
            double initialCash,
            double initialPrice,
            double endingPrice,
            double endingCash,
            int endingKevinShares,
            List<AgentGoal> goalHistory,
            Map<Integer, GrowthPoint> checkpoints,
            IdentityShape identityShape) { }

    private record IdentityShape(int retailCount, int traderIdentityCount,
            int accountIdentityCount) { }

    private record TransactionObservation(
            int tick, int volume, String buyerName, String sellerName, boolean marketOrder,
            String orderType, boolean buyerInitiated, boolean kevinBuyer, boolean kevinSeller,
            boolean otherRetail, double price) { }

    private record GoalProgressObservation(
            int tick, String goalId, long currentSettledShares, long progressShares,
            boolean completed) { }

    private record GrowthPoint(
            int tick, int goalHistorySize, int pauseIntervalsSize, int decisionTraceSize,
            int riskTraceSize, int actionabilityTraceSize, int cadenceTraceSize,
            int reentryTraceSize, int acceptedOrderTraceSize, long sourceEvaluations,
            long waitDecisions, long allowedProposals, long attempts, long committedFillVolume,
            long goalsCreated, long pausedGoals, long riskFallbackDecisions, long marketTransactions,
            double endingPrice, long openOrdersP95) { }

    private record WaitEpisode(int waitTick, long latency) { }

    private record LongStats(List<Long> values) {
        private int count() { return values.size(); }
        private double mean() { return values.stream().mapToLong(Long::longValue).average().orElse(0.0); }
        private long min() { return values.isEmpty() ? 0 : values.get(0); }
        private long p50() { return percentile(.50); }
        private long p75() { return percentile(.75); }
        private long p90() { return percentile(.90); }
        private long p95() { return percentile(.95); }
        private long max() { return values.isEmpty() ? 0 : values.get(values.size() - 1); }
        private long percentile(double value) {
            if (values.isEmpty()) return 0;
            int index = Math.max(0, Math.min(values.size() - 1,
                    (int) Math.ceil(value * values.size()) - 1));
            return values.get(index);
        }
    }

    private record DoubleStats(List<Double> values) {
        private int count() { return values.size(); }
        private double mean() { return values.stream().mapToDouble(Double::doubleValue).average().orElse(0.0); }
        private double min() { return values.isEmpty() ? 0.0 : values.get(0); }
        private double p50() { return percentile(.50); }
        private double p75() { return percentile(.75); }
        private double p90() { return percentile(.90); }
        private double p95() { return percentile(.95); }
        private double max() { return values.isEmpty() ? 0.0 : values.get(values.size() - 1); }
        private double percentile(double value) {
            if (values.isEmpty()) return 0.0;
            int index = Math.max(0, Math.min(values.size() - 1,
                    (int) Math.ceil(value * values.size()) - 1));
            return values.get(index);
        }
    }

    private record RepeatSummary(
            int sourceSamples, int attemptSamples, int sameFingerprintEvaluations,
            int repeatedAttempts, int redundantAttempts, double rawSameFingerprintEvaluationRatio,
            double rawSameFingerprintAttemptRatio, double redundantRatio,
            Map<RepeatClass, Integer> classes, Map<Outcome, Integer> outcomes,
            LongStats allGaps, LongStats validGaps, LongStats redundantGaps) { }

    private record CancellationSummary(long cancelled, long count, double ratio) { }

    private record PauseOscillation(LongStats latencies, long shortCount) { }

    private record DeterminismResult(boolean transactions, boolean state, boolean lifecycle,
            boolean ending, String transactionHash, String stateHash, String lifecycleHash) {
        private boolean pass() { return transactions && state && lifecycle && ending; }
    }

    private record GateMetrics(
            long sourceEvaluations, double sourceDensity, LongStats reentry, DoubleStats spread,
            LongStats depth, LongStats openOrders, LongStats orderLifetimes, LongStats goalDurations,
            LongStats pauseDurations, long waitDecisions, long holdDecisions, long allowedProposals,
            long attempts, long accepted, long fills, double attemptsPer1000, double acceptedPer1000,
            double fillsPer1000, long rolling10Attempts, long rolling20Attempts, long acceptedLimit,
            long cancelled, double cancelRatio, long sourceCooldownLongerThanOrder,
            long fallbackCooldown, CancellationSummary cadenceCancellation, RepeatSummary repeat,
            long goalsCreated, long completedGoals, long abortedGoals, long failedGoals, long pausedGoals,
            long resumedGoals, long maxNoProgress, long zeroProgressGoalCount, long stallWarnings,
            long deadWarnings, long riskPauses,
            long riskResumes, long riskFallbacks, long defensiveOrders, long defensiveFills,
            long openPauses, long openLongPauses, PauseOscillation oscillation,
            long marketTransactions, long marketVolume,
            double marketMinPrice, double marketMaxPrice, double endingPrice, double averageSpread,
            long p95Spread, double averageDepth, long p95Depth, long otherRetailFills,
            double endingCash, double endingAssets, int endingShares, double maxDrawdown) {
        private long longUnresolvedPauses() {
            return openLongPauses;
        }
        private long zeroProgressGoals() { return zeroProgressGoalCount; }
    }

    private static final class TickClock extends Clock {
        private long millis = Instant.parse("2026-01-01T00:00:00Z").toEpochMilli();

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(millis); }
        @Override public long millis() { return millis; }
    }
}
