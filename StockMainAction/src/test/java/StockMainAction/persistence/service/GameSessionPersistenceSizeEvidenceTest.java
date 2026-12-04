package StockMainAction.persistence.service;

import static org.junit.Assert.assertTrue;

import StockMainAction.model.StockMarketModel;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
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

/** Emits durable V1 size and platform-mode evidence for the implementation report. */
public class GameSessionPersistenceSizeEvidenceTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void reportsRepresentativePayloadAndEnvelopeSizes() throws Exception {
        reportSize(42L, 500, "seed42-checkpoint500");
        reportSize(987_654L, 5_000, "seed987654-checkpoint5000");
    }

    private void reportSize(long seed, int ticks, String directoryName) throws Exception {
        Path directory = temporaryFolder.newFolder(directoryName).toPath();
        FileGameSaveRepository repository = new FileGameSaveRepository(directory);
        GameSessionSaveCodec codec = new GameSessionSaveCodec();
        try (StockMarketModel model = new StockMarketModel(seed, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            for (int tick = 0; tick < ticks; tick++) runtime.runSimulationTick();
            GameSessionPersistenceService.SaveResult result =
                    new GameSessionPersistenceService(runtime, codec, repository, CLOCK)
                            .save(SaveId.of("evidence"));
            assertTrue(result.encoded().payloadBytes() > 0);
            assertTrue(result.encoded().bytes().length <= codec.maxSaveBytes());
            System.out.println("PERSISTENCE_SIZE|seed=" + seed
                    + "|tick=" + ticks
                    + "|payloadBytes=" + result.encoded().payloadBytes()
                    + "|envelopeBytes=" + result.encoded().bytes().length
                    + "|replacement=" + result.write().replacementMode()
                    + "|directorySync=" + result.write().directorySyncMode());
        }
    }
}
