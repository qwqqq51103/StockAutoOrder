package StockMainAction.persistence;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.StockMarketModel;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.diagnostic.SnapshotStructuralDiff;
import StockMainAction.persistence.restore.DetachedRestoredGameSession;
import StockMainAction.persistence.restore.GameSessionSnapshotRestoreService;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.Test;

/**
 * FIX-3 regression evidence for live-clock journal state and bounded diff
 * diagnostics.  The production-like case deliberately uses a live clock;
 * fixed-clock persistence coverage remains in the Phase 2F test matrix.
 */
public class ProductionSmokeFix3PersistenceTest {
    @Test
    public void liveClockJournalCaptureRestoreRecapturePreservesCanonicalFingerprint() {
        Clock clock = Clock.systemUTC();
        try (StockMarketModel model = new StockMarketModel(987654L, clock)) {
            for (int tick = 0; tick < 500; tick++) model.runSimulationTick();
            GameSessionSnapshot source = model.captureSnapshot();
            assertTrue("production-like case must contain journal records",
                    source.transactionJournal().records().size() > 0);

            try (DetachedRestoredGameSession restored =
                    GameSessionSnapshotRestoreService.restore(source, clock)) {
                assertEquals(source.semanticFingerprint(), restored.restoredFingerprint());
                // The validator's recapture runs inside the frozen validation
                // clock and is represented by restoredFingerprint.  After
                // return the model is live again, so relative ages may move.
                GameSessionSnapshot recaptured = restored.model().captureSnapshot();
                assertEquals(source.transactionJournal().records().size(),
                        recaptured.transactionJournal().records().size());
            }
        }
    }

    @Test
    public void advancingClockMakesRestoreValidationWindowDriftDeterministic() {
        Clock clock = new AdvancingClock(2_000_000L);
        try (StockMarketModel model = new StockMarketModel(987654L, clock)) {
            for (int tick = 0; tick < 500; tick++) model.runSimulationTick();
            GameSessionSnapshot source = model.captureSnapshot();

            try (DetachedRestoredGameSession restored =
                    GameSessionSnapshotRestoreService.restore(source, clock)) {
                assertEquals(source.semanticFingerprint(), restored.restoredFingerprint());
            }
        }
    }

    @Test
    public void structuralDiffReportsFirstSnapshotFieldAndCategory() {
        GameSessionSnapshot.TransactionRecordSnapshot source = transaction(10L);
        GameSessionSnapshot.TransactionRecordSnapshot recaptured = transaction(11L);

        List<SnapshotStructuralDiff.Difference> differences = SnapshotStructuralDiff.compare(
                source, recaptured, 10);

        assertTrue(differences.stream().anyMatch(value ->
                value.path().endsWith(".ageMillisAtCapture")
                        && value.category() == SnapshotStructuralDiff.Category.DIFFERENT_VALUE));
    }

    @Test
    public void dynamicEliteTopologyStillRestoresWithLiveClock() {
        Clock clock = Clock.systemUTC();
        try (StockMarketModel model = new StockMarketModel(20260923L, clock)) {
            model.configureEliteBots(false, 2);
            for (int tick = 0; tick < 40; tick++) model.runSimulationTick();
            GameSessionSnapshot source = model.captureSnapshot();

            try (DetachedRestoredGameSession restored =
                    GameSessionSnapshotRestoreService.restore(source, clock)) {
                assertEquals(2, restored.model().getEliteBotCount());
                assertEquals(source.semanticFingerprint(), restored.restoredFingerprint());
            }
        }
    }

    @Test
    public void liveClockCodecRoundTripStillUsesStrictRestoreValidation() {
        Clock clock = Clock.systemUTC();
        GameSessionSaveCodec codec = new GameSessionSaveCodec();
        try (StockMarketModel model = new StockMarketModel(20260911L, clock)) {
            for (int tick = 0; tick < 120; tick++) model.runSimulationTick();
            GameSessionSnapshot source = model.captureSnapshot();
            GameSessionSnapshot decoded = codec.decode(codec.encode(
                    source, StockMainAction.persistence.repository.SaveId.of("fix3-live"),
                    Instant.now()).bytes()).snapshot();

            try (DetachedRestoredGameSession restored =
                    GameSessionSnapshotRestoreService.restore(decoded, clock)) {
                assertEquals(decoded.semanticFingerprint(), restored.restoredFingerprint());
            }
        }
    }

    private static GameSessionSnapshot.TransactionRecordSnapshot transaction(long age) {
        return new GameSessionSnapshot.TransactionRecordSnapshot(
                "transaction.fix3", 10L, 1_000L, 10.0, 2, "BUY", "LIMIT_BUY",
                "LIMIT_ORDER", "actor.personal", "actor.noise.1", "account.personal",
                "account.noise.1", "Personal", 10.0, 10.0, 0.0, 0.0, 2, 2,
                true, "", 10.0, 10.0, true, "TWSE_STRICT", age);
    }

    /** A deterministic wall-clock surrogate that advances on every read. */
    private static final class AdvancingClock extends Clock {
        private final AtomicLong millis;
        private final ZoneId zone;

        private AdvancingClock(long initialMillis) {
            this(new AtomicLong(initialMillis), ZoneOffset.UTC);
        }

        private AdvancingClock(AtomicLong millis, ZoneId zone) {
            this.millis = millis;
            this.zone = zone;
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new AdvancingClock(millis, zone);
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis());
        }

        @Override
        public long millis() {
            return millis.getAndIncrement();
        }
    }
}
