package StockMainAction.model;

import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.KevinActionabilityTrace;
import StockMainAction.model.agent.KevinAcceptedOrderTrace;
import StockMainAction.model.agent.KevinCadencePolicy;
import StockMainAction.model.agent.KevinCadenceTrace;
import StockMainAction.model.agent.KevinGoalCoordinator;
import StockMainAction.model.agent.KevinGoalDiagnosticsSnapshot;
import StockMainAction.model.agent.KevinReentryAttributionTrace;
import StockMainAction.model.agent.KevinReentryDelayCause;
import StockMainAction.model.agent.KevinGoalStrategyMode;
import StockMainAction.model.agent.NamedAgentAdapter;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.RiskPauseInterval;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.core.Transaction;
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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Phase 2B.3.2B implementation-support A/B run.
 *
 * <p>This is deliberately not the Phase 2B.3 activation gate. It compares
 * the same goal-aware configuration with the candidate cadence disabled and
 * enabled, while asserting only architecture/accounting/determinism health.
 * It does not tune thresholds or change runtime defaults.</p>
 */
public class KevinCadencePolicySupportRunTest {
    // Phase2B.3.2C attribution output is intentionally support evidence only.
    private static final long[] FORMAL_SEEDS = {42L, 1001L, 20260911L, 987654L};
    private static final int FORMAL_TICKS = 1500;
    private static final int SOAK_TICKS = 5000;
    private static final int KEVIN_INDEX = 3;

    @Test
    public void cadenceCandidatePassesSupportRunsWithoutBreakingHardInvariants() throws Exception {
        List<RunResult> baseline = new ArrayList<>();
        List<RunResult> candidate = new ArrayList<>();
        for (long seed : FORMAL_SEEDS) {
            RunResult baselineRun = run(seed, FORMAL_TICKS, false);
            RunResult candidateRun = run(seed, FORMAL_TICKS, true);
            assertHardInvariants(baselineRun);
            assertHardInvariants(candidateRun);
            baseline.add(baselineRun);
            candidate.add(candidateRun);
            printComparison("FORMAL", baselineRun, candidateRun);
            printAttributionComparison("FORMAL", baselineRun, candidateRun);
        }

        RunResult baselineSoak = run(987654L, SOAK_TICKS, false);
        RunResult candidateSoak = run(987654L, SOAK_TICKS, true);
        assertHardInvariants(baselineSoak);
        assertHardInvariants(candidateSoak);
        printComparison("SOAK", baselineSoak, candidateSoak);
        printAttributionComparison("SOAK", baselineSoak, candidateSoak);
        printWaitEpisodeReview(candidateSoak);
        printCanonicalPauseTrace(candidateSoak);

        assertTrue("candidate must emit bounded cadence traces",
                candidateSoak.diagnostics().cadenceTrace().size() > 0);
        assertTrue("candidate must emit source-skip evidence",
                candidateSoak.diagnostics().sourceSkippedByCadence()
                        + candidateSoak.diagnostics().sourceSkippedByTradeCooldown() > 0);
        assertTrue("candidate WAIT must not hold an active full trade cooldown",
                candidateSoak.diagnostics().cadenceTrace().stream()
                        .filter(trace -> trace.sourceEvaluated()
                        && "WAIT".equals(trace.proposalDisposition()))
                        .allMatch(trace -> trace.tradeCooldownUntilTick() <= trace.tick()));
        assertAttributionEvidence(baselineSoak);
        assertAttributionEvidence(candidateSoak);
        assertEquals("candidate soak must retain the 11 completed WAIT re-entry episodes",
                11, attributionMetrics(candidateSoak).completedWaitEpisodes());

        RunResult replayA = run(42L, FORMAL_TICKS, true);
        RunResult replayB = run(42L, FORMAL_TICKS, true);
        assertHardInvariants(replayA);
        assertHardInvariants(replayB);
        assertEquals("candidate same-seed state sequence must be deterministic",
                replayA.stateSequence(), replayB.stateSequence());
        assertEquals("candidate same-seed diagnostic sequence must be deterministic",
                canonicalTrace(replayA), canonicalTrace(replayB));
        System.out.println("PHASE2B32_DETERMINISM|seed=42|ticks=1500|candidate=true|result=PASS"
                + "|trace=" + digest(canonicalTrace(replayA))
                + "|state=" + digest(String.join("\n", replayA.stateSequence())));

        printComparison("SOAK_987654_5000", baselineSoak, candidateSoak);
        System.out.println("PHASE2B32_SUPPORT_GATE|result=PASS|runs=AB-4x1500+AB-987654x5000"
                + "|activationGate=DEFERRED|phase2c=NOT_STARTED|thresholdTuning=NONE");
    }

    private static RunResult run(long seed, int ticks, boolean candidate) throws Exception {
        TickClock clock = new TickClock();
        try (StockMarketModel model = new StockMarketModel(seed, clock)) {
            String defaultMode = model.getKevinGoalStrategyMode().name();
            model.setKevinGoalStrategyMode(KevinGoalStrategyMode.PHASE2B2_GOAL_AWARE);
            model.setKevinCadenceCandidateEnabled(candidate);

            RetailInvestorAI kevin = model.getRetailInvestors().get(KEVIN_INDEX);
            List<Transaction> pendingTransactions = new ArrayList<>();
            model.addTransactionListener(pendingTransactions::add);
            List<TransactionObservation> transactions = new ArrayList<>();
            List<String> stateSequence = new ArrayList<>();
            List<String> hardViolations = new ArrayList<>();
            checkIdentity(model, kevin, hardViolations);
            int initialInventory = model.calculateMarketInventory();
            double initialCash = totalCash(model);
            long maxCyclesInOneTick = 0;

            for (int tick = 1; tick <= ticks; tick++) {
                KevinGoalCoordinator coordinator = model.getKevinGoalCoordinator().orElseThrow();
                long beforeCycles = coordinator.decisionCycleCount();
                clock.millis += 1000L;
                model.runSimulationTick();
                SwingUtilities.invokeAndWait(() -> { });
                long afterCycles = coordinator.decisionCycleCount();
                long cyclesThisTick = afterCycles - beforeCycles;
                maxCyclesInOneTick = Math.max(maxCyclesInOneTick, cyclesThisTick);
                if (cyclesThisTick > 1) {
                    hardViolations.add("multiple Kevin strategy cycles at tick " + tick);
                }

                List<Transaction> committedThisTick = new ArrayList<>(pendingTransactions);
                pendingTransactions.clear();
                for (Transaction transaction : committedThisTick) {
                    int volume = transaction == null ? 0
                            : transaction.isMarketOrder()
                                    ? transaction.getActualVolume() : transaction.getVolume();
                    if (transaction != null && volume > 0) {
                        boolean kevinBuyer = transaction.getBuyer() == kevin;
                        boolean kevinSeller = transaction.getSeller() == kevin;
                        boolean otherRetail = !transaction.isMarketOrder()
                                && ((transaction.getBuyer() instanceof RetailInvestorAI buyer
                                        && buyer != kevin)
                                || (transaction.getSeller() instanceof RetailInvestorAI seller
                                        && seller != kevin));
                        transactions.add(new TransactionObservation(
                                tick, transaction, volume, kevinBuyer, kevinSeller, otherRetail));
                    }
                }

                if (model.calculateMarketInventory() != initialInventory) {
                    hardViolations.add("inventory changed at tick " + tick);
                }
                if (Math.abs(totalCash(model) - initialCash) > 0.01) {
                    hardViolations.add("cash changed at tick " + tick);
                }
                checkAccountsAndOrders(model, hardViolations, tick);
                stateSequence.add(canonicalState(model, tick));
            }

            // A final EDT barrier makes the listener observation complete even
            // when the last settlement posted multiple UI callbacks.
            SwingUtilities.invokeAndWait(() -> { });
            KevinGoalDiagnosticsSnapshot diagnostics = model.getKevinGoalDiagnostics();
            KevinGoalCoordinator coordinator = model.getKevinGoalCoordinator().orElseThrow();
            return new RunResult(seed, ticks, candidate, defaultMode, diagnostics,
                    List.copyOf(transactions), List.copyOf(stateSequence),
                    List.copyOf(hardViolations), maxCyclesInOneTick,
                    coordinator.decisionCycleCount(), initialInventory, initialCash,
                    model.getStock().getPrice(), totalCash(model),
                    kevin.getAccount().getStockInventory());
        }
    }

