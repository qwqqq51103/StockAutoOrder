package StockMainAction.model;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.KevinDecisionTrace;
import StockMainAction.model.agent.KevinGoalCoordinator;
import StockMainAction.model.agent.KevinGoalDiagnosticsSnapshot;
import StockMainAction.model.agent.KevinGoalStrategyMode;
import StockMainAction.model.agent.KevinRiskTrace;
import StockMainAction.model.agent.NamedAgentAdapter;
import StockMainAction.model.agent.RiskPauseInterval;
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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.ToLongFunction;
import java.util.stream.Collectors;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Formal Phase 2B.3 validation and activation-gate suite.
 *
 * <p>The suite deliberately asserts architecture, accounting, matching,
 * lifecycle and determinism invariants. WAIT/risk/style distributions are
 * emitted as evidence for human activation review rather than reduced to an
 * arbitrary single gameplay threshold.</p>
 */
public class KevinGoalAwareActivationValidationTest {
    private static final long[] REQUIRED_SEEDS = {42L, 1001L, 20260911L, 987654L};
    private static final int FORMAL_TICKS = 1500;
    private static final int SOAK_TICKS = 5000;
    private static final int KEVIN_INDEX = 3;

    @Test
    public void phase2b3FormalActivationGate() throws Exception {
        List<RunResult> fourBy1500 = new ArrayList<>();
        for (long seed : REQUIRED_SEEDS) {
            RunResult result = run(seed, FORMAL_TICKS,
                    KevinGoalStrategyMode.PHASE2B2_GOAL_AWARE);
            assertHardInvariants(result);
            fourBy1500.add(result);
            printRun("FORMAL", result);
        }

        RunResult soak = run(987654L, SOAK_TICKS,
                KevinGoalStrategyMode.PHASE2B2_GOAL_AWARE);
        assertHardInvariants(soak);
        printRun("SOAK", soak);
        printCanonicalPauseTrace(soak);

        List<RunResult> comparison = new ArrayList<>();
        for (KevinGoalStrategyMode mode : KevinGoalStrategyMode.values()) {
            RunResult result = run(987654L, FORMAL_TICKS, mode);
            assertHardInvariants(result);
            comparison.add(result);
            printRun("COMPARE", result);
        }
        printComparisonTable(comparison);

        RunResult replayA = run(42L, FORMAL_TICKS,
                KevinGoalStrategyMode.PHASE2B2_GOAL_AWARE);
        RunResult replayB = run(42L, FORMAL_TICKS,
                KevinGoalStrategyMode.PHASE2B2_GOAL_AWARE);
        assertHardInvariants(replayA);
        assertHardInvariants(replayB);
        String fingerprintA = canonicalFingerprint(replayA);
        String fingerprintB = canonicalFingerprint(replayB);
        assertEquals("same seed/config must produce the same canonical replay",
                fingerprintA, fingerprintB);
        System.out.println("PHASE2B3_DETERMINISM|seed=42|ticks=1500|mode=PHASE2B2_GOAL_AWARE"
                + "|result=PASS|fingerprint=" + fingerprintA);

        try (StockMarketModel model = new StockMarketModel(42L, new TickClock())) {
            assertEquals("default Kevin mode must remain rollback-safe Legacy",
                    KevinGoalStrategyMode.LEGACY, model.getKevinGoalStrategyMode());
            System.out.println("PHASE2B3_DEFAULT|mode=" + model.getKevinGoalStrategyMode());
        }
        System.out.println("PHASE2B3_GATE|result=PASS|runs=4x1500+1x5000+3x1500+2x1500-replay");
    }

    private static RunResult run(long seed, int ticks, KevinGoalStrategyMode mode)
            throws Exception {
        TickClock clock = new TickClock();
        try (StockMarketModel model = new StockMarketModel(seed, clock)) {
            KevinGoalStrategyMode defaultMode = model.getKevinGoalStrategyMode();
            model.setKevinGoalStrategyMode(mode);
            RetailInvestorAI kevin = model.getRetailInvestors().get(KEVIN_INDEX);
            RunRecorder recorder = new RunRecorder(kevin, seed, ticks, mode);
            model.addTransactionListener(recorder::recordCommittedEvent);
            recorder.checkIdentity(model, defaultMode);
            int initialInventory = model.calculateMarketInventory();
            double initialCash = totalCash(model);
            long previousCycles = model.getKevinGoalCoordinator().orElseThrow().decisionCycleCount();

            for (int tick = 1; tick <= ticks; tick++) {
                long cyclesBefore = model.getKevinGoalCoordinator().orElseThrow().decisionCycleCount();
                clock.millis += 1000L;
                model.runSimulationTick();
                SwingUtilities.invokeAndWait(() -> { });
                long cyclesAfter = model.getKevinGoalCoordinator().orElseThrow().decisionCycleCount();
                recorder.maxCyclesInOneTick = Math.max(recorder.maxCyclesInOneTick,
                        cyclesAfter - cyclesBefore);
                recorder.observeTick(model, tick, initialInventory, initialCash);
                previousCycles = cyclesAfter;
            }

            KevinGoalDiagnosticsSnapshot diagnostics = mode == KevinGoalStrategyMode.LEGACY
                    ? KevinGoalDiagnosticsSnapshot.empty() : model.getKevinGoalDiagnostics();
            KevinGoalCoordinator coordinator = model.getKevinGoalCoordinator().orElseThrow();
            recorder.finish(model, diagnostics, coordinator.goalHistory(), previousCycles);
            return recorder.result();
        }
    }

    private static void assertHardInvariants(RunResult result) {
        assertTrue("hard invariant failure seed=" + result.seed + " mode=" + result.mode
                        + ": " + result.hardViolations,
                result.hardViolations.isEmpty());
        assertTrue("market must produce transactions seed=" + result.seed
                        + " mode=" + result.mode,
                result.market.transactions > 0);
        assertTrue("market must produce positive volume seed=" + result.seed
                        + " mode=" + result.mode,
                result.market.volume > 0);
        assertTrue("market end price must be finite and positive seed=" + result.seed,
                Double.isFinite(result.market.endPrice) && result.market.endPrice > 0.0);
        assertTrue("max cycles per tick must be <= 1 seed=" + result.seed,
                result.maxCyclesInOneTick <= 1);
        if (result.mode != KevinGoalStrategyMode.LEGACY) {
            assertEquals("diagnostics strategy cycles must match coordinator",
                    result.coordinatorCycles, result.diagnostics.strategyCycles());
            assertEquals("diagnostics must observe every committed transaction",
                    result.market.transactions, result.diagnostics.marketTransactions());
            assertEquals("diagnostics market volume must match committed transactions",
                    result.market.volume, result.diagnostics.marketVolume());
            assertTrue("Kevin must create a Goal in enabled run", result.diagnostics.goalsCreated() > 0);
            assertTrue("Goal history must remain bounded",
                    result.diagnostics.goalHistorySize() <= 512);
        }
    }

