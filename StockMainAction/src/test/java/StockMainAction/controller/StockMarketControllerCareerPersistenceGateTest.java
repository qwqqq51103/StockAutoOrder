package StockMainAction.controller;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.fail;

import StockMainAction.model.StockMarketModel;
import StockMainAction.persistence.service.GameSessionPersistenceService;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class StockMarketControllerCareerPersistenceGateTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-11T00:00:00Z"), ZoneOffset.UTC);

    @Rule
    public final TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void careerFormalPersistenceCompositionDoesNotCreateSaveDirectory() throws Exception {
        Path parent = temporaryFolder.newFolder("controller-save-parent").toPath();
        Path saveDirectory = parent.resolve("saves");
        try (StockMarketModel model = StockMarketModel.createCareerSession(715L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            GameSessionPersistenceService persistence = StockMarketController.createFormalPersistence(
                    runtime, saveDirectory, CLOCK);

            expectFailure(persistence::listSaves);
            expectFailure(() -> persistence.deleteSave(
                    StockMainAction.persistence.repository.SaveId.of("blocked")));

            assertFalse(Files.exists(saveDirectory));
        }
    }

    private static void expectFailure(Runnable operation) {
        try {
            operation.run();
            fail("Career persistence must reject before repository initialization");
        } catch (IllegalStateException expected) {
            // Rejected before LazyFileGameSaveRepository can create its delegate.
        }
    }
}
