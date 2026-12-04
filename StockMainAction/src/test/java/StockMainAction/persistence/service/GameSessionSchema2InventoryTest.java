package StockMainAction.persistence.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import StockMainAction.model.Schema2SnapshotValidationBridge;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.codec.Schema2CodecValidationBridge;
import StockMainAction.persistence.repository.FileGameSaveRepository;
import StockMainAction.persistence.repository.SaveId;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Schema-aware inventory metadata stays separate from loadability. */
public class GameSessionSchema2InventoryTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void listPreservesSchemaTwoMetadataButKeepsFormalLoadGateClosed() throws Exception {
        Path directory = temporaryFolder.newFolder("schema-two-inventory").toPath();
        FileGameSaveRepository repository = new FileGameSaveRepository(directory);
        GameSessionSaveCodec codec = new GameSessionSaveCodec();
        SaveId id = SaveId.of("schema-two");
        try (StockMarketModel source = new StockMarketModel(42L, CLOCK)) {
            source.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            var snapshot = Schema2SnapshotValidationBridge.capture(source);
            byte[] bytes = Schema2CodecValidationBridge.encode(codec, snapshot, id, CLOCK.instant()).bytes();
            repository.save(id, bytes);
        }

        try (StockMarketModel current = new StockMarketModel(1_001L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(current)) {
            GameSessionPersistenceService service =
                    new GameSessionPersistenceService(runtime, codec, repository, CLOCK);

            var entries = service.listSaves();

            assertEquals(1, entries.size());
            assertEquals(2, entries.get(0).snapshotSchemaVersion());
            assertEquals(GameSessionPersistenceService.SaveInventoryStatus.UNSUPPORTED,
                    entries.get(0).status());
            assertNotEquals("", entries.get(0).symbol());
        }
    }
}
