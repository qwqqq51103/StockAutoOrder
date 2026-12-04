package StockMainAction.application.intelligence;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.StockMarketModel;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

/**
 * Phase 3B.3.4A.1 cadence proof.  Query frequency is varied while the
 * simulation-owned journal is allowed to run with the UI closed, once per
 * tick, ten times per tick, or at an irregular cadence.
 */
public class PublicIntelligenceCadenceImpactCharacterizationTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void queryFrequencyCannotChangeSimulationOwnedJournal() {
        for (long seed : new long[] {42L, 1001L, 20260911L, 987654L}) {
            RunStats none = run(seed, 1500, QueryMode.NONE);
            RunStats everyTick = run(seed, 1500, QueryMode.EVERY_TICK);
            RunStats tenTimes = run(seed, 1500, QueryMode.TEN_TIMES_PER_TICK);
            RunStats irregular = run(seed, 1500, QueryMode.IRREGULAR);

            assertEquals(none.authoritativeFingerprint(), everyTick.authoritativeFingerprint());
            assertEquals(none.authoritativeFingerprint(), tenTimes.authoritativeFingerprint());
            assertEquals(none.authoritativeFingerprint(), irregular.authoritativeFingerprint());
            assertEquals(none.journalFingerprint(), everyTick.journalFingerprint());
            assertEquals(none.journalFingerprint(), tenTimes.journalFingerprint());
            assertEquals(none.journalFingerprint(), irregular.journalFingerprint());
            assertEquals(1500L, none.l1Evaluations());
            assertEquals(1500L, none.l2Evaluations());
            assertEquals(1500L, none.journalPasses());
        }
    }

    @Test
    public void noQueryFastForwardRetainsTransitionsForLaterRead() {
        RunStats result = run(987654L, 5000, QueryMode.NONE);
        assertTrue("simulation-owned history must exist without UI queries",
                result.retainedRecords() > 0);
        assertTrue("long-run journal must expose retention loss explicitly",
                result.droppedCount() > 0);
        assertTrue(result.historyCompleteSinceStart() == (result.droppedCount() == 0));
    }

    private static RunStats run(long seed, int ticks, QueryMode mode) {
        try (StockMarketModel model = new StockMarketModel(seed, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            for (int tick = 1; tick <= ticks; tick++) {
                runtime.runSimulationTick();
                query(runtime, mode, tick);
            }
            var metrics = runtime.publicIntelligenceMetrics();
            var cursor = PlayerPublicTransitionCursor.atStart(runtime.currentGeneration().value());
            var history = runtime.readPublicTransitions(cursor);
            String journalFingerprint = runtime.readPublicMarketIntelligence()
                    + "|" + runtime.readParticipantActivity()
                    + "|" + history;
            String authoritativeFingerprint = model.getTimeStep()
                    + "|" + Double.toString(model.getStock().getPrice())
                    + "|" + model.getTransactionHistory().size()
                    + "|" + model.getLastTradeVolume();
            return new RunStats(
                    authoritativeFingerprint, journalFingerprint,
                    metrics.l1EvaluationCount(), metrics.l2EvaluationCount(),
                    metrics.journalProductionPassCount(), metrics.retainedRecordCount(),
                    metrics.droppedCount(), history.historyCompleteSinceCursor());
        }
    }

    private static void query(GameSessionRuntime runtime, QueryMode mode, int tick) {
        int count = switch (mode) {
            case NONE -> 0;
            case EVERY_TICK -> 1;
            case TEN_TIMES_PER_TICK -> 10;
            case IRREGULAR -> tick % 7 == 0 ? 3 : tick % 3 == 0 ? 1 : 0;
        };
        for (int index = 0; index < count; index++) {
            runtime.readPublicMarketIntelligence();
            runtime.readParticipantActivity();
            runtime.readPublicTransitions(runtime.publicIntelligenceHeadCursor());
        }
    }

    private enum QueryMode {
        NONE,
        EVERY_TICK,
        TEN_TIMES_PER_TICK,
        IRREGULAR
    }

    private record RunStats(
            String authoritativeFingerprint,
            String journalFingerprint,
            long l1Evaluations,
            long l2Evaluations,
            long journalPasses,
            int retainedRecords,
            long droppedCount,
            boolean historyCompleteSinceStart) {
    }
}
