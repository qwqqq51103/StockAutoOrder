package StockMainAction.application.intelligence;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.model.intelligence.activity.ParticipantActivityBias;
import StockMainAction.model.intelligence.activity.ParticipantActivitySignal;
import StockMainAction.model.intelligence.activity.ParticipantActivityType;
import StockMainAction.model.intelligence.activity.ParticipantActivityView;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

/** Frozen-parameter Phase 3B.2 characterization matrix. */
public class ParticipantActivityCharacterizationTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);
    private static final long[] SEEDS = {42L, 1001L, 20260911L, 987654L};

    @Test
    public void frozenSeedMatrixRemainsAnonymousDeterministicAndBounded() throws IOException {
        StringBuilder output = new StringBuilder();
        for (long seed : SEEDS) {
            append(output, run(seed, 1500));
        }
        append(output, run(987654L, 5000));
        append(output, run(987654L, 10000));
        Path report = Path.of("target", "phase-3b2-participant-activity-characterization.txt");
        Files.createDirectories(report.getParent());
        Files.writeString(report, output.toString());
        assertTrue(Files.size(report) > 0);
    }

    private static RunStats run(long seed, int ticks) {
        try (StockMarketModel model = new StockMarketModel(seed, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            EnumMap<ParticipantActivityType, Integer> activeByType =
                    new EnumMap<>(ParticipantActivityType.class);
            int maximumCurrent = 0;
            int maximumHistory = 0;
            long activeSamples = 0L;
            long unknownBiasSamples = 0L;
            ParticipantActivityView last = null;

            for (int tick = 1; tick <= ticks; tick++) {
                runtime.runSimulationTick();
                PublicMarketIntelligenceView market = runtime.readPublicMarketIntelligence();
                last = runtime.readParticipantActivity();
                assertEquals(tick, market.sourceTick());
                assertEquals(market.sourceTick(), last.sourceTick());
                assertTrue(last.currentActivities().size() <= ParticipantActivityType.values().length);
                assertTrue(last.historySize() <= 256);

                Set<ParticipantActivityType> unique = EnumSet.noneOf(ParticipantActivityType.class);
                for (ParticipantActivitySignal activity : last.currentActivities()) {
                    assertTrue("duplicate current activity type", unique.add(activity.activityType()));
                    assertEquals("V1 activity must remain anonymous",
                            StockMainAction.model.intelligence.activity.ParticipantAttributionLevel.UNKNOWN,
                            activity.attributionLevel());
                    assertTrue("activity must retain public evidence references",
                            !activity.evidenceRefs().isEmpty());
                    assertTrue("activity projection must not expose named owners",
                            !activity.toString().contains("actor.")
                                    && !activity.toString().contains("Kevin")
                                    && !activity.toString().contains("Black Shark")
                                    && !activity.toString().contains("老王"));
                    activeByType.merge(activity.activityType(), 1, Integer::sum);
                    if (activity.bias() == ParticipantActivityBias.UNKNOWN) unknownBiasSamples++;
                }
                maximumCurrent = Math.max(maximumCurrent, last.currentActivities().size());
                maximumHistory = Math.max(maximumHistory, last.historySize());
                activeSamples += last.currentActivities().size();
            }

            assertTrue(last != null);
            var metrics = runtime.publicIntelligenceMetrics();
            return new RunStats(
                    seed, ticks, maximumCurrent, maximumHistory, activeSamples,
                    unknownBiasSamples, activeByType,
                    metrics.l2CandidateCounts(), metrics.l2ActivationCounts(), metrics.l2ExpiryCounts(),
                    metrics.l2CoalescedCounts(), metrics.l2ConflictCounts(),
                    metrics.retainedRecordCount());
        }
    }

    private static void append(StringBuilder output, RunStats stats) {
        output.append(stats).append(System.lineSeparator());
    }

    private record RunStats(
            long seed,
            int ticks,
            int maximumCurrent,
            int maximumHistory,
            long activeSamples,
            long unknownBiasSamples,
            Map<ParticipantActivityType, Integer> activeByType,
            Map<ParticipantActivityType, Long> candidates,
            Map<ParticipantActivityType, Long> activations,
            Map<ParticipantActivityType, Long> expiries,
            Map<ParticipantActivityType, Long> coalesced,
            Map<ParticipantActivityType, Long> conflicts,
            int retainedHistory) {
        @Override
        public String toString() {
            StringBuilder result = new StringBuilder()
                    .append("seed=").append(seed)
                    .append(",ticks=").append(ticks)
                    .append(",activePer1000=").append(activeSamples * 1000.0 / ticks)
                    .append(",unknownBiasPer1000=").append(unknownBiasSamples * 1000.0 / ticks)
                    .append(",maxCurrent=").append(maximumCurrent)
                    .append(",maxHistory=").append(maximumHistory)
                    .append(",retainedHistory=").append(retainedHistory)
                    .append(",activeByType=").append(activeByType)
                    .append(System.lineSeparator());
            for (ParticipantActivityType type : ParticipantActivityType.values()) {
                long candidate = candidates.getOrDefault(type, 0L);
                long activation = activations.getOrDefault(type, 0L);
                long conflict = conflicts.getOrDefault(type, 0L);
                int active = activeByType.getOrDefault(type, 0);
                result.append("  ").append(type)
                        .append(" candidate=").append(candidate)
                        .append(" activation=").append(activation)
                        .append(" expiry=").append(expiries.getOrDefault(type, 0L))
                        .append(" coalesced=").append(coalesced.getOrDefault(type, 0L))
                        .append(" conflict=").append(conflict)
                        .append(" activeSamples=").append(active)
                        .append(" classification=").append(classification(
                                candidate, activation, active, ticks, conflict))
                        .append(System.lineSeparator());
            }
            return result.toString().stripTrailing();
        }
    }

    private static String classification(
            long candidate, long activation, int activeSamples, int ticks, long conflicts) {
        if (candidate == 0L) return "EVIDENCE_NOT_READY";
        if (activation == 0L) return "CANDIDATE_ONLY";
        if (conflicts >= Math.max(2L, candidate / 2L)) return "CONFLICT_HEAVY";
        if (activeSamples >= ticks) return "PERSISTENT_OR_SATURATED";
        return "COHERENT_BOUNDED";
    }
}