    private static void assertHardInvariants(RunResult result) {
        assertTrue("hard invariant failure: " + result.hardViolations(),
                result.hardViolations().isEmpty());
        assertEquals("product default must remain LEGACY", "LEGACY", result.defaultMode());
        assertTrue("market must produce transactions", result.transactions().size() > 0);
        assertTrue("market must produce positive volume", result.transactions().stream()
                .mapToInt(TransactionObservation::volume).sum() > 0);
        assertTrue("ending price must be finite and positive",
                Double.isFinite(result.endingPrice()) && result.endingPrice() > 0.0);
        assertTrue("Kevin must create at least one Goal",
                result.diagnostics().goalsCreated() > 0);
        assertEquals("one coordinator decision observation per tick",
                result.ticks(), result.diagnostics().decisionTicks());
        assertEquals("coordinator cycles must match diagnostics",
                result.coordinatorCycles(), result.diagnostics().strategyCycles());
        assertEquals("one actionability trace per decision tick", result.ticks(),
                result.diagnostics().actionabilityTrace().size());
        assertEquals("source trace count must match strategy cycles",
                result.diagnostics().strategyCycles(), result.diagnostics().actionabilityTrace().stream()
                        .filter(KevinActionabilityTrace::sourceEvaluated).count());
        assertTrue("no tick may contain more than one coordinator cycle",
                result.maxCyclesInOneTick() <= 1);
        assertTrue("Goal history must remain bounded",
                result.diagnostics().goalHistorySize() <= 512);
        assertTrue("canonical risk pause interval trace must remain bounded",
                result.diagnostics().pauseIntervals().size() <= 512);
        assertTrue("canonical risk pause intervals must be well formed",
                result.diagnostics().pauseIntervals().stream().allMatch(interval ->
                        interval.startTick() >= 0
                                && interval.endTick() >= interval.startTick()
                                && interval.durationTicks() >= 0));
        assertTrue("ending cash must remain finite and non-negative",
                Double.isFinite(result.endingCash()) && result.endingCash() >= -0.01);
        assertTrue("ending Kevin shares must remain non-negative", result.endingKevinShares() >= 0);

        if (result.candidate()) {
            KevinGoalDiagnosticsSnapshot d = result.diagnostics();
            assertEquals("candidate source eval count must match cadence trace",
                    d.sourceEvaluations(), d.cadenceTrace().stream()
                            .filter(KevinCadenceTrace::sourceEvaluated).count());
            assertEquals("candidate cadence skip count must match trace",
                    d.sourceSkippedByCadence(), d.cadenceTrace().stream()
                            .filter(trace -> !trace.sourceAllowed()
                                    && trace.gate() == KevinCadencePolicy.Gate.TACTICAL_RECHECK_DELAY)
                            .count());
            assertEquals("candidate trade skip count must match trace",
                    d.sourceSkippedByTradeCooldown(), d.cadenceTrace().stream()
                            .filter(trace -> !trace.sourceAllowed()
                                    && trace.gate() == KevinCadencePolicy.Gate.TRADE_COOLDOWN)
                            .count());
            assertEquals("candidate source evaluations must be coordinator strategy cycles",
                    d.strategyCycles(), d.sourceEvaluations());
        } else {
            assertEquals("baseline must not emit candidate cadence traces", 0,
                    result.diagnostics().cadenceTrace().size());
            assertEquals("baseline cadence counters must remain zero", 0,
                    result.diagnostics().sourceEvaluations());
        }
    }

