package StockMainAction.model;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.KevinActionabilityTrace;
import StockMainAction.model.agent.KevinGoalCoordinator;
import StockMainAction.model.agent.KevinGoalDiagnosticsSnapshot;
import StockMainAction.model.agent.KevinHoldReason;
import StockMainAction.model.agent.KevinGoalStrategyMode;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.core.Trader;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.ExecutionStyle;
import StockMainAction.model.strategy.ExecutionUrgency;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Phase 2B.3.1 behavioral diagnosis and observability suite.
 *
 * <p>This suite consumes the production Goal-aware path once per tick.  It
 * does not tune thresholds, change defaults, create Goals, or invoke any
 * strategy a second time for shadow analysis.</p>
 */
public class KevinTacticalActionabilityAnalysisTest {
    private static final long[] FORMAL_SEEDS = {42L, 1001L, 20260911L, 987654L};
    private static final int FORMAL_TICKS = 1500;
    private static final int SOAK_TICKS = 5000;
    private static final int KEVIN_INDEX = 3;
    private static final long STALL_WARNING_TICKS = 300L;

    @Test
    public void phase2b31ActionabilityAnalysis() throws Exception {
        List<RunResult> formalRuns = new ArrayList<>();
        for (long seed : FORMAL_SEEDS) {
            RunResult result = run(seed, FORMAL_TICKS);
            assertRun(result);
            formalRuns.add(result);
            printRun(result);
        }

        RunResult soak = run(987654L, SOAK_TICKS);
        assertRun(soak);
        printRun(soak);

        printScopeAnalysis("FORMAL_4X1500", formalRuns);
        printScopeAnalysis("SOAK_987654_5000", List.of(soak));

        RunResult replayA = run(42L, FORMAL_TICKS);
        RunResult replayB = run(42L, FORMAL_TICKS);
        assertRun(replayA);
        assertRun(replayB);
        String fingerprintA = canonicalFingerprint(replayA);
        String fingerprintB = canonicalFingerprint(replayB);
        assertEquals("same seed/config must keep the same actionability replay",
                fingerprintA, fingerprintB);
        assertEquals("market/account/order state sequence must remain deterministic",
                replayA.stateSequence, replayB.stateSequence);
        System.out.println("PHASE2B31_DETERMINISM|seed=42|ticks=1500|mode=PHASE2B2_GOAL_AWARE"
                + "|result=PASS|fingerprint=" + fingerprintA
                + "|stateSequence=" + fingerprint(replayA.stateSequence));

        try (StockMarketModel model = new StockMarketModel(42L, new TickClock())) {
            assertEquals("default mode must remain rollback-safe LEGACY",
                    KevinGoalStrategyMode.LEGACY, model.getKevinGoalStrategyMode());
            System.out.println("PHASE2B31_DEFAULT|mode=" + model.getKevinGoalStrategyMode());
        }
        System.out.println("PHASE2B31_GATE|result=PASS|runs=4x1500+1x5000+2x1500-replay"
                + "|default=LEGACY|tuning=NONE|phase2c=NOT_STARTED");
    }

    private static RunResult run(long seed, int ticks) throws Exception {
        TickClock clock = new TickClock();
        try (StockMarketModel model = new StockMarketModel(seed, clock)) {
            String defaultMode = model.getKevinGoalStrategyMode().name();
            model.setKevinGoalStrategyMode(KevinGoalStrategyMode.PHASE2B2_GOAL_AWARE);
            RetailInvestorAI kevin = model.getRetailInvestors().get(KEVIN_INDEX);
            AnalysisRecorder recorder = new AnalysisRecorder(kevin, seed, ticks, defaultMode);
            model.addTransactionListener(recorder::recordCommittedEvent);
            recorder.checkIdentity(model);
            int initialInventory = model.calculateMarketInventory();
            double initialCash = totalCash(model);
            long previousCycles = model.getKevinGoalCoordinator().orElseThrow().decisionCycleCount();
            double previousPrice = model.getStock().getPrice();

            for (int tick = 1; tick <= ticks; tick++) {
                long cyclesBefore = model.getKevinGoalCoordinator().orElseThrow().decisionCycleCount();
                clock.millis += 1000L;
                model.runSimulationTick();
                SwingUtilities.invokeAndWait(() -> { });
                long cyclesAfter = model.getKevinGoalCoordinator().orElseThrow().decisionCycleCount();
                recorder.maxCyclesInOneTick = Math.max(recorder.maxCyclesInOneTick,
                        cyclesAfter - cyclesBefore);
                recorder.observeTick(model, tick, initialInventory, initialCash, previousPrice);
                previousPrice = model.getStock().getPrice();
                previousCycles = cyclesAfter;
            }

            KevinGoalDiagnosticsSnapshot diagnostics = model.getKevinGoalDiagnostics();
            KevinGoalCoordinator coordinator = model.getKevinGoalCoordinator().orElseThrow();
            recorder.finish(model, diagnostics, coordinator.goalHistory(), previousCycles);
            return recorder.result();
        }
    }

    private static void assertRun(RunResult result) {
        KevinGoalDiagnosticsSnapshot d = result.diagnostics;
        assertTrue("hard invariant failure seed=" + result.seed + ": " + result.hardViolations,
                result.hardViolations.isEmpty());
        assertTrue("market must produce transactions", result.transactions.size() > 0);
        assertTrue("market must produce positive volume", result.transactions.stream()
                .mapToInt(TransactionObservation::volume).sum() > 0);
        assertTrue("ending price must be finite and positive",
                Double.isFinite(result.endingPrice) && result.endingPrice > 0.0);
        assertEquals("one diagnostics decision per tick", result.ticks, d.decisionTicks());
        assertEquals("one actionability trace per tick", result.ticks, d.actionabilityTrace().size());
        assertEquals("source trace count must equal source strategy cycles",
                d.strategyCycles(), d.actionabilityTrace().stream()
                        .filter(KevinActionabilityTrace::sourceEvaluated).count());
        assertEquals("coordinator cycle count must equal strategy cycles",
                result.coordinatorCycles, d.strategyCycles());
        assertEquals("diagnostics must observe every committed transaction",
                result.transactions.size(), d.marketTransactions());
        assertTrue("decision cycles must not be repeated within one tick",
                result.maxCyclesInOneTick <= 1);
        assertTrue("actionability sequence must be unique",
                result.diagnostics.actionabilityTrace().stream()
                        .map(KevinActionabilityTrace::sequence).distinct().count() == result.ticks);
        assertTrue("Kevin actor identity must remain stable", result.identityStable);
    }

