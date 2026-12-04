package StockMainAction.persistence.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.StockMarketModel;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.continuation.GameplayContinuationFingerprint;
import StockMainAction.persistence.repository.FileGameSaveRepository;
import StockMainAction.persistence.repository.GameSaveRepository;
import StockMainAction.persistence.repository.SaveId;
import StockMainAction.persistence.repository.SaveWriteResult;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import StockMainAction.persistence.session.SessionPublishException;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import StockMainAction.persistence.restore.DetachedRestoredGameSession;
import StockMainAction.persistence.restore.GameSessionSnapshotRestoreService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Durable save/load transaction and fresh-runtime continuation proof. */
public class GameSessionPersistenceServiceTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void loadFailureDoesNotMutateCurrentRuntime() throws Exception {
        Path directory = temporaryFolder.newFolder("transaction").toPath();
        FileGameSaveRepository repository = new FileGameSaveRepository(directory);
        GameSessionSaveCodec codec = new GameSessionSaveCodec();
        SaveId id = SaveId.of("checkpoint");
        try (StockMarketModel source = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime sourceRuntime = new GameSessionRuntime(source)) {
            GameSessionPersistenceService sourceService =
                    new GameSessionPersistenceService(sourceRuntime, codec, repository, CLOCK);
            sourceRuntime.runSimulationTick();
            sourceService.save(id);
        }