    private static void checkIdentity(StockMarketModel model, RetailInvestorAI kevin,
            List<String> violations) {
        NamedAgentAdapter adapter = model.getActorIdentityResolver().findAdapter("actor.kevin")
                .orElse(null);
        if (adapter == null || adapter.getDelegate() != kevin) {
            violations.add("actor.kevin does not reuse retail investor index 3");
        }
        if (model.getRetailInvestors().get(KEVIN_INDEX) != kevin) {
            violations.add("retail investor index 3 changed identity");
        }
        if (model.getKevinGoalCoordinator().isEmpty()
                || !"actor.kevin".equals(model.getKevinGoalCoordinator().get().ownerAgentId())) {
            violations.add("Kevin coordinator identity mismatch");
        }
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

    private static String canonicalState(StockMarketModel model, int tick) {
        StringBuilder value = new StringBuilder();
        value.append(tick).append('|')
                .append(String.format(Locale.ROOT, "%.10f", model.getStock().getPrice()));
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
        return order.getSide() + ":" + String.format(Locale.ROOT, "%.10f", order.getPrice())
                + ":" + order.getVolume() + ":"
                + (order.getTrader() == null ? "-" : order.getTrader().getDisplayName());
    }

    private static void printComparison(String label, RunResult baseline, RunResult candidate) {
        Metrics base = metrics(baseline);
        Metrics next = metrics(candidate);
        System.out.println(String.format(Locale.ROOT,
                "PHASE2B32_AB|label=%s|seed=%d|ticks=%d|baselineSource=%d|candidateSource=%d"
                        + "|baselineCadenceSkip=%d|candidateCadenceSkip=%d|candidateTradeSkip=%d"
                        + "|baselineReentryP50=%s|baselineReentryP95=%s"
                        + "|candidateReentryP50=%s|candidateReentryP95=%s"
                        + "|baselineReentry20=%d/%d|candidateReentry20=%d/%d"
                        + "|baselineHoldRoot=%s|candidateHoldRoot=%s"
                        + "|baselineOrders100=%.4f|candidateOrders100=%.4f"
                        + "|baselineRolling10Max=%d|candidateRolling10Max=%d"
                        + "|baselineSameSignalRepeat=%d/%d|candidateSameSignalRepeat=%d/%d"
                        + "|baselineGoalStall=%d/%d|candidateGoalStall=%d/%d"
                        + "|baselineRiskPause=%d|candidateRiskPause=%d"
                        + "|baselineMarketTx=%d|candidateMarketTx=%d"
                        + "|baselineOtherRetailFills=%d|candidateOtherRetailFills=%d"
                        + "|baselineEndPrice=%.6f|candidateEndPrice=%.6f",
                label, baseline.seed(), baseline.ticks(), baseline.diagnostics().strategyCycles(),
                candidate.diagnostics().sourceEvaluations(),
                baseline.diagnostics().sourceSkippedByCadence(),
                candidate.diagnostics().sourceSkippedByCadence(),
                candidate.diagnostics().sourceSkippedByTradeCooldown(),
                formatPercentile(base.reentryP50()), formatPercentile(base.reentryP95()),
                formatPercentile(next.reentryP50()), formatPercentile(next.reentryP95()),
                base.reentryWithin20(), base.reentrySamples(), next.reentryWithin20(), next.reentrySamples(),
                base.holdRoot(), next.holdRoot(), base.ordersPer100(), next.ordersPer100(),
                base.rolling10Max(), next.rolling10Max(), base.sameSignalRepeats(), base.sourceSamples(),
                next.sameSignalRepeats(), next.sourceSamples(), baseline.diagnostics().maxActiveNoProgressTicks(),
                baseline.diagnostics().stalledGoalWarnings(), candidate.diagnostics().maxActiveNoProgressTicks(),
                candidate.diagnostics().stalledGoalWarnings(), baseline.diagnostics().riskPauseCount(),
                candidate.diagnostics().riskPauseCount(), baseline.transactions().size(),
                candidate.transactions().size(), otherRetailFills(baseline), otherRetailFills(candidate),
                baseline.endingPrice(), candidate.endingPrice()));
    }

    private static void assertAttributionEvidence(RunResult result) {
        KevinGoalDiagnosticsSnapshot diagnostics = result.diagnostics();
        List<KevinReentryAttributionTrace> traces = attributionTraces(result);
        assertEquals("one re-entry attribution trace per Kevin Goal-aware tick",
                result.ticks(), traces.size());
        assertEquals("attribution source evaluations must match actionability source evidence",
                diagnostics.actionabilityTrace().stream()
                        .filter(KevinActionabilityTrace::sourceEvaluated).count(),
                traces.stream().filter(KevinReentryAttributionTrace::sourceEvaluated).count());
        assertEquals("attribution ticks must be unique",
                traces.size(), traces.stream().map(KevinReentryAttributionTrace::tick).distinct().count());
        assertTrue("WAIT attribution must remain zero-intent and non-executing",
                traces.stream()
                        .filter(trace -> trace.disposition()
                                == StockMainAction.model.strategy.ExecutionProposal.Disposition.WAIT)
                        .allMatch(trace -> trace.intentQuantity() == 0
                                && !trace.executionAttempted()
                                && !trace.executionAccepted()));
        assertTrue("accepted-order attribution must be LIMIT-only",
                diagnostics.acceptedOrderTrace().stream()
                        .allMatch(trace -> trace.orderType() == OrderType.LIMIT));
        assertTrue("accepted-order lifecycle ticks must be ordered",
                diagnostics.acceptedOrderTrace().stream().allMatch(trace ->
                        trace.acceptedTick() >= 0
                                && (trace.terminalTick() < 0
                                || trace.terminalTick() >= trace.acceptedTick())));
        assertTrue("attribution delay cause must be explicit",
                traces.stream().allMatch(trace -> trace.primaryDelayCause() != null));
    }

    private static void printAttributionComparison(
            String label, RunResult baseline, RunResult candidate) {
        AttributionMetrics base = attributionMetrics(baseline);
        AttributionMetrics next = attributionMetrics(candidate);
        System.out.println(String.format(Locale.ROOT,
                "PHASE2B32C_COMPARISON|label=%s|seed=%d|ticks=%d"
                        + "|baselineWaitEpisodes=%d|candidateWaitEpisodes=%d"
                        + "|baselineReentry=%s|candidateReentry=%s"
                        + "|baselineSourceEval=%d/%d|candidateSourceEval=%d/%d"
                        + "|baselineAccepted=%d|candidateAccepted=%d"
                        + "|baselineLimit=%d|candidateLimit=%d",
                label, baseline.seed(), baseline.ticks(), base.episodes().size(),
                next.episodes().size(), compactPercentiles(base.allowedLatency()),
                compactPercentiles(next.allowedLatency()), base.sourceEvaluations(),
                base.sourceEligibleTicks(), next.sourceEvaluations(), next.sourceEligibleTicks(),
                baseline.diagnostics().submittedOrders(), candidate.diagnostics().submittedOrders(),
                base.closedLimitOrders() + base.openLimitOrders(),
                next.closedLimitOrders() + next.openLimitOrders()));
        printAttributionRun("BASELINE", baseline, base);
        printAttributionRun("CANDIDATE", candidate, next);
    }

    private static void printAttributionRun(
            String mode, RunResult result, AttributionMetrics metrics) {
        KevinGoalDiagnosticsSnapshot d = result.diagnostics();
        System.out.println(String.format(Locale.ROOT,
                "PHASE2B32C_ATTRIBUTION|mode=%s|seed=%d|ticks=%d|waitEpisodes=%d"
                        + "|completedWaitEpisodes=%d|sourceEligible=%d|sourceEvaluations=%d"
                        + "|sourceEvalOverTrace=%.6f|sourceEvalOverEligible=%.6f"
                        + "|waitDecisions=%d|allowedProposals=%d|normalDirectional=%d"
                        + "|activeCooldownTicks=%d|rejectionBackoffTicks=%d"
                        + "|maxCooldownRemaining=%d|cadenceSkip=%d|tradeSkip=%d"
                        + "|acceptedOrders=%d|rejectedOrders=%d|limitClosed=%d|limitOpen=%d"
                        + "|cooldownLongerThanPendingLifetime=%d/%d",
                mode, result.seed(), result.ticks(), metrics.episodes().size(),
                metrics.completedWaitEpisodes(), metrics.sourceEligibleTicks(),
                metrics.sourceEvaluations(), metrics.sourceEvaluations()
                        / (double) Math.max(1, metrics.sourceTraceTicks()),
                metrics.sourceEvaluations()
                        / (double) Math.max(1, metrics.sourceEligibleTicks()),
                d.waitDecisions(), d.allowedProposals(), d.normalDirectionalDecisions(),
                metrics.activeCooldownTicks(), metrics.rejectionBackoffTicks(),
                metrics.maxCooldownRemaining(), d.sourceSkippedByCadence(),
                d.sourceSkippedByTradeCooldown(), d.submittedOrders(), d.rejectedOrders(),
                metrics.closedLimitOrders(), metrics.openLimitOrders(),
                metrics.cooldownLongerThanPendingLifetime(), metrics.closedLimitOrders()));
        printLatency(mode, "REENTRY_ALLOWED", metrics.allowedLatency());
        printLatency(mode, "EVALUATION", metrics.evaluationLatency());
        printLatency(mode, "COMPATIBILITY", metrics.compatibilityLatency());
        printLatency(mode, "PROPOSAL", metrics.proposalLatency());
        printLatency(mode, "EXECUTION", metrics.executionLatency());
        printLatency(mode, "FILL", metrics.fillLatency());
        printLatency(mode, "ELIGIBLE_TO_ALLOWED", metrics.eligibleToAllowedLatency());
        printRecheckAndClockMetrics(mode, metrics);
        for (KevinReentryDelayCause cause : KevinReentryDelayCause.values()) {
            int count = metrics.delayCauseTicks().getOrDefault(cause, 0);
            if (count > 0) {
                System.out.println(String.format(Locale.ROOT,
                        "PHASE2B32C_CAUSE|mode=%s|cause=%s|ticks=%d|pct=%.6f",
                        mode, cause, count, count * 100.0
                                / Math.max(1, metrics.delayIntervalTicks())));
            }
        }
        System.out.println("PHASE2B32C_SUGGESTED_COOLDOWN|mode=" + mode
                + "|" + integerStats(metrics.suggestedCooldowns()));
        printAcceptedTradeCooldownSummary(mode, result);
        printAcceptedCooldownSummary(mode, d);
        List<KevinReentryAttributionTrace> source = attributionTraces(result).stream()
                .filter(KevinReentryAttributionTrace::sourceEvaluated).toList();
        printCooldownGroups(mode, "GOAL", source,
                trace -> trace.goalType() == null ? "UNKNOWN" : trace.goalType().name());
        printCooldownGroups(mode, "STYLE", source,
                trace -> trace.style().name());
        printCooldownGroups(mode, "ORDER_TYPE", source, trace -> {
            OrderType type = trace.sourceOrderType() == null
                    ? trace.intentType() : trace.sourceOrderType();
            return type == null ? "UNKNOWN" : type.name();
        });
        printCooldownGroups(mode, "EVENT", source,
                trace -> trace.eventActive() ? "ACTIVE" : "INACTIVE");
        printCooldownGroups(mode, "RISK", source,
                trace -> trace.riskActive() ? "ACTIVE" : trace.riskState().name());
        printCooldownGroups(mode, "OPEN_ORDER", source,
                trace -> trace.openOrderCount() > 0 ? "OPEN" : "EMPTY");
        TreeMap<String, Integer> goalCauseTicks = new TreeMap<>();
        for (WaitEpisode episode : metrics.episodes()) {
            int end = episode.endTick();
            for (KevinReentryAttributionTrace trace : episode.timeline()) {
                if (trace.tick() < episode.waitTick() || trace.tick() >= end) continue;
                if (trace.primaryDelayCause() == KevinReentryDelayCause.NONE) continue;
                String key = episode.goalId() + ":" + trace.primaryDelayCause();
                goalCauseTicks.merge(key, 1, Integer::sum);
            }
        }
        goalCauseTicks.forEach((key, value) -> System.out.println(
                "PHASE2B32C_GOAL_CAUSE|mode=" + mode + "|goalCause=" + key + "|ticks=" + value));
        if (result.ticks() == SOAK_TICKS) printGoalAttribution(mode, result);
    }

    private static void printLatency(String mode, String metric, List<Long> values) {
        System.out.println("PHASE2B32C_LATENCY|mode=" + mode + "|metric=" + metric
                + "|" + longStats(values));
    }

    private static void printRecheckAndClockMetrics(
            String mode, AttributionMetrics metrics) {
        List<Long> scheduled = new ArrayList<>();
        List<Long> extraAfterDue = new ArrayList<>();
        int recheckDueCount = 0;
        int sourceEvaluatedAtDue = 0;
        int sourceEvaluatedLate = 0;
        int sourceNeverEvaluatedBeforeBoundary = 0;
        for (WaitEpisode episode : metrics.episodes()) {
            if (episode.timeline().isEmpty()) continue;
            KevinReentryAttributionTrace start = episode.timeline().get(0);
            int dueTick = start.recheckNotBeforeTick();
            if (dueTick <= episode.waitTick()) continue;
            recheckDueCount++;
            scheduled.add((long) dueTick - episode.waitTick());
            int firstEvaluation = episode.firstSourceEvaluationTick();
            if (firstEvaluation < 0) {
                sourceNeverEvaluatedBeforeBoundary++;
            } else if (firstEvaluation == dueTick) {
                sourceEvaluatedAtDue++;
                extraAfterDue.add(0L);
            } else if (firstEvaluation > dueTick) {
                sourceEvaluatedLate++;
                extraAfterDue.add((long) firstEvaluation - dueTick);
            } else {
                // An evaluation before the committed deadline is conservative
                // evidence of no extra delay, never negative latency.
                extraAfterDue.add(0L);
            }
        }
        System.out.println("PHASE2B32C_RECHECK|mode=" + mode
                + "|scheduled=" + longStats(scheduled)
                + "|extraAfterDue=" + longStats(extraAfterDue)
                + "|recheckDueCount=" + recheckDueCount
                + "|sourceEvaluatedAtDue=" + sourceEvaluatedAtDue
                + "|sourceEvaluatedLate=" + sourceEvaluatedLate
                + "|sourceNeverEvaluatedBeforeBoundary="
                + sourceNeverEvaluatedBeforeBoundary);

        List<Long> wallClock = new ArrayList<>();
        List<Long> eligibleClock = new ArrayList<>();
        long riskExcludedTicks = 0;
        long eventTicks = 0;
        for (WaitEpisode episode : metrics.episodes()) {
            if (episode.firstAllowedTick() < 0) continue;
            long wall = (long) episode.firstAllowedTick() - episode.waitTick();
            long risk = 0;
            long event = 0;
            for (KevinReentryAttributionTrace trace : episode.timeline()) {
                if (trace.tick() < episode.waitTick()
                        || trace.tick() >= episode.firstAllowedTick()) continue;
                if (trace.primaryDelayCause() == KevinReentryDelayCause.RISK_DELAY) risk++;
                if (trace.primaryDelayCause()
                        == KevinReentryDelayCause.EVENT_SUPPRESSION_DELAY) event++;
            }
            wallClock.add(wall);
            eligibleClock.add(Math.max(0L, wall - risk));
            riskExcludedTicks += risk;
            eventTicks += event;
        }
        System.out.println("PHASE2B32C_CLOCK|mode=" + mode
                + "|wallClock=" + longStats(wallClock)
                + "|eligibleClock=" + longStats(eligibleClock)
                + "|riskExcludedTicks=" + riskExcludedTicks
                + "|eventTicks=" + eventTicks
                + "|definition=eligible-clock subtracts only primary RISK_DELAY;"
                + " event is reported but not silently removed");
    }

    private static void printGoalAttribution(String mode, RunResult result) {
        TreeMap<String, GoalAccumulator> goals = new TreeMap<>();
        for (KevinReentryAttributionTrace trace : attributionTraces(result)) {
            GoalAccumulator goal = goals.computeIfAbsent(trace.goalId(),
                    ignored -> new GoalAccumulator(trace.goalId(), trace.goalType()));
            goal.observe(trace);
        }
        for (KevinActionabilityTrace trace : result.diagnostics().actionabilityTrace()) {
            GoalAccumulator goal = goals.get(trace.goalId());
            if (goal != null) goal.progressShares = Math.max(goal.progressShares,
                    trace.goalProgressShares());
        }
        goals.values().forEach(goal -> System.out.println(
                "PHASE2B32C_GOAL_SUMMARY|mode=" + mode
                        + "|goal=" + goal.goalId
                        + "|goalType=" + goal.goalType
                        + "|start=" + goal.startTick
                        + "|terminal=" + goal.terminalTick
                        + "|duration=" + goal.duration(result.ticks())
                        + "|sourceEvaluations=" + goal.sourceEvaluations
                        + "|wait=" + goal.waitDecisions
                        + "|allowed=" + goal.allowedProposals
                        + "|accepted=" + goal.acceptedOrders
                        + "|fills=" + goal.fills
                        + "|cadenceBlocked=" + goal.cause(KevinReentryDelayCause.TACTICAL_RECHECK_DELAY)
                        + "|tradeCooldownBlocked=" + goal.cause(KevinReentryDelayCause.TRADE_COOLDOWN_DELAY)
                        + "|rejectionBackoff=" + goal.cause(KevinReentryDelayCause.REJECTION_BACKOFF_DELAY)
                        + "|riskBlocked=" + goal.cause(KevinReentryDelayCause.RISK_DELAY)
                        + "|eventHold=" + goal.cause(KevinReentryDelayCause.EVENT_SUPPRESSION_DELAY)
                        + "|openOrderHold=" + goal.cause(KevinReentryDelayCause.OPEN_ORDER_DELAY)
                        + "|sourceHold=" + goal.cause(KevinReentryDelayCause.SOURCE_HOLD_DELAY)
                        + "|settledProgressShares=" + goal.progressShares));
    }

    private static final class GoalAccumulator {
        private final String goalId;
        private final GoalType goalType;
        private final EnumMap<KevinReentryDelayCause, Integer> causes =
                new EnumMap<>(KevinReentryDelayCause.class);
        private int startTick = Integer.MAX_VALUE;
        private int terminalTick = -1;
        private int sourceEvaluations;
        private int waitDecisions;
        private int allowedProposals;
        private int acceptedOrders;
        private int fills;
        private long progressShares;

        private GoalAccumulator(String goalId, GoalType goalType) {
            this.goalId = goalId;
            this.goalType = goalType;
        }

        private void observe(KevinReentryAttributionTrace trace) {
            startTick = Math.min(startTick, trace.tick());
            if (trace.goalTerminalTick() >= 0) {
                terminalTick = terminalTick < 0 ? trace.goalTerminalTick()
                        : Math.min(terminalTick, trace.goalTerminalTick());
            }
            if (trace.sourceEvaluated()) sourceEvaluations++;
            if (trace.disposition()
                    == StockMainAction.model.strategy.ExecutionProposal.Disposition.WAIT) {
                waitDecisions++;
            }
            if (trace.disposition()
                    == StockMainAction.model.strategy.ExecutionProposal.Disposition.ALLOWED) {
                allowedProposals++;
            }
            if (trace.executionAccepted()
                    && trace.disposition()
                    == StockMainAction.model.strategy.ExecutionProposal.Disposition.ALLOWED) {
                acceptedOrders++;
            }
            if (trace.immediateFilled() || trace.committedFillVolume() > 0) fills++;
            causes.merge(trace.primaryDelayCause(), 1, Integer::sum);
        }

        private int cause(KevinReentryDelayCause cause) {
            return causes.getOrDefault(cause, 0);
        }

        private int duration(int totalTicks) {
            int end = terminalTick >= 0 ? terminalTick : totalTicks + 1;
            return Math.max(0, end - startTick);
        }
    }

    private static void printCooldownGroups(
            String mode,
            String dimension,
            List<KevinReentryAttributionTrace> source,
            Function<KevinReentryAttributionTrace, String> keyFunction) {
        TreeMap<String, List<Integer>> groups = new TreeMap<>();
        for (KevinReentryAttributionTrace trace : source) {
            if (trace.sourceSuggestedCooldownTicks() <= 0) continue;
            String key = keyFunction.apply(trace);
            groups.computeIfAbsent(key == null || key.isBlank() ? "UNKNOWN" : key,
                    ignored -> new ArrayList<>()).add(trace.sourceSuggestedCooldownTicks());
        }
        groups.forEach((key, values) -> System.out.println(
                "PHASE2B32C_COOLDOWN_GROUP|mode=" + mode + "|dimension=" + dimension
                        + "|key=" + key + "|" + integerStats(values)));
    }

    private static void printAcceptedCooldownSummary(
            String mode, KevinGoalDiagnosticsSnapshot diagnostics) {
        List<KevinAcceptedOrderTrace> orders = diagnostics.acceptedOrderTrace().stream()
                .filter(trace -> trace.orderType() == OrderType.LIMIT
                        && trace.disposition()
                        == StockMainAction.model.strategy.ExecutionProposal.Disposition.ALLOWED)
                .toList();
        List<Integer> suggested = orders.stream()
                .map(KevinAcceptedOrderTrace::sourceSuggestedCooldownTicks)
                .filter(value -> value > 0).toList();
        List<Integer> actual = orders.stream()
                .map(trace -> Math.max(0, trace.committedCooldownUntilTick()
                        - trace.acceptedTick())).toList();
        long fallback = orders.stream().filter(KevinAcceptedOrderTrace::fallbackCooldownUsed).count();
        System.out.println("PHASE2B32C_ACCEPTED_COOLDOWN|mode=" + mode
                + "|orders=" + orders.size()
                + "|suggestedPositive=" + suggested.size()
                + "|fallbackUsed=" + fallback
                + "|suggested=" + integerStats(suggested)
                + "|actualDuration=" + integerStats(actual));
        printAcceptedCooldownGroups(mode, "GOAL", orders,
                trace -> trace.goalType() == null ? "UNKNOWN" : trace.goalType().name());
        printAcceptedCooldownGroups(mode, "STYLE", orders,
                trace -> trace.style().name());
        printAcceptedCooldownGroups(mode, "ORDER_TYPE", orders,
                trace -> trace.orderType().name());
    }

    private static void printAcceptedTradeCooldownSummary(
            String mode, RunResult result) {
        List<KevinReentryAttributionTrace> accepted = attributionTraces(result).stream()
                .filter(trace -> trace.disposition()
                        == StockMainAction.model.strategy.ExecutionProposal.Disposition.ALLOWED)
                .filter(KevinReentryAttributionTrace::executionAccepted)
                .filter(trace -> trace.intentQuantity() > 0).toList();
        List<Integer> suggested = accepted.stream()
                .map(KevinReentryAttributionTrace::sourceSuggestedCooldownTicks)
                .filter(value -> value > 0).toList();
        List<Integer> actual = accepted.stream()
                .map(trace -> Math.max(0, (result.candidate()
                        ? trace.tradeCooldownUntilTick()
                        : trace.sourceCommittedCooldownUntilTick()) - trace.tick())).toList();
        long fallback = accepted.stream().filter(trace -> trace.sourceSuggestedCooldownTicks() <= 0
                && (result.candidate() ? trace.tradeCooldownUntilTick()
                : trace.sourceCommittedCooldownUntilTick()) > trace.tick()).count();
        System.out.println("PHASE2B32C_ACCEPTED_TRADE_COOLDOWN|mode=" + mode
                + "|orders=" + accepted.size()
                + "|suggestedPositive=" + suggested.size()
                + "|fallbackUsed=" + fallback
                + "|suggested=" + integerStats(suggested)
                + "|actualDuration=" + integerStats(actual));
        printAcceptedTradeCooldownGroups(mode, "GOAL", accepted,
                trace -> trace.goalType() == null ? "UNKNOWN" : trace.goalType().name());
        printAcceptedTradeCooldownGroups(mode, "STYLE", accepted,
                trace -> trace.style().name());
        printAcceptedTradeCooldownGroups(mode, "ORDER_TYPE", accepted,
                trace -> trace.intentType() == null ? "UNKNOWN" : trace.intentType().name());
    }

    private static void printAcceptedTradeCooldownGroups(
            String mode,
            String dimension,
            List<KevinReentryAttributionTrace> traces,
            Function<KevinReentryAttributionTrace, String> keyFunction) {
        TreeMap<String, List<Integer>> groups = new TreeMap<>();
        for (KevinReentryAttributionTrace trace : traces) {
            if (trace.sourceSuggestedCooldownTicks() <= 0) continue;
            String key = keyFunction.apply(trace);
            groups.computeIfAbsent(key == null || key.isBlank() ? "UNKNOWN" : key,
                    ignored -> new ArrayList<>()).add(trace.sourceSuggestedCooldownTicks());
        }
        groups.forEach((key, values) -> System.out.println(
                "PHASE2B32C_ACCEPTED_TRADE_COOLDOWN_GROUP|mode=" + mode
                        + "|dimension=" + dimension + "|key=" + key
                        + "|" + integerStats(values)));
    }

    private static void printAcceptedCooldownGroups(
            String mode,
            String dimension,
            List<KevinAcceptedOrderTrace> orders,
            Function<KevinAcceptedOrderTrace, String> keyFunction) {
        TreeMap<String, List<Integer>> groups = new TreeMap<>();
        for (KevinAcceptedOrderTrace trace : orders) {
            if (trace.sourceSuggestedCooldownTicks() <= 0) continue;
            String key = keyFunction.apply(trace);
            groups.computeIfAbsent(key == null || key.isBlank() ? "UNKNOWN" : key,
                    ignored -> new ArrayList<>()).add(trace.sourceSuggestedCooldownTicks());
        }
        groups.forEach((key, values) -> System.out.println(
                "PHASE2B32C_ACCEPTED_COOLDOWN_GROUP|mode=" + mode
                        + "|dimension=" + dimension + "|key=" + key
                        + "|" + integerStats(values)));
    }

    private static void printWaitEpisodeReview(RunResult result) {
        List<WaitEpisode> allEpisodes = waitEpisodes(result);
        List<WaitEpisode> episodes = allEpisodes.stream()
                .filter(episode -> episode.firstAllowedTick() >= 0).toList();
        System.out.println("PHASE2B32C_WAIT_EPISODE_HEADER|seed=" + result.seed()
                + "|ticks=" + result.ticks() + "|count=" + episodes.size()
                + "|totalEpisodes=" + allEpisodes.size()
                + "|definition=WAIT source decision through first normal ALLOWED, terminal, or PAUSED boundary");
        for (int index = 0; index < episodes.size(); index++) {
            WaitEpisode episode = episodes.get(index);
            KevinReentryAttributionTrace start = episode.timeline().get(0);
            String timeline = compactCauseTimeline(episode.timeline());
            if (timeline.length() > 3000) timeline = timeline.substring(0, 3000) + "...";
            System.out.println(String.format(Locale.ROOT,
                    "PHASE2B32C_WAIT_EPISODE|index=%d|goal=%s|goalType=%s|waitTick=%d"
                            + "|sourceAction=%s|tacticalBias=%s|sourceConfidence=%.4f"
                            + "|sourceSuggestedCooldown=%d|recheckNotBefore=%d"
                            + "|tradeCooldownUntil=%d|rejectionBackoffUntil=%d|riskState=%s"
                            + "|openOrderCount=%d|eventActive=%s|firstSourceEligible=%d"
                            + "|firstSourceEvaluation=%d|firstCompatibleTactical=%d"
                            + "|firstAllowed=%d|firstIntent=%d|firstAccepted=%d|firstFill=%d"
                            + "|goalTerminal=%d|riskPauseBoundary=%d|endTick=%d|timeline=%s",
                    index + 1, episode.goalId(), episode.goalType(), episode.waitTick(),
                    start.sourceAction(), start.tacticalBias(), start.sourceConfidence(),
                    start.sourceSuggestedCooldownTicks(), start.recheckNotBeforeTick(),
                    start.tradeCooldownUntilTick(), start.rejectionBackoffUntilTick(),
                    start.riskState(), start.openOrderCount(), start.eventActive(),
                    episode.firstSourceEligibleTick(), episode.firstSourceEvaluationTick(),
                    episode.firstCompatibleTacticalTick(), episode.firstAllowedTick(),
                    episode.firstIntentTick(), episode.firstAcceptedTick(), episode.firstFillTick(),
                    episode.goalTerminalTick(), episode.riskPauseBoundaryTick(),
                    episode.endTick(), timeline));
        }
    }

    private static String compactCauseTimeline(List<KevinReentryAttributionTrace> timeline) {
        if (timeline == null || timeline.isEmpty()) return "EMPTY";
        List<String> spans = new ArrayList<>();
        KevinReentryDelayCause activeCause = null;
        int spanStart = -1;
        int spanEnd = -1;
        for (KevinReentryAttributionTrace trace : timeline) {
            KevinReentryDelayCause cause = trace.primaryDelayCause();
            if (activeCause == null) {
                activeCause = cause;
                spanStart = trace.tick();
                spanEnd = trace.tick();
                continue;
            }
            if (cause == activeCause && trace.tick() == spanEnd + 1) {
                spanEnd = trace.tick();
                continue;
            }
            spans.add(formatCauseSpan(spanStart, spanEnd, activeCause));
            activeCause = cause;
            spanStart = trace.tick();
            spanEnd = trace.tick();
        }
        spans.add(formatCauseSpan(spanStart, spanEnd, activeCause));
        return String.join(";", spans);
    }

    private static String formatCauseSpan(
            int startTick, int endTick, KevinReentryDelayCause cause) {
        return startTick == endTick
                ? startTick + ":" + cause
                : startTick + "-" + endTick + ":" + cause;
    }

    private static void printCanonicalPauseTrace(RunResult candidate) {
        long totalDuration = candidate.diagnostics().pauseIntervals().stream()
                .mapToLong(RiskPauseInterval::durationTicks).sum();
        long fallbackCount = candidate.diagnostics().pauseIntervals().stream()
                .filter(RiskPauseInterval::fallbackActive).count();
        System.out.println("PHASE2B32_CANONICAL_PAUSE_HEADER|seed=" + candidate.seed()
                + "|ticks=" + candidate.ticks()
                + "|count=" + candidate.diagnostics().pauseIntervals().size()
                + "|totalDuration=" + totalDuration
                + "|fallbackCount=" + fallbackCount
                + "|definition=RiskPauseInterval only; cadence re-check is not a risk interval");
        candidate.diagnostics().pauseIntervals().stream()
                .sorted(Comparator.comparingLong(RiskPauseInterval::durationTicks).reversed())
                .limit(8)
                .forEach(interval -> System.out.println(
                        "PHASE2B32_CANONICAL_PAUSE|goal=" + interval.goalId()
                                + "|start=" + interval.startTick()
                                + "|end=" + interval.endTick()
                                + "|duration=" + interval.durationTicks()
                                + "|cause=" + interval.riskCause()
                                + "|closed=" + interval.closed()
                                + "|fallback=" + interval.fallbackActive()));
    }

    private static void assertAttributionEvidenceForMetrics(RunResult result) {
        // Keep the analysis path executable even when a focused test calls the
        // metrics helpers directly in a debugger.
        assertAttributionEvidence(result);
        attributionMetrics(result);
    }

    private static List<KevinReentryAttributionTrace> attributionTraces(RunResult result) {
        return result.diagnostics().reentryAttributionTrace().stream()
                .sorted(Comparator.comparingInt(KevinReentryAttributionTrace::tick)).toList();
    }

    private static AttributionMetrics attributionMetrics(RunResult result) {
        List<KevinReentryAttributionTrace> traces = attributionTraces(result);
        List<WaitEpisode> episodes = waitEpisodes(result);
        List<Long> evaluation = new ArrayList<>();
        List<Long> compatibility = new ArrayList<>();
        List<Long> proposal = new ArrayList<>();
        List<Long> allowed = new ArrayList<>();
        List<Long> execution = new ArrayList<>();
        List<Long> fill = new ArrayList<>();
        List<Long> eligibleToAllowed = new ArrayList<>();
        EnumMap<KevinReentryDelayCause, Integer> causes =
                new EnumMap<>(KevinReentryDelayCause.class);
        int delayIntervalTicks = 0;
        int completedWaitEpisodes = 0;
        for (WaitEpisode episode : episodes) {
            if (episode.firstSourceEvaluationTick() >= 0) {
                evaluation.add((long) episode.firstSourceEvaluationTick() - episode.waitTick());
            }
            if (episode.firstCompatibleTacticalTick() >= 0) {
                compatibility.add((long) episode.firstCompatibleTacticalTick() - episode.waitTick());
            }
            if (episode.firstAllowedTick() >= 0) {
                long latency = (long) episode.firstAllowedTick() - episode.waitTick();
                proposal.add(latency);
                allowed.add(latency);
                completedWaitEpisodes++;
            }
            if (episode.firstAcceptedTick() >= 0) {
                execution.add((long) episode.firstAcceptedTick() - episode.waitTick());
            }
            if (episode.firstFillTick() >= 0) {
                fill.add((long) episode.firstFillTick() - episode.waitTick());
            }
            if (episode.firstSourceEligibleTick() >= 0 && episode.firstAllowedTick() >= 0) {
                eligibleToAllowed.add((long) episode.firstAllowedTick()
                        - episode.firstSourceEligibleTick());
            }
            for (KevinReentryAttributionTrace trace : episode.timeline()) {
                if (trace.tick() < episode.waitTick() || trace.tick() >= episode.endTick()) continue;
                delayIntervalTicks++;
                KevinReentryDelayCause cause = trace.primaryDelayCause();
                if (cause != KevinReentryDelayCause.NONE) {
                    causes.merge(cause, 1, Integer::sum);
                }
            }
        }

        List<Integer> suggestedCooldowns = traces.stream()
                .filter(KevinReentryAttributionTrace::sourceEvaluated)
                .map(KevinReentryAttributionTrace::sourceSuggestedCooldownTicks)
                .filter(value -> value > 0).toList();
        long activeCooldownTicks = 0;
        long rejectionBackoffTicks = 0;
        int maxCooldownRemaining = 0;
        for (KevinReentryAttributionTrace trace : traces) {
            int actualDeadline = result.candidate()
                    ? trace.tradeCooldownUntilTick() : trace.sourceCommittedCooldownUntilTick();
            if (actualDeadline > trace.tick()) {
                activeCooldownTicks++;
                maxCooldownRemaining = Math.max(maxCooldownRemaining, actualDeadline - trace.tick());
            }
            if (trace.rejectionBackoffUntilTick() > trace.tick()) rejectionBackoffTicks++;
        }
        int closedLimitOrders = 0;
        int openLimitOrders = 0;
        int cooldownLongerThanPendingLifetime = 0;
        for (KevinAcceptedOrderTrace order : result.diagnostics().acceptedOrderTrace()) {
            if (order.orderType() != OrderType.LIMIT
                    || order.disposition()
                    != StockMainAction.model.strategy.ExecutionProposal.Disposition.ALLOWED) continue;
            if (order.terminalTick() < 0) {
                openLimitOrders++;
                continue;
            }
            closedLimitOrders++;
            int cooldownDuration = Math.max(0, order.committedCooldownUntilTick()
                    - order.acceptedTick());
            int lifetime = Math.max(0, order.terminalTick() - order.acceptedTick());
            if (cooldownDuration > lifetime) cooldownLongerThanPendingLifetime++;
        }
        return new AttributionMetrics(episodes, completedWaitEpisodes,
                traces.stream().filter(KevinReentryAttributionTrace::sourceEligible).count(),
                traces.stream().filter(KevinReentryAttributionTrace::sourceEvaluated).count(),
                traces.size(), evaluation, compatibility, proposal, allowed, execution, fill,
                eligibleToAllowed, causes, delayIntervalTicks, suggestedCooldowns,
                activeCooldownTicks, rejectionBackoffTicks, maxCooldownRemaining,
                cooldownLongerThanPendingLifetime, closedLimitOrders, openLimitOrders);
    }

    private static List<WaitEpisode> waitEpisodes(RunResult result) {
        List<KevinReentryAttributionTrace> traces = attributionTraces(result);
        List<WaitEpisode> episodes = new ArrayList<>();
        for (int index = 0; index < traces.size(); index++) {
            KevinReentryAttributionTrace start = traces.get(index);
            if (!isWaitStart(start)) continue;
            List<KevinReentryAttributionTrace> timeline = new ArrayList<>();
            timeline.add(start);
            int endIndex = index;
            int riskPauseBoundary = -1;
            for (int next = index + 1; next < traces.size(); next++) {
                KevinReentryAttributionTrace trace = traces.get(next);
                if (!start.goalId().equals(trace.goalId())) break;
                if (trace.goalState() == GoalState.PAUSED) {
                    riskPauseBoundary = trace.tick();
                    break;
                }
                timeline.add(trace);
                endIndex = next;
                if (isNormalAllowed(trace)) break;
                if (trace.goalTerminalTick() >= 0
                        && trace.tick() >= trace.goalTerminalTick()) break;
            }
            int firstSourceEligible = firstAfter(timeline, start.tick(),
                    KevinReentryAttributionTrace::sourceEligible);
            int firstSourceEvaluation = firstAfter(timeline, start.tick(),
                    KevinReentryAttributionTrace::sourceEvaluated);
            int firstCompatible = firstAfter(timeline, start.tick(),
                    KevinCadencePolicySupportRunTest::isCompatibleActionable);
            int firstAllowed = firstAfter(timeline, start.tick(),
                    KevinCadencePolicySupportRunTest::isNormalAllowed);
            int firstIntent = firstAfter(timeline, start.tick(),
                    trace -> trace.intentQuantity() > 0);
            int firstAccepted = firstAfter(timeline, start.tick(),
                    trace -> trace.executionAccepted()
                            && trace.disposition()
                            == StockMainAction.model.strategy.ExecutionProposal.Disposition.ALLOWED);
            int goalTerminal = -1;
            for (KevinReentryAttributionTrace trace : timeline) {
                if (trace.goalTerminalTick() >= 0
                        && (goalTerminal < 0 || trace.goalTerminalTick() < goalTerminal)) {
                    goalTerminal = trace.goalTerminalTick();
                }
            }
            int firstFill = firstFillTick(result, start, timeline, firstAccepted);
            int endTick = firstAllowed >= 0 ? firstAllowed
                    : riskPauseBoundary >= 0 ? riskPauseBoundary
                    : goalTerminal >= 0 ? goalTerminal
                    : timeline.get(timeline.size() - 1).tick() + 1;
            episodes.add(new WaitEpisode(
                    start.goalId(), start.goalType(), start.tick(), firstSourceEligible,
                    firstSourceEvaluation, firstCompatible, firstAllowed, firstIntent,
                    firstAccepted, firstFill, goalTerminal, riskPauseBoundary, endTick,
                    List.copyOf(timeline)));
            index = endIndex;
        }
        return episodes;
    }

    private static boolean isWaitStart(KevinReentryAttributionTrace trace) {
        return trace.sourceEvaluated()
                && trace.disposition() == StockMainAction.model.strategy.ExecutionProposal.Disposition.WAIT
                && trace.goalState() == GoalState.ACTIVE;
    }

    private static boolean isNormalAllowed(KevinReentryAttributionTrace trace) {
        return trace.disposition() == StockMainAction.model.strategy.ExecutionProposal.Disposition.ALLOWED
                && trace.goalState() == GoalState.ACTIVE;
    }

    private static boolean isCompatibleActionable(KevinReentryAttributionTrace trace) {
        if (!trace.sourceEvaluated() || !trace.tacticalActionable()) return false;
        if (trace.goalType() == GoalType.BUILD_POSITION) {
            return trace.tacticalBias() == StockMainAction.model.strategy.TacticalBias.BULLISH;
        }
        if (trace.goalType() == GoalType.REDUCE_POSITION) {
            return trace.tacticalBias() == StockMainAction.model.strategy.TacticalBias.BEARISH;
        }
        return false;
    }

    private static int firstAfter(
            List<KevinReentryAttributionTrace> timeline,
            int startTick,
            Function<KevinReentryAttributionTrace, Boolean> predicate) {
        for (KevinReentryAttributionTrace trace : timeline) {
            if (trace.tick() > startTick && Boolean.TRUE.equals(predicate.apply(trace))) {
                return trace.tick();
            }
        }
        return -1;
    }

    private static int firstFillTick(
            RunResult result,
            KevinReentryAttributionTrace start,
            List<KevinReentryAttributionTrace> timeline,
            int firstAcceptedTick) {
        if (firstAcceptedTick < 0) return -1;
        int first = -1;
        for (KevinReentryAttributionTrace trace : timeline) {
            if (trace.tick() < firstAcceptedTick) continue;
            // A LIMIT fill is attributed by its accepted-order lifecycle.  A
            // market/FOK fill has no pending order id and is safe to use from
            // the per-tick execution trace.
            if (trace.tick() == firstAcceptedTick
                    && (trace.immediateFilled()
                    || (trace.submittedOrderId().isBlank() && trace.committedFillVolume() > 0))) {
                first = first < 0 ? trace.tick() : Math.min(first, trace.tick());
            }
        }
        for (KevinAcceptedOrderTrace order : result.diagnostics().acceptedOrderTrace()) {
            if (!start.goalId().equals(order.goalId()) || order.acceptedTick() != firstAcceptedTick
                    || order.firstFillTick() < 0) continue;
            first = first < 0 ? order.firstFillTick() : Math.min(first, order.firstFillTick());
        }
        return first;
    }

    private static String longStats(List<Long> values) {
        if (values == null || values.isEmpty()) {
            return "samples=0|mean=NA|p50=NA|p75=NA|p90=NA|p95=NA|max=NA";
        }
        double mean = values.stream().mapToLong(Long::longValue).average().orElse(0.0);
        return String.format(Locale.ROOT,
                "samples=%d|mean=%.4f|p50=%d|p75=%d|p90=%d|p95=%d|max=%d",
                values.size(), mean, percentile(values, .50), percentile(values, .75),
                percentile(values, .90), percentile(values, .95), values.stream()
                        .mapToLong(Long::longValue).max().orElse(0));
    }

    private static String integerStats(List<Integer> values) {
        return longStats(values == null ? List.of() : values.stream()
                .map(Integer::longValue).toList());
    }

    private static String compactPercentiles(List<Long> values) {
        if (values == null || values.isEmpty()) return "NA/NA";
        return percentile(values, .50) + "/" + percentile(values, .95);
    }

    private static Metrics metrics(RunResult result) {
        List<KevinActionabilityTrace> source = result.diagnostics().actionabilityTrace().stream()
                .filter(KevinActionabilityTrace::sourceEvaluated)
                .sorted(Comparator.comparingInt(KevinActionabilityTrace::tick)).toList();
        List<Long> latencies = new ArrayList<>();
        int episodes = 0;
        int within20 = 0;
        String episodeGoal = "";
        boolean inWaitEpisode = false;
        for (int index = 0; index < source.size(); index++) {
            KevinActionabilityTrace trace = source.get(index);
            if (trace.disposition() == StockMainAction.model.strategy.ExecutionProposal.Disposition.WAIT) {
                if (!inWaitEpisode || !episodeGoal.equals(trace.goalId())) {
                    episodes++;
                    episodeGoal = trace.goalId();
                    Long latency = nextAllowedLatency(source, index);
                    if (latency != null) {
                        latencies.add(latency);
                        if (latency <= 20) within20++;
                    }
                }
                inWaitEpisode = true;
            } else {
                inWaitEpisode = false;
                episodeGoal = "";
            }
        }

        Map<String, Long> holdCounts = result.diagnostics().actionabilityTrace().stream()
                .filter(trace -> trace.disposition()
                        == StockMainAction.model.strategy.ExecutionProposal.Disposition.HOLD)
                .collect(Collectors.groupingBy(trace -> trace.reason().name(), TreeMap::new,
                        Collectors.counting()));
        String holdRoot = holdCounts.isEmpty() ? "NONE:0"
                : holdCounts.entrySet().stream()
                        .sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                                .thenComparing(Map.Entry::getKey))
                        .findFirst().map(entry -> entry.getKey() + ":" + entry.getValue())
                        .orElse("NONE:0");

        int[] ordersByTick = new int[Math.max(1, result.ticks() + 1)];
        for (KevinActionabilityTrace trace : result.diagnostics().actionabilityTrace()) {
            if (trace.executionAttempted() && trace.tick() >= 0 && trace.tick() < ordersByTick.length) {
                ordersByTick[trace.tick()]++;
            }
        }
        int rolling10Max = 0;
        int rolling = 0;
        for (int tick = 0; tick < ordersByTick.length; tick++) {
            rolling += ordersByTick[tick];
            if (tick >= 10) rolling -= ordersByTick[tick - 10];
            rolling10Max = Math.max(rolling10Max, rolling);
        }

        int sameSignalRepeats = 0;
        String previousFingerprint = "";
        for (KevinActionabilityTrace trace : source) {
            String fingerprint = KevinCadencePolicy.fingerprint(trace, trace.goalId()).hash();
            if (!previousFingerprint.isEmpty() && previousFingerprint.equals(fingerprint)) {
                sameSignalRepeats++;
            }
            previousFingerprint = fingerprint;
        }
        return new Metrics(percentile(latencies, .50), percentile(latencies, .95), within20,
                latencies.size(), holdRoot, result.diagnostics().orderAttempts() * 100.0
                        / Math.max(1, source.size()), rolling10Max,
                sameSignalRepeats, source.size());
    }