    private static void printRun(String label, RunResult result) {
        WaitMetrics wait = waitMetrics(result);
        RiskMetrics risk = riskMetrics(result);
        GoalMetrics goal = goalMetrics(result);
        ProposalMetrics proposals = proposalMetrics(result);
        StyleSemantics styleSemantics = styleSemantics(result);
        String holdReasons = result.mode == KevinGoalStrategyMode.LEGACY ? "N/A"
                : result.diagnostics.decisionTrace().stream()
                        .filter(t -> t.disposition() == ExecutionProposal.Disposition.HOLD)
                        .collect(Collectors.groupingBy(
                                KevinDecisionTrace::reasonCode, TreeMap::new, Collectors.counting()))
                        .toString();
        System.out.println(String.format(Locale.ROOT,
                "PHASE2B3_RUN|label=%s|mode=%s|seed=%d|ticks=%d|default=%s"
                        + "|decisionCycles=%s|orders=%d|fills=%d|buyVol=%d|sellVol=%d"
                        + "|endingCash=%.2f|endingShares=%d|endingAssets=%.2f|peakAssets=%.2f|drawdown=%.6f"
                        + "|goals=%d|build=%d|reduce=%d|completed=%d|aborted=%d|paused=%d|resumed=%d|failed=%d"
                        + "|goalAvg=%s|goalMax=%d|goalMaxNoProgress=%d|goalChurn=%d|dead=%d|stalled=%d"
                        + "|progressingGoals=%d|maxProgress=%d|goalEnd=%s|goalEndId=%s"
                        + "|normalAllowed=%d|normalWait=%d|normalBlocked=%d"
                        + "|wait=%d|waitRateAll=%.6f|waitRateDirectional=%.6f|waitEpisodes=%d|waitP50=%d|waitP95=%d|waitMax=%d|waitConversion=%s"
                        + "|hold=%d|holdReasons=%s"
                        + "|pauseCount=%d|resumeCount=%d|pauseAvg=%.2f|pauseP50=%d|pauseP95=%d|pauseMax=%d|openPause=%d|pausedAtEnd=%s"
                        + "|fallbackEntered=%d|fallbackResolved=%d|fallbackResolutionRate=%.6f|fallbackOpen=%s|fallbackMax=%d|riskRecoveryRate=%.6f"
                        + "|defensiveProposals=%d|defensiveOrders=%d|defensiveFills=%d"
                        + "|style=PASSIVE:%d,NORMAL:%d,AGGRESSIVE:%d,DEFENSIVE:%d"
                        + "|urgency=DEFERRED:%d,NORMAL:%d,URGENT:%d,EMERGENCY:%d"
                        + "|styleSemantics=%s|urgentAllowed=%d|urgentMarket=%d"
                        + "|marketTx=%d|marketVol=%d|minPrice=%.6f|maxPrice=%.6f|endPrice=%.6f"
                        + "|spreadAvg=%.6f|spreadP95=%.6f|spreadMax=%.6f|volRatioAvg=%.6f|volRatioP95=%.6f|volRatioMax=%.6f|liquidityAvg=%.2f|liquidityMin=%d"
                        + "|otherRetailFills=%d|hard=%s|violations=%s",
                label, result.mode, result.seed, result.ticks,
                result.defaultMode, result.mode == KevinGoalStrategyMode.LEGACY
                        ? "N/A" : Long.toString(result.diagnostics.strategyCycles()),
                result.observableKevinOrders(), result.market.kevinFills,
                result.market.kevinBuyVolume, result.market.kevinSellVolume,
                result.account.endingCash, result.account.endingShares, result.account.endingAssets,
                result.account.peakAssets, result.account.maxDrawdown,
                result.diagnostics.goalsCreated(), result.diagnostics.buildGoalsCreated(),
                result.diagnostics.reduceGoalsCreated(), result.diagnostics.completedGoals(),
                result.diagnostics.abortedGoals(), result.diagnostics.pausedGoals(),
                result.diagnostics.resumedGoals(), result.diagnostics.failedGoals(),
                result.mode == KevinGoalStrategyMode.LEGACY ? "N/A"
                        : String.format(Locale.ROOT, "%.2f", result.diagnostics.averageCompletedGoalDurationTicks()),
                result.diagnostics.maxGoalDurationTicks(), result.diagnostics.maxActiveNoProgressTicks(),
                goal.churn, goal.deadWarnings, goal.stalledWarnings, goal.progressingGoals,
                goal.maxProgress,
                result.diagnostics.endingGoalState(), result.diagnostics.endingGoalId(),
                proposals.allowed, proposals.waitCount, proposals.blocked,
                wait.count, wait.rateAll, wait.rateDirectional, wait.episodes.size(),
                wait.p50, wait.p95, wait.max, wait.conversionCounts,
                result.mode == KevinGoalStrategyMode.LEGACY ? 0 : holdReasonsCount(result), holdReasons,
                risk.pauseCount, result.diagnostics.resumedGoals(), risk.average, risk.p50, risk.p95, risk.max,
                risk.openCount, result.diagnostics.pausedAtEnd(), risk.fallbackEntered,
                risk.fallbackResolved, risk.fallbackEntered == 0 ? 0.0
                        : (double) risk.fallbackResolved / risk.fallbackEntered, risk.fallbackOpen,
                risk.fallbackMax, risk.resolvedRate, risk.defensiveProposals, result.diagnostics.defensiveOrders(),
                result.diagnostics.defensiveFills(), result.diagnostics.passiveStyleProposals(),
                result.diagnostics.normalStyleProposals(), result.diagnostics.aggressiveStyleProposals(),
                result.diagnostics.defensiveStyleProposals(), result.diagnostics.deferredUrgencyProposals(),
                result.diagnostics.normalUrgencyProposals(), result.diagnostics.urgentUrgencyProposals(),
                result.diagnostics.emergencyUrgencyProposals(),
                styleSemantics.description, styleSemantics.urgentAllowed, styleSemantics.urgentMarket,
                result.market.transactions,
                result.market.volume, result.market.minPrice, result.market.maxPrice,
                result.market.endPrice, result.market.averageSpread(), result.market.p95Spread(),
                result.market.maxSpread(), result.market.averageVolatilityRatio(),
                result.market.p95VolatilityRatio(), result.market.maxVolatilityRatio(),
                result.market.averageLiquidity(), result.market.minLiquidity(),
                result.market.otherRetailFills, result.hardViolations.isEmpty(), result.hardViolations));
        if (result.mode != KevinGoalStrategyMode.LEGACY) {
            System.out.println("PHASE2B3_HOLD_REASON|seed=" + result.seed + "|ticks=" + result.ticks
                    + "|mode=" + result.mode + "|reasons=" + holdReasons);
            System.out.println("PHASE2B3_RISK_CAUSE|seed=" + result.seed + "|ticks=" + result.ticks
                    + "|mode=" + result.mode + "|causes=" + risk.causeCounts);
        }
    }

