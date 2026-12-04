package StockMainAction.persistence.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.game.GameMode;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.repository.GameSaveRepository;
import StockMainAction.persistence.repository.SaveId;
import StockMainAction.persistence.repository.SaveWriteResult;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.Test;

public class GameSessionPersistenceServiceG06GateTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-05T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void saveReadAndLoadRejectBeforeRepositoryAccess() {
        CountingRepository repository = new CountingRepository();
        try (StockMarketModel model = StockMarketModel.createProductionSession(
                42L, CLOCK, GameMode.PRO);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            GameSessionPersistenceService service = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(), repository, CLOCK);
            expectFailure(() -> service.save(SaveId.of("blocked")));
            expectFailure(() -> service.read(SaveId.of("blocked")));
            expectFailure(() -> service.loadAndPublish(SaveId.of("blocked")));
            service.listSaves();
            service.deleteSave(SaveId.of("blocked"));
            assertEquals(0, repository.writeCount);
            assertEquals(0, repository.readCount);
            assertEquals(1, repository.inventoryCount);
            assertEquals(1, repository.deleteCount);
            assertEquals(1L, runtime.currentGeneration().value());

            model.close();
            service.listSaves();
            service.deleteSave(SaveId.of("closed-model"));
            assertEquals(2, repository.inventoryCount);
            assertEquals(2, repository.deleteCount);
        }
    }

    private static void expectFailure(Runnable operation) {
        try {
            operation.run();
            fail("G-06 persistence policy must reject the operation");
        } catch (RuntimeException expected) {
            // Expected before codec or repository activity.
        }
    }

    private static final class CountingRepository implements GameSaveRepository {
        private int writeCount;
        private int readCount;
        private int inventoryCount;
        private int deleteCount;

        @Override
        public SaveWriteResult save(SaveId saveId, byte[] contents) {
            writeCount++;
            return null;
        }

        @Override
        public byte[] load(SaveId saveId) {
            readCount++;
            return new byte[0];
        }

        @Override
        public List<SaveId> listSaveIds() {
            inventoryCount++;
            return List.of();
        }

        @Override
        public void delete(SaveId saveId) { deleteCount++; }
    }
}