    private static Long nextAllowedLatency(List<KevinActionabilityTrace> source, int index) {
        KevinActionabilityTrace start = source.get(index);
        for (int next = index + 1; next < source.size(); next++) {
            KevinActionabilityTrace candidate = source.get(next);
            if (!start.goalId().equals(candidate.goalId())) return null;
            if (candidate.disposition()
                    == StockMainAction.model.strategy.ExecutionProposal.Disposition.ALLOWED
                    && candidate.goalState() == GoalState.ACTIVE) {
                return Math.max(0L, (long) candidate.tick() - start.tick());
            }
            if (candidate.disposition()
                    == StockMainAction.model.strategy.ExecutionProposal.Disposition.RISK_OVERRIDE) {
                return null;
            }
        }
        return null;
    }

    private static long otherRetailFills(RunResult result) {
        return result.transactions().stream().filter(TransactionObservation::otherRetail).count();
    }

    private static String canonicalTrace(RunResult result) {
        return result.diagnostics().actionabilityTrace().stream()
                .map(trace -> trace.tick() + ":" + trace.goalId() + ":"
                        + trace.sourceEvaluated() + ":" + trace.disposition() + ":"
                        + trace.reasonCode() + ":" + trace.intentCount() + ":"
                        + trace.executionAccepted() + ":" + trace.committedFillVolume())
                .collect(Collectors.joining("|"));
    }