    private static void printCanonicalPauseTrace(RunResult result) {
        RiskMetrics risk = riskMetrics(result);
        System.out.println("PHASE2B3_CANONICAL_PAUSE_HEADER|seed=" + result.seed
                + "|ticks=" + result.ticks + "|definition=start/end are coordinator pause interval ticks;"
                + " duration=end-start; defensiveFills=Kevin committed fills on defensive ticks");
        risk.details.stream()
                .sorted(Comparator.comparingLong(PauseDetail::duration).reversed())
                .limit(12)
                .forEach(detail -> System.out.println(String.format(Locale.ROOT,
                        "PHASE2B3_CANONICAL_PAUSE|goal=%s|start=%d|end=%s|duration=%d|cause=%s|closed=%s"
                                + "|fallback=%s|defensiveProposals=%d|defensiveIntentTicks=%d|defensiveFills=%d"
                                + "|positionStart=%.6f|positionEnd=%.6f|exposureDelta=%.6f|resolved=%s",
                        detail.interval.goalId(), detail.interval.startTick(),
                        detail.interval.closed() ? Integer.toString(detail.interval.endTick()) : "OPEN",
                        detail.duration(), detail.interval.riskCause(), detail.interval.closed(),
                        detail.interval.fallbackActive(), detail.defensiveProposals,
                        detail.defensiveIntentTicks, detail.defensiveFills,
                        detail.positionStart, detail.positionEnd,
                        detail.positionEnd - detail.positionStart, detail.resolved)));
    }

    private static void printComparisonTable(List<RunResult> results) {
        System.out.println("PHASE2B3_COMPARISON_HEADER|seed=987654|ticks=1500"
                + "|columns=mode,decisionCycles,orders,fills,buyVol,sellVol,endingAssets,endingShares,maxDrawdown,marketTx,finalPrice");
        for (RunResult result : results) {
            System.out.println(String.format(Locale.ROOT,
                    "PHASE2B3_COMPARISON|mode=%s|decisionCycles=%s|orders=%d|fills=%d|buyVol=%d|sellVol=%d"
                            + "|endingAssets=%.2f|endingShares=%d|maxDrawdown=%.6f|marketTx=%d|finalPrice=%.6f",
                    result.mode,
                    result.mode == KevinGoalStrategyMode.LEGACY ? "N/A"
                            : Long.toString(result.diagnostics.strategyCycles()),
                    result.observableKevinOrders(), result.market.kevinFills,
                    result.market.kevinBuyVolume, result.market.kevinSellVolume,
                    result.account.endingAssets, result.account.endingShares,
                    result.account.maxDrawdown, result.market.transactions,
                    result.market.endPrice));
        }
    }

    private static int holdReasonsCount(RunResult result) {
        return (int) result.diagnostics.decisionTrace().stream()
                .filter(t -> t.disposition() == ExecutionProposal.Disposition.HOLD).count();
    }

    private static ProposalMetrics proposalMetrics(RunResult result) {
        if (result.mode == KevinGoalStrategyMode.LEGACY) return ProposalMetrics.empty();
        List<KevinDecisionTrace> traces = result.diagnostics.decisionTrace();
        return new ProposalMetrics(
                countDisposition(traces, ExecutionProposal.Disposition.ALLOWED),
                countDisposition(traces, ExecutionProposal.Disposition.WAIT),
                countDisposition(traces, ExecutionProposal.Disposition.BLOCKED_BY_GOAL),
                countDisposition(traces, ExecutionProposal.Disposition.HOLD));
    }

    private static long countDisposition(List<KevinDecisionTrace> traces,
            ExecutionProposal.Disposition disposition) {
        return traces.stream().filter(t -> t.disposition() == disposition).count();
    }

    private static StyleSemantics styleSemantics(RunResult result) {
        if (result.mode == KevinGoalStrategyMode.LEGACY) return StyleSemantics.empty();
        List<KevinDecisionTrace> traces = result.diagnostics.decisionTrace();
        long passiveLimit = traces.stream().filter(t -> t.style() == ExecutionStyle.PASSIVE
                && t.intentType() == OrderType.LIMIT && t.intentCount() > 0).count();
        long aggressiveMarket = traces.stream().filter(t -> t.style() == ExecutionStyle.AGGRESSIVE
                && t.intentType() == OrderType.MARKET && t.intentCount() > 0).count();
        long defensiveIntent = traces.stream().filter(t -> t.style() == ExecutionStyle.DEFENSIVE
                && t.disposition() == ExecutionProposal.Disposition.RISK_OVERRIDE
                && t.intentCount() > 0).count();
        long urgentAllowed = traces.stream().filter(t -> t.urgency() == ExecutionUrgency.URGENT
                && t.disposition() == ExecutionProposal.Disposition.ALLOWED).count();
        long urgentMarket = traces.stream().filter(t -> t.urgency() == ExecutionUrgency.URGENT
                && t.intentType() == OrderType.MARKET && t.intentCount() > 0).count();
        String description = "PASSIVE_LIMIT=" + passiveLimit
                + ",AGGRESSIVE_MARKET=" + aggressiveMarket
                + ",DEFENSIVE_INTENT=" + defensiveIntent;
        return new StyleSemantics(description, urgentAllowed, urgentMarket);
    }

