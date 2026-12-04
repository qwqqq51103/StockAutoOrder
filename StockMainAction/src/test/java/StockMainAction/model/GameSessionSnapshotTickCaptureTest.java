package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

/** Exercises capture at a post-settlement boundary after real simulation work. */
public class GameSessionSnapshotTickCaptureTest {
    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void captureAfterTicksIncludesDetachedContinuationState() {
        try (StockMarketModel model = new StockMarketModel(987654L, FIXED_CLOCK)) {
            for (int i = 0; i < 50; i++) model.runSimulationTick();

            GameSessionSnapshot snapshot = model.captureSnapshot();

            assertNotNull(snapshot);
            assertEquals(50L, snapshot.session().tick());
            assertTrue(snapshot.transactionJournal().records().size()
                    <= snapshot.transactionJournal().capacity());
            assertTrue(snapshot.rng().streams().size() > 0);
            assertTrue(snapshot.goalBeliefRisk().size() == snapshot.identities().size());
            assertEquals(snapshot.semanticFingerprint(), model.captureSnapshot().semanticFingerprint());
        }
    }
}
