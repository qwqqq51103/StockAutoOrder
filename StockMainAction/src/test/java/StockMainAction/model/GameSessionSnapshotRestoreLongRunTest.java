package StockMainAction.model;

import static org.junit.Assert.assertEquals;

import StockMainAction.persistence.restore.DetachedRestoredGameSession;
import StockMainAction.persistence.restore.GameSessionSnapshotRestoreService;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

/** Mandatory Phase 2F.2B capture/restore/recapture seed matrix. */
public class GameSessionSnapshotRestoreLongRunTest {
    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void formalSeedMatrixRoundTripsWithoutGameplayContinuation() {
        Case[] cases = {
            new Case(42L, 1_500),
            new Case(1_001L, 1_500),
            new Case(20_260_911L, 1_500),
            new Case(987_654L, 1_500),
            new Case(987_654L, 5_000)
        };

        for (Case testCase : cases) {
            String label = testCase.seed() + "x" + testCase.ticks();
            try (StockMarketModel live = new StockMarketModel(testCase.seed(), FIXED_CLOCK)) {
                for (int tick = 0; tick < testCase.ticks(); tick++) {
                    live.runSimulationTick();
                }
                GameSessionSnapshot source = live.captureSnapshot();

                try (DetachedRestoredGameSession restored =
                        GameSessionSnapshotRestoreService.restore(source, FIXED_CLOCK)) {
                    assertEquals(label, source.semanticFingerprint(), restored.restoredFingerprint());
                    assertEquals(label, source.semanticFingerprint(),
                            restored.model().captureSnapshot().semanticFingerprint());
                }
            }
        }
    }

    private record Case(long seed, int ticks) { }
}