        Path file = directory.resolve(id.fileName());
        byte[] valid = Files.readAllBytes(file);
        valid[valid.length - 2] = (byte) (valid[valid.length - 2] ^ 0x01);
        Files.write(file, valid);
        try (StockMarketModel current = new StockMarketModel(1001L, CLOCK);
                GameSessionRuntime currentRuntime = new GameSessionRuntime(current)) {
            GameSessionPersistenceService currentService =
                    new GameSessionPersistenceService(currentRuntime, codec, repository, CLOCK);
            String before = GameplayContinuationFingerprint.fromModel(currentRuntime.currentModel());
            try {
                currentService.loadAndPublish(id);
                fail("expected corrupt save rejection");
            } catch (RuntimeException expected) {
                // The current root must remain the same object/state.
            }
            assertEquals(before, GameplayContinuationFingerprint.fromModel(currentRuntime.currentModel()));
            assertEquals(1L, currentRuntime.currentGeneration().value());
        }
    }

    @Test
    public void freshRuntimeDiskMatrixMatchesUninterruptedContinuation() throws Exception {
        Case[] cases = {
            new Case(42L, 500, 1_500),
            new Case(1_001L, 500, 1_500),
            new Case(20_260_911L, 500, 1_500),
            new Case(987_654L, 500, 1_500),
            new Case(987_654L, 2_500, 5_000),
            new Case(987_654L, 5_000, 10_000)
        };
        for (Case testCase : cases) assertDiskContinuation(testCase);
    }

    @Test
    public void diskDowntimeClockDoesNotChangeLogicalContinuation() throws Exception {
        Path directory = temporaryFolder.newFolder("downtime").toPath();
        FileGameSaveRepository repository = new FileGameSaveRepository(directory);
        GameSessionSaveCodec codec = new GameSessionSaveCodec();
        SaveId id = SaveId.of("downtime");
        Clock futureClock = Clock.fixed(Instant.parse("2026-09-15T00:00:00Z"), ZoneOffset.UTC);
        try (StockMarketModel control = new StockMarketModel(987_654L, CLOCK);
                StockMarketModel source = new StockMarketModel(987_654L, CLOCK)) {
            for (int tick = 0; tick < 500; tick++) {
                control.runSimulationTick();
                source.runSimulationTick();
            }
            try (GameSessionRuntime runtimeA = new GameSessionRuntime(source)) {
                new GameSessionPersistenceService(runtimeA, codec, repository, CLOCK).save(id);
            }
            try (StockMarketModel placeholder = new StockMarketModel(987_654L, futureClock);
                    GameSessionRuntime runtimeB = new GameSessionRuntime(placeholder)) {
                GameSessionPersistenceService serviceB =
                        new GameSessionPersistenceService(runtimeB, codec, repository, futureClock);
                serviceB.loadAndPublish(id);
                for (int tick = 501; tick <= 1_500; tick++) {
                    control.runSimulationTick();
                    runtimeB.runSimulationTick();
                    if (tick == 1_500 || tick % 100 == 0) {
                        assertEquals("downtime first divergence at tick " + tick,
                                GameplayContinuationFingerprint.fromModel(control),
                                GameplayContinuationFingerprint.fromModel(runtimeB.currentModel()));
                    }
                }
            }
        }
    }

    @Test
    public void loadRejectsStaleGenerationWithoutPublishingDetachedState() throws Exception {
        Path directory = temporaryFolder.newFolder("stale-generation").toPath();
        FileGameSaveRepository fileRepository = new FileGameSaveRepository(directory);
        GameSessionSaveCodec codec = new GameSessionSaveCodec();
        SaveId id = SaveId.of("checkpoint");
        try (StockMarketModel source = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime sourceRuntime = new GameSessionRuntime(source)) {
            new GameSessionPersistenceService(sourceRuntime, codec, fileRepository, CLOCK).save(id);
        }

        CountDownLatch loadEntered = new CountDownLatch(1);
        CountDownLatch releaseLoad = new CountDownLatch(1);
        GameSaveRepository blockingRepository = new GameSaveRepository() {
            @Override
            public SaveWriteResult save(SaveId saveId, byte[] contents) {
                return fileRepository.save(saveId, contents);
            }

            @Override
            public byte[] load(SaveId saveId) {
                loadEntered.countDown();
                await(releaseLoad);
                return fileRepository.load(saveId);
            }
        };
        try (StockMarketModel current = new StockMarketModel(1001L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(current)) {
            GameSessionPersistenceService service =
                    new GameSessionPersistenceService(runtime, codec, blockingRepository, CLOCK);
            java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newSingleThreadExecutor();
            try {
                java.util.concurrent.Future<GameSessionPersistenceService.LoadResult> load =
                        executor.submit(() -> service.loadAndPublish(id));
                assertTrue(loadEntered.await(5, TimeUnit.SECONDS));
                GameSessionSnapshot snapshot = runtime.captureSnapshot();
                try (DetachedRestoredGameSession detached =
                        GameSessionSnapshotRestoreService.restore(snapshot, CLOCK)) {
                    runtime.publish(detached);
                }
                releaseLoad.countDown();
                try {
                    load.get(5, TimeUnit.SECONDS);
                    fail("expected stale generation rejection");
                } catch (java.util.concurrent.ExecutionException exception) {
                    assertTrue(exception.getCause() instanceof SessionPublishException);
                    assertEquals(SessionPublishException.Code.STALE_SESSION_GENERATION,
                            ((SessionPublishException) exception.getCause()).code());
                }
                assertEquals(2L, runtime.currentGeneration().value());
                assertEquals(snapshot.semanticFingerprint(),
                        GameplayContinuationFingerprint.fromModel(runtime.currentModel()));
            } finally {
                releaseLoad.countDown();
                executor.shutdownNow();
                executor.awaitTermination(5, TimeUnit.SECONDS);
            }
        }
    }

    private void assertDiskContinuation(Case testCase) throws Exception {
        String label = testCase.seed() + "@" + testCase.checkpoint() + "->" + testCase.end();
        Path directory = temporaryFolder.newFolder("case-" + testCase.seed() + "-" + testCase.checkpoint())
                .toPath();
        FileGameSaveRepository repository = new FileGameSaveRepository(directory);
        GameSessionSaveCodec codec = new GameSessionSaveCodec();
        SaveId id = SaveId.of("checkpoint");
        try (StockMarketModel control = new StockMarketModel(testCase.seed(), CLOCK);
                StockMarketModel source = new StockMarketModel(testCase.seed(), CLOCK)) {
            for (int tick = 0; tick < testCase.checkpoint(); tick++) {
                control.runSimulationTick();
                source.runSimulationTick();
            }
            String sourcePrefix = GameplayContinuationFingerprint.fromModel(source);
            try (GameSessionRuntime runtimeA = new GameSessionRuntime(source)) {
                GameSessionPersistenceService serviceA =
                        new GameSessionPersistenceService(runtimeA, codec, repository, CLOCK);
                GameSessionPersistenceService.SaveResult saved = serviceA.save(id);
                assertEquals(testCase.checkpoint(), saved.encoded().logicalTick());
            }
            // A is closed and its object graph is no longer used for restore.
            try (StockMarketModel placeholder = new StockMarketModel(testCase.seed(), CLOCK);
                    GameSessionRuntime runtimeB = new GameSessionRuntime(placeholder)) {
                GameSessionPersistenceService serviceB =
                        new GameSessionPersistenceService(runtimeB, codec, repository, CLOCK);
                GameSessionPersistenceService.LoadResult loaded = serviceB.loadAndPublish(id);
                assertEquals(label, sourcePrefix,
                        GameplayContinuationFingerprint.fromModel(runtimeB.currentModel()));
                assertEquals(2L, loaded.publishedGeneration().value());
                for (int tick = testCase.checkpoint() + 1; tick <= testCase.end(); tick++) {
                    control.runSimulationTick();
                    runtimeB.runSimulationTick();
                    if (tick == testCase.end() || tick % 100 == 0) {
                        assertEquals(label + " first divergence at tick " + tick,
                                GameplayContinuationFingerprint.fromModel(control),
                                GameplayContinuationFingerprint.fromModel(runtimeB.currentModel()));
                    }
                }
            }
        }
    }

    private record Case(long seed, int checkpoint, int end) { }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) throw new AssertionError("barrier timeout");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(exception);
        }
    }
}