    private static WaitMetrics waitMetrics(RunResult result) {
        if (result.mode == KevinGoalStrategyMode.LEGACY) return WaitMetrics.empty();
        List<KevinDecisionTrace> traces = result.diagnostics.decisionTrace().stream()
                .sorted(Comparator.comparingInt(KevinDecisionTrace::tick)).toList();
        List<WaitEpisode> episodes = new ArrayList<>();
        WaitEpisodeBuilder current = null;
        for (KevinDecisionTrace trace : traces) {
            if (trace.disposition() != ExecutionProposal.Disposition.WAIT) {
                if (current != null) {
                    episodes.add(current.finish(result));
                    current = null;
                }
                continue;
            }
            if (current == null || trace.tick() != current.endTick + 1
                    || !trace.goalId().equals(current.goalId)) {
                if (current != null) episodes.add(current.finish(result));
                current = new WaitEpisodeBuilder(trace);
            } else {
                current.endTick = trace.tick();
            }
        }
        if (current != null) episodes.add(current.finish(result));
        long count = traces.stream().filter(t -> t.disposition() == ExecutionProposal.Disposition.WAIT).count();
        long directional = traces.stream().filter(t -> t.sourceAction() != StockMainAction.model.bot.BotDecision.Action.HOLD
                && t.disposition() != ExecutionProposal.Disposition.RISK_OVERRIDE).count();
        long p50 = percentileLong(episodes.stream().map(WaitEpisode::duration).toList(), 0.50);
        long p95 = percentileLong(episodes.stream().map(WaitEpisode::duration).toList(), 0.95);
        long max = episodes.stream().mapToLong(WaitEpisode::duration).max().orElse(0L);
        Map<WaitConversion, Long> conversions = episodes.stream().collect(Collectors.groupingBy(
                WaitEpisode::conversion, () -> new TreeMap<>(Comparator.comparing(WaitConversion::name)),
                Collectors.counting()));
        return new WaitMetrics(count, traces.isEmpty() ? 0.0 : (double) count / traces.size(),
                directional == 0 ? 0.0 : (double) count / directional,
                episodes, p50, p95, max, conversions);
    }

    private static GoalMetrics goalMetrics(RunResult result) {
        KevinGoalDiagnosticsSnapshot d = result.diagnostics;
        if (result.mode == KevinGoalStrategyMode.LEGACY) {
            return GoalMetrics.empty();
        }
        long maxProgress = result.maxProgress.values().stream().mapToLong(Long::longValue).max().orElse(0L);
        long progressingGoals = result.maxProgress.values().stream()
                .filter(progress -> progress > 0L).count();
        long totalTarget = result.goalHistory.stream().filter(g -> g.state() == GoalState.ACTIVE
                        || g.state() == GoalState.PAUSED || g.state().terminal())
                .mapToLong(AgentGoal::targetDeltaShares).distinct().sum();
        return new GoalMetrics(d.goalsCreated(), d.completedGoals(), d.abortedGoals(), d.pausedGoals(),
                d.resumedGoals(), d.buildToReduceTransitions() + d.reduceToBuildTransitions(),
                d.averageCompletedGoalDurationTicks(), d.maxGoalDurationTicks(), maxProgress, totalTarget,
                progressingGoals, d.deadGoalWarnings(), d.stalledGoalWarnings());
    }

    private static RiskMetrics riskMetrics(RunResult result) {
        if (result.mode == KevinGoalStrategyMode.LEGACY) return RiskMetrics.empty();
        List<RiskPauseInterval> intervals = result.diagnostics.pauseIntervals();
        List<Long> durations = intervals.stream().map(RiskPauseInterval::durationTicks).toList();
        Map<String, Long> causes = intervals.stream().collect(Collectors.groupingBy(
                RiskPauseInterval::riskCause, TreeMap::new, Collectors.counting()));
        int openCount = (int) intervals.stream().filter(i -> !i.closed()).count();
        int fallbackEntered = (int) intervals.stream().filter(RiskPauseInterval::fallbackActive).count();
        int fallbackResolved = (int) intervals.stream()
                .filter(i -> i.fallbackActive() && i.closed() && resumedAt(result, i)).count();
        boolean fallbackOpen = intervals.stream().anyMatch(i -> !i.closed() && i.fallbackActive());
        long fallbackMax = fallbackSpans(result.diagnostics.riskTrace()).stream()
                .mapToLong(Long::longValue).max().orElse(0L);
        List<PauseDetail> details = intervals.stream().map(i -> pauseDetail(result, i)).toList();
        long p50 = percentileLong(durations, 0.50);
        long p95 = percentileLong(durations, 0.95);
        long max = durations.stream().mapToLong(Long::longValue).max().orElse(0L);
        double average = durations.stream().mapToLong(Long::longValue).average().orElse(0.0);
        long closed = intervals.stream().filter(RiskPauseInterval::closed).count();
        long resolved = intervals.stream().filter(i -> i.closed() && resumedAt(result, i)).count();
        double resolvedRate = closed == 0 ? 0.0 : (double) resolved / closed;
        long defensiveProposals = result.diagnostics.decisionTrace().stream()
                .filter(t -> t.disposition() == ExecutionProposal.Disposition.RISK_OVERRIDE).count();
        return new RiskMetrics(intervals.size(), openCount, average, p50, p95, max, causes,
                fallbackEntered, fallbackResolved, fallbackOpen, fallbackMax, resolvedRate,
                defensiveProposals, details);
    }

    private static boolean resumedAt(RunResult result, RiskPauseInterval interval) {
        return result.goalHistory.stream().anyMatch(g -> g.goalId().equals(interval.goalId())
                && g.state() == GoalState.ACTIVE && g.updatedTick() == interval.endTick());
    }

    private static List<Long> fallbackSpans(List<KevinRiskTrace> traces) {
        List<KevinRiskTrace> sorted = traces.stream()
                .filter(KevinRiskTrace::fallbackActive)
                .sorted(Comparator.comparingInt(KevinRiskTrace::tick)).toList();
        List<Long> spans = new ArrayList<>();
        KevinRiskTrace first = null;
        KevinRiskTrace last = null;
        for (KevinRiskTrace trace : sorted) {
            if (first == null || !trace.goalId().equals(last.goalId()) || trace.tick() != last.tick() + 1) {
                if (first != null) spans.add((long) last.tick() - first.tick() + 1L);
                first = trace;
            }
            last = trace;
        }
        if (first != null) spans.add((long) last.tick() - first.tick() + 1L);
        return spans;
    }

