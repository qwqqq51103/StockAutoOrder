package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.agent.GoalAttributionReason;
import StockMainAction.model.agent.GoalDecisionOperation;
import StockMainAction.model.agent.GoalShadowAttributionSnapshot;
import StockMainAction.model.agent.GoalShadowDiagnosticsSnapshot;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.NoGoalObstructionOverlap;
import StockMainAction.model.agent.OpenOrderObstructionEpisode;
import StockMainAction.model.agent.OpenOrderReconciliationSnapshot;
import StockMainAction.model.belief.BeliefRuntimeMode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.Test;

/**
 * Phase2C.5.2 formal open-order/lifetime reconciliation and non-causality evidence.
 *
 * <p>This is characterization evidence, not an activation gate.  It does not
 * tune thresholds, inspect P&amp;L, or enable GOAL_AWARE.</p>
 */
public class LaoWangBeliefGoalShadowLongRunTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-12T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void formalSeedsAndRequiredTenThousandTickRunComplete() {
        runAndPrint(42L, 1_500);
        runAndPrint(1_001L, 1_500);
        runAndPrint(20_260_911L, 1_500);
        runAndPrint(987_654L, 1_500);
        runAndPrint(987_654L, 5_000);
        // Required by the Phase2C.5.1 prompt; this must not remain NOT_RUN.
        runAndPrint(987_654L, 10_000);
    }

    @Test
    public void observeOnlyAndGoalShadowHaveExactActualAndBeliefParity() {
        try (StockMarketModel observeOnly = new StockMarketModel(42L, CLOCK);
                StockMarketModel shadow = new StockMarketModel(42L, CLOCK)) {
            observeOnly.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.OBSERVE_ONLY);
            shadow.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_SHADOW);
            for (int tick = 0; tick < 1_500; tick++) {
                observeOnly.runSimulationTick();
                shadow.runSimulationTick();
                assertEquals("actual parity drift at tick " + tick,
                        fingerprint(observeOnly), fingerprint(shadow));
                assertEquals("belief parity drift at tick " + tick,
                        observeOnly.getLaoWangBeliefDiagnostics().currentView().fingerprint(),
                        shadow.getLaoWangBeliefDiagnostics().currentView().fingerprint());
            }
            assertEquals(1_500L, observeOnly.getLaoWangBeliefDiagnostics().updateCount());
            assertEquals(1_500L, shadow.getLaoWangBeliefDiagnostics().updateCount());
            assertEquals(1_500L, shadow.getLaoWangGoalShadowDiagnostics().evaluationCount());
            assertEquals(0L, shadow.getLaoWangGoalShadowDiagnostics()
                    .duplicateGoalEvaluationCount());
            assertEquals(BeliefRuntimeMode.OBSERVE_ONLY,
                    observeOnly.getLaoWangBeliefRuntimeMode());
            assertEquals(BeliefRuntimeMode.GOAL_SHADOW,
                    shadow.getLaoWangBeliefRuntimeMode());
        }
    }

    @Test
    public void seed42ShadowAttributionIsDeterministic() {
        try (StockMarketModel first = new StockMarketModel(42L, CLOCK);
                StockMarketModel second = new StockMarketModel(42L, CLOCK)) {
            first.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_SHADOW);
            second.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_SHADOW);
            for (int tick = 0; tick < 1_500; tick++) {
                first.runSimulationTick();
                second.runSimulationTick();
                assertEquals("deterministic actual drift at tick " + tick,
                        fingerprint(first), fingerprint(second));
                assertEquals("deterministic belief drift at tick " + tick,
                        first.getLaoWangBeliefDiagnostics().currentView().fingerprint(),
                        second.getLaoWangBeliefDiagnostics().currentView().fingerprint());
            }
            GoalShadowDiagnosticsSnapshot a = first.getLaoWangGoalShadowDiagnostics();
            GoalShadowDiagnosticsSnapshot b = second.getLaoWangGoalShadowDiagnostics();
            assertEquals(a.attribution(), b.attribution());
            assertEquals(a.trace(), b.trace());
            assertEquals(first.getLaoWangBeliefDiagnostics().currentView().fingerprint(),
                    second.getLaoWangBeliefDiagnostics().currentView().fingerprint());
        }
    }

    private static GoalShadowDiagnosticsSnapshot runAndPrint(long seed, int ticks) {
        try (StockMarketModel model = new StockMarketModel(seed, CLOCK)) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_SHADOW);
            for (int tick = 0; tick < ticks; tick++) model.runSimulationTick();

            GoalShadowDiagnosticsSnapshot diagnostics =
                    model.getLaoWangGoalShadowDiagnostics();
            GoalShadowAttributionSnapshot attribution = diagnostics.attribution();
            assertEquals(ticks, diagnostics.evaluationCount());
            assertEquals(ticks, model.getLaoWangBeliefDiagnostics().updateCount());
            assertEquals(0L, diagnostics.duplicateGoalEvaluationCount());
            assertEquals(0L, model.getLaoWangBeliefDiagnostics().duplicateUpdateCount());
            assertEquals(diagnostics.noGoalDecisions(), attribution.noGoalAllTicks());
            assertEquals(attribution.noGoalAllTicks(),
                    attribution.primaryNoGoalReasonCounts().values().stream()
                            .mapToLong(Long::longValue).sum());
            assertTrue(attribution.opportunityEpisodes().size() <= 256);
            assertTrue(attribution.goalLifetimes().size() <= 256);
            assertTrue(attribution.noGoalDurations().size() <= 256);
            assertTrue(attribution.candidateNoGoalDurations().size() <= 256);
            assertTrue(diagnostics.trace().size() <= 128);
            assertExactZeroSafetyGates(diagnostics, attribution);
            assertOpenOrderReconciliation(diagnostics, attribution);
            assertCanonicalLifetimeSemantics(diagnostics, attribution);
            assertEveryRecentNoGoalIsTyped(diagnostics);

            printRun(seed, ticks, diagnostics, attribution);
            return diagnostics;
        }
    }

    private static void assertEveryRecentNoGoalIsTyped(GoalShadowDiagnosticsSnapshot diagnostics) {
        diagnostics.trace().stream()
                .filter(trace -> trace.decision().operation() == GoalDecisionOperation.NO_GOAL)
                .forEach(trace -> {
                    assertTrue(trace.attribution().primaryReason()
                            != GoalAttributionReason.NONE);
                    assertTrue(trace.attribution().secondaryReasons().size() <= 8);
                });
    }

    private static void assertExactZeroSafetyGates(
            GoalShadowDiagnosticsSnapshot diagnostics,
            GoalShadowAttributionSnapshot attribution) {
        assertEquals(0L, attribution.saturatedPressureSoleGoalDecision());
        assertEquals(0L, attribution.liquidityUnknownBlockedCreateTicks());
        assertEquals(0L, attribution.liquidityUnknownBlockedInvalidateTicks());
        assertEquals(0L, diagnostics.liquidityUnknownTreatedSafe());
        assertEquals(0L, diagnostics.staleSoleCreate());
        assertEquals(0L, diagnostics.staleSoleInvalidate());
        assertEquals(0L, diagnostics.retiredContribution());
        assertEquals(0L, diagnostics.sameTickOppositeGoal());
        assertEquals(0L, diagnostics.antiThrashViolations());
    }

    private static void printRun(long seed, int ticks,
            GoalShadowDiagnosticsSnapshot diagnostics,
            GoalShadowAttributionSnapshot a) {
        long candidates = a.ticksWithBuildAccountCandidate()
                + a.ticksWithReduceAccountCandidate();
        long bothEvidence = a.buildBothEligibleTicks() + a.reduceBothEligibleTicks();
        long opportunities = a.opportunityEpisodeCount();
        long converted = a.opportunityConvertedToCreate();
        System.out.println("PHASE2C52_RUN|seed=" + seed + "|ticks=" + ticks
                + "|actualParity=PASS|beliefParity=PASS"
                + "|rawUncertainty=" + rate(a.uncertaintyTicks(), ticks)
                + "|decisionRelevantUncertainty="
                + rate(a.decisionRelevantUncertaintyTicks(), ticks)
                + "|uncertaintyBlocked=" + rate(a.uncertaintyBlockedDecisionTicks(), ticks)
                + "|uncertaintyBreakdown=" + a.primaryUncertainTicks() + "/"
                + a.corroborationUncertainTicks() + "/" + a.conflictUncertainTicks() + "/"
                + a.staleContextTicks() + "/" + a.missingOptionalContextTicks()
                + "|liquidity=" + a.liquidityUnknownTicks() + "/"
                + a.liquidityUnknownDecisionRelevantTicks() + "/"
                + a.liquidityUnknownBlockedCreateTicks() + "/"
                + a.liquidityUnknownBlockedInvalidateTicks()
                + "|saturation=" + a.saturatedBuyingPressureTicks() + "/"
                + a.saturatedPressureDecisionRelevantTicks() + "/"
                + a.saturatedPressureSoleGoalDecision()
                + "|noGoalAll=" + rate(a.noGoalAllTicks(), ticks)
                + "|noGoalCandidate=" + rate(a.noGoalCandidateTicks(), candidates)
                + "|topReason=" + topReason(a)
                + "|buildCandidate=" + rate(a.ticksWithBuildAccountCandidate(), ticks)
                + "|reduceCandidate=" + rate(a.ticksWithReduceAccountCandidate(), ticks)
                + "|buildDensity=" + density(a.buildPrimaryEligibleTicks(),
                        a.buildCorroborationEligibleTicks(), a.buildBothEligibleTicks(), ticks)
                + "|reduceDensity=" + density(a.reducePrimaryEligibleTicks(),
                        a.reduceCorroborationEligibleTicks(), a.reduceBothEligibleTicks(), ticks)
                + "|createFunnel=" + bothEvidence + "/"
                + a.createStreakQualifiedTicks() + "/" + a.createWindowQualifiedTicks()
                + "/" + a.createDecisions()
                + "|invalidateFunnel=" + a.invalidateContradictionEligibleTicks() + "/"
                + a.invalidateStreakQualifiedTicks() + "/"
                + a.invalidateWindowQualifiedTicks() + "/"
                + a.invalidateNoProgressTicks() + "/" + a.invalidateDecisions()
                + "|opportunityConversion=" + converted + "/" + opportunities
                + "|opportunityTimeToCreate=" + summary(a.opportunityTimeToCreate())
                + "|goalLifetime=" + summary(diagnostics.goalLifetimes())
                + "|goalLifetimeByType=" + lifetimeByType(a)
                + "|canonicalLifetime=" + canonicalLifetime(a)
                + "|noGoalEpisode=" + summary(a.noGoalDurations())
                + "|candidateNoGoalEpisode=" + summary(a.candidateNoGoalDurations())
                + "|openOrderObstruction=" + openOrderObstruction(diagnostics.openOrderReconciliation())
                + "|openOrderDuration=" + summary(diagnostics.openOrderReconciliation()
                        .obstructionDurations())
                + "|openNoGoalOverlap=" + openNoGoalOverlap(diagnostics.openOrderReconciliation())
                + "|openNoGoalOverlapRatio=" + overlapRatioSummary(
                        diagnostics.openOrderReconciliation())
                + "|openOrderFilter=" + openOrderFilter(diagnostics.openOrderReconciliation())
                + "|longestObstruction=" + longestObstruction(
                        diagnostics.openOrderReconciliation())
                + "|pathologicalNoGoal=" + countAtLeast(a.noGoalDurations(), 50)
                + "/" + countAtLeast(a.candidateNoGoalDurations(), 50)
                + "|openNoGoal=" + a.openNoGoalDuration()
                + "|openCandidateNoGoal=" + a.openCandidateNoGoalDuration()
                + "|activeEnd=" + activeEnd(diagnostics)
                + "|terminalStates=" + a.terminalStates()
                + "|pause=" + diagnostics.pauseDecisions() + "/" + diagnostics.resumeDecisions()
                + ",intervals=" + diagnostics.pauseIntervals().size()
                + "|churn=" + diagnostics.createDecisions() + "/"
                + diagnostics.invalidateDecisions() + "/" + a.directionReversals()
                + "|zeroSaturatedSole=" + a.saturatedPressureSoleGoalDecision()
                + "|zeroLiquidityBlocked=" + a.liquidityUnknownBlockedCreateTicks()
                + "/" + a.liquidityUnknownBlockedInvalidateTicks()
                + "|zeroStaleSole=" + diagnostics.staleSoleCreate()
                + "/" + diagnostics.staleSoleInvalidate()
                + "|zeroRetired=" + diagnostics.retiredContribution()
                + "|zeroSameTickOpposite=" + diagnostics.sameTickOppositeGoal()
                + "|sameTickTerminal=" + countSameTickTerminal(a)
                + "|trace=" + diagnostics.trace().size());
    }

    private static void assertOpenOrderReconciliation(
            GoalShadowDiagnosticsSnapshot diagnostics,
            GoalShadowAttributionSnapshot attribution) {
        OpenOrderReconciliationSnapshot open = diagnostics.openOrderReconciliation();
        assertTrue(open.obstructionDurations().size() <= 256);
        assertTrue(open.obstructionEpisodes().size() <= 256);
        assertTrue(open.noGoalOverlaps().size() <= 256);
        assertEquals(attribution.openOrderObstructionTicks(), open.obstructionTicks());
        assertEquals(0L, attribution.primaryNoGoalReasonCounts().getOrDefault(
                GoalAttributionReason.OPEN_ORDER_OBSTRUCTION, 0L).longValue());
        assertEquals(0L, open.terminalRowsCountedAsObstruction());
        assertEquals(0L, open.zeroRemainingRowsCountedAsObstruction());
        assertTrue(open.terminalFilterPassed());
        if (open.obstructionEpisodeCount() > 0) {
            assertTrue(open.longestObstructionEpisode() != null);
            assertEquals(open.maxObstructionDuration(),
                    open.longestObstructionEpisode().duration());
        }
        for (OpenOrderObstructionEpisode episode : open.obstructionEpisodes()) {
            assertEquals(episode.endTick() - episode.startTick() + 1,
                    episode.duration());
            if (episode.representativeSide()
                    != StockMainAction.model.belief.ObservedOrderSide.UNKNOWN) {
                assertTrue(episode.initialRemainingQuantity() > 0);
            }
            assertTrue(episode.finalRemainingQuantity() >= 0);
        }
        for (NoGoalObstructionOverlap overlap : open.noGoalOverlaps()) {
            assertEquals(overlap.endTick() - overlap.startTick() + 1,
                    overlap.duration());
            assertEquals((double) overlap.obstructionTicks() / overlap.duration(),
                    overlap.obstructionOverlapRatio(), 0.0);
        }
    }

    private static void assertCanonicalLifetimeSemantics(
            GoalShadowDiagnosticsSnapshot diagnostics,
            GoalShadowAttributionSnapshot attribution) {
        assertEquals(diagnostics.goalLifetimes(), attribution.goalLifetimes().stream()
                .map(GoalShadowAttributionSnapshot.GoalLifetimeSample::activeLifetimeTicks)
                .toList());
        for (GoalShadowAttributionSnapshot.GoalLifetimeSample sample
                : attribution.goalLifetimes()) {
            assertEquals(sample.createdTick(), sample.activationTick());
            assertEquals(Math.max(0, sample.createdTick() - 1), sample.proposalTick());
            assertEquals(sample.terminalTick() - sample.activationTick(),
                    sample.activeLifetimeTicks());
            assertTrue(sample.terminalTick() >= sample.activationTick());
            assertFalse(sample.terminalizedOnProposalTick());
        }
    }

    private static String topReason(GoalShadowAttributionSnapshot a) {
        return a.primaryNoGoalReasonCounts().entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(entry -> entry.getKey() + ":" + entry.getValue())
                .orElse("NONE:0");
    }

    private static String density(long primary, long corroboration, long both, long denominator) {
        return rate(primary, denominator) + "/" + rate(corroboration, denominator)
                + "/" + rate(both, denominator);
    }

    private static String lifetimeByType(GoalShadowAttributionSnapshot a) {
        return "BUILD=" + summary(a.goalLifetimes().stream()
                .filter(sample -> sample.goalType() == GoalType.BUILD_POSITION)
                .map(GoalShadowAttributionSnapshot.GoalLifetimeSample::duration).toList())
                + ";REDUCE=" + summary(a.goalLifetimes().stream()
                .filter(sample -> sample.goalType() == GoalType.REDUCE_POSITION)
                .map(GoalShadowAttributionSnapshot.GoalLifetimeSample::duration).toList())
                + ";ALL=" + summary(a.goalLifetimes().stream()
                .map(GoalShadowAttributionSnapshot.GoalLifetimeSample::duration).toList());
    }

    private static String canonicalLifetime(GoalShadowAttributionSnapshot a) {
        return "proposal=T,activation=T+1,active=terminal-activation,sameTickTerminal="
                + countSameTickTerminal(a);
    }

    private static long countSameTickTerminal(GoalShadowAttributionSnapshot a) {
        return a.goalLifetimes().stream()
                .filter(GoalShadowAttributionSnapshot.GoalLifetimeSample::terminalizedOnProposalTick)
                .count();
    }

    private static String openOrderObstruction(OpenOrderReconciliationSnapshot open) {
        return open.obstructionTicks() + "/" + open.obstructionEpisodeCount()
                + "/max=" + open.maxObstructionDuration();
    }

    private static String openNoGoalOverlap(OpenOrderReconciliationSnapshot open) {
        return open.noGoalTicksOverlappingObstruction() + "/episodes="
                + open.noGoalEpisodesOverlappingObstruction()
                + "/duration=" + summary(open.noGoalOverlaps().stream()
                        .map(NoGoalObstructionOverlap::duration).toList());
    }

    private static String overlapRatioSummary(OpenOrderReconciliationSnapshot open) {
        java.util.List<Double> values = open.noGoalOverlaps().stream()
                .map(NoGoalObstructionOverlap::obstructionOverlapRatio).sorted().toList();
        if (values.isEmpty()) return "n=0,p50=0.0000,p95=0.0000,max=0.0000";
        return "n=" + values.size()
                + ",p50=" + format(values.get(percentileIndex(values.size(), .50)))
                + ",p95=" + format(values.get(percentileIndex(values.size(), .95)))
                + ",max=" + format(values.get(values.size() - 1));
    }

    private static int percentileIndex(int size, double quantile) {
        return Math.max(0, Math.min(size - 1, (int) Math.ceil(quantile * size) - 1));
    }

    private static String format(double value) {
        return String.format(java.util.Locale.ROOT, "%.4f", value);
    }

    private static String openOrderFilter(OpenOrderReconciliationSnapshot open) {
        return "terminalObserved=" + open.terminalRowsObserved()
                + ",zeroRemainingObserved=" + open.zeroRemainingRowsObserved()
                + ",terminalCounted=" + open.terminalRowsCountedAsObstruction()
                + ",zeroRemainingCounted=" + open.zeroRemainingRowsCountedAsObstruction()
                + ",foreignIgnored=" + open.foreignRowsIgnored()
                + ",summaryFallbackTicks=" + open.summaryFallbackObstructionTicks()
                + ",summaryFallbackEpisodes=" + open.summaryFallbackEpisodeCount()
                + ",summaryFallbackRanges=" + open.obstructionEpisodes().stream()
                        .filter(episode -> episode.representativeSide()
                                == StockMainAction.model.belief.ObservedOrderSide.UNKNOWN)
                        .map(episode -> episode.startTick() + "-" + episode.endTick())
                        .toList();
    }

    private static String longestObstruction(OpenOrderReconciliationSnapshot open) {
        OpenOrderObstructionEpisode episode = open.longestObstructionEpisode();
        return episode == null ? "NONE" : "start=" + episode.startTick()
                        + ",end=" + episode.endTick()
                        + ",duration=" + episode.duration()
                        + ",candidate=" + episode.candidateGoalType()
                        + ",feasibility=" + episode.candidateFeasibility()
                        + ",primary=" + episode.primaryAvailability()
                        + ",corroboration=" + episode.corroboratingAvailability()
                        + ",createEligible=" + episode.createEvidenceEligible()
                        + ",invalidateEligible=" + episode.invalidateEvidenceEligible()
                        + ",shadowDecision=" + episode.shadowDecision()
                        + ",shadowReason=" + episode.shadowDecisionReason()
                        + ",shadowState=" + episode.shadowGoalState()
                        + ",side=" + episode.representativeSide()
                        + ",type=" + episode.representativeType()
                        + ",price=" + episode.representativePrice()
                        + ",initialQty=" + quantity(episode.initialRemainingQuantity(), episode)
                        + ",finalQty=" + quantity(episode.finalRemainingQuantity(), episode)
                        + ",partialFill=" + episode.partialFillQuantity()
                        + "/events=" + episode.partialFillEvents()
                        + ",endReason=" + episode.endReason()
                        + ",openAtSnapshot=" + episode.openAtSnapshot();
    }

    private static String quantity(int quantity, OpenOrderObstructionEpisode episode) {
        return episode.representativeSide()
                == StockMainAction.model.belief.ObservedOrderSide.UNKNOWN
                ? "UNKNOWN" : Integer.toString(quantity);
    }

    private static String rate(long numerator, long denominator) {
        return denominator <= 0 ? "0.0000" : String.format(java.util.Locale.ROOT,
                "%.4f", (double) numerator / denominator);
    }

    private static String summary(java.util.List<Integer> values) {
        if (values == null || values.isEmpty()) return "n=0,p50=0,p75=0,p90=0,p95=0,max=0";
        java.util.List<Integer> sorted = values.stream().sorted().toList();
        return "n=" + sorted.size()
                + ",p50=" + percentile(sorted, .50)
                + ",p75=" + percentile(sorted, .75)
                + ",p90=" + percentile(sorted, .90)
                + ",p95=" + percentile(sorted, .95)
                + ",max=" + sorted.get(sorted.size() - 1);
    }

    private static int percentile(java.util.List<Integer> values, double quantile) {
        int index = (int) Math.ceil(quantile * values.size()) - 1;
        return values.get(Math.max(0, Math.min(values.size() - 1, index)));
    }

    private static long countAtLeast(java.util.List<Integer> values, int threshold) {
        return values.stream().filter(value -> value >= threshold).count();
    }

    private static String activeEnd(GoalShadowDiagnosticsSnapshot diagnostics) {
        if (diagnostics.currentShadowGoal() == null) return "NO_ACTIVE_GOAL";
        if (diagnostics.currentShadowGoal().state()
                == StockMainAction.model.agent.ShadowGoalState.PAUSED) return "PAUSED";
        if (diagnostics.evidenceState().ticksSinceMeaningfulSettledProgress() >= 50) {
            return "ACTIVE_NO_PROGRESS_50_PLUS";
        }
        if (diagnostics.evidenceState().supportStreak() == 0
                && diagnostics.evidenceState().supportCountWindow() == 0) {
            return "ACTIVE_PENDING_EVIDENCE";
        }
        return "ACTIVE_WITH_EVIDENCE";
    }

    private static String fingerprint(StockMarketModel model) {
        StringBuilder value = new StringBuilder()
                .append(Double.doubleToLongBits(model.getStock().getPrice())).append('|')
                .append(model.getTransactionHistory().size()).append('|')
                .append(model.calculateMarketInventory()).append('|')
                .append("actualGoal=")
                .append(model.getLaoWangRuntime().runtime().currentGoal().orElse(null))
                .append("|actualGoalHistory=")
                .append(model.getLaoWangRuntime().runtime().goalHistory()).append('|');
        model.getTransactionHistory().forEach(transaction -> value.append("tx=")
                .append(transaction.getBuyerName()).append(':')
                .append(transaction.getSellerName()).append(':')
                .append(transaction.getOrderType()).append(':')
                .append(transaction.getPrice()).append(':')
                .append(transaction.getVolume()).append(':')
                .append(transaction.getActualVolume()).append(':')
                .append(transaction.getMatchingMode()).append(';'));
        model.getRetailInvestors().forEach(investor -> value.append(investor.getAccount().snapshot())
                .append(';'));
        model.getInstitutionalInvestors().forEach(investor -> value.append(investor.getAccount().snapshot())
                .append(';'));
        value.append(model.getMainForce().getAccount().snapshot()).append('|');
        Stream.concat(model.getOrderBook().getBuyOrders().stream(), model.getOrderBook().getSellOrders().stream())
                .sorted(Comparator
                        .comparing((StockMainAction.model.core.Order order)
                                -> order.getTrader().getDisplayName())
                        .thenComparing(order -> order.getSide().name())
                        .thenComparing(order -> order.getOrderType().name())
                        .thenComparingDouble(StockMainAction.model.core.Order::getPrice)
                        .thenComparingInt(StockMainAction.model.core.Order::getVolume))
                .forEach(order -> value.append(order.getTrader().getDisplayName())
                        .append(':').append(order.getSide()).append(':').append(order.getOrderType())
                        .append(':').append(order.getPrice()).append(':').append(order.getVolume())
                        .append(';'));
        return value.toString();
    }
}
