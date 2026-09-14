package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.agent.LaoWangRuntime;
import StockMainAction.model.agent.LaoWangRuntimeSupport;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.LegacyBotDecisionTacticalAdapter;
import StockMainAction.model.strategy.TacticalAction;
import StockMainAction.model.strategy.TacticalAssessment;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.Test;

/**
 * Phase 2B.4F.1 analysis-only harness for Lao Wang's Goal-direction contract.
 *
 * <p>This test deliberately observes the candidate route. It does not modify
 * production policy, re-run the tactical source, synthesize legacy orders, or
 * use the collected numbers as a runtime threshold.</p>
 */
public class LaoWangGoalDirectionReviewTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-12T00:00:00Z"), ZoneOffset.UTC);
    private static final long[] FORMAL_SEEDS = {42L, 1001L, 20260911L, 987654L};
    private static final int FORMAL_HORIZON = 1_500;
    private static final int SOAK_HORIZON = 5_000;
    private static final int DIAGNOSTIC_OPPOSITE_THRESHOLD = 10;
    private static final int LAO_INDEX = 2;

    private final LegacyBotDecisionTacticalAdapter tacticalAdapter =
            new LegacyBotDecisionTacticalAdapter();

    @Test
    public void formalCandidateGoalDirectionReviewIsReproducible() {
        List<RunTrace> runs = new ArrayList<>();
        for (long seed : FORMAL_SEEDS) {
            runs.add(runCandidate(seed, FORMAL_HORIZON));
        }
        runs.add(runCandidate(987654L, SOAK_HORIZON));

        for (RunTrace run : runs) {
            assertRunInvariants(run);
            printRun(run);
        }

        RunTrace replayA = runCandidate(42L, FORMAL_HORIZON);
        RunTrace replayB = runCandidate(42L, FORMAL_HORIZON);
        assertEquals("seed=42 candidate replay must be deterministic",
                replayA.fingerprint(), replayB.fingerprint());
        System.out.println("LAO_REVIEW_DETERMINISM seed=42 result=PASS");

        Aggregate aggregate = Aggregate.from(runs);
        assertTrue("formal run must exercise WAIT semantics", aggregate.waitEpisodes() > 0);
        assertTrue("formal run must exercise source evaluations", aggregate.sourceEvaluations() > 0);
        printAggregate(aggregate);
    }

    private RunTrace runCandidate(long seed, int horizon) {
        try (StockMarketModel model = new StockMarketModel(seed, CLOCK)) {
            model.setLaoWangCandidateEnabled(true);
            LaoWangRuntime runtime = model.getLaoWangRuntime();
            assertNotNull(runtime);
            TraceCollector collector = new TraceCollector(seed, horizon, model, runtime);
            for (int tick = 0; tick < horizon; tick++) {
                model.runSimulationTick();
                collector.capture();
            }
            return collector.finish();
        }
    }

    private void assertRunInvariants(RunTrace run) {
        assertEquals("horizon must be fully captured", run.horizon(), run.observations().size());
        assertEquals("source must be evaluated once per candidate tick",
                run.horizon(), run.sourceEvaluations());
        assertEquals("source adapter must not report duplicate evaluation",
                0L, run.duplicateSourceEvaluations());
        assertEquals("stable actor id", "actor.lao_wang", run.actorId());
        assertEquals("legacy binding", "RetailInvestor3", run.legacyTraderId());
        assertEquals("personality", "CONTRARIAN", run.personality());
        assertSame("Lao Wang must reuse RetailInvestor3 account",
                run.owner(), run.actorDelegate());
        assertNotNull("the existing OrderBook must remain present", run.orderBook());
        assertTrue("all prices must remain finite and positive",
                run.observations().stream().allMatch(observation ->
                        Double.isFinite(observation.price()) && observation.price() > 0.0));
        assertTrue("account cash and holdings must remain non-negative",
                run.observations().stream().allMatch(observation -> {
                    AccountSnapshot account = observation.account();
                    return account.availableCashCents() >= 0
                            && account.frozenCashCents() >= 0
                            && account.availableStocks() >= 0
                            && account.frozenStocks() >= 0;
                }));
        assertTrue("market inventory must remain conserved",
                run.observations().stream().allMatch(observation ->
                        observation.marketInventory() == run.initialMarketInventory()));
        assertTrue("Goal progress must remain a non-negative settled-state observation",
                run.observations().stream().allMatch(observation -> {
                    GoalProgress progress = observation.progress();
                    return progress == null || progress.currentSettledShares() >= 0;
                }));
        assertTrue("every recorded Goal belongs to Lao Wang",
                run.goals().stream().allMatch(goal ->
                        "actor.lao_wang".equals(goal.ownerAgentId())));
        assertTrue("candidate must preserve both source action and Goal-aware outcomes",
                run.sourceCounts().getOrDefault(BotDecision.Action.SELL, 0L) > 0
                        && run.sourceCounts().getOrDefault(BotDecision.Action.BUY, 0L) > 0
                        && run.waitEpisodes() > 0
                        && run.allowedTicks() > 0);
    }

    private void printRun(RunTrace run) {
        System.out.println("LAO_RUN seed=" + run.seed()
                + " horizon=" + run.horizon()
                + " goals=" + run.goals().size()
                + " completed=" + run.completedGoals()
                + " aborted=" + run.abortedGoals()
                + " replaced=" + run.replacedGoals()
                + " activeAtEnd=" + run.activeGoalsAtEnd()
                + " waitEpisodes=" + run.waitEpisodes()
                + " waitTicks=" + run.waitTicks()
                + " activeGoalTicks=" + run.activeGoalTicks()
                + " waitShare=" + formatRatio(run.waitTicks(), run.activeGoalTicks())
                + " holdTicks=" + run.holdTicks()
                + " allowedTicks=" + run.allowedTicks()
                + " acceptedOrders=" + run.acceptedOrders()
                + " fills=" + run.fills()
                + " settledProgress=" + run.settledProgress()
                + " sourceEvaluations=" + run.sourceEvaluations()
                + " duplicateSourceEvaluations=" + run.duplicateSourceEvaluations()
                + " potentialLockIn=" + run.potentialLockInEpisodes()
                + " persistentOppositeMax=" + run.maxOppositeEvaluations()
                + " consecutiveOppositeMax=" + run.maxConsecutiveOpposite());
        System.out.println("LAO_RUN_WAIT_DISTRIBUTION seed=" + run.seed()
                + " horizon=" + run.horizon() + " " + distribution(run.waitDurations()));
        System.out.println("LAO_RUN_WAIT_EXITS seed=" + run.seed()
                + " horizon=" + run.horizon() + " " + exitReasonCounts(run.waitEpisodesList()));
        System.out.println("LAO_RUN_REENTRY seed=" + run.seed()
                + " horizon=" + run.horizon() + " " + reentrySummary(run.waitEpisodesList()));
        System.out.println("LAO_RUN_SOURCE seed=" + run.seed()
                + " horizon=" + run.horizon()
                + " actions=" + actionCounts(run.sourceCounts())
                + " mapping=" + run.mappingSummary()
                + " suppressionRatio=" + formatRatio(
                        run.oppositeActionableWaitTicks(),
                        run.oppositeActionableWaitTicks() + run.compatibleActionableAllowedTicks()));
        System.out.println("LAO_RUN_NO_PROGRESS seed=" + run.seed()
                + " horizon=" + run.horizon()
                + " longestTicks=" + run.longestNoProgressTicks()
                + " goal=" + run.longestNoProgressGoalId());
        run.waitEpisodesList().stream()
                .sorted(Comparator.comparingInt(WaitEpisode::maxConsecutiveOpposite).reversed()
                        .thenComparing(Comparator.comparingInt(WaitEpisode::duration).reversed())
                        .thenComparingInt(WaitEpisode::startTick))
                .limit(3)
                .forEach(episode -> System.out.println(
                        "LAO_WAIT_EPISODE " + episode.describe()));
        run.contraryEvidenceList().stream()
                .sorted(contraryEvidenceComparator())
                .limit(5)
                .forEach(evidence -> System.out.println(
                        "LAO_CONTRARY " + evidence.describe()));
        printTopGoals(run, "ACTIVE_DURATION", Comparator.comparingInt(GoalSummary::activeDuration).reversed());
        printTopGoals(run, "NO_PROGRESS", Comparator.comparingInt(GoalSummary::maxNoProgress).reversed());
        printTopGoals(run, "WAIT_DURATION", Comparator.comparingInt(GoalSummary::maxWaitDuration).reversed());
        printPriceContext(run);
    }

    private void printAggregate(Aggregate aggregate) {
        System.out.println("LAO_AGGREGATE runs=" + aggregate.runs()
                + " observations=" + aggregate.observations()
                + " goals=" + aggregate.goals()
                + " completed=" + aggregate.completedGoals()
                + " aborted=" + aggregate.abortedGoals()
                + " replaced=" + aggregate.replacedGoals()
                + " activeAtEnd=" + aggregate.activeGoalsAtEnd()
                + " waitEpisodes=" + aggregate.waitEpisodes()
                + " waitTicks=" + aggregate.waitTicks()
                + " activeGoalTicks=" + aggregate.activeGoalTicks()
                + " waitShare=" + formatRatio(aggregate.waitTicks(), aggregate.activeGoalTicks())
                + " holdTicks=" + aggregate.holdTicks()
                + " allowedTicks=" + aggregate.allowedTicks()
                + " acceptedOrders=" + aggregate.acceptedOrders()
                + " fills=" + aggregate.fills()
                + " settledProgress=" + aggregate.settledProgress()
                + " potentialLockIn=" + aggregate.potentialLockInEpisodes()
                + " persistentOppositeMax=" + aggregate.maxOppositeEvaluations()
                + " consecutiveOppositeMax=" + aggregate.maxConsecutiveOpposite());
        System.out.println("LAO_AGGREGATE_WAIT_DISTRIBUTION " + distribution(aggregate.waitDurations()));
        System.out.println("LAO_AGGREGATE_WAIT_EXITS "
                + exitReasonCounts(aggregate.waitEpisodesList()));
        System.out.println("LAO_AGGREGATE_REENTRY " + reentrySummary(aggregate.waitEpisodesList()));
        System.out.println("LAO_AGGREGATE_SOURCE actions=" + actionCounts(aggregate.sourceCounts())
                + " mapping=" + aggregate.mappingSummary()
                + " suppressionRatio=" + formatRatio(
                        aggregate.oppositeActionableWaitTicks(),
                        aggregate.oppositeActionableWaitTicks()
                                + aggregate.compatibleActionableAllowedTicks()));
        System.out.println("LAO_AGGREGATE_NO_PROGRESS longestTicks="
                + aggregate.longestNoProgressTicks() + " goal=" + aggregate.longestNoProgressGoalId());
        aggregate.contraryEvidenceList().stream()
                .sorted(contraryEvidenceComparator())
                .limit(10)
                .forEach(evidence -> System.out.println(
                        "LAO_AGGREGATE_CONTRARY " + evidence.describe()));
        printPriceContext(aggregate.waitEpisodesList());
    }

    private static void printTopGoals(
            RunTrace run, String label, Comparator<GoalSummary> comparator) {
        List<GoalSummary> top = run.goalSummaries().stream()
                .sorted(comparator.thenComparing(GoalSummary::goalId))
                .limit(3)
                .toList();
        for (GoalSummary goal : top) {
            System.out.println("LAO_TOP_GOAL type=" + label + " seed=" + run.seed()
                    + " horizon=" + run.horizon() + " " + goal.describe());
        }
    }

    private static Comparator<ContraryEvidence> contraryEvidenceComparator() {
        return Comparator.comparingInt(ContraryEvidence::oppositeEvaluations).reversed()
                .thenComparing(Comparator.comparingInt(
                        ContraryEvidence::maxConsecutiveOpposite).reversed())
                .thenComparingInt(ContraryEvidence::firstOppositeTick);
    }

    private static void printPriceContext(RunTrace run) {
        printPriceContext(run.waitEpisodesList());
    }

    private static void printPriceContext(List<WaitEpisode> episodes) {
        for (int offset : new int[] {5, 10, 20, 50}) {
            List<Double> returns = episodes.stream()
                    .map(episode -> episode.priceReturn(offset))
                    .filter(Optional::isPresent)
                    .map(Optional::get)
                    .toList();
            if (!returns.isEmpty()) {
                System.out.println("LAO_PRICE_CONTEXT offset=" + offset
                        + " samples=" + returns.size()
                        + " avgReturn=" + format(returns.stream()
                                .mapToDouble(Double::doubleValue).average().orElse(0.0))
                        + " p50Return=" + format(percentileDouble(returns, 0.50))
                        + " minReturn=" + format(returns.stream()
                                .mapToDouble(Double::doubleValue).min().orElse(0.0))
                        + " maxReturn=" + format(returns.stream()
                                .mapToDouble(Double::doubleValue).max().orElse(0.0)));
            }
        }
    }

    private static String reentrySummary(List<WaitEpisode> episodes) {
        long[] counts = new long[5];
        long exitedToAllowed = 0;
        for (WaitEpisode episode : episodes) {
            if (episode.reentryDelay().present()) {
                exitedToAllowed++;
                int delay = episode.reentryDelay().value();
                if (delay <= 1) counts[0]++;
                if (delay <= 3) counts[1]++;
                if (delay <= 5) counts[2]++;
                if (delay <= 10) counts[3]++;
                if (delay <= 20) counts[4]++;
            }
        }
        return "episodes=" + episodes.size()
                + " reentered=" + exitedToAllowed
                + " <=1=" + counts[0]
                + " <=3=" + counts[1]
                + " <=5=" + counts[2]
                + " <=10=" + counts[3]
                + " <=20=" + counts[4]
                + " <=20Pct=" + formatRatio(counts[4], episodes.size());
    }

    private static String exitReasonCounts(List<WaitEpisode> episodes) {
        Map<String, Long> counts = episodes.stream().collect(Collectors.groupingBy(
                WaitEpisode::exitReason, LinkedHashMap::new, Collectors.counting()));
        return counts.toString();
    }

    private static String distribution(List<Integer> values) {
        if (values.isEmpty()) {
            return "count=0 p50=NA p75=NA p95=NA p99=NA max=NA avg=NA";
        }
        return "count=" + values.size()
                + " p50=" + percentileInt(values, 0.50)
                + " p75=" + percentileInt(values, 0.75)
                + " p95=" + percentileInt(values, 0.95)
                + " p99=" + percentileInt(values, 0.99)
                + " max=" + values.stream().mapToInt(Integer::intValue).max().orElse(0)
                + " avg=" + format(values.stream().mapToInt(Integer::intValue)
                        .average().orElse(0.0));
    }

    private static String actionCounts(Map<BotDecision.Action, Long> counts) {
        return "BUY=" + counts.getOrDefault(BotDecision.Action.BUY, 0L)
                + ",SELL=" + counts.getOrDefault(BotDecision.Action.SELL, 0L)
                + ",HOLD=" + counts.getOrDefault(BotDecision.Action.HOLD, 0L);
    }

    private static String formatRatio(long numerator, long denominator) {
        if (denominator <= 0) return "0.0000";
        return format((double) numerator / denominator);
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.6f", value);
    }

    private static int percentileInt(List<Integer> values, double quantile) {
        List<Integer> sorted = values.stream().sorted().toList();
        int index = (int) Math.ceil(quantile * sorted.size()) - 1;
        return sorted.get(Math.max(0, Math.min(sorted.size() - 1, index)));
    }

    private static double percentileDouble(List<Double> values, double quantile) {
        List<Double> sorted = values.stream().sorted().toList();
        int index = (int) Math.ceil(quantile * sorted.size()) - 1;
        return sorted.get(Math.max(0, Math.min(sorted.size() - 1, index)));
    }

    private static boolean isOpposite(AgentGoal goal, TacticalAssessment tactical) {
        if (goal == null || goal.state() != GoalState.ACTIVE
                || tactical == null || !tactical.actionable()) return false;
        return (goal.goalType() == GoalType.BUILD_POSITION
                && tactical.sourceAction() == TacticalAction.SELL
                && tactical.bearish())
                || (goal.goalType() == GoalType.REDUCE_POSITION
                && tactical.sourceAction() == TacticalAction.BUY
                && tactical.bullish());
    }

    private static boolean isCompatible(AgentGoal goal, TacticalAssessment tactical) {
        if (goal == null || goal.state() != GoalState.ACTIVE
                || tactical == null || !tactical.actionable()) return false;
        return (goal.goalType() == GoalType.BUILD_POSITION && tactical.bullish())
                || (goal.goalType() == GoalType.REDUCE_POSITION && tactical.bearish());
    }

    private static ExecutionProposal proposal(TickObservation observation) {
        LaoWangRuntimeSupport.DecisionTrace trace = observation.decisionTrace();
        return trace != null && trace.tick() == observation.tick() ? trace.proposal() : null;
    }

    private static ExecutionProposal.Disposition disposition(TickObservation observation) {
        ExecutionProposal proposal = proposal(observation);
        return proposal == null ? null : proposal.disposition();
    }

    private static AgentGoal decisionGoal(TickObservation observation) {
        LaoWangRuntimeSupport.DecisionTrace trace = observation.decisionTrace();
        return trace != null && trace.tick() == observation.tick()
                ? trace.goal() : observation.goalAfter();
    }

    private final class TraceCollector {
        private final long seed;
        private final int horizon;
        private final StockMarketModel model;
        private final LaoWangRuntime runtime;
        private final RetailInvestorAI owner;
        private final int initialMarketInventory;
        private final List<TickObservation> observations = new ArrayList<>();
        private final Set<String> seenTransactionIds = new HashSet<>();
        private long previousAcceptedExecutions;
        private long previousActorFills;
        private long actorFillsSoFar;
        private int actorVolumeSoFar;

        private TraceCollector(long seed, int horizon, StockMarketModel model,
                LaoWangRuntime runtime) {
            this.seed = seed;
            this.horizon = horizon;
            this.model = Objects.requireNonNull(model, "model");
            this.runtime = Objects.requireNonNull(runtime, "runtime");
            this.owner = runtime.owner();
            this.initialMarketInventory = model.calculateMarketInventory();
        }

        private void capture() {
            int tick = model.getTimeStep();
            LaoWangRuntimeSupport.Snapshot diagnostics = runtime.diagnosticsSnapshot();
            LaoWangRuntimeSupport.DecisionTrace decisionTrace = diagnostics.lastDecision();
            BotDecision sourceDecision = runtime.tacticalPolicy().decisionFor(tick);
            TacticalAssessment tactical = tacticalAdapter(sourceDecision, tick);
            AccountSnapshot account = owner.getAccount().snapshot();
            for (Transaction transaction : model.getTransactionHistory()) {
                if (transaction == null || transaction.getId() == null
                        || !seenTransactionIds.add(transaction.getId())) continue;
                if (isActorTransaction(transaction, owner)) {
                    actorFillsSoFar++;
                    actorVolumeSoFar += transaction.getVolume();
                }
            }
            long actorFills = actorFillsSoFar;
            int actorVolume = actorVolumeSoFar;
            long acceptedExecutions = diagnostics.acceptedExecutions();
            long acceptedExecutionsDelta = Math.max(
                    0L, acceptedExecutions - previousAcceptedExecutions);
            long actorFillsDelta = Math.max(0L, actorFills - previousActorFills);
            int openOrders = countOpenOrders();
            observations.add(new TickObservation(
                    tick,
                    model.getStock().getPrice(),
                    sourceDecision,
                    tactical,
                    decisionTrace,
                    runtime.runtime().currentGoal().orElse(null),
                    runtime.runtime().lastProgress().orElse(null),
                    account,
                    diagnostics.lastAccountObservation() != null
                            && diagnostics.lastAccountObservation().tick() == tick
                            ? diagnostics.lastAccountObservation().account() : account,
                    model.getTransactionHistory().size(),
                    actorFills,
                    actorVolume,
                    openOrders,
                    acceptedExecutions,
                    acceptedExecutionsDelta,
                    diagnostics.rejectedExecutions(),
                    actorFillsDelta,
                    model.calculateMarketInventory()));
            previousAcceptedExecutions = acceptedExecutions;
            previousActorFills = actorFills;
        }

        private boolean isActorTransaction(Transaction transaction, RetailInvestorAI actor) {
            return transaction.getBuyer() == actor || transaction.getSeller() == actor
                    || actor.getDisplayName().equals(transaction.getBuyerName())
                    || actor.getDisplayName().equals(transaction.getSellerName());
        }

        private TacticalAssessment tacticalAdapter(BotDecision sourceDecision, int tick) {
            return LaoWangGoalDirectionReviewTest.this.tacticalAdapter
                    .assess(sourceDecision, tick);
        }

        private int countOpenOrders() {
            return (int) java.util.stream.Stream.concat(
                            model.getOrderBook().getBuyOrders().stream(),
                            model.getOrderBook().getSellOrders().stream())
                    .filter(order -> order.getTrader() == owner)
                    .count();
        }

        private RunTrace finish() {
            return RunTrace.build(seed, horizon, model, owner, initialMarketInventory,
                    observations);
        }
    }

    private record TickObservation(
            int tick,
            double price,
            BotDecision sourceDecision,
            TacticalAssessment tactical,
            LaoWangRuntimeSupport.DecisionTrace decisionTrace,
            AgentGoal goalAfter,
            GoalProgress progress,
            AccountSnapshot account,
            AccountSnapshot settlementAccount,
            int transactionCount,
            long actorFills,
            int actorVolume,
            int openOrders,
            long acceptedExecutions,
            long acceptedExecutionsDelta,
            long rejectedExecutions,
            long actorFillsDelta,
            int marketInventory) {
        private TickObservation {
            if (tick < 1) throw new IllegalArgumentException("tick must be positive");
            if (!Double.isFinite(price) || price <= 0.0) {
                throw new IllegalArgumentException("price must be finite and positive");
            }
        }
    }

    private record WaitEpisode(
            String runId,
            String goalId,
            GoalType goalType,
            int startTick,
            int endTick,
            int duration,
            TacticalAction oppositeAction,
            double firstConfidence,
            double lastConfidence,
            double minConfidence,
            double maxConfidence,
            double averageConfidence,
            String sourceReason,
            double startPrice,
            double endPrice,
            String startMarketState,
            String endMarketState,
            int oppositeEvaluationCount,
            int maxConsecutiveOpposite,
            long progressAtStart,
            long progressAtEnd,
            String exitReason,
            OptionalIntValue reentryDelay,
            boolean potentialLockIn,
            Map<Integer, Double> priceReturns) {

        private Optional<Double> priceReturn(int offset) {
            return priceReturns.containsKey(offset)
                    ? Optional.of(priceReturns.get(offset)) : Optional.empty();
        }

        private String describe() {
            return "run=" + runId
                    + " goal=" + goalId
                    + " type=" + goalType
                    + " start=" + startTick
                    + " end=" + endTick
                    + " duration=" + duration
                    + " opposite=" + oppositeAction
                    + " confidence=" + format(firstConfidence) + "->" + format(lastConfidence)
                    + " range=" + format(minConfidence) + ".." + format(maxConfidence)
                    + " oppositeEvaluations=" + oppositeEvaluationCount
                    + " maxConsecutiveOpposite=" + maxConsecutiveOpposite
                    + " reason=" + sourceReason
                    + " price=" + format(startPrice) + "->" + format(endPrice)
                    + " progress=" + progressAtStart + "->" + progressAtEnd
                    + " exit=" + exitReason
                    + " reentry=" + (reentryDelay.present() ? reentryDelay.value() : "NONE")
                    + " potentialLockIn=" + potentialLockIn
                    + " marketStart=" + startMarketState
                    + " marketEnd=" + endMarketState;
        }
    }

    private record OptionalIntValue(boolean present, int value) {
        private static OptionalIntValue empty() { return new OptionalIntValue(false, -1); }
        private static OptionalIntValue of(int value) { return new OptionalIntValue(true, value); }
    }

    private record GoalSummary(
            String goalId,
            GoalType goalType,
            int activationTick,
            int baselineSettledShares,
            int targetDeltaShares,
            long targetSettledShares,
            int endTick,
            GoalState endingState,
            OptionalIntValue completionTick,
            OptionalIntValue abortTick,
            OptionalIntValue replacementTick,
            int activeDuration,
            int maxNoProgress,
            int waitTicks,
            int holdTicks,
            int gateBlockedTicks,
            int allowedTicks,
            long acceptedOrders,
            long fills,
            long settledProgress,
            long settledDelta,
            String causeBreakdown) {
        private int maxWaitDuration() { return waitTicks; }

        private String describe() {
            return "goal=" + goalId
                    + " goalType=" + goalType
                    + " activation=" + activationTick
                    + " baselineSettledShares=" + baselineSettledShares
                    + " targetDelta=" + targetDeltaShares
                    + " targetSettledShares=" + targetSettledShares
                    + " end=" + endTick
                    + " endingState=" + endingState
                    + " completed=" + optional(completionTick)
                    + " aborted=" + optional(abortTick)
                    + " replaced=" + optional(replacementTick)
                    + " activeDuration=" + activeDuration
                    + " maxNoProgress=" + maxNoProgress
                    + " waitTicks=" + waitTicks
                    + " holdTicks=" + holdTicks
                    + " gateBlockedTicks=" + gateBlockedTicks
                    + " allowedTicks=" + allowedTicks
                    + " acceptedOrders=" + acceptedOrders
                    + " fills=" + fills
                    + " settledProgress=" + settledProgress
                    + " settledDelta=" + settledDelta
                    + " causes=" + causeBreakdown;
        }

        private static String optional(OptionalIntValue value) {
            return value.present() ? Integer.toString(value.value()) : "NONE";
        }
    }

    /**
     * Analysis-only evidence over the lifetime of one Goal. A WAIT episode is
     * intentionally not used as the unit here because source HOLD decisions
     * can fragment a long-lived contrary-direction window into many one-tick
     * WAIT episodes.
     */
    private record ContraryEvidence(
            String runId,
            String goalId,
            GoalType goalType,
            int firstOppositeTick,
            int lastOppositeTick,
            int oppositeEvaluations,
            int maxConsecutiveOpposite,
            double firstConfidence,
            double lastConfidence,
            double minConfidence,
            double maxConfidence,
            double averageConfidence,
            int compatibleAllowedAfterFirstOpposite,
            long progressAtFirstOpposite,
            long progressAtLastOpposite,
            int endingTick,
            GoalState endingState,
            int noProgressAfterFirstOpposite,
            boolean potentialLockIn) {

        private String describe() {
            return "run=" + runId
                    + " goal=" + goalId
                    + " type=" + goalType
                    + " first=" + firstOppositeTick
                    + " last=" + lastOppositeTick
                    + " oppositeEvaluations=" + oppositeEvaluations
                    + " maxConsecutiveOpposite=" + maxConsecutiveOpposite
                    + " confidence=" + format(firstConfidence) + "->" + format(lastConfidence)
                    + " range=" + format(minConfidence) + ".." + format(maxConfidence)
                    + " average=" + format(averageConfidence)
                    + " compatibleAllowedAfterFirst=" + compatibleAllowedAfterFirstOpposite
                    + " progress=" + progressAtFirstOpposite + "->" + progressAtLastOpposite
                    + " ending=" + endingTick + "/" + endingState
                    + " noProgressAfterFirst=" + noProgressAfterFirstOpposite
                    + " potentialLockIn=" + potentialLockIn;
        }
    }

    private record RunTrace(
            long seed,
            int horizon,
            String actorId,
            String legacyTraderId,
            String personality,
            RetailInvestorAI owner,
            RetailInvestorAI actorDelegate,
            StockMainAction.model.core.OrderBook orderBook,
            int initialMarketInventory,
            List<TickObservation> observations,
            List<AgentGoal> goals,
            List<GoalSummary> goalSummaries,
            List<WaitEpisode> waitEpisodesList,
            Map<BotDecision.Action, Long> sourceCounts,
            long sourceEvaluations,
            long duplicateSourceEvaluations,
            long completedGoals,
            long abortedGoals,
            long replacedGoals,
            long activeGoalsAtEnd,
            long waitTicks,
            long activeGoalTicks,
            long holdTicks,
            long allowedTicks,
            long acceptedOrders,
            long fills,
            long settledProgress,
            long oppositeActionableWaitTicks,
            long compatibleActionableAllowedTicks,
            long potentialLockInEpisodes,
            List<ContraryEvidence> contraryEvidenceList,
            int maxOppositeEvaluations,
            int maxConsecutiveOpposite,
            int longestNoProgressTicks,
            String longestNoProgressGoalId,
            String mappingSummary) {

        private static RunTrace build(long seed, int horizon, StockMarketModel model,
                RetailInvestorAI owner, int initialMarketInventory,
                List<TickObservation> observations) {
            LaoWangRuntime runtime = model.getLaoWangRuntime();
            List<AgentGoal> history = runtime.runtime().goalHistory();
            Map<String, List<AgentGoal>> historyById = history.stream()
                    .collect(Collectors.groupingBy(AgentGoal::goalId,
                            LinkedHashMap::new, Collectors.toList()));
            List<WaitEpisode> waitEpisodes = buildWaitEpisodes(
                    seed + "@" + horizon, observations, historyById);
            List<GoalSummary> summaries = buildGoalSummaries(
                    historyById, observations, waitEpisodes, horizon);
            List<ContraryEvidence> contraryEvidence = buildContraryEvidence(
                    seed + "@" + horizon, historyById, observations, summaries);
            Map<BotDecision.Action, Long> sourceCounts = observations.stream()
                    .filter(observation -> observation.sourceDecision() != null)
                    .collect(Collectors.groupingBy(
                            observation -> observation.sourceDecision().action(),
                            () -> new EnumMap<>(BotDecision.Action.class), Collectors.counting()));
            long activeGoalTicks = observations.stream()
                    .filter(observation -> {
                        AgentGoal goal = decisionGoal(observation);
                        return goal != null && goal.state() == GoalState.ACTIVE;
                    }).count();
            long waitTicks = waitEpisodes.stream().mapToLong(WaitEpisode::duration).sum();
            long holdTicks = observations.stream()
                    .filter(observation -> disposition(observation) == ExecutionProposal.Disposition.HOLD)
                    .count();
            long allowedTicks = observations.stream()
                    .filter(observation -> disposition(observation) == ExecutionProposal.Disposition.ALLOWED)
                    .count();
            long acceptedOrders = observations.isEmpty() ? 0
                    : observations.get(observations.size() - 1).acceptedExecutions();
            long fills = observations.isEmpty() ? 0
                    : observations.get(observations.size() - 1).actorFills();
            long settledProgress = summaries.stream().mapToLong(GoalSummary::settledProgress).sum();
            long oppositeWait = observations.stream()
                    .filter(observation -> isOpposite(decisionGoal(observation), observation.tactical())
                            && disposition(observation) == ExecutionProposal.Disposition.WAIT)
                    .count();
            long compatibleAllowed = observations.stream()
                    .filter(observation -> isCompatible(decisionGoal(observation), observation.tactical())
                            && disposition(observation) == ExecutionProposal.Disposition.ALLOWED)
                    .count();
            long potentialLockIn = contraryEvidence.stream()
                    .filter(ContraryEvidence::potentialLockIn).count();
            int maxOppositeEvaluations = contraryEvidence.stream()
                    .mapToInt(ContraryEvidence::oppositeEvaluations).max().orElse(0);
            int maxConsecutiveOpposite = contraryEvidence.stream()
                    .mapToInt(ContraryEvidence::maxConsecutiveOpposite).max().orElse(0);
            GoalSummary longest = summaries.stream()
                    .max(Comparator.comparingInt(GoalSummary::maxNoProgress))
                    .orElse(null);
            String mapping = "compatibleAllowed=" + compatibleAllowed
                    + ",oppositeWait=" + oppositeWait
                    + ",other=" + Math.max(0, observations.size() - compatibleAllowed - oppositeWait);
            return new RunTrace(
                    seed, horizon, "actor.lao_wang", "RetailInvestor3", "CONTRARIAN",
                    owner, model.getRetailInvestors().get(LAO_INDEX), model.getOrderBook(),
                    initialMarketInventory,
                    List.copyOf(observations), uniqueGoals(historyById), summaries, waitEpisodes,
                    sourceCounts,
                    runtime.tacticalPolicy().sourceEvaluationCount(),
                    runtime.tacticalPolicy().duplicateSourceEvaluationCount(),
                    summaries.stream().filter(summary -> summary.endingState() == GoalState.COMPLETED).count(),
                    summaries.stream().filter(summary -> summary.endingState() == GoalState.ABORTED).count(),
                    summaries.stream().filter(summary -> summary.replacementTick().present()).count(),
                    observations.isEmpty() ? 0 : (isActive(observations.get(observations.size() - 1)) ? 1 : 0),
                    waitTicks, activeGoalTicks, holdTicks, allowedTicks, acceptedOrders, fills,
                    settledProgress, oppositeWait, compatibleAllowed, potentialLockIn,
                    contraryEvidence, maxOppositeEvaluations, maxConsecutiveOpposite,
                    longest == null ? 0 : longest.maxNoProgress(),
                    longest == null ? "NONE" : longest.goalId(), mapping);
        }

        private static List<AgentGoal> uniqueGoals(Map<String, List<AgentGoal>> historyById) {
            return historyById.values().stream()
                    .map(states -> states.get(states.size() - 1))
                    .toList();
        }

        private static boolean isActive(TickObservation observation) {
            AgentGoal goal = decisionGoal(observation);
            return goal != null && (goal.state() == GoalState.ACTIVE
                    || goal.state() == GoalState.PAUSED);
        }

        private String fingerprint() {
            StringBuilder value = new StringBuilder();
            for (TickObservation observation : observations) {
                value.append(observation.tick()).append('|')
                        .append(Double.doubleToLongBits(observation.price())).append('|')
                        .append(observation.sourceDecision()).append('|')
                        .append(observation.tactical()).append('|')
                        .append(disposition(observation)).append('|')
                        .append(observation.decisionTrace() == null ? "NONE"
                                : observation.decisionTrace().proposal().reasonCode()).append('|')
                        .append(observation.goalAfter()).append('|')
                        .append(observation.progress()).append('|')
                        .append(observation.account()).append('|')
                        .append(observation.settlementAccount()).append('|')
                        .append(observation.transactionCount()).append('|')
                        .append(observation.actorFills()).append('|')
                        .append(observation.acceptedExecutionsDelta()).append('|')
                        .append(observation.actorFillsDelta()).append('|')
                        .append(observation.openOrders()).append('\n');
            }
            return value.toString();
        }

        private int waitEpisodes() {
            return waitEpisodesList.size();
        }

        private List<Integer> waitDurations() {
            return waitEpisodesList.stream().map(WaitEpisode::duration).toList();
        }

    }

    private record Aggregate(
            int runs,
            long observations,
            long goals,
            long completedGoals,
            long abortedGoals,
            long replacedGoals,
            long activeGoalsAtEnd,
            long waitEpisodes,
            long waitTicks,
            long activeGoalTicks,
            long holdTicks,
            long allowedTicks,
            long acceptedOrders,
            long fills,
            long settledProgress,
            long potentialLockInEpisodes,
            List<ContraryEvidence> contraryEvidenceList,
            int maxOppositeEvaluations,
            int maxConsecutiveOpposite,
            List<Integer> waitDurations,
            List<WaitEpisode> waitEpisodesList,
            Map<BotDecision.Action, Long> sourceCounts,
            long sourceEvaluations,
            long oppositeActionableWaitTicks,
            long compatibleActionableAllowedTicks,
            String mappingSummary,
            int longestNoProgressTicks,
            String longestNoProgressGoalId) {
        private static Aggregate from(List<RunTrace> runs) {
            Map<BotDecision.Action, Long> sourceCounts = new EnumMap<>(BotDecision.Action.class);
            runs.forEach(run -> run.sourceCounts().forEach((action, count) ->
                    sourceCounts.merge(action, count, Long::sum)));
            List<WaitEpisode> episodes = runs.stream()
                    .flatMap(run -> run.waitEpisodesList().stream()).toList();
            List<ContraryEvidence> contraryEvidence = runs.stream()
                    .flatMap(run -> run.contraryEvidenceList().stream()).toList();
            RunTrace longest = runs.stream()
                    .max(Comparator.comparingInt(RunTrace::longestNoProgressTicks))
                    .orElseThrow();
            long opposite = runs.stream().mapToLong(RunTrace::oppositeActionableWaitTicks).sum();
            long compatible = runs.stream().mapToLong(RunTrace::compatibleActionableAllowedTicks).sum();
            return new Aggregate(
                    runs.size(),
                    runs.stream().mapToLong(run -> run.observations().size()).sum(),
                    runs.stream().mapToLong(run -> run.goals().size()).sum(),
                    runs.stream().mapToLong(RunTrace::completedGoals).sum(),
                    runs.stream().mapToLong(RunTrace::abortedGoals).sum(),
                    runs.stream().mapToLong(RunTrace::replacedGoals).sum(),
                    runs.stream().mapToLong(RunTrace::activeGoalsAtEnd).sum(),
                    episodes.size(), episodes.stream().mapToLong(WaitEpisode::duration).sum(),
                    runs.stream().mapToLong(RunTrace::activeGoalTicks).sum(),
                    runs.stream().mapToLong(RunTrace::holdTicks).sum(),
                    runs.stream().mapToLong(RunTrace::allowedTicks).sum(),
                    runs.stream().mapToLong(RunTrace::acceptedOrders).sum(),
                    runs.stream().mapToLong(RunTrace::fills).sum(),
                    runs.stream().mapToLong(RunTrace::settledProgress).sum(),
                    contraryEvidence.stream().filter(ContraryEvidence::potentialLockIn).count(),
                    contraryEvidence,
                    contraryEvidence.stream().mapToInt(ContraryEvidence::oppositeEvaluations)
                            .max().orElse(0),
                    contraryEvidence.stream().mapToInt(ContraryEvidence::maxConsecutiveOpposite)
                            .max().orElse(0),
                    episodes.stream().map(WaitEpisode::duration).toList(), episodes,
                    sourceCounts, runs.stream().mapToLong(RunTrace::sourceEvaluations).sum(),
                    opposite, compatible,
                    "compatibleAllowed=" + compatible + ",oppositeWait=" + opposite
                            + ",other=" + Math.max(0L, runs.stream()
                                    .mapToLong(run -> run.observations().size()).sum()
                                    - compatible - opposite),
                    longest.longestNoProgressTicks(), longest.longestNoProgressGoalId());
        }
    }

    private static List<WaitEpisode> buildWaitEpisodes(
            String runId, List<TickObservation> observations,
            Map<String, List<AgentGoal>> historyById) {
        List<WaitEpisode> episodes = new ArrayList<>();
        int index = 0;
        while (index < observations.size()) {
            if (!isWaitObservation(observations.get(index))) {
                index++;
                continue;
            }
            int end = index;
            String goalId = decisionGoal(observations.get(index)).goalId();
            while (end + 1 < observations.size()
                    && observations.get(end + 1).tick() == observations.get(end).tick() + 1
                    && isWaitObservation(observations.get(end + 1))
                    && goalId.equals(decisionGoal(observations.get(end + 1)).goalId())) {
                end++;
            }
            episodes.add(createWaitEpisode(
                    runId, observations, index, end, historyById));
            index = end + 1;
        }
        return List.copyOf(episodes);
    }

    private static List<ContraryEvidence> buildContraryEvidence(
            String runId,
            Map<String, List<AgentGoal>> historyById,
            List<TickObservation> observations,
            List<GoalSummary> summaries) {
        Map<String, GoalSummary> summaryById = summaries.stream()
                .collect(Collectors.toMap(GoalSummary::goalId, Function.identity()));
        List<ContraryEvidence> evidence = new ArrayList<>();
        for (Map.Entry<String, List<AgentGoal>> entry : historyById.entrySet()) {
            List<TickObservation> goalObservations = observations.stream()
                    .filter(observation -> {
                        AgentGoal goal = decisionGoal(observation);
                        return goal != null && entry.getKey().equals(goal.goalId());
                    })
                    .toList();
            List<TickObservation> opposite = goalObservations.stream()
                    .filter(observation -> isOpposite(
                            decisionGoal(observation), observation.tactical()))
                    .toList();
            if (opposite.isEmpty()) continue;

            TickObservation first = opposite.get(0);
            TickObservation last = opposite.get(opposite.size() - 1);
            int firstIndex = goalObservations.indexOf(first);
            List<TickObservation> afterFirst = goalObservations.subList(firstIndex,
                    goalObservations.size());
            int maxConsecutive = maxConsecutiveOpposite(goalObservations);
            int compatibleAfterFirst = (int) afterFirst.stream()
                    .filter(observation -> isCompatible(
                            decisionGoal(observation), observation.tactical())
                            && disposition(observation) == ExecutionProposal.Disposition.ALLOWED)
                    .count();
            long progressAtFirst = progressShares(first.progress());
            long progressAtLast = progressShares(last.progress());
            int noProgressAfterFirst = noProgressDuration(afterFirst);
            GoalSummary summary = summaryById.get(entry.getKey());
            AgentGoal ending = entry.getValue().get(entry.getValue().size() - 1);
            int endingTick = ending.isTerminal() ? ending.updatedTick()
                    : observations.isEmpty() ? ending.updatedTick()
                    : observations.get(observations.size() - 1).tick();
            boolean activeAtEnd = ending.state() == GoalState.ACTIVE
                    || ending.state() == GoalState.PAUSED;
            boolean potentialLockIn = opposite.size() >= DIAGNOSTIC_OPPOSITE_THRESHOLD
                    && activeAtEnd
                    && compatibleAfterFirst == 0
                    && noProgressAfterFirst >= DIAGNOSTIC_OPPOSITE_THRESHOLD
                    && summary != null;
            List<Double> confidences = opposite.stream()
                    .map(observation -> observation.tactical().confidence()).toList();
            evidence.add(new ContraryEvidence(
                    runId, entry.getKey(), decisionGoal(first).goalType(), first.tick(), last.tick(),
                    opposite.size(), maxConsecutive,
                    confidences.get(0), confidences.get(confidences.size() - 1),
                    confidences.stream().mapToDouble(Double::doubleValue).min().orElse(0.0),
                    confidences.stream().mapToDouble(Double::doubleValue).max().orElse(0.0),
                    confidences.stream().mapToDouble(Double::doubleValue).average().orElse(0.0),
                    compatibleAfterFirst, progressAtFirst, progressAtLast, endingTick,
                    ending.state(), noProgressAfterFirst, potentialLockIn));
        }
        return List.copyOf(evidence);
    }

    private static int maxConsecutiveOpposite(List<TickObservation> observations) {
        int current = 0;
        int max = 0;
        for (TickObservation observation : observations) {
            if (isOpposite(decisionGoal(observation), observation.tactical())) {
                current++;
                max = Math.max(max, current);
            } else {
                current = 0;
            }
        }
        return max;
    }

    private static long progressShares(GoalProgress progress) {
        return progress == null ? 0L : progress.progressShares();
    }

    private static boolean isWaitObservation(TickObservation observation) {
        ExecutionProposal proposal = proposal(observation);
        AgentGoal goal = decisionGoal(observation);
        return proposal != null && proposal.disposition() == ExecutionProposal.Disposition.WAIT
                && isOpposite(goal, observation.tactical());
    }

    private static WaitEpisode createWaitEpisode(
            String runId, List<TickObservation> observations, int start, int end,
            Map<String, List<AgentGoal>> historyById) {
        TickObservation first = observations.get(start);
        TickObservation last = observations.get(end);
        AgentGoal goal = decisionGoal(first);
        List<TickObservation> episodeObservations = observations.subList(start, end + 1);
        List<Double> confidences = episodeObservations.stream()
                .map(observation -> observation.tactical().confidence()).toList();
        List<TickObservation> oppositeTrace = new ArrayList<>();
        int consecutive = 0;
        int maxConsecutive = 0;
        for (int index = start; index < observations.size(); index++) {
            TickObservation observation = observations.get(index);
            AgentGoal observedGoal = decisionGoal(observation);
            if (observedGoal == null || !goal.goalId().equals(observedGoal.goalId())
                    || observedGoal.state() != GoalState.ACTIVE
                    || !isOpposite(observedGoal, observation.tactical())) break;
            oppositeTrace.add(observation);
            consecutive++;
            maxConsecutive = Math.max(maxConsecutive, consecutive);
        }
        String exitReason = exitReason(observations, start, end, goal, historyById);
        OptionalIntValue reentry = findReentry(observations, start, end, goal);
        long startProgress = first.progress() == null ? 0 : first.progress().progressShares();
        long endProgress = last.progress() == null ? startProgress
                : last.progress().progressShares();
        Map<Integer, Double> priceReturns = new LinkedHashMap<>();
        for (int offset : new int[] {5, 10, 20, 50}) {
            int target = start + offset;
            if (target < observations.size()) {
                double startPrice = first.price();
                priceReturns.put(offset,
                        (observations.get(target).price() - startPrice) / startPrice);
            }
        }
        boolean potentialLockIn = maxConsecutive >= DIAGNOSTIC_OPPOSITE_THRESHOLD
                && startProgress == endProgress
                && (reentry.present() ? reentry.value() > 20 : true)
                && !"GOAL_COMPLETED".equals(exitReason)
                && !"GOAL_REPLACED".equals(exitReason);
        String reason = first.tactical().sourceReason();
        return new WaitEpisode(
                runId, goal.goalId(), goal.goalType(), first.tick(), last.tick(),
                last.tick() - first.tick() + 1, first.tactical().sourceAction(),
                confidences.get(0), confidences.get(confidences.size() - 1),
                confidences.stream().mapToDouble(Double::doubleValue).min().orElse(0.0),
                confidences.stream().mapToDouble(Double::doubleValue).max().orElse(0.0),
                confidences.stream().mapToDouble(Double::doubleValue).average().orElse(0.0),
                reason, first.price(), last.price(), marketState(first), marketState(last),
                oppositeTrace.size(), maxConsecutive, startProgress, endProgress,
                exitReason, reentry, potentialLockIn, priceReturns);
    }

    private static String exitReason(List<TickObservation> observations, int start, int end,
            AgentGoal goal, Map<String, List<AgentGoal>> historyById) {
        TickObservation last = observations.get(end);
        if (last.goalAfter() != null && last.goalAfter().goalId().equals(goal.goalId())
                && last.goalAfter().state() == GoalState.COMPLETED) return "GOAL_COMPLETED";
        if (last.goalAfter() != null && last.goalAfter().goalId().equals(goal.goalId())
                && (last.goalAfter().state() == GoalState.ABORTED
                || last.goalAfter().state() == GoalState.FAILED)) return "GOAL_ABORTED";
        if (end + 1 >= observations.size()) return "END_OF_RUN";
        TickObservation next = observations.get(end + 1);
        AgentGoal nextGoal = decisionGoal(next);
        if (nextGoal == null || !goal.goalId().equals(nextGoal.goalId())) {
            AgentGoal finalState = finalGoalState(historyById.get(goal.goalId()));
            if (finalState != null && finalState.state() == GoalState.COMPLETED) {
                return "GOAL_COMPLETED";
            }
            if (finalState != null && finalState.state() == GoalState.ABORTED) {
                return hasReplacementAt(goal.goalId(), finalState.updatedTick(), historyById)
                        ? "GOAL_REPLACED" : "GOAL_ABORTED";
            }
            return "GOAL_ABORTED";
        }
        ExecutionProposal nextProposal = proposal(next);
        if (nextProposal != null && nextProposal.disposition() == ExecutionProposal.Disposition.ALLOWED) {
            return "TACTICAL_BECAME_COMPATIBLE";
        }
        if (nextProposal != null && (nextProposal.disposition()
                == ExecutionProposal.Disposition.RISK_OVERRIDE
                || "INVALID_MARKET".equals(nextProposal.reasonCode()))) {
            return "RISK_STATE";
        }
        if (nextProposal == null
                || "EXECUTION_GATE_CLOSED".equals(nextProposal.reasonCode())
                || "NO_EXECUTABLE_QUANTITY".equals(nextProposal.reasonCode())) {
            return "RESOURCE_BLOCKED";
        }
        return "OTHER";
    }

    private static boolean hasReplacementAt(
            String goalId, int abortTick, Map<String, List<AgentGoal>> historyById) {
        return historyById.entrySet().stream()
                .filter(entry -> !goalId.equals(entry.getKey()))
                .flatMap(entry -> entry.getValue().stream())
                .anyMatch(goal -> goal.createdTick() == abortTick);
    }

    private static AgentGoal finalGoalState(List<AgentGoal> states) {
        return states == null || states.isEmpty() ? null : states.get(states.size() - 1);
    }

    private static OptionalIntValue findReentry(
            List<TickObservation> observations, int start, int end, AgentGoal goal) {
        for (int index = end + 1; index < observations.size(); index++) {
            TickObservation observation = observations.get(index);
            AgentGoal observedGoal = decisionGoal(observation);
            if (observedGoal == null || !goal.goalId().equals(observedGoal.goalId())) return OptionalIntValue.empty();
            ExecutionProposal proposal = proposal(observation);
            if (proposal != null && proposal.disposition() == ExecutionProposal.Disposition.ALLOWED) {
                return OptionalIntValue.of(observation.tick() - observations.get(start).tick());
            }
            if (observedGoal.isTerminal()) return OptionalIntValue.empty();
        }
        return OptionalIntValue.empty();
    }

    private static List<GoalSummary> buildGoalSummaries(
            Map<String, List<AgentGoal>> historyById,
            List<TickObservation> observations,
            List<WaitEpisode> waitEpisodes,
            int horizon) {
        List<GoalSummary> summaries = new ArrayList<>();
        for (Map.Entry<String, List<AgentGoal>> entry : historyById.entrySet()) {
            List<AgentGoal> states = entry.getValue();
            AgentGoal active = states.stream()
                    .filter(goal -> goal.state() != GoalState.CREATED)
                    .findFirst().orElse(states.get(0));
            AgentGoal terminal = states.get(states.size() - 1);
            int activation = active.activatedTick() >= 0 ? active.activatedTick() : active.createdTick();
            int endTick = terminal.isTerminal() ? terminal.updatedTick() : horizon;
            List<TickObservation> goalObservations = observations.stream()
                    .filter(observation -> {
                        AgentGoal goal = decisionGoal(observation);
                        return goal != null && entry.getKey().equals(goal.goalId());
                    }).toList();
            List<WaitEpisode> goalWaits = waitEpisodes.stream()
                    .filter(episode -> entry.getKey().equals(episode.goalId())).toList();
            int activeDuration = Math.max(0, endTick - activation + 1);
            int maxNoProgress = noProgressDuration(goalObservations);
            int holdTicks = (int) goalObservations.stream()
                    .filter(observation -> disposition(observation) == ExecutionProposal.Disposition.HOLD)
                    .count();
            int gateBlockedTicks = (int) goalObservations.stream()
                    .filter(observation -> proposal(observation) == null)
                    .count();
            int allowedTicks = (int) goalObservations.stream()
                    .filter(observation -> disposition(observation) == ExecutionProposal.Disposition.ALLOWED)
                    .count();
            long acceptedOrders = goalObservations.stream()
                    .mapToLong(TickObservation::acceptedExecutionsDelta).sum();
            long fills = goalObservations.stream()
                    .mapToLong(TickObservation::actorFillsDelta).sum();
            long settledProgress = goalObservations.stream()
                    .map(TickObservation::progress)
                    .filter(Objects::nonNull)
                    .mapToLong(GoalProgress::progressShares)
                    .max().orElse(0L);
            long firstProgress = goalObservations.stream()
                    .map(TickObservation::progress)
                    .filter(Objects::nonNull)
                    .mapToLong(GoalProgress::progressShares)
                    .findFirst().orElse(0L);
            Map<String, Long> causes = goalWaits.stream().collect(Collectors.groupingBy(
                    WaitEpisode::exitReason, LinkedHashMap::new, Collectors.counting()));
            OptionalIntValue completionTick = stateTick(states, GoalState.COMPLETED);
            OptionalIntValue abortTick = stateTick(states, GoalState.ABORTED);
            OptionalIntValue replacementTick = replacementTick(
                    entry.getKey(), abortTick, historyById);
            summaries.add(new GoalSummary(
                    entry.getKey(), active.goalType(), activation,
                    active.baselineSettledShares(), active.targetDeltaShares(),
                    active.targetSettledShares(), endTick, terminal.state(), completionTick,
                    abortTick, replacementTick, activeDuration, maxNoProgress,
                    goalWaits.stream().mapToInt(WaitEpisode::duration).sum(), holdTicks,
                    gateBlockedTicks, allowedTicks, acceptedOrders, fills, settledProgress,
                    settledProgress - firstProgress, causes.toString()));
        }
        return List.copyOf(summaries);
    }

    private static OptionalIntValue stateTick(List<AgentGoal> states, GoalState state) {
        return states.stream().filter(goal -> goal.state() == state)
                .map(goal -> OptionalIntValue.of(goal.updatedTick()))
                .findFirst().orElse(OptionalIntValue.empty());
    }

    private static OptionalIntValue replacementTick(
            String goalId, OptionalIntValue abortTick,
            Map<String, List<AgentGoal>> historyById) {
        if (!abortTick.present()) return OptionalIntValue.empty();
        int tick = abortTick.value();
        boolean replaced = historyById.entrySet().stream()
                .filter(entry -> !goalId.equals(entry.getKey()))
                .flatMap(entry -> entry.getValue().stream())
                .anyMatch(goal -> goal.createdTick() == tick);
        return replaced ? abortTick : OptionalIntValue.empty();
    }

    private static int noProgressDuration(List<TickObservation> observations) {
        long lastProgress = Long.MIN_VALUE;
        int current = 0;
        int max = 0;
        for (TickObservation observation : observations) {
            if (observation.progress() == null) continue;
            long progress = observation.progress().progressShares();
            if (lastProgress != Long.MIN_VALUE && progress > lastProgress) current = 0;
            current++;
            max = Math.max(max, current);
            lastProgress = progress;
        }
        return max;
    }

    private static String marketState(TickObservation observation) {
        AccountSnapshot account = observation.account();
        return "price=" + format(observation.price())
                + ",settledShares=" + account.totalStocks()
                + ",availableCash=" + account.availableCashCents()
                + ",frozenCash=" + account.frozenCashCents()
                + ",openOrders=" + observation.openOrders()
                + ",tx=" + observation.transactionCount()
                + ",source=" + observation.sourceDecision();
    }
}
