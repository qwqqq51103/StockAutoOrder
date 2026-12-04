package StockMainAction.application.intelligence;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.intelligence.MarketSignal;
import StockMainAction.model.intelligence.MarketSignalType;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

/**
 * Frozen-parameter Phase 3B.1 characterization matrix.
 *
 * <p>This is deliberately descriptive: it checks bounded deterministic
 * operation and writes measurements, but does not turn signal frequency into a
 * performance or profitability gate.</p>
 */
public class PublicMarketIntelligenceCharacterizationTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);
    private static final long[] SEEDS = {42L, 1001L, 20260911L, 987654L};

    @Test
    public void frozenSeedMatrixRemainsBoundedAndWritesCharacterization() throws IOException {
        StringBuilder output = new StringBuilder();
        for (long seed : SEEDS) {
            append(output, run(seed, 1500));
        }
        append(output, run(987654L, 5000));
        append(output, run(987654L, 10000));
        Path report = Path.of("target", "phase-3b1-public-intelligence-characterization.txt");
        Files.createDirectories(report.getParent());
        Files.writeString(report, output.toString());
        assertTrue(Files.size(report) > 0);
    }

    private static RunStats run(long seed, int ticks) {
        try (StockMarketModel model = new StockMarketModel(seed, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            long started = System.nanoTime();
            EnumMap<MarketSignalType, Integer> activeByType =
                    new EnumMap<>(MarketSignalType.class);
            int maximumCurrent = 0;
            int maximumHistory = 0;
            long activeSamples = 0L;
            long insufficientSamples = 0L;
            PublicMarketIntelligenceView last = null;

            for (int tick = 1; tick <= ticks; tick++) {
                runtime.runSimulationTick();
                last = runtime.readPublicMarketIntelligence();
                assertEquals(tick, last.sourceTick());
                assertTrue(last.currentSignals().size() <= MarketSignalType.values().length);
                assertTrue(last.historySize() <= 256);
                Set<MarketSignalType> unique = new HashSet<>();
                for (MarketSignal signal : last.currentSignals()) {
                    assertTrue("duplicate current type", unique.add(signal.type()));
                    activeByType.merge(signal.type(), 1, Integer::sum);
                }
                maximumCurrent = Math.max(maximumCurrent, last.currentSignals().size());
                maximumHistory = Math.max(maximumHistory, last.historySize());
                activeSamples += last.currentSignals().size();
                insufficientSamples += last.insufficientDataSignals().size();
            }

            assertTrue(last != null);
            var metrics = runtime.publicIntelligenceMetrics();
            long elapsedNanos = System.nanoTime() - started;
            return new RunStats(
                    seed, ticks, maximumCurrent, maximumHistory, activeSamples,
                    insufficientSamples, activeByType, last.recentTransitions().size(),
                    metrics.l1CoalescedObservationCount(),
                    metrics.l1ExpiredSignalCount(),
                    last.deferredSignals().size(), metrics.l1EvaluationCount(),
                    metrics.l2EvaluationCount(), metrics.retainedRecordCount(),
                    metrics.droppedCount(), metrics.earliestRetainedSequence(),
                    metrics.latestSequence(), metrics.l1TransitionCounts(),
                    metrics.l2TransitionCounts(), metrics.l2CandidateCount(),
                    metrics.l2ActivationCount(), metrics.l2ExpiryCount(), elapsedNanos);
        }
    }

    private static void append(StringBuilder output, RunStats stats) {
        output.append(stats).append(System.lineSeparator());
    }

    private record RunStats(
            long seed,
            int ticks,
            int maximumCurrentSignals,
            int maximumHistory,
            long activeSamples,
            long insufficientSamples,
            Map<MarketSignalType, Integer> activeByType,
            int transitionCount,
            long coalescedObservations,
            long expiredSignals,
            int deferredSignalsAtEnd,
            long l1Evaluations,
            long l2Evaluations,
            int retainedJournalRecords,
            long droppedJournalRecords,
            long earliestRetainedSequence,
            long latestSequence,
            Map<PlayerPublicTransitionKind, Long> l1TransitionCounts,
            Map<PlayerPublicTransitionKind, Long> l2TransitionCounts,
            long l2Candidates,
            long l2Activations,
            long l2Expiries,
            long elapsedNanos) {
        @Override
        public String toString() {
            return "seed=" + seed
                    + ",ticks=" + ticks
                    + ",activePer1000=" + (activeSamples * 1000.0 / ticks)
                    + ",insufficientPer1000=" + (insufficientSamples * 1000.0 / ticks)
                    + ",maxCurrent=" + maximumCurrentSignals
                    + ",maxHistory=" + maximumHistory
                    + ",transitions=" + transitionCount
                    + ",coalesced=" + coalescedObservations
                    + ",expired=" + expiredSignals
                    + ",deferredAtEnd=" + deferredSignalsAtEnd
                    + ",l1Evaluations=" + l1Evaluations
                    + ",l2Evaluations=" + l2Evaluations
                    + ",retainedJournalRecords=" + retainedJournalRecords
                    + ",droppedJournalRecords=" + droppedJournalRecords
                    + ",earliestRetainedSequence=" + earliestRetainedSequence
                    + ",latestSequence=" + latestSequence
                    + ",l1TransitionCounts=" + l1TransitionCounts
                    + ",l2TransitionCounts=" + l2TransitionCounts
                    + ",l2Candidates=" + l2Candidates
                    + ",l2Activations=" + l2Activations
                    + ",l2Expiries=" + l2Expiries
                    + ",elapsedMillis=" + (elapsedNanos / 1_000_000.0)
                    + ",meanMicrosPerTick=" + (elapsedNanos / 1_000.0 / ticks)
                    + ",activeByType=" + activeByType;
        }
    }
}