    private static String formatPercentile(long value) {
        return value <= 0 ? "NA" : Long.toString(value);
    }

    private static long percentile(List<Long> values, double percentile) {
        if (values == null || values.isEmpty()) return 0;
        List<Long> sorted = values.stream().sorted().toList();
        int index = Math.max(0, Math.min(sorted.size() - 1,
                (int) Math.ceil(percentile * sorted.size()) - 1));
        return sorted.get(index);
    }

    private static String digest(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : bytes) hex.append(String.format(Locale.ROOT, "%02x", b));
            return hex.toString().substring(0, 16);
        } catch (NoSuchAlgorithmException exception) {
            throw new AssertionError(exception);
        }
    }

    private static double totalCash(StockMarketModel model) {
        return model.getTraderSnapshots().stream()
                .mapToDouble(snapshot -> snapshot.availableFunds + snapshot.frozenFunds).sum();
    }

    private record Metrics(
            long reentryP50,
            long reentryP95,
            int reentryWithin20,
            int reentrySamples,
            String holdRoot,
            double ordersPer100,
            int rolling10Max,
            int sameSignalRepeats,
            int sourceSamples) { }

    private record WaitEpisode(
            String goalId,
            GoalType goalType,
            int waitTick,
            int firstSourceEligibleTick,
            int firstSourceEvaluationTick,
            int firstCompatibleTacticalTick,
            int firstAllowedTick,
            int firstIntentTick,
            int firstAcceptedTick,
        int firstFillTick,
        int goalTerminalTick,
        int riskPauseBoundaryTick,
        int endTick,
            List<KevinReentryAttributionTrace> timeline) { }

    private record AttributionMetrics(
            List<WaitEpisode> episodes,
            int completedWaitEpisodes,
            long sourceEligibleTicks,
            long sourceEvaluations,
            int sourceTraceTicks,
            List<Long> evaluationLatency,
            List<Long> compatibilityLatency,
            List<Long> proposalLatency,
            List<Long> allowedLatency,
            List<Long> executionLatency,
            List<Long> fillLatency,
            List<Long> eligibleToAllowedLatency,
            Map<KevinReentryDelayCause, Integer> delayCauseTicks,
            int delayIntervalTicks,
            List<Integer> suggestedCooldowns,
            long activeCooldownTicks,
            long rejectionBackoffTicks,
            int maxCooldownRemaining,
            int cooldownLongerThanPendingLifetime,
            int closedLimitOrders,
            int openLimitOrders) { }

    private record RunResult(
            long seed,
            int ticks,
            boolean candidate,
            String defaultMode,
            KevinGoalDiagnosticsSnapshot diagnostics,
            List<TransactionObservation> transactions,
            List<String> stateSequence,
            List<String> hardViolations,
            long maxCyclesInOneTick,
            long coordinatorCycles,
            int initialInventory,
            double initialCash,
            double endingPrice,
            double endingCash,
            int endingKevinShares) { }

    private record TransactionObservation(
            int tick,
            Transaction transaction,
            int volume,
            boolean kevinBuyer,
            boolean kevinSeller,
            boolean otherRetail) { }

    private static final class TickClock extends Clock {
        private long millis = Instant.parse("2026-01-01T00:00:00Z").toEpochMilli();

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(millis); }
        @Override public long millis() { return millis; }
    }
}