    private static void printRun(RunResult result) {
        KevinGoalDiagnosticsSnapshot d = result.diagnostics;
        List<KevinActionabilityTrace> traces = traces(result);
        Map<KevinHoldReason, Long> holds = countBy(traces.stream()
                .filter(t -> t.disposition() == ExecutionProposal.Disposition.HOLD)
                .toList(), KevinActionabilityTrace::reason);
        WaitAnalysis wait = waitAnalysis(result);
        PassiveFunnel passive = passiveFunnel(traces);
        List<StalledGoal> stalled = stalledGoals(result);
        System.out.println(String.format(Locale.ROOT,
                "PHASE2B31_RUN|seed=%d|ticks=%d|mode=%s|default=%s|cycles=%d|sourceEvaluated=%d"
                        + "|allowed=%d|wait=%d|hold=%d|risk=%d|orders=%d|accepted=%d|fills=%d"
                        + "|holdPrimary=%s|holdPrimaryPct=%.6f|waitEpisodes=%d|waitNext=%s"
                        + "|reentry20=%d/%d|holdStreakP50=%d|holdStreakP95=%d|holdStreakMax=%d"
                        + "|passive=%s|stalled=%d|deadWarnings=%d|stalledWarnings=%d|hard=%s",
                result.seed, result.ticks, KevinGoalStrategyMode.PHASE2B2_GOAL_AWARE,
                result.defaultMode, d.strategyCycles(), traces.stream()
                        .filter(KevinActionabilityTrace::sourceEvaluated).count(),
                countDisposition(traces, ExecutionProposal.Disposition.ALLOWED),
                countDisposition(traces, ExecutionProposal.Disposition.WAIT),
                countDisposition(traces, ExecutionProposal.Disposition.HOLD),
                countDisposition(traces, ExecutionProposal.Disposition.RISK_OVERRIDE),
                traces.stream().filter(KevinActionabilityTrace::executionAttempted).count(),
                traces.stream().filter(KevinActionabilityTrace::executionAccepted).count(),
                traces.stream().filter(t -> t.committedFillVolume() > 0).count(),
                primaryKey(holds), percentage(primaryValue(holds), holdCount(traces)),
                wait.episodes.size(), wait.nextCounts,
                wait.reentryWithin20, wait.episodes.size(), percentileLong(holdStreaks(traces), .50),
                percentileLong(holdStreaks(traces), .95), maxLong(holdStreaks(traces)),
                passive, stalled.size(), d.deadGoalWarnings(), d.stalledGoalWarnings(),
                result.hardViolations.isEmpty()));
    }

    private static void printScopeAnalysis(String scope, List<RunResult> results) {
        List<KevinActionabilityTrace> traces = results.stream()
                .flatMap(result -> traces(result).stream()).toList();
        List<KevinActionabilityTrace> holds = traces.stream()
                .filter(t -> t.disposition() == ExecutionProposal.Disposition.HOLD).toList();
        Map<KevinHoldReason, Long> holdReasons = countBy(holds, KevinActionabilityTrace::reason);
        Map<String, Long> holdGoal = holds.stream().collect(Collectors.groupingBy(
                trace -> (trace.goalType() == null ? "NONE" : trace.goalType().name())
                        + ":" + trace.reason().name(), TreeMap::new, Collectors.counting()));
        Funnel funnel = funnel(traces);
        WaitAggregate wait = waitAggregate(results);
        PassiveFunnel passive = passiveFunnel(traces);
        List<Long> streaks = results.stream().flatMap(result -> holdStreaks(traces(result)).stream()).toList();
        Map<String, Long> risk = countByName(traces, t -> t.riskState().name());
        Map<String, Long> causes = countByName(traces, t -> t.riskCause().name());
        Map<String, Long> urgency = traces.stream().collect(Collectors.groupingBy(
                t -> t.urgency().name() + ":" + t.disposition().name(), TreeMap::new, Collectors.counting()));
        Map<String, Long> market = marketBuckets(traces);
        Map<String, Long> source = countByName(traces, t -> t.sourceAction().name());
        Map<String, Long> sourceOutcome = sourceOutcome(traces);
        Map<String, Long> holdPrevious = holdReasonsByPreviousDisposition(traces);
        Map<String, Long> waitNextHoldReasons = waitNextHoldReasons(traces);
        Map<String, Long> confidence = confidenceBuckets(traces);
        Map<String, String> confidenceSummary = confidenceSummary(traces);
        Map<String, Long> quantity = quantityBuckets(traces);
        Map<String, Long> openOrders = openOrderBuckets(traces);
        Map<String, Long> goalProgress = goalProgressBuckets(traces);
        List<StalledGoal> stalled = results.stream()
                .flatMap(result -> stalledGoals(result).stream()).toList();
        Map<String, Long> stalledRoot = stalledRootCounts(stalled);
        String primaryReason = primaryKey(holdReasons);
        long primaryCount = primaryValue(holdReasons);
        KevinHoldReason primaryEnum = primaryEnum(holdReasons);
        String primaryLayer = primaryEnum == null ? "MIXED" : primaryEnum.layer(true).name();
        long actionableLoss = funnel.adapterHold;

        System.out.println("PHASE2B31_SCOPE|scope=" + scope
                + "|runs=" + results.size()
                + "|decisionCycles=" + traces.size()
                + "|sourceEvaluated=" + funnel.sourceEvaluated
                + "|directional=" + funnel.directional
                + "|confidenceSufficient=" + funnel.confidenceSufficient
                + "|quantityPositive=" + funnel.quantityPositive
                + "|riskAllows=" + funnel.riskAllows
                + "|executionConditionsAllow=" + funnel.executionConditionsAllow
                + "|tacticalActionable=" + funnel.tacticalActionable
                + "|goalCompatible=" + funnel.goalCompatible
                + "|allowed=" + dispositionCount(traces, ExecutionProposal.Disposition.ALLOWED)
                + "|wait=" + dispositionCount(traces, ExecutionProposal.Disposition.WAIT)
                + "|hold=" + holds.size()
                + "|riskOverride=" + dispositionCount(traces, ExecutionProposal.Disposition.RISK_OVERRIDE)
                + "|primaryHold=" + primaryReason
                + "|primaryHoldPct=" + percentage(primaryCount, holds.size())
                + "|primaryHoldAllPct=" + percentage(primaryCount, traces.size())
                + "|primaryLayer=" + primaryLayer
                + "|goalAwareActionabilityLoss=" + (actionableLoss > 0 ? "PARTIAL" : "NO"));
        System.out.println("PHASE2B31_HOLD_REASON|scope=" + scope + "|denominator=HOLD|counts=" + holdReasons);
        System.out.println("PHASE2B31_HOLD_GOAL|scope=" + scope + "|counts=" + holdGoal);
        System.out.println("PHASE2B31_HOLD_STREAK|scope=" + scope + "|episodes=" + streaks.size()
                + "|average=" + format(average(streaks)) + "|p50=" + percentileLong(streaks, .50)
                + "|p95=" + percentileLong(streaks, .95) + "|max=" + maxLong(streaks));
        System.out.println("PHASE2B31_WAIT_NEXT|scope=" + scope + "|waitCycles=" + wait.waitCycles
                + "|episodes=" + wait.episodes + "|nextCounts=" + wait.nextCounts
                + "|waitToHoldPct=" + percentage(wait.nextCounts.getOrDefault("HOLD", 0L), wait.waitCycles)
                + "|waitToAllowedPct=" + percentage(wait.nextCounts.getOrDefault("ALLOWED", 0L), wait.waitCycles)
                + "|waitToRiskPct=" + percentage(wait.nextCounts.getOrDefault("RISK_OVERRIDE", 0L), wait.waitCycles));
        System.out.println("PHASE2B31_WAIT_REENTRY|scope=" + scope + "|episodes=" + wait.episodes
                + "|within1=" + wait.reentryWithin1 + "|within3=" + wait.reentryWithin3
                + "|within5=" + wait.reentryWithin5 + "|within10=" + wait.reentryWithin10
                + "|within20=" + wait.reentryWithin20 + "|noReentryWithin20=" + wait.noReentryWithin20
                + "|pct1=" + percentage(wait.reentryWithin1, wait.episodes)
                + "|pct3=" + percentage(wait.reentryWithin3, wait.episodes)
                + "|pct5=" + percentage(wait.reentryWithin5, wait.episodes)
                + "|pct10=" + percentage(wait.reentryWithin10, wait.episodes)
                + "|pct20=" + percentage(wait.reentryWithin20, wait.episodes)
                + "|outcomes=" + wait.outcomes);
        System.out.println("PHASE2B31_REENTRY_LATENCY|scope=" + scope + "|successes=" + wait.latencies.size()
                + "|average=" + format(average(wait.latencies)) + "|p50=" + percentileLong(wait.latencies, .50)
                + "|p95=" + percentileLong(wait.latencies, .95) + "|max=" + maxLong(wait.latencies));
        System.out.println("PHASE2B31_FUNNEL|scope=" + scope + "|" + funnel);
        System.out.println("PHASE2B31_SOURCE|scope=" + scope + "|actions=" + source
                + "|confidenceBuckets=" + confidence + "|quantityBuckets=" + quantity);
        System.out.println("PHASE2B31_SOURCE_OUTCOME|scope=" + scope + "|counts=" + sourceOutcome);
        System.out.println("PHASE2B31_HOLD_PREVIOUS|scope=" + scope + "|counts=" + holdPrevious
                + "|waitNextHoldReasons=" + waitNextHoldReasons);
        System.out.println("PHASE2B31_CONFIDENCE|scope=" + scope + "|summary=" + confidenceSummary);
        System.out.println("PHASE2B31_OPEN_ORDER|scope=" + scope + "|buckets=" + openOrders);
        System.out.println("PHASE2B31_RISK|scope=" + scope + "|states=" + risk + "|causes=" + causes);
        System.out.println("PHASE2B31_PASSIVE|scope=" + scope + "|" + passive
                + "|rootCause=" + passiveRootCause(passive));
        System.out.println("PHASE2B31_URGENCY|scope=" + scope + "|counts=" + urgency);
        System.out.println("PHASE2B31_MARKET|scope=" + scope + "|buckets=" + market);
        System.out.println("PHASE2B31_GOAL_PROGRESS|scope=" + scope + "|buckets=" + goalProgress);
        System.out.println("PHASE2B31_STALLED|scope=" + scope + "|warningGoals=" + stalled.size()
                + "|rows=" + stalled + "|rootCause=" + stalledRoot);
        System.out.println("PHASE2B31_HARD|scope=" + scope + "|allPass="
                + results.stream().allMatch(result -> result.hardViolations.isEmpty())
                + "|violations=" + results.stream().flatMap(result -> result.hardViolations.stream()).toList());
    }