    private static PauseDetail pauseDetail(RunResult result, RiskPauseInterval interval) {
        int end = interval.closed() ? interval.endTick() : result.ticks;
        List<KevinDecisionTrace> traces = result.diagnostics.decisionTrace().stream()
                .filter(t -> t.tick() >= interval.startTick() && t.tick() <= end
                        && t.goalId().equals(interval.goalId()))
                .toList();
        List<TransactionObservation> transactions = result.transactions.stream()
                .filter(t -> t.tick >= interval.startTick() && t.tick <= end
                        && (t.kevinBuyer || t.kevinSeller))
                .toList();
        List<KevinRiskTrace> risks = result.diagnostics.riskTrace().stream()
                .filter(t -> t.tick() >= interval.startTick() && t.tick() <= end
                        && t.goalId().equals(interval.goalId()))
                .toList();
        double positionStart = risks.stream().min(Comparator.comparingInt(KevinRiskTrace::tick))
                .map(KevinRiskTrace::positionRatio).orElse(Double.NaN);
        double positionEnd = risks.stream().max(Comparator.comparingInt(KevinRiskTrace::tick))
                .map(KevinRiskTrace::positionRatio).orElse(Double.NaN);
        long defensiveProposals = traces.stream()
                .filter(t -> t.disposition() == ExecutionProposal.Disposition.RISK_OVERRIDE).count();
        long defensiveIntentTicks = traces.stream()
                .filter(t -> t.disposition() == ExecutionProposal.Disposition.RISK_OVERRIDE
                        && t.intentCount() > 0).count();
        long defensiveFills = transactions.stream().filter(t ->
                result.diagnostics.decisionTrace().stream().anyMatch(d -> d.tick() == t.tick
                        && d.disposition() == ExecutionProposal.Disposition.RISK_OVERRIDE)).count();
        boolean resolved = interval.closed() && resumedAt(result, interval);
        return new PauseDetail(interval, interval.durationTicks(), defensiveProposals,
                defensiveIntentTicks, defensiveFills, positionStart, positionEnd, resolved);
    }

    private static long percentileLong(List<Long> values, double percentile) {
        if (values == null || values.isEmpty()) return 0L;
        List<Long> sorted = values.stream().sorted().toList();
        int index = Math.max(0, Math.min(sorted.size() - 1,
                (int) Math.ceil(percentile * sorted.size()) - 1));
        return sorted.get(index);
    }

    private static String canonicalFingerprint(RunResult result) {
        String canonical = result.mode + "|" + result.seed + "|" + result.ticks
                + "|" + result.transactions.stream().map(TransactionObservation::canonical).collect(Collectors.joining(";"))
                + "|goals=" + result.goalHistory
                + "|pause=" + result.diagnostics.pauseIntervals()
                + "|decision=" + result.diagnostics.decisionTrace()
                + "|risk=" + result.diagnostics.riskTrace()
                + "|account=" + result.account
                + "|market=" + result.market;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(canonical.getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder();
            for (byte value : bytes) out.append(String.format(Locale.ROOT, "%02x", value));
            return out.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError("SHA-256 unavailable", e);
        }
    }

    private static double totalCash(StockMarketModel model) {
        return model.getTraderSnapshots().stream()
                .mapToDouble(snapshot -> snapshot.availableFunds + snapshot.frozenFunds)
                .sum();
    }

    private enum WaitConversion {
        ALLOWED_EXECUTION,
        HOLD,
        RISK_OVERRIDE,
        GOAL_COMPLETED,
        GOAL_ABORTED,
        GOAL_CHANGED,
        END_OF_RUN
    }

    private static final class WaitEpisodeBuilder {
        private final int startTick;
        private int endTick;
        private final String goalId;

        private WaitEpisodeBuilder(KevinDecisionTrace trace) {
            startTick = trace.tick();
            endTick = trace.tick();
            goalId = trace.goalId();
        }

        private WaitEpisode finish(RunResult result) {
            KevinDecisionTrace next = result.diagnostics.decisionTrace().stream()
                    .filter(t -> t.tick() > endTick)
                    .min(Comparator.comparingInt(KevinDecisionTrace::tick)).orElse(null);
            WaitConversion conversion = WaitConversion.END_OF_RUN;
            if (next != null) {
                if (next.disposition() == ExecutionProposal.Disposition.ALLOWED) {
                    conversion = WaitConversion.ALLOWED_EXECUTION;
                } else if (next.disposition() == ExecutionProposal.Disposition.HOLD) {
                    conversion = WaitConversion.HOLD;
                } else if (next.disposition() == ExecutionProposal.Disposition.RISK_OVERRIDE) {
                    conversion = WaitConversion.RISK_OVERRIDE;
                } else if (!next.goalId().equals(goalId)) {
                    conversion = terminalConversion(result, goalId).orElse(WaitConversion.GOAL_CHANGED);
                }
            } else {
                conversion = terminalConversion(result, goalId).orElse(WaitConversion.END_OF_RUN);
            }
            return new WaitEpisode(goalId, startTick, endTick, conversion);
        }

        private static Optional<WaitConversion> terminalConversion(RunResult result, String goalId) {
            return result.goalHistory.stream()
                    .filter(g -> g.goalId().equals(goalId) && g.state().terminal())
                    .max(Comparator.comparingInt(AgentGoal::updatedTick))
                    .map(g -> g.state() == GoalState.COMPLETED
                            ? WaitConversion.GOAL_COMPLETED : WaitConversion.GOAL_ABORTED);
        }
    }

    private static final class RunRecorder {
        private final RetailInvestorAI kevin;
        private final long seed;
        private final int ticks;
        private final KevinGoalStrategyMode mode;
        private final MarketAccumulator market;
        private final AccountAccumulator account = new AccountAccumulator();
        private final Map<String, Long> maxProgress = new HashMap<>();
        private final Map<String, Long> progressByGoal = new HashMap<>();
        private final List<TransactionObservation> transactions = new ArrayList<>();
        private final List<Transaction> committedEvents = new ArrayList<>();
        private final List<String> hardViolations = new ArrayList<>();
        private final Set<String> transactionIds = new HashSet<>();
        private final Map<String, Integer> orderFillVolumes = new HashMap<>();
        private long maxCyclesInOneTick;
        private long coordinatorCycles;
        private KevinGoalDiagnosticsSnapshot diagnostics = KevinGoalDiagnosticsSnapshot.empty();
        private List<AgentGoal> goalHistory = List.of();
        private String defaultMode = "UNKNOWN";
        private int finalOpenKevinOrders;

