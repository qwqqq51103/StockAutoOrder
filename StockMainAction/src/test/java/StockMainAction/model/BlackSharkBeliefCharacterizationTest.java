package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.agent.BlackSharkBeliefDiagnostics;
import StockMainAction.model.agent.BlackSharkBeliefVocabulary;
import StockMainAction.model.belief.BeliefDiagnosticEntry;
import StockMainAction.model.belief.Evidence;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.core.Trader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.Test;

/**
 * Phase2D.2 formal characterization.  Observe-only must be causally inert,
 * while the actor-private evidence stream remains deterministic and bounded.
 */
public class BlackSharkBeliefCharacterizationTest {
    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);
    private static final long[] FORMAL_SEEDS = {42L, 1001L, 20260911L, 987654L};

    @Test
    public void formalMatrixPreservesExactObserveOnlyParityAndBoundedDiagnostics() {
        List<RunReport> reports = new ArrayList<>();
        for (long seed : FORMAL_SEEDS) reports.add(runPair(seed, 1_500));
        reports.add(runPair(987654L, 5_000));
        reports.add(runPair(987654L, 10_000));

        reports.forEach(RunReport::print);
        assertTrue("every formal run must preserve full world parity",
                reports.stream().allMatch(RunReport::parity));
        assertTrue("every formal run must update once per Black Shark tick",
                reports.stream().allMatch(report -> report.updates() == report.horizon()
                        && report.observations() == report.horizon()
                        && report.extractions() == report.horizon()
                        && report.duplicateBeliefUpdates() == 0
                        && report.duplicateOwnExecutionObservations() == 0));
        assertTrue("every formal run must retain all bounded proposition metrics",
                reports.stream().allMatch(report -> report.propositionCount()
                        == BlackSharkBeliefVocabulary.all().size()
                        && report.maxBeliefEntries() <= 8
                        && report.maxContributors() <= 3
                        && report.traceEntries() <= 128
                        && report.maxLastEvidence() <= 64));
        assertTrue("the frozen public vocabulary must receive characterization evidence",
                reports.stream().anyMatch(RunReport::hasEvidence));
    }

    @Test
    public void sameSeedObserveOnlyReplayHasExactWorldAndBeliefFingerprint() {
        String first = replayDigest(42L, 1_500);
        String second = replayDigest(42L, 1_500);
        assertEquals("GOAL_OFF/observe-only replay must not drift RNG or state", first, second);
        System.out.println("PHASE2D2_DETERMINISM|seed=42|horizon=1500|result=PASS|digest=" + first);
    }

    private static RunReport runPair(long seed, int horizon) {
        try (StockMarketModel control = new StockMarketModel(seed, FIXED_CLOCK);
                StockMarketModel observed = new StockMarketModel(seed, FIXED_CLOCK)) {
            observed.setBlackSharkObserveOnlyEnabled(true);
            boolean parity = true;
            for (int tick = 0; tick < horizon; tick++) {
                control.runSimulationTick();
                observed.runSimulationTick();
                if (!worldFingerprint(control).equals(worldFingerprint(observed))) parity = false;
                if (!institutionalTraceFingerprint(control)
                        .equals(institutionalTraceFingerprint(observed))) parity = false;
            }
            assertEquals("observe-only transaction history must remain unchanged",
                    transactionHistoryFingerprint(control), transactionHistoryFingerprint(observed));
            BlackSharkBeliefDiagnostics.Snapshot diagnostics =
                    observed.getBlackSharkBeliefDiagnostics();
            RunReport report = new RunReport(seed, horizon, parity,
                    diagnostics.observationCount(), diagnostics.extractionCount(),
                    diagnostics.updateCount(), diagnostics.duplicateBeliefUpdateCount(),
                    diagnostics.duplicateOwnExecutionObservationCount(),
                    diagnostics.ownExecutionObservationCount(),
                    diagnostics.propositionMetrics(), diagnostics.maxBeliefEntries(),
                    diagnostics.maxContributorsPerKey(), diagnostics.maxDiagnosticEntries(),
                    diagnostics.lastEvidence().size(), diagnostics.trace().size(),
                    diagnostics.currentView().snapshots().size());
            assertEquals("observe-only must activate at the first tick boundary", horizon,
                    diagnostics.lastObservationTick());
            return report;
        }
    }

    private static String replayDigest(long seed, int horizon) {
        try (StockMarketModel first = new StockMarketModel(seed, FIXED_CLOCK);
                StockMarketModel second = new StockMarketModel(seed, FIXED_CLOCK)) {
            first.setBlackSharkObserveOnlyEnabled(true);
            second.setBlackSharkObserveOnlyEnabled(true);
            MessageDigest a = digest();
            MessageDigest b = digest();
            for (int tick = 0; tick < horizon; tick++) {
                first.runSimulationTick();
                second.runSimulationTick();
                updateDigest(a, first);
                updateDigest(b, second);
            }
            String firstFingerprint = hex(a.digest());
            String secondFingerprint = hex(b.digest());
            assertEquals("same-seed belief replay fingerprint", firstFingerprint, secondFingerprint);
            return firstFingerprint;
        }
    }

    private static void updateDigest(MessageDigest digest, StockMarketModel model) {
        BlackSharkBeliefDiagnostics.Snapshot snapshot = model.getBlackSharkBeliefDiagnostics();
        String value = worldFingerprint(model) + "|" + snapshot.currentView().fingerprint()
                + "|" + evidenceFingerprint(snapshot.lastEvidence()) + "|"
                + diagnosticTraceFingerprint(snapshot.trace()) + "|"
                + institutionalTraceFingerprint(model);
        digest.update(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String diagnosticTraceFingerprint(List<BeliefDiagnosticEntry> trace) {
        return trace.stream().map(value -> value.tick() + ":" + value.evidenceCount() + ":"
                + value.ownExecutionCount() + ":" + value.beliefFingerprint()).toList().toString();
    }

    private static String evidenceFingerprint(List<Evidence> evidence) {
        return evidence.stream().sorted(Comparator
                        .comparing((Evidence value) -> value.target().qualifiedId())
                        .thenComparing(value -> value.category().name())
                        .thenComparing(value -> value.source().name())
                        .thenComparing(value -> value.direction().name())
                        .thenComparing(Evidence::provenanceKey))
                .map(value -> value.target().qualifiedId() + ":" + value.category() + ":"
                        + value.source() + ":" + value.direction() + ":"
                        + Double.doubleToLongBits(value.strength()) + ":"
                        + Double.doubleToLongBits(value.reliability()) + ":"
                        + value.provenanceKey()).toList().toString();
    }

    /** Stable world projection intentionally excludes UUID/order identity. */
    private static String worldFingerprint(StockMarketModel model) {
        StringBuilder value = new StringBuilder()
                .append("tick=").append(model.getTimeStep())
                .append("|price=").append(Double.doubleToLongBits(model.getStock().getPrice()))
                .append("|transactions=").append(model.getTransactionHistory().size())
                .append("|inventory=").append(model.calculateMarketInventory());
        model.getRetailInvestors().stream()
                .sorted(Comparator.comparing(Trader::getDisplayName))
                .forEach(investor -> appendAccount(value, investor.getDisplayName(), investor.getAccount().snapshot()));
        model.getInstitutionalInvestors().stream()
                .sorted(Comparator.comparing(Trader::getDisplayName))
                .forEach(investor -> appendAccount(value, investor.getDisplayName(), investor.getAccount().snapshot()));
        model.getMarketMakers().stream()
                .sorted(Comparator.comparing(Trader::getDisplayName))
                .forEach(investor -> appendAccount(value, investor.getDisplayName(), investor.getAccount().snapshot()));
        model.getNoiseTraders().stream()
                .sorted(Comparator.comparing(Trader::getDisplayName))
                .forEach(investor -> appendAccount(value, investor.getDisplayName(), investor.getAccount().snapshot()));
        appendAccount(value, "MAIN_FORCE", model.getMainForce().getAccount().snapshot());
        appendAccount(value, "PERSONAL", model.getUserInvestor().getAccount().snapshot());

        Stream.concat(model.getOrderBook().getBuyOrders().stream(),
                        model.getOrderBook().getSellOrders().stream())
                .sorted(Comparator.comparing((Order order) -> order.getTrader().getDisplayName())
                        .thenComparing(order -> order.getSide().name())
                        .thenComparing(order -> order.getOrderType().name())
                        .thenComparingDouble(Order::getPrice)
                        .thenComparingInt(Order::getOriginalVolume)
                        .thenComparingInt(Order::getVolume)
                        .thenComparing(order -> order.getStatus().name()))
                .forEach(order -> value.append("|order=").append(order.getTrader().getDisplayName())
                        .append(':').append(order.getSide()).append(':').append(order.getOrderType())
                        .append(':').append(Double.doubleToLongBits(order.getPrice()))
                        .append(':').append(order.getOriginalVolume()).append(':').append(order.getVolume())
                        .append(':').append(order.getStatus()));
        Transaction last = model.getTransactionHistory().isEmpty() ? null
                : model.getTransactionHistory().get(model.getTransactionHistory().size() - 1);
        if (last != null) appendTransaction(value, last);
        return value.toString();
    }

    private static String institutionalTraceFingerprint(StockMarketModel model) {
        InstitutionalTraderAI.RuntimeTrace trace = model.getInstitutionalInvestors().get(0).runtimeTrace();
        StringBuilder value = new StringBuilder()
                .append(trace.tick()).append('|').append(trace.sourceEvaluated())
                .append("|decision=").append(trace.decision())
                .append("|intent=").append(trace.intent() == null ? "NONE"
                        : trace.intent().side() + ":" + trace.intent().type() + ":"
                                + trace.intent().quantity() + ":"
                                + Double.doubleToLongBits(trace.intent().price()) + ":"
                                + trace.intent().reason())
                .append("|execution=");
        if (trace.executionResult() == null) value.append("NONE");
        else {
            value.append(trace.executionResult().accepted()).append(':')
                    .append(trace.executionResult().failureReason());
            if (trace.executionResult().submission() != null) {
                value.append("|submission=").append(trace.executionResult().submission().accepted())
                        .append(':').append(trace.executionResult().submission().failureReason());
            }
            if (trace.executionResult().execution() != null) {
                value.append("|fill=").append(trace.executionResult().execution().requestedVolume())
                        .append(':').append(trace.executionResult().execution().filledVolume())
                        .append(':').append(Double.doubleToLongBits(
                                trace.executionResult().execution().averagePrice()))
                        .append(':').append(Double.doubleToLongBits(
                                trace.executionResult().execution().totalValue()))
                        .append(':').append(trace.executionResult().execution().failureReason());
            }
        }
        value.append("|gate=");
        if (trace.cadenceGate() == null) value.append("NONE");
        else {
            var gate = trace.cadenceGate();
            value.append(gate.sourceAllowed()).append(':').append(gate.reasonCode())
                    .append(':').append(gate.cooldownBefore()).append(':')
                    .append(gate.cooldownAfterEntry()).append(':')
                    .append(gate.cancellationGateOpened()).append(':')
                    .append(gate.cancelledOrderCount()).append(':')
                    .append(gate.cancellationAttempts().stream().map(attempt -> attempt.tick()
                            + ":" + attempt.side() + ":" + attempt.orderType() + ":"
                            + attempt.ageTicks() + ":" + Double.doubleToLongBits(attempt.priceDistance())
                            + ":" + attempt.eligible() + ":" + attempt.cancelResult() + ":"
                            + attempt.remainingVolume()).toList());
        }
        return value.toString();
    }

    private static String transactionHistoryFingerprint(StockMarketModel model) {
        StringBuilder value = new StringBuilder();
        for (Transaction transaction : model.getTransactionHistory()) appendTransaction(value, transaction);
        return value.toString();
    }

    private static void appendTransaction(StringBuilder value, Transaction transaction) {
        value.append("|trade=").append(String.valueOf(transaction.getBuyerName()))
                .append(':').append(String.valueOf(transaction.getSellerName()))
                .append(':').append(transaction.getTransactionType())
                .append(':').append(Double.doubleToLongBits(transaction.getPrice()))
                .append(':').append(transaction.getVolume())
                .append(':').append(transaction.getActualVolume())
                .append(':').append(Double.doubleToLongBits(transaction.getAveragePrice()))
                .append(':').append(transaction.isBuyerInitiated());
    }

    private static void appendAccount(StringBuilder value, String name,
            StockMainAction.model.account.AccountSnapshot account) {
        value.append("|account=").append(name).append(':').append(account);
    }

    private static MessageDigest digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError("SHA-256 is unavailable", impossible);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder value = new StringBuilder(bytes.length * 2);
        for (byte item : bytes) value.append(String.format(Locale.ROOT, "%02x", item));
        return value.toString();
    }

    private record RunReport(long seed, int horizon, boolean parity,
            long observations, long extractions, long updates,
            long duplicateBeliefUpdates, long duplicateOwnExecutionObservations,
            long ownExecutionObservations,
            Map<String, BlackSharkBeliefDiagnostics.PropositionMetrics> propositionMetrics,
            int maxBeliefEntries, int maxContributors, int maxDiagnosticEntries,
            int maxLastEvidence, int traceEntries, int viewEntries) {
        private boolean hasEvidence() {
            return propositionMetrics.values().stream().anyMatch(value ->
                    value.supportEvents() + value.contradictionEvents() > 0);
        }

        private int propositionCount() { return propositionMetrics.size(); }

        private void print() {
            System.out.println("BLACK_SHARK_BELIEF_RUN|seed=" + seed + "|horizon=" + horizon
                    + "|parity=" + (parity ? "PASS" : "FAIL") + "|observation=" + observations
                    + "|extraction=" + extractions + "|updates=" + updates
                    + "|duplicateBelief=" + duplicateBeliefUpdates
                    + "|duplicateOwnExecution=" + duplicateOwnExecutionObservations
                    + "|ownExecutionObservations=" + ownExecutionObservations
                    + "|viewEntries=" + viewEntries + "|traceEntries=" + traceEntries
                    + "|maxBeliefEntries=" + maxBeliefEntries
                    + "|maxContributors=" + maxContributors
                    + "|maxLastEvidence=" + maxLastEvidence);
            propositionMetrics.forEach((key, metric) -> System.out.println(
                    "BLACK_SHARK_BELIEF_PROP|seed=" + seed + "|horizon=" + horizon
                            + "|proposition=" + key + "|samples=" + metric.samples()
                            + "|active=" + format(metric.activeRate())
                            + "|unknown=" + format(metric.unknownRate())
                            + "|stale=" + format(metric.staleRate())
                            + "|retired=" + format(metric.retiredRate())
                            + "|support=" + metric.supportEvents()
                            + "|contradiction=" + metric.contradictionEvents()
                            + "|transitions=" + metric.lifecycleTransitions()
                            + "|saturation=" + format(metric.saturationRate())
                            + "|confidenceMean=" + format(metric.confidenceMean())
                            + "|p50=" + format(metric.confidenceP50())
                            + "|p95=" + format(metric.confidenceP95())));
        }
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.4f", value);
    }
}