    private static List<KevinActionabilityTrace> traces(RunResult result) {
        return result.diagnostics.actionabilityTrace().stream()
                .sorted(Comparator.comparingLong(KevinActionabilityTrace::sequence)).toList();
    }

    private static Funnel funnel(List<KevinActionabilityTrace> traces) {
        long sourceEvaluated = traces.stream().filter(KevinActionabilityTrace::sourceEvaluated).count();
        long directional = traces.stream().filter(t -> t.sourceEvaluated()
                && t.sourceAction() != StockMainAction.model.bot.BotDecision.Action.HOLD).count();
        long confidence = traces.stream().filter(t -> t.sourceEvaluated()
                && t.sourceAction() != StockMainAction.model.bot.BotDecision.Action.HOLD
                && t.sourceConfidence() >= .20).count();
        long quantity = traces.stream().filter(t -> t.sourceEvaluated()
                && t.sourceAction() != StockMainAction.model.bot.BotDecision.Action.HOLD
                && t.sourceQuantityRatio() > 0.0).count();
        long riskAllows = traces.stream().filter(t -> t.sourceEvaluated()
                && !t.riskActive() && !t.defensiveRequired()).count();
        long executionConditionsAllow = traces.stream().filter(t -> t.sourceEvaluated()
                && t.tacticalActionable() && !t.riskActive() && !t.defensiveRequired()
                && t.intentCount() > 0).count();
        long tactical = traces.stream().filter(t -> t.sourceEvaluated() && t.tacticalActionable()).count();
        long compatible = traces.stream().filter(t -> t.disposition() == ExecutionProposal.Disposition.ALLOWED).count();
        long adapterHold = traces.stream().filter(t -> t.reason() == KevinHoldReason.EXECUTION_NOT_FEASIBLE).count();
        long intent = traces.stream().filter(t -> t.intentCount() > 0).count();
        long submitted = traces.stream().filter(KevinActionabilityTrace::executionAttempted).count();
        long accepted = traces.stream().filter(KevinActionabilityTrace::executionAccepted).count();
        long filled = traces.stream().filter(t -> t.committedFillVolume() > 0).count();
        return new Funnel(sourceEvaluated, directional, confidence, quantity, riskAllows,
                executionConditionsAllow, tactical, compatible, intent, submitted, accepted,
                filled, adapterHold);
    }

    private static WaitAggregate waitAggregate(List<RunResult> results) {
        long waitCycles = 0;
        int episodes = 0;
        Map<String, Long> next = new TreeMap<>();
        Map<String, Long> outcomes = new TreeMap<>();
        List<Long> latencies = new ArrayList<>();
        int within1 = 0, within3 = 0, within5 = 0, within10 = 0, within20 = 0, no20 = 0;
        for (RunResult result : results) {
            WaitAnalysis analysis = waitAnalysis(result);
            waitCycles += analysis.waitCycles;
            episodes += analysis.episodes.size();
            mergeCounts(next, analysis.nextCounts);
            mergeCounts(outcomes, analysis.outcomes);
            latencies.addAll(analysis.latencies);
            within1 += analysis.reentryWithin1;
            within3 += analysis.reentryWithin3;
            within5 += analysis.reentryWithin5;
            within10 += analysis.reentryWithin10;
            within20 += analysis.reentryWithin20;
            no20 += analysis.noReentryWithin20;
        }
        return new WaitAggregate(waitCycles, episodes, next, outcomes, latencies,
                within1, within3, within5, within10, within20, no20);
    }