        private RunRecorder(RetailInvestorAI kevin, long seed, int ticks,
                KevinGoalStrategyMode mode) {
            this.kevin = kevin;
            this.seed = seed;
            this.ticks = ticks;
            this.mode = mode;
            this.market = new MarketAccumulator(kevin);
        }

        private void checkIdentity(StockMarketModel model, KevinGoalStrategyMode initialMode) {
            defaultMode = initialMode.name();
            Optional<NamedAgentAdapter> named = model.getNamedActor("actor.kevin");
            if (named.isEmpty() || named.get().getDelegate() != kevin) {
                violation("actor.kevin identity must reuse retail index 3");
            }
            if (model.getKevinGoalCoordinator().isEmpty()
                    || !"actor.kevin".equals(model.getKevinGoalCoordinator().get().ownerAgentId())) {
                violation("Kevin coordinator owner identity mismatch");
            }
        }

        private synchronized void recordCommittedEvent(Transaction transaction) {
            if (transaction != null) committedEvents.add(transaction);
        }

        private void observeTick(StockMarketModel model, int tick,
                int initialInventory, double initialCash) {
            List<Transaction> newEvents;
            synchronized (this) {
                newEvents = new ArrayList<>(committedEvents);
                committedEvents.clear();
            }
            for (Transaction transaction : newEvents) observeTransaction(model, transaction, tick);
            checkAccountsAndOrders(model, tick, initialInventory, initialCash);
            market.observe(model, tick);
            AccountSnapshot accountSnapshot = kevin.getAccount().snapshot();
            account.observe(model.getStock().getPrice(), accountSnapshot);

            KevinGoalCoordinator coordinator = model.getKevinGoalCoordinator().orElseThrow();
            if (mode == KevinGoalStrategyMode.LEGACY) return;
            KevinGoalDiagnosticsSnapshot tickDiagnostics = coordinator.diagnosticsSnapshot();
            List<KevinDecisionTrace> tickDecisions = tickDiagnostics.decisionTrace().stream()
                    .filter(trace -> trace.tick() == tick).toList();
            List<TransactionObservation> tickKevinTransactions = transactions.stream()
                    .filter(transaction -> transaction.tick == tick
                            && (transaction.kevinBuyer || transaction.kevinSeller)).toList();
            List<AgentGoal> transitions = coordinator.goalHistory().stream()
                    .filter(goal -> goal.updatedTick() == tick).toList();
            checkGoalInvariants(tick, tickDecisions, transitions, tickKevinTransactions, coordinator);
            Optional<AgentGoal> currentGoal = coordinator.currentGoal();
            Optional<GoalProgress> progress = coordinator.lastProgress();
            if (currentGoal.isPresent() && progress.isPresent()) {
                String goalId = currentGoal.get().goalId();
                long before = progressByGoal.getOrDefault(goalId, 0L);
                long after = progress.get().progressShares();
                maxProgress.merge(goalId, after, Math::max);
                progressByGoal.put(goalId, after);
                boolean acceptedWithoutSettlement = tickDecisions.stream().anyMatch(trace ->
                        trace.goalId().equals(goalId)
                                && trace.disposition() == ExecutionProposal.Disposition.ALLOWED
                                && trace.intentCount() > 0);
                if (after > before && !tickKevinTransactions.isEmpty()) {
                    boolean defensiveSell = tickDecisions.stream().anyMatch(trace ->
                            trace.disposition() == ExecutionProposal.Disposition.RISK_OVERRIDE
                                    && trace.sourceAction() == StockMainAction.model.bot.BotDecision.Action.SELL
                                    && trace.goalType() == GoalType.BUILD_POSITION);
                    if (defensiveSell) violation("defensive SELL increased BUILD progress at tick " + tick);
                } else if (after > before && acceptedWithoutSettlement) {
                    violation("accepted/open proposal changed Goal progress without Kevin settlement at tick " + tick);
                }
            }
        }

        private void checkGoalInvariants(int tick, List<KevinDecisionTrace> decisions,
                List<AgentGoal> transitions, List<TransactionObservation> tickTransactions,
                KevinGoalCoordinator coordinator) {
            for (KevinDecisionTrace decision : decisions) {
                if (decision.goalId().isBlank()) continue;
                if (decision.goalState() != null && decision.goalState().terminal()
                        && decision.intentCount() > 0) {
                    violation("terminal Goal reached normal decision path at tick " + tick);
                }
                if (decision.disposition() == ExecutionProposal.Disposition.WAIT
                        && decision.intentCount() != 0) {
                    violation("WAIT carried an executable intent at tick " + tick);
                }
                if (decision.disposition() == ExecutionProposal.Disposition.WAIT) {
                    boolean changedSameTick = transitions.stream().anyMatch(goal ->
                            goal.goalId().equals(decision.goalId())
                                    && (goal.state() == GoalState.PAUSED
                                        || goal.state() == GoalState.ABORTED
                                        || goal.state() == GoalState.FAILED));
                    if (changedSameTick) {
                        violation("WAIT changed Goal lifecycle at tick " + tick
                                + " transitions=" + transitions + " settlements=" + tickTransactions.size());
                    }
                    boolean completedWithoutSettlement = transitions.stream().anyMatch(goal ->
                            goal.goalId().equals(decision.goalId())
                                    && goal.state() == GoalState.COMPLETED)
                            && tickTransactions.isEmpty();
                    if (completedWithoutSettlement) {
                        violation("WAIT completed Goal without a Kevin settlement at tick " + tick);
                    }
                }
            }
            List<AgentGoal> completed = transitions.stream()
                    .filter(goal -> goal.state() == GoalState.COMPLETED).toList();
            for (AgentGoal goal : completed) {
                boolean secondGoalDecision = decisions.stream().anyMatch(decision ->
                        !decision.goalId().isBlank() && !decision.goalId().equals(goal.goalId()));
                if (secondGoalDecision) {
                    violation("Goal completion and second Goal execution share tick " + tick);
                }
            }
            if (coordinator.lastProgress().isPresent()
                    && coordinator.lastProgress().get().currentSettledShares() < 0) {
                violation("negative settled holdings at tick " + tick);
            }
        }

