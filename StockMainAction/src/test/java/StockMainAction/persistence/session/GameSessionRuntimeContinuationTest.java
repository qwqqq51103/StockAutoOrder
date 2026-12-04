package StockMainAction.persistence.session;

import static org.junit.Assert.assertEquals;

import StockMainAction.model.StockMarketModel;
import StockMainAction.persistence.continuation.GameplayContinuationFingerprint;
import StockMainAction.persistence.restore.DetachedRestoredGameSession;
import StockMainAction.persistence.restore.GameSessionSnapshotRestoreService;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

/** Deterministic uninterrupted-vs-restore/publish continuation proof. */
public class GameSessionRuntimeContinuationTest {
    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void shortContinuationMatchesAtEveryPostPublishTick() {
        assertContinuation(42L, 10, 60, true);
    }

    @Test
    public void formalContinuationMatrixMatchesAtRequiredCheckpoints() {
        Case[] cases = {
            new Case(42L, 500, 1_500),
            new Case(1_001L, 500, 1_500),
            new Case(20_260_911L, 500, 1_500),
            new Case(987_654L, 500, 1_500),
            new Case(987_654L, 2_500, 5_000),
            new Case(987_654L, 5_000, 10_000)
        };
        for (Case testCase : cases) {
            assertContinuation(testCase.seed(), testCase.checkpoint(), testCase.end(), false);
        }
    }

    private static void assertContinuation(long seed, int checkpoint, int end,
            boolean compareEveryTick) {
        String label = seed + "@" + checkpoint + "->" + end;
        try (StockMarketModel uninterrupted = new StockMarketModel(seed, FIXED_CLOCK);
                StockMarketModel placeholder = new StockMarketModel(seed, FIXED_CLOCK);
                GameSessionRuntime restoredRuntime = new GameSessionRuntime(placeholder)) {
            for (int tick = 0; tick < checkpoint; tick++) {
                uninterrupted.runSimulationTick();
            }
            GameSessionSnapshot source = uninterrupted.captureSnapshot();
            try (DetachedRestoredGameSession candidate =
                    GameSessionSnapshotRestoreService.restore(source, FIXED_CLOCK)) {
                restoredRuntime.publish(candidate);
                assertEquals(label + " publish must not mutate gameplay state",
                        GameplayContinuationFingerprint.fromSnapshot(source),
                        GameplayContinuationFingerprint.fromModel(restoredRuntime.currentModel()));

                for (int tick = checkpoint + 1; tick <= end; tick++) {
                    uninterrupted.runSimulationTick();
                    restoredRuntime.runSimulationTick();
                    if (compareEveryTick || tick == end || tick % 100 == 0) {
                        assertEquals(label + " first divergence at tick " + tick,
                                GameplayContinuationFingerprint.fromModel(uninterrupted),
                                GameplayContinuationFingerprint.fromModel(restoredRuntime.currentModel()));
                    }
                }
            }
        }
    }

    private record Case(long seed, int checkpoint, int end) { }
}