    private static WaitAnalysis waitAnalysis(RunResult result) {
        List<KevinActionabilityTrace> traces = traces(result);
        List<WaitEpisode> episodes = new ArrayList<>();
        int start = -1;
        for (int index = 0; index < traces.size(); index++) {
            KevinActionabilityTrace trace = traces.get(index);
            boolean wait = trace.disposition() == ExecutionProposal.Disposition.WAIT;
            boolean contiguous = start >= 0 && index > start
                    && traces.get(index - 1).sequence() + 1 == trace.sequence()
                    && traces.get(index - 1).goalId().equals(trace.goalId())
                    && traces.get(index - 1).disposition() == ExecutionProposal.Disposition.WAIT;
            if (wait && start < 0) start = index;
            else if (wait && !contiguous) {
                episodes.add(buildWaitEpisode(result, traces, start, index - 1));
                start = index;
            } else if (!wait && start >= 0) {
                episodes.add(buildWaitEpisode(result, traces, start, index - 1));
                start = -1;
            }
        }
        if (start >= 0) episodes.add(buildWaitEpisode(result, traces, start, traces.size() - 1));

        Map<String, Long> nextCounts = new TreeMap<>();
        for (int index = 0; index < traces.size(); index++) {
            if (traces.get(index).disposition() != ExecutionProposal.Disposition.WAIT) continue;
            String next = index + 1 >= traces.size() ? "END_OF_RUN"
                    : traces.get(index + 1).disposition().name();
            nextCounts.merge(next, 1L, Long::sum);
        }
        Map<String, Long> outcomes = episodes.stream().collect(Collectors.groupingBy(
                episode -> episode.outcome, TreeMap::new, Collectors.counting()));
        List<Long> latencies = episodes.stream().filter(episode -> episode.latency > 0)
                .map(episode -> episode.latency).toList();
        return new WaitAnalysis(
                traces.stream().filter(t -> t.disposition() == ExecutionProposal.Disposition.WAIT).count(),
                episodes, nextCounts, outcomes, latencies,
                (int) episodes.stream().filter(e -> e.latency > 0 && e.latency <= 1).count(),
                (int) episodes.stream().filter(e -> e.latency > 0 && e.latency <= 3).count(),
                (int) episodes.stream().filter(e -> e.latency > 0 && e.latency <= 5).count(),
                (int) episodes.stream().filter(e -> e.latency > 0 && e.latency <= 10).count(),
                (int) episodes.stream().filter(e -> e.latency > 0 && e.latency <= 20).count(),
                (int) episodes.stream().filter(e -> e.latency <= 0 || e.latency > 20).count());
    }

    private static WaitEpisode buildWaitEpisode(
            RunResult result, List<KevinActionabilityTrace> traces, int start, int end) {
        if (start < 0 || end < start) return new WaitEpisode("", 0, 0, "END_OF_RUN", 0);
        String goalId = traces.get(start).goalId();
        long latency = 0;
        String outcome = "END_OF_RUN";
        for (int index = end + 1; index < traces.size(); index++) {
            KevinActionabilityTrace candidate = traces.get(index);
            if (!goalId.equals(candidate.goalId())) {
                outcome = "GOAL_CHANGED";
                break;
            }
            if (candidate.disposition() == ExecutionProposal.Disposition.RISK_OVERRIDE) {
                outcome = "RISK";
                break;
            }
            if (candidate.disposition() == ExecutionProposal.Disposition.ALLOWED
                    && candidate.goalState() == GoalState.ACTIVE) {
                latency = candidate.sequence() - traces.get(end).sequence();
                outcome = "ALLOWED_REENTRY";
                break;
            }
        }
        if (latency == 0) {
            Optional<AgentGoal> terminal = result.goalHistory.stream()
                    .filter(goal -> goal.goalId().equals(goalId) && goal.state().terminal()
                            && goal.updatedTick() > traces.get(end).tick())
                    .max(Comparator.comparingInt(AgentGoal::updatedTick));
            if (terminal.isPresent()) {
                outcome = terminal.get().state() == GoalState.COMPLETED
                        ? "GOAL_COMPLETED" : "GOAL_ABORTED";
            }
        }
        return new WaitEpisode(goalId, traces.get(start).tick(), traces.get(end).tick(), outcome, latency);
    }

    private static PassiveFunnel passiveFunnel(List<KevinActionabilityTrace> traces) {
        List<KevinActionabilityTrace> passive = traces.stream()
                .filter(t -> t.style() == ExecutionStyle.PASSIVE).toList();
        return new PassiveFunnel(
                passive.size(),
                countDisposition(passive, ExecutionProposal.Disposition.WAIT),
                countDisposition(passive, ExecutionProposal.Disposition.HOLD),
                countDisposition(passive, ExecutionProposal.Disposition.ALLOWED),
                passive.stream().filter(t -> t.intentCount() > 0).count(),
                passive.stream().filter(KevinActionabilityTrace::executionAttempted).count(),
                passive.stream().filter(KevinActionabilityTrace::executionAccepted).count(),
                passive.stream().filter(t -> t.committedFillVolume() > 0).count());
    }

    private static String passiveRootCause(PassiveFunnel passive) {
        long upstream = passive.waitCount + passive.hold;
        long postIntent = passive.intentProduced - passive.submitted;
        long postSubmit = passive.accepted - passive.filled;
        if (upstream >= passive.allowed && upstream >= postIntent && upstream >= postSubmit) {
            return "PASSIVE selection is mostly lost before an OrderIntent: WAIT/HOLD dominates.";
        }
        if (postIntent >= postSubmit) return "PASSIVE loss is between intent production and submission.";
        return "PASSIVE intents are submitted but mostly do not fill in the observed window.";
    }

    private static List<Long> holdStreaks(List<KevinActionabilityTrace> traces) {
        List<Long> result = new ArrayList<>();
        long current = 0;
        long previousSequence = Long.MIN_VALUE;
        for (KevinActionabilityTrace trace : traces) {
            boolean contiguous = previousSequence != Long.MIN_VALUE && trace.sequence() == previousSequence + 1;
            if (trace.disposition() == ExecutionProposal.Disposition.HOLD && contiguous) current++;
            else {
                if (current > 0) result.add(current);
                current = trace.disposition() == ExecutionProposal.Disposition.HOLD ? 1 : 0;
            }
            previousSequence = trace.sequence();
        }
        if (current > 0) result.add(current);
        return result;
    }