        private void observeTransaction(StockMarketModel model, Transaction transaction, int tick) {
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
            boolean otherRetailBuyer = transaction.getBuyer() instanceof RetailInvestorAI
                    && transaction.getBuyer() != kevin;
            boolean otherRetailSeller = transaction.getSeller() instanceof RetailInvestorAI
                    && transaction.getSeller() != kevin;
            transactions.add(new TransactionObservation(tick, transaction, volume, kevinBuyer,
                    kevinSeller, otherRetailBuyer || otherRetailSeller));
            market.record(transactions.get(transactions.size() - 1));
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
            if (Math.abs(totalCash(model) - initialCash) > 0.01) {
                violation("cash reconciliation failure at tick " + tick);
            }
            for (StockMarketModel.TraderSnapshot snapshot : model.getTraderSnapshots()) {
                if (!Double.isFinite(snapshot.availableFunds)
                        || !Double.isFinite(snapshot.frozenFunds)
                        || !Double.isFinite(snapshot.totalAssets)) {
                    violation("NaN/Infinity account snapshot at tick " + tick);
                }
                if (snapshot.availableFunds < -0.01 || snapshot.frozenFunds < -0.01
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
            this.finalOpenKevinOrders = (int) model.getOrderBook().getBuyOrders().stream()
                    .filter(order -> order.getTrader() == kevin).count()
                    + (int) model.getOrderBook().getSellOrders().stream()
                            .filter(order -> order.getTrader() == kevin).count();
            if (mode != KevinGoalStrategyMode.LEGACY) {
                if (diagnostics.decisionTicks() != ticks) {
                    violation("diagnostics decision tick count mismatch: " + diagnostics.decisionTicks());
                }
                if (diagnostics.decisionTrace().stream().anyMatch(trace ->
                        !trace.goalId().isBlank() && !trace.goalId().startsWith("actor.kevin."))) {
                    violation("private non-Kevin Goal leaked into Kevin trace");
                }
            }
        }

        private void violation(String message) {
            if (hardViolations.size() < 64) hardViolations.add(message);
        }

        private RunResult result() {
            return new RunResult(seed, ticks, mode, defaultMode, diagnostics, goalHistory,
                    market.finish(), account.finish(), maxCyclesInOneTick, coordinatorCycles,
                    finalOpenKevinOrders, maxProgress, List.copyOf(transactions),
                    List.copyOf(hardViolations));
        }
    }

    private static final class MarketAccumulator {
        private final RetailInvestorAI kevin;
        private long transactions;
        private long volume;
        private long kevinFills;
        private long kevinBuyVolume;
        private long kevinSellVolume;
        private long otherRetailFills;
        private double minPrice = Double.NaN;
        private double maxPrice = Double.NaN;
        private double endPrice = Double.NaN;
        private final List<Double> spreads = new ArrayList<>();
        private final List<Double> volatilityRatios = new ArrayList<>();
        private final List<Integer> liquidities = new ArrayList<>();

        private MarketAccumulator(RetailInvestorAI kevin) { this.kevin = kevin; }

        private void observe(StockMarketModel model, int tick) {
            List<Order> buys = model.getOrderBook().getBuyOrders();
            List<Order> sells = model.getOrderBook().getSellOrders();
            double price = model.getStock().getPrice();
            endPrice = price;
            if (Double.isFinite(price) && price > 0.0) {
                double bid = buys.stream().mapToDouble(Order::getPrice).max().orElse(Double.NaN);
                double ask = sells.stream().mapToDouble(Order::getPrice).min().orElse(Double.NaN);
                if (Double.isFinite(bid) && Double.isFinite(ask) && ask >= bid) {
                    spreads.add(Math.max(0.0, (ask - bid) / price));
                }
                double volatility = model.getMarketAnalyzer().getVolatility();
                if (Double.isFinite(volatility)) volatilityRatios.add(Math.max(0.0, volatility / price));
            }
            liquidities.add(buys.stream().mapToInt(Order::getVolume).sum()
                    + sells.stream().mapToInt(Order::getVolume).sum());
        }

        private MarketSummary finish() {
            return new MarketSummary(transactions, volume, kevinFills, kevinBuyVolume,
                    kevinSellVolume, otherRetailFills, minPrice, maxPrice, endPrice,
                    spreads, volatilityRatios, liquidities);
        }

        private void record(TransactionObservation observation) {
            transactions++;
            volume += observation.volume;
            if (Double.isNaN(minPrice)) minPrice = observation.transaction.getPrice();
            else minPrice = Math.min(minPrice, observation.transaction.getPrice());
            if (Double.isNaN(maxPrice)) maxPrice = observation.transaction.getPrice();
            else maxPrice = Math.max(maxPrice, observation.transaction.getPrice());
            if (observation.kevinBuyer || observation.kevinSeller) {
                kevinFills++;
                if (observation.kevinBuyer) kevinBuyVolume += observation.volume;
                if (observation.kevinSeller) kevinSellVolume += observation.volume;
            }
            if (observation.otherRetail) otherRetailFills++;
        }
    }

    private static final class AccountAccumulator {
        private double endingCash;
        private int endingShares;
        private double endingAssets;
        private double peakAssets = Double.NaN;
        private double maxDrawdown;

        private void observe(double price, AccountSnapshot snapshot) {
            endingCash = snapshot.totalCashCents() / 100.0;
            endingShares = snapshot.totalStocks();
            endingAssets = endingCash + endingShares * price;
            if (!Double.isFinite(endingAssets)) return;
            peakAssets = Double.isFinite(peakAssets) ? Math.max(peakAssets, endingAssets) : endingAssets;
            if (peakAssets > 0.0) maxDrawdown = Math.max(maxDrawdown,
                    Math.max(0.0, (peakAssets - endingAssets) / peakAssets));
        }

        private AccountSummary finish() {
            return new AccountSummary(endingCash, endingShares, endingAssets, peakAssets, maxDrawdown);
        }
    }

    private record RunResult(
            long seed,
            int ticks,
            KevinGoalStrategyMode mode,
            String defaultMode,
            KevinGoalDiagnosticsSnapshot diagnostics,
            List<AgentGoal> goalHistory,
            MarketSummary market,
            AccountSummary account,
            long maxCyclesInOneTick,
            long coordinatorCycles,
            int finalOpenKevinOrders,
            Map<String, Long> maxProgress,
            List<TransactionObservation> transactions,
            List<String> hardViolations) {

        private long observableKevinOrders() {
            if (mode != KevinGoalStrategyMode.LEGACY) return diagnostics.submittedOrders();
            return transactions.stream()
                    .filter(t -> t.kevinBuyer || t.kevinSeller)
                    .flatMap(t -> java.util.stream.Stream.of(
                            t.kevinBuyer ? t.transaction.getBuyOrder() : null,
                            t.kevinSeller ? t.transaction.getSellOrder() : null))
                    .filter(Objects::nonNull)
                    .map(Order::getId).distinct().count() + finalOpenKevinOrders;
        }
    }

    private record AccountSummary(
            double endingCash,
            int endingShares,
            double endingAssets,
            double peakAssets,
            double maxDrawdown) { }

    private static final class MarketSummary {
        private final long transactions;
        private final long volume;
        private final long kevinFills;
        private final long kevinBuyVolume;
        private final long kevinSellVolume;
        private final long otherRetailFills;
        private final double minPrice;
        private final double maxPrice;
        private final double endPrice;
        private final List<Double> spreads;
        private final List<Double> volatilityRatios;
        private final List<Integer> liquidities;

        private MarketSummary(long transactions, long volume, long kevinFills,
                long kevinBuyVolume, long kevinSellVolume, long otherRetailFills,
                double minPrice, double maxPrice, double endPrice,
                List<Double> spreads, List<Double> volatilityRatios, List<Integer> liquidities) {
            this.transactions = transactions;
            this.volume = volume;
            this.kevinFills = kevinFills;
            this.kevinBuyVolume = kevinBuyVolume;
            this.kevinSellVolume = kevinSellVolume;
            this.otherRetailFills = otherRetailFills;
            this.minPrice = minPrice;
            this.maxPrice = maxPrice;
            this.endPrice = endPrice;
            this.spreads = List.copyOf(spreads);
            this.volatilityRatios = List.copyOf(volatilityRatios);
            this.liquidities = List.copyOf(liquidities);
        }

        private double averageSpread() { return spreads.stream().mapToDouble(Double::doubleValue).average().orElse(0.0); }
        private double p95Spread() { return percentileDouble(spreads, 0.95); }
        private double maxSpread() { return spreads.stream().mapToDouble(Double::doubleValue).max().orElse(0.0); }
        private double averageVolatilityRatio() { return volatilityRatios.stream().mapToDouble(Double::doubleValue).average().orElse(0.0); }
        private double p95VolatilityRatio() { return percentileDouble(volatilityRatios, 0.95); }
        private double maxVolatilityRatio() { return volatilityRatios.stream().mapToDouble(Double::doubleValue).max().orElse(0.0); }
        private double averageLiquidity() { return liquidities.stream().mapToInt(Integer::intValue).average().orElse(0.0); }
        private int minLiquidity() { return liquidities.stream().mapToInt(Integer::intValue).min().orElse(0); }

        @Override
        public String toString() {
            return String.format(Locale.ROOT,
                    "MarketSummary{transactions=%d,volume=%d,kevinFills=%d,kevinBuyVolume=%d,kevinSellVolume=%d,otherRetailFills=%d,minPrice=%.10f,maxPrice=%.10f,endPrice=%.10f,spreads=%s,volatilityRatios=%s,liquidities=%s}",
                    transactions, volume, kevinFills, kevinBuyVolume, kevinSellVolume,
                    otherRetailFills, minPrice, maxPrice, endPrice, spreads,
                    volatilityRatios, liquidities);
        }
    }

    private record TransactionObservation(
            int tick,
            Transaction transaction,
            int volume,
            boolean kevinBuyer,
            boolean kevinSeller,
            boolean otherRetail) {

        private String canonical() {
            return tick + ":" + String.format(Locale.ROOT, "%.10f", transaction.getPrice())
                    + ":" + volume + ":" + transaction.isMarketOrder()
                    + ":" + participant(transaction.getBuyer()) + ":" + participant(transaction.getSeller());
        }
    }

    private record WaitEpisode(String goalId, int startTick, int endTick,
            WaitConversion conversion) {
        private long duration() { return Math.max(0L, (long) endTick - startTick + 1L); }
    }

    private record WaitMetrics(
            long count,
            double rateAll,
            double rateDirectional,
            List<WaitEpisode> episodes,
            long p50,
            long p95,
            long max,
            Map<WaitConversion, Long> conversionCounts) {
        private static WaitMetrics empty() {
            return new WaitMetrics(0, 0.0, 0.0, List.of(), 0, 0, 0, Map.of());
        }
    }

    private record GoalMetrics(
            long created,
            long completed,
            long aborted,
            long paused,
            long resumed,
            long churn,
            double averageDuration,
            long maxDuration,
            long maxProgress,
            long totalTarget,
            long progressingGoals,
            long deadWarnings,
            long stalledWarnings) {
        private static GoalMetrics empty() {
            return new GoalMetrics(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
        }
    }

    private record RiskMetrics(
            int pauseCount,
            int openCount,
            double average,
            long p50,
            long p95,
            long max,
            Map<String, Long> causeCounts,
            int fallbackEntered,
            int fallbackResolved,
            boolean fallbackOpen,
            long fallbackMax,
            double resolvedRate,
            long defensiveProposals,
            List<PauseDetail> details) {
        private static RiskMetrics empty() {
            return new RiskMetrics(0, 0, 0.0, 0, 0, 0, Map.of(),
                    0, 0, false, 0, 0.0, 0, List.of());
        }
    }

    private record ProposalMetrics(long allowed, long waitCount, long blocked, long hold) {
        private static ProposalMetrics empty() { return new ProposalMetrics(0, 0, 0, 0); }
    }

    private record StyleSemantics(String description, long urgentAllowed, long urgentMarket) {
        private static StyleSemantics empty() { return new StyleSemantics("N/A", 0, 0); }
    }

    private record PauseDetail(
            RiskPauseInterval interval,
            long duration,
            long defensiveProposals,
            long defensiveIntentTicks,
            long defensiveFills,
            double positionStart,
            double positionEnd,
            boolean resolved) { }

    private static double percentileDouble(List<Double> values, double percentile) {
        if (values == null || values.isEmpty()) return 0.0;
        List<Double> sorted = values.stream().sorted().toList();
        int index = Math.max(0, Math.min(sorted.size() - 1,
                (int) Math.ceil(percentile * sorted.size()) - 1));
        return sorted.get(index);
    }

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
