package StockMainAction.application.formal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.StockMarketModel;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.repository.FileGameSaveRepository;
import StockMainAction.persistence.repository.SaveId;
import StockMainAction.persistence.service.GameSessionPersistenceService;
import StockMainAction.persistence.session.GameSessionRuntime;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class FormalTradingSaveFacadeTest {
    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void listsNewestFirstWithMetadataAndDoesNotRestoreLiveSession() throws Exception {
        Path directory = temporaryFolder.newFolder("save-manager").toPath();
        MutableClock clock = new MutableClock(Instant.parse("2026-09-20T00:00:00Z"));
        try (StockMarketModel model = new StockMarketModel(42L, clock);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FileGameSaveRepository repository = new FileGameSaveRepository(directory);
            GameSessionPersistenceService persistence = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(), repository, clock);
            FormalTradingSaveFacade facade = new FormalTradingSaveFacade(persistence);
            long generationBefore = runtime.currentGeneration().value();

            persistence.save(SaveId.of("older"), "第一局");
            clock.advance(Duration.ofSeconds(5));
            model.runSimulationTick();
            persistence.save(SaveId.of("newer"), "第二局");

            var saves = facade.listSaves();
            assertEquals(2, saves.size());
            assertEquals(SaveId.of("newer"), saves.get(0).saveId());
            assertEquals("第二局", saves.get(0).displayName());
            assertTrue(saves.get(0).tick() > saves.get(1).tick());
            assertEquals(model.getStock().getName(), saves.get(0).symbol());
            assertTrue(saves.get(0).playerTotalAssets() >= 0);
            assertEquals(generationBefore, runtime.currentGeneration().value());
            assertTrue(runtime.currentModel() == model);
        }
    }

    @Test
    public void malformedEntryIsVisibleButNotLoadableAndDeleteLeavesLiveSessionUntouched() throws Exception {
        Path directory = temporaryFolder.newFolder("invalid-save-manager").toPath();
        MutableClock clock = new MutableClock(Instant.parse("2026-09-20T00:00:00Z"));
        try (StockMarketModel model = new StockMarketModel(1001L, clock);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FileGameSaveRepository repository = new FileGameSaveRepository(directory);
            GameSessionPersistenceService persistence = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(), repository, clock);
            FormalTradingSaveFacade facade = new FormalTradingSaveFacade(persistence);
            persistence.save(SaveId.of("valid"), "可用存檔");
            GameSessionSaveCodec.EncodedSave futureEncoded = new GameSessionSaveCodec().encode(
                    model.captureSnapshot(), SaveId.of("future"), clock.instant(), "未來格式");
            ObjectMapper mapper = new ObjectMapper();
            ObjectNode futureEnvelope = (ObjectNode) mapper.readTree(futureEncoded.bytes());
            futureEnvelope.put("envelopeVersion", 2);
            repository.save(SaveId.of("future"), mapper.writeValueAsBytes(futureEnvelope));
            Files.write(directory.resolve("broken.save.json"),
                    "not-json".getBytes(StandardCharsets.UTF_8));

            var saves = facade.listSaves();
            assertEquals(3, saves.size());
            assertTrue(saves.stream().anyMatch(save -> save.status() == SaveGameSummary.Status.UNREADABLE));
            assertTrue(saves.stream().anyMatch(save -> save.status() == SaveGameSummary.Status.UNSUPPORTED));

            long generationBefore = runtime.currentGeneration().value();
            facade.deleteSave(SaveId.of("valid"));
            assertEquals(2, facade.listSaves().size());
            assertEquals(generationBefore, runtime.currentGeneration().value());
            assertTrue(runtime.currentModel() == model);
        }
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        private MutableClock(Instant current) {
            this.current = current;
        }

        private void advance(Duration amount) {
            current = current.plus(amount);
        }

        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return current; }
    }
}