    private static List<StalledGoal> stalledGoals(RunResult result) {
        Map<String, List<KevinActionabilityTrace>> byGoal = traces(result).stream()
                .filter(t -> !t.goalId().isBlank())
                .collect(Collectors.groupingBy(KevinActionabilityTrace::goalId,
                        LinkedHashMap::new, Collectors.toList()));
        List<StalledGoal> resultRows = new ArrayList<>();
        for (Map.Entry<String, List<KevinActionabilityTrace>> entry : byGoal.entrySet()) {
            List<KevinActionabilityTrace> values = entry.getValue();
            long maxNoProgress = 0;
            long noProgress = 0;
            long lastProgress = -1;
            for (KevinActionabilityTrace trace : values) {
                if (trace.goalState() != GoalState.ACTIVE) {
                    noProgress = 0;
                    continue;
                }
                if (lastProgress < 0 || trace.goalProgressShares() > lastProgress) {
                    lastProgress = Math.max(lastProgress, trace.goalProgressShares());
                    noProgress = 0;
                } else {
                    noProgress++;
                    maxNoProgress = Math.max(maxNoProgress, noProgress);
                }
            }
            if (maxNoProgress <= STALL_WARNING_TICKS) continue;
            long hold = values.stream().filter(t -> t.disposition() == ExecutionProposal.Disposition.HOLD).count();
            long wait = values.stream().filter(t -> t.disposition() == ExecutionProposal.Disposition.WAIT).count();
            long risk = values.stream().filter(t -> t.disposition() == ExecutionProposal.Disposition.RISK_OVERRIDE
                    || t.goalState() == GoalState.PAUSED).count();
            long allowed = values.stream().filter(t -> t.disposition() == ExecutionProposal.Disposition.ALLOWED).count();
            long orders = values.stream().filter(KevinActionabilityTrace::executionAccepted).count();
            long fills = values.stream().filter(t -> t.committedFillVolume() > 0).count();
            long noFill = values.stream().filter(t -> t.disposition() == ExecutionProposal.Disposition.ALLOWED
                    && t.intentCount() > 0 && t.committedFillVolume() == 0).count();
            long progress = values.stream().mapToLong(KevinActionabilityTrace::goalProgressShares).max().orElse(0L);
            resultRows.add(new StalledGoal(entry.getKey(), values.get(0).goalType(), maxNoProgress,
                    hold, wait, risk, allowed, noFill, orders, fills, progress));
        }
        return resultRows;
    }

    private static Map<String, Long> stalledRootCounts(List<StalledGoal> stalled) {
        Map<String, Long> counts = new TreeMap<>();
        for (StalledGoal row : stalled) {
            Map<String, Long> rowCounts = new LinkedHashMap<>();
            rowCounts.put("HOLD", row.hold);
            rowCounts.put("WAIT", row.waitCount);
            rowCounts.put("RISK", row.risk);
            rowCounts.put("NO_FILL", row.noFill);
            String root = rowCounts.entrySet().stream().max(Map.Entry.comparingByValue())
                    .map(Map.Entry::getKey).orElse("MIXED");
            long top = rowCounts.getOrDefault(root, 0L);
            if (rowCounts.values().stream().filter(value -> value == top).count() > 1) root = "MIXED";
            counts.merge(root, 1L, Long::sum);
        }
        return counts;
    }

    private static Map<String, Long> marketBuckets(List<KevinActionabilityTrace> traces) {
        Map<String, Long> result = new TreeMap<>();
        for (KevinActionabilityTrace trace : traces) {
            String spread = !Double.isFinite(trace.spreadRatio()) ? "INVALID"
                    : trace.bestBid() <= 0.0 || trace.bestAsk() <= 0.0 ? "NO_BOOK"
                            : trace.spreadRatio() > .008 ? "WIDE" : "NARROW";
            String volatility = !Double.isFinite(trace.relativeVolatility()) ? "INVALID"
                    : trace.relativeVolatility() > .02 ? "HIGH" : "LOW";
            String liquidity = trace.bidVolume() + trace.askVolume() == 0 ? "EMPTY"
                    : trace.bidVolume() + trace.askVolume() < 100 ? "LOW" : "AVAILABLE";
            String event = trace.eventActive() ? "EVENT_ACTIVE" : "NO_EVENT";
            result.merge(spread + ":" + volatility + ":" + liquidity + ":" + event, 1L, Long::sum);
        }
        return result;
    }

    private static Map<String, Long> confidenceBuckets(List<KevinActionabilityTrace> traces) {
        Map<String, Long> result = new TreeMap<>();
        for (KevinActionabilityTrace trace : traces) {
            if (!trace.sourceEvaluated()) continue;
            String bucket;
            if (trace.sourceAction() == StockMainAction.model.bot.BotDecision.Action.HOLD) bucket = "SOURCE_HOLD_NORMALIZED_0";
            else if (trace.sourceConfidence() < .20) bucket = "0.00-0.19";
            else if (trace.sourceConfidence() < .50) bucket = "0.20-0.49";
            else if (trace.sourceConfidence() < .85) bucket = "0.50-0.84";
            else bucket = "0.85-1.00";
            result.merge(bucket, 1L, Long::sum);
        }
        return result;
    }

    private static Map<String, Long> quantityBuckets(List<KevinActionabilityTrace> traces) {
        Map<String, Long> result = new TreeMap<>();
        for (KevinActionabilityTrace trace : traces) {
            if (!trace.sourceEvaluated()) continue;
            String source = trace.sourceQuantityRatio() > 0.0 ? "SOURCE_NONZERO" : "SOURCE_ZERO";
            String intent = trace.intentCount() > 0 ? "INTENT_NONZERO" : "INTENT_ZERO";
            result.merge(source + ":" + intent, 1L, Long::sum);
        }
        return result;
    }

    private static Map<String, Long> openOrderBuckets(List<KevinActionabilityTrace> traces) {
        Map<String, Long> result = new TreeMap<>();
        for (KevinActionabilityTrace trace : traces) {
            String bucket = trace.openOrderCount() == 0 ? "0"
                    : trace.openOrderCount() < 3 ? "1-2" : "3+";
            result.merge(bucket + ":" + trace.disposition().name(), 1L, Long::sum);
        }
        return result;
    }

    private static Map<String, Long> goalProgressBuckets(List<KevinActionabilityTrace> traces) {
        Map<String, Long> result = new TreeMap<>();
        for (KevinActionabilityTrace trace : traces) {
            long remaining = trace.goalRemainingShares();
            String bucket = remaining <= 0 ? "0"
                    : remaining <= 100 ? "1-100"
                            : remaining <= 500 ? "101-500" : "501+";
            result.merge(bucket + ":" + trace.disposition().name(), 1L, Long::sum);
        }
        return result;
    }

    private static Map<String, Long> countByName(
            List<KevinActionabilityTrace> values, Function<KevinActionabilityTrace, String> key) {
        return values.stream().collect(Collectors.groupingBy(key, TreeMap::new, Collectors.counting()));
    }

    private static Map<String, Long> sourceOutcome(List<KevinActionabilityTrace> traces) {
        return traces.stream().collect(Collectors.groupingBy(
                trace -> trace.sourceAction().name() + ":" + trace.disposition().name(),
                TreeMap::new, Collectors.counting()));
    }

    private static Map<String, Long> holdReasonsByPreviousDisposition(
            List<KevinActionabilityTrace> traces) {
        Map<String, Long> result = new TreeMap<>();
        for (int index = 0; index < traces.size(); index++) {
            KevinActionabilityTrace trace = traces.get(index);
            if (trace.disposition() != ExecutionProposal.Disposition.HOLD) continue;
            String previous = index == 0 ? "START" : traces.get(index - 1).disposition().name();
            result.merge(previous + ":" + trace.reason().name(), 1L, Long::sum);
        }
        return result;
    }

    private static Map<String, Long> waitNextHoldReasons(
            List<KevinActionabilityTrace> traces) {
        Map<String, Long> result = new TreeMap<>();
        for (int index = 0; index + 1 < traces.size(); index++) {
            if (traces.get(index).disposition() == ExecutionProposal.Disposition.WAIT
                    && traces.get(index + 1).disposition() == ExecutionProposal.Disposition.HOLD) {
                result.merge(traces.get(index + 1).reason().name(), 1L, Long::sum);
            }
        }
        return result;
    }

    private static Map<String, String> confidenceSummary(
            List<KevinActionabilityTrace> traces) {
        Map<String, String> result = new TreeMap<>();
        List<KevinActionabilityTrace> directional = traces.stream()
                .filter(trace -> trace.sourceEvaluated()
                        && trace.sourceAction() != StockMainAction.model.bot.BotDecision.Action.HOLD)
                .toList();
        result.put("DIRECTIONAL_ALL", confidenceStats(directional));
        for (ExecutionProposal.Disposition disposition : ExecutionProposal.Disposition.values()) {
            result.put(disposition.name(), confidenceStats(directional.stream()
                    .filter(trace -> trace.disposition() == disposition).toList()));
        }
        return result;
    }

    private static String confidenceStats(List<KevinActionabilityTrace> traces) {
        List<Double> values = traces.stream().map(KevinActionabilityTrace::sourceConfidence)
                .filter(Double::isFinite).toList();
        if (values.isEmpty()) return "n=0";
        return String.format(Locale.ROOT, "n=%d,mean=%.6f,p50=%.6f,p95=%.6f",
                values.size(), values.stream().mapToDouble(Double::doubleValue).average().orElse(0.0),
                percentileDouble(values, .50), percentileDouble(values, .95));
    }

    private static <T, K> Map<K, Long> countBy(List<T> values, Function<T, K> key) {
        return values.stream().collect(Collectors.groupingBy(key, TreeMap::new, Collectors.counting()));
    }

    private static long countDisposition(List<KevinActionabilityTrace> traces,
            ExecutionProposal.Disposition disposition) {
        return traces.stream().filter(trace -> trace.disposition() == disposition).count();
    }

    private static long dispositionCount(List<KevinActionabilityTrace> traces,
            ExecutionProposal.Disposition disposition) {
        return countDisposition(traces, disposition);
    }

    private static long holdCount(List<KevinActionabilityTrace> traces) {
        return traces.stream().filter(t -> t.disposition() == ExecutionProposal.Disposition.HOLD).count();
    }

    private static String primaryKey(Map<KevinHoldReason, Long> values) {
        return values.entrySet().stream().max(Map.Entry.comparingByValue())
                .map(entry -> entry.getKey().name()).orElse("NONE");
    }

    private static long primaryValue(Map<KevinHoldReason, Long> values) {
        return values.values().stream().mapToLong(Long::longValue).max().orElse(0L);
    }

    private static KevinHoldReason primaryEnum(Map<KevinHoldReason, Long> values) {
        return values.entrySet().stream().max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey).orElse(null);
    }

    private static void mergeCounts(Map<String, Long> target, Map<String, Long> source) {
        source.forEach((key, value) -> target.merge(key, value, Long::sum));
    }

    private static double percentage(long numerator, long denominator) {
        return denominator == 0 ? 0.0 : (double) numerator / denominator;
    }

    private static double average(List<? extends Number> values) {
        return values.stream().mapToDouble(Number::doubleValue).average().orElse(0.0);
    }

    private static long percentileLong(List<Long> values, double percentile) {
        if (values == null || values.isEmpty()) return 0L;
        List<Long> sorted = values.stream().sorted().toList();
        int index = Math.max(0, Math.min(sorted.size() - 1,
                (int) Math.ceil(percentile * sorted.size()) - 1));
        return sorted.get(index);
    }

    private static double percentileDouble(List<Double> values, double percentile) {
        if (values == null || values.isEmpty()) return 0.0;
        List<Double> sorted = values.stream().sorted().toList();
        int index = Math.max(0, Math.min(sorted.size() - 1,
                (int) Math.ceil(percentile * sorted.size()) - 1));
        return sorted.get(index);
    }

    private static long maxLong(List<Long> values) {
        return values.stream().mapToLong(Long::longValue).max().orElse(0L);
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.6f", value);
    }

    private static double totalCash(StockMarketModel model) {
        return model.getTraderSnapshots().stream()
                .mapToDouble(snapshot -> snapshot.availableFunds + snapshot.frozenFunds).sum();
    }

    private static String canonicalFingerprint(RunResult result) {
        String canonical = result.seed + "|" + result.ticks
                + "|tx=" + result.transactions.stream().map(TransactionObservation::canonical)
                        .collect(Collectors.joining(";"))
                + "|state=" + result.stateSequence
                + "|goals=" + result.goalHistory
                + "|decision=" + result.diagnostics.decisionTrace()
                + "|risk=" + result.diagnostics.riskTrace()
                + "|actionability=" + result.diagnostics.actionabilityTrace().stream()
                        .map(KevinTacticalActionabilityAnalysisTest::canonicalActionability)
                        .collect(Collectors.joining(";"))
                + "|pause=" + result.diagnostics.pauseIntervals()
                + "|account=" + result.endingCash + ":" + result.endingShares + ":" + result.endingAssets;
        return fingerprint(List.of(canonical));
    }

    private static String fingerprint(List<String> values) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(String.join("\n", values).getBytes(StandardCharsets.UTF_8));
            StringBuilder output = new StringBuilder();
            for (byte value : bytes) output.append(String.format(Locale.ROOT, "%02x", value));
            return output.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError("SHA-256 unavailable", e);
        }
    }

    /** Order UUIDs are intentionally non-canonical; they are only correlation keys at runtime. */
    private static String canonicalActionability(KevinActionabilityTrace trace) {
        return trace.submittedOrderId().isBlank()
                ? trace.toString()
                : trace.toString().replace(trace.submittedOrderId(), "<ORDER_ID>");
    }

    private static final class AnalysisRecorder {
        private final RetailInvestorAI kevin;
        private final long seed;
        private final int ticks;
        private final String defaultMode;
        private final List<Transaction> committedEvents = new ArrayList<>();
        private final List<TransactionObservation> transactions = new ArrayList<>();
        private final Set<String> transactionIds = new HashSet<>();
        private final Map<String, Integer> orderFillVolumes = new HashMap<>();
        private final Map<String, Long> progressByGoal = new HashMap<>();
        private final List<String> hardViolations = new ArrayList<>();
        private final List<String> stateSequence = new ArrayList<>();
        private boolean identityStable;
        private long maxCyclesInOneTick;
        private long coordinatorCycles;
        private KevinGoalDiagnosticsSnapshot diagnostics = KevinGoalDiagnosticsSnapshot.empty();
        private List<AgentGoal> goalHistory = List.of();
        private double endingCash;
        private int endingShares;
        private double endingAssets;
        private double endingPrice;

        private AnalysisRecorder(RetailInvestorAI kevin, long seed, int ticks, String defaultMode) {
            this.kevin = kevin;
            this.seed = seed;
            this.ticks = ticks;
            this.defaultMode = defaultMode;
        }

        private synchronized void recordCommittedEvent(Transaction transaction) {
            if (transaction != null) committedEvents.add(transaction);
        }

        private void checkIdentity(StockMarketModel model) {
            Optional<StockMainAction.model.agent.NamedAgentAdapter> named = model.getNamedActor("actor.kevin");
            identityStable = named.isPresent() && named.get().getDelegate() == kevin
                    && model.getKevinGoalCoordinator().isPresent()
                    && "actor.kevin".equals(model.getKevinGoalCoordinator().get().ownerAgentId());
            if (!identityStable) violation("actor.kevin stable identity or coordinator owner mismatch");
        }

        private void observeTick(StockMarketModel model, int tick, int initialInventory,
                double initialCash, double previousPrice) {
            List<Transaction> events;
            synchronized (this) {
                events = new ArrayList<>(committedEvents);
                committedEvents.clear();
            }
            for (Transaction transaction : events) observeTransaction(transaction, tick);
            checkAccountsAndOrders(model, tick, initialInventory, initialCash);
            double price = model.getStock().getPrice();
            if (events.isEmpty() && Double.isFinite(previousPrice) && Double.isFinite(price)
                    && Math.abs(previousPrice - price) > 1.0e-9) {
                violation("price changed without a committed transaction at tick " + tick);
            }
            KevinGoalCoordinator coordinator = model.getKevinGoalCoordinator().orElseThrow();
            KevinGoalDiagnosticsSnapshot current = coordinator.diagnosticsSnapshot();
            List<KevinActionabilityTrace> actionability = current.actionabilityTrace().stream()
                    .filter(trace -> trace.tick() == tick).toList();
            List<StockMainAction.model.agent.KevinDecisionTrace> decisions = current.decisionTrace().stream()
                    .filter(trace -> trace.tick() == tick).toList();
            if (actionability.size() != 1 || decisions.size() != 1) {
                violation("expected one Kevin decision/actionability trace at tick " + tick
                        + ", got " + decisions.size() + "/" + actionability.size());
            } else {
                checkTraceConsistency(actionability.get(0), decisions.get(0), tick);
                checkProposalInvariants(actionability.get(0), tick);
            }
            Optional<AgentGoal> goal = coordinator.currentGoal();
            Optional<StockMainAction.model.agent.GoalProgress> progress = coordinator.lastProgress();
            if (goal.isPresent() && progress.isPresent()) {
                String goalId = goal.get().goalId();
                long before = progressByGoal.getOrDefault(goalId, progress.get().progressShares());
                long after = progress.get().progressShares();
                if (after > before && transactions.stream().noneMatch(t -> t.tick == tick
                        && (t.kevinBuyer || t.kevinSeller))) {
                    violation("Goal progress changed without a Kevin settled transaction at tick " + tick);
                }
                progressByGoal.put(goalId, after);
            }
            stateSequence.add(canonicalState(model, tick));
        }

        private void checkTraceConsistency(KevinActionabilityTrace actionability,
                StockMainAction.model.agent.KevinDecisionTrace decision, int tick) {
            if (actionability.disposition() != decision.disposition()
                    || actionability.urgency() != decision.urgency()
                    || actionability.style() != decision.style()
                    || !actionability.reasonCode().equals(decision.reasonCode())
                    || actionability.intentCount() != decision.intentCount()) {
                violation("summary/actionability trace mismatch at tick " + tick);
            }
        }

        private void checkProposalInvariants(KevinActionabilityTrace trace, int tick) {
            if ((trace.disposition() == ExecutionProposal.Disposition.WAIT
                    || trace.disposition() == ExecutionProposal.Disposition.HOLD)
                    && trace.intentCount() != 0) {
                violation("WAIT/HOLD carried an intent at tick " + tick);
            }
            if (trace.disposition() == ExecutionProposal.Disposition.ALLOWED
                    && trace.intentCount() <= 0) {
                violation("ALLOWED did not carry an intent at tick " + tick);
            }
            if (trace.disposition() == ExecutionProposal.Disposition.ALLOWED
                    && !trace.tacticalActionable()) {
                violation("ALLOWED bypassed TacticalAssessment actionability at tick " + tick);
            }
            if (trace.goalState() != null && trace.goalState().terminal()
                    && trace.intentCount() > 0) {
                violation("terminal Goal carried an intent at tick " + tick);
            }
            if (trace.sourceEvaluated() && trace.sourceAction()
                    == StockMainAction.model.bot.BotDecision.Action.HOLD
                    && trace.sourceQuantityRatio() != 0.0) {
                violation("BotDecision HOLD exposed non-zero source quantity at tick " + tick);
            }
        }

        private void observeTransaction(Transaction transaction, int tick) {
            int volume = transaction.isMarketOrder() ? transaction.getActualVolume() : transaction.getVolume();
            String id = transaction.getId() == null ? "" : transaction.getId();
            if (!transactionIds.add(id)) violation("duplicate transaction id at tick " + tick);
            if (volume <= 0) violation("non-positive committed volume at tick " + tick);
            if (!Double.isFinite(transaction.getPrice()) || transaction.getPrice() <= 0.0) {
                violation("invalid committed price at tick " + tick);
            }
            observeOrderFill(transaction.getBuyOrder(), volume, tick);
            observeOrderFill(transaction.getSellOrder(), volume, tick);
            boolean kevinBuyer = transaction.getBuyer() == kevin;
            boolean kevinSeller = transaction.getSeller() == kevin;
            transactions.add(new TransactionObservation(tick, transaction, volume, kevinBuyer, kevinSeller));
        }

        private void observeOrderFill(Order order, int volume, int tick) {
            if (order == null) return;
            int filled = orderFillVolumes.merge(order.getId(), Math.max(0, volume), Integer::sum);
            if (filled > order.getOriginalVolume()) {
                violation("order fill volume exceeded original volume at tick " + tick);
            }
        }

        private void checkAccountsAndOrders(StockMarketModel model, int tick,
                int initialInventory, double initialCash) {
            if (model.calculateMarketInventory() != initialInventory) {
                violation("inventory conservation failure at tick " + tick);
            }
            if (Math.abs(totalCash(model) - initialCash) > .01) {
                violation("cash reconciliation failure at tick " + tick);
            }
            for (StockMarketModel.TraderSnapshot snapshot : model.getTraderSnapshots()) {
                if (!Double.isFinite(snapshot.availableFunds)
                        || !Double.isFinite(snapshot.frozenFunds)
                        || !Double.isFinite(snapshot.totalAssets)) {
                    violation("NaN/Infinity account snapshot at tick " + tick);
                }
                if (snapshot.availableFunds < -.01 || snapshot.frozenFunds < -.01
                        || snapshot.availableStocks < 0 || snapshot.frozenStocks < 0) {
                    violation("negative account resource at tick " + tick);
                }
            }
            Set<String> ids = new HashSet<>();
            List<Order> orders = new ArrayList<>(model.getOrderBook().getBuyOrders());
            orders.addAll(model.getOrderBook().getSellOrders());
            for (Order order : orders) {
                if (!ids.add(order.getId())) violation("duplicate open OrderBook order id at tick " + tick);
                if (order.getVolume() <= 0) violation("non-positive open order volume at tick " + tick);
                if (!Double.isFinite(order.getPrice())) violation("invalid open order price at tick " + tick);
                if (order.isMarketOrder() ? order.getPrice() != 0.0 : order.getPrice() <= 0.0) {
                    violation("open order price/type mismatch at tick " + tick);
                }
                if (order.getStatus() == OrderStatus.CANCELLED || order.getStatus() == OrderStatus.REJECTED) {
                    violation("cancelled/rejected order remained open at tick " + tick);
                }
                if (order.getTraderAccount() != order.getTrader().getAccount()) {
                    violation("Order trader/account truth mismatch at tick " + tick);
                }
            }
        }

        private void finish(StockMarketModel model, KevinGoalDiagnosticsSnapshot diagnostics,
                List<AgentGoal> goalHistory, long coordinatorCycles) {
            this.diagnostics = diagnostics;
            this.goalHistory = List.copyOf(goalHistory);
            this.coordinatorCycles = coordinatorCycles;
            AccountSnapshot account = kevin.getAccount().snapshot();
            endingCash = account.totalCashCents() / 100.0;
            endingShares = account.totalStocks();
            endingPrice = model.getStock().getPrice();
            endingAssets = endingCash + endingShares * endingPrice;
            if (diagnostics.actionabilityTrace().stream().anyMatch(trace ->
                    !trace.goalId().isBlank() && !trace.goalId().startsWith("actor.kevin."))) {
                violation("private non-Kevin Goal leaked into actionability trace");
            }
        }

        private void violation(String message) {
            if (hardViolations.size() < 128) hardViolations.add(message);
        }

        private String canonicalState(StockMarketModel model, int tick) {
            AccountSnapshot account = kevin.getAccount().snapshot();
            List<String> open = new ArrayList<>();
            model.getOrderBook().getBuyOrders().stream().filter(order -> order.getTrader() == kevin)
                    .map(order -> order.getSide() + ":" + order.getOrderType() + ":"
                            + String.format(Locale.ROOT, "%.10f", order.getPrice()) + ":" + order.getVolume())
                    .forEach(open::add);
            model.getOrderBook().getSellOrders().stream().filter(order -> order.getTrader() == kevin)
                    .map(order -> order.getSide() + ":" + order.getOrderType() + ":"
                            + String.format(Locale.ROOT, "%.10f", order.getPrice()) + ":" + order.getVolume())
                    .forEach(open::add);
            return String.format(Locale.ROOT, "%d:%.10f:%d:%d:%d:%s", tick,
                    model.getStock().getPrice(), account.availableCashCents(), account.frozenCashCents(),
                    account.totalStocks(), String.join(",", open));
        }

        private RunResult result() {
            return new RunResult(seed, ticks, defaultMode, diagnostics, goalHistory,
                    List.copyOf(transactions), List.copyOf(stateSequence), List.copyOf(hardViolations),
                    identityStable, maxCyclesInOneTick, coordinatorCycles, endingCash, endingShares,
                    endingAssets, endingPrice);
        }
    }

    private record RunResult(
            long seed,
            int ticks,
            String defaultMode,
            KevinGoalDiagnosticsSnapshot diagnostics,
            List<AgentGoal> goalHistory,
            List<TransactionObservation> transactions,
            List<String> stateSequence,
            List<String> hardViolations,
            boolean identityStable,
            long maxCyclesInOneTick,
            long coordinatorCycles,
            double endingCash,
            int endingShares,
            double endingAssets,
            double endingPrice) { }

    private record TransactionObservation(
            int tick, Transaction transaction, int volume, boolean kevinBuyer, boolean kevinSeller) {
        private String canonical() {
            return tick + ":" + String.format(Locale.ROOT, "%.10f", transaction.getPrice())
                    + ":" + volume + ":" + transaction.isMarketOrder()
                    + ":" + participant(transaction.getBuyer()) + ":" + participant(transaction.getSeller());
        }
    }

    private record Funnel(
            long sourceEvaluated,
            long directional,
            long confidenceSufficient,
            long quantityPositive,
            long riskAllows,
            long executionConditionsAllow,
            long tacticalActionable,
            long goalCompatible,
            long intentProduced,
            long submitted,
            long accepted,
            long filled,
            long adapterHold) { }

    private record PassiveFunnel(
            long selected,
            long waitCount,
            long hold,
            long allowed,
            long intentProduced,
            long submitted,
            long accepted,
            long filled) { }

    private record WaitEpisode(String goalId, int startTick, int endTick,
            String outcome, long latency) { }

    private record WaitAnalysis(
            long waitCycles,
            List<WaitEpisode> episodes,
            Map<String, Long> nextCounts,
            Map<String, Long> outcomes,
            List<Long> latencies,
            int reentryWithin1,
            int reentryWithin3,
            int reentryWithin5,
            int reentryWithin10,
            int reentryWithin20,
            int noReentryWithin20) { }

    private record WaitAggregate(
            long waitCycles,
            int episodes,
            Map<String, Long> nextCounts,
            Map<String, Long> outcomes,
            List<Long> latencies,
            int reentryWithin1,
            int reentryWithin3,
            int reentryWithin5,
            int reentryWithin10,
            int reentryWithin20,
            int noReentryWithin20) { }

    private record StalledGoal(
            String goalId,
            GoalType goalType,
            long maxNoProgress,
            long hold,
            long waitCount,
            long risk,
            long allowed,
            long noFill,
            long orders,
            long fills,
            long settledProgress) { }

    private static String participant(Trader trader) {
        return trader == null ? "-" : trader.getTraderType() + ":" + trader.getDisplayName();
    }

    private static final class TickClock extends Clock {
        private long millis = Instant.parse("2026-01-01T00:00:00Z").toEpochMilli();

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(millis); }
        @Override public long millis() { return millis; }
    }
}
