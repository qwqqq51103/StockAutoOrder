package StockMainAction.persistence.service;

import static org.junit.Assert.assertEquals;

import StockMainAction.model.StockMarketModel;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.repository.CareerStorageCapability;
import StockMainAction.persistence.repository.GameSaveRepository;
import StockMainAction.persistence.repository.LazyFileGameSaveRepository;
import StockMainAction.persistence.repository.SaveId;
import StockMainAction.persistence.repository.SaveWriteResult;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;

/** Career save/read/load entry points reject before touching the legacy repository. */
public class GameSessionPersistenceCareerGateTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Rule
    public final TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void saveReadAndLoadRejectCareerBeforeRepositoryIo() throws Exception {
        AtomicInteger repositoryCalls = new AtomicInteger();
        AtomicInteger capabilityChecks = new AtomicInteger();
        GameSaveRepository repository = new GameSaveRepository() {
            @Override
            public CareerStorageCapability careerStorageCapability() {
                capabilityChecks.incrementAndGet();
                return CareerStorageCapability.STRICT_DURABLE;
            }

            @Override
            public SaveWriteResult save(SaveId saveId, byte[] contents) {
                repositoryCalls.incrementAndGet();
                throw new AssertionError("Career save reached the repository");
            }

            @Override
            public byte[] load(SaveId saveId) {
                repositoryCalls.incrementAndGet();
                throw new AssertionError("Career read/load reached the repository");
            }

            @Override
            public List<SaveId> listSaveIds() {
                repositoryCalls.incrementAndGet();
                throw new AssertionError("Career inventory reached the repository");
            }

            @Override
            public void delete(SaveId saveId) {
                repositoryCalls.incrementAndGet();
                throw new AssertionError("Career deletion reached the repository");
            }

        };

        try (StockMarketModel model = StockMarketModel.createCareerSession(711L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            // Isolate the independent Career gate from its separately tested G-06 latch.
            setField(model, "anonymousPlayerTraceLatched", false);
            GameSessionPersistenceService service = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(), repository, CLOCK);

            expectCareerRejectedBeforeRepositoryAccess(capabilityChecks,
                    () -> service.save((SaveId) null));
            expectCareerRejectedBeforeRepositoryAccess(capabilityChecks,
                    () -> service.save(SaveId.of("career")));
            expectCareerRejectedBeforeRepositoryAccess(capabilityChecks,
                    () -> service.save(SaveId.of("career-generation"), "Career",
                            runtime.currentGeneration()));
            expectCareerRejectedBeforeRepositoryAccess(capabilityChecks,
                    () -> service.read(SaveId.of("career-read")));
            expectCareerRejectedBeforeRepositoryAccess(capabilityChecks,
                    () -> service.loadAndPublish(SaveId.of("career-load")));
            expectCareerRejectedBeforeRepositoryAccess(capabilityChecks, service::listSaves);
            expectCareerRejectedBeforeRepositoryAccess(capabilityChecks,
                    () -> service.deleteSave(SaveId.of("career-delete")));

            assertEquals(0, repositoryCalls.get());
            assertEquals(0, capabilityChecks.get());
        }
    }

    @Test
    public void careerRejectsBeforeLazyRepositoryTouchesExistingSaveDirectory() throws Exception {
        Path parent = temporaryFolder.newFolder("career-save-parent").toPath();
        Path saveDirectory = parent.resolve("saves");
        Files.createDirectories(saveDirectory);
        Path existingSlot = saveDirectory.resolve("career-lazy.save.json");
        byte[] existingSlotBytes = new byte[] {0x43, 0x41, 0x52, 0x45, 0x45, 0x52};
        Files.write(existingSlot, existingSlotBytes);
        List<String> existingEntries = listFileNames(saveDirectory);
        try (StockMarketModel model = StockMarketModel.createCareerSession(712L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            setField(model, "anonymousPlayerTraceLatched", false);
            GameSessionPersistenceService service = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(),
                    new LazyFileGameSaveRepository(saveDirectory), CLOCK);

            expectFailure(IllegalStateException.class,
                    () -> service.save(SaveId.of("career-lazy")));
            expectFailure(IllegalStateException.class,
                    () -> service.read(SaveId.of("career-lazy")));
            expectFailure(IllegalStateException.class,
                    () -> service.loadAndPublish(SaveId.of("career-lazy")));
            expectFailure(IllegalStateException.class, service::listSaves);
            expectFailure(IllegalStateException.class,
                    () -> service.deleteSave(SaveId.of("career-lazy")));

            org.junit.Assert.assertEquals(existingEntries, listFileNames(saveDirectory));
            org.junit.Assert.assertArrayEquals(existingSlotBytes, Files.readAllBytes(existingSlot));
        }
    }

    @Test
    public void careerGateStillRejectsWhenModelIsAlreadyRetired() throws Exception {
        AtomicInteger repositoryCalls = new AtomicInteger();
        GameSaveRepository repository = new GameSaveRepository() {
            @Override
            public SaveWriteResult save(SaveId saveId, byte[] contents) {
                repositoryCalls.incrementAndGet();
                return null;
            }

            @Override
            public byte[] load(SaveId saveId) {
                repositoryCalls.incrementAndGet();
                return new byte[0];
            }

            @Override
            public List<SaveId> listSaveIds() {
                repositoryCalls.incrementAndGet();
                return List.of();
            }

            @Override
            public void delete(SaveId saveId) {
                repositoryCalls.incrementAndGet();
            }
        };

        try (StockMarketModel model = StockMarketModel.createCareerSession(713L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            setField(model, "anonymousPlayerTraceLatched", false);
            GameSessionPersistenceService service = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(), repository, CLOCK);
            setField(model, "sessionRetired", true);
            try {
                expectFailure(IllegalStateException.class, service::listSaves);
                expectFailure(IllegalStateException.class,
                        () -> service.deleteSave(SaveId.of("career-closed-model")));
                assertEquals(0, repositoryCalls.get());
            } finally {
                setField(model, "sessionRetired", false);
            }
        }
    }

    @Test
    public void closedCareerRuntimeCanStillManageGlobalSaveSlots() throws Exception {
        AtomicInteger repositoryCalls = new AtomicInteger();
        GameSaveRepository repository = new GameSaveRepository() {
            @Override
            public SaveWriteResult save(SaveId saveId, byte[] contents) {
                repositoryCalls.incrementAndGet();
                return null;
            }

            @Override
            public byte[] load(SaveId saveId) {
                repositoryCalls.incrementAndGet();
                return new byte[0];
            }

            @Override
            public List<SaveId> listSaveIds() {
                repositoryCalls.incrementAndGet();
                return List.of();
            }

            @Override
            public void delete(SaveId saveId) {
                repositoryCalls.incrementAndGet();
            }
        };

        StockMarketModel model = StockMarketModel.createCareerSession(714L, CLOCK);
        GameSessionRuntime runtime = new GameSessionRuntime(model);
        setField(model, "anonymousPlayerTraceLatched", false);
        GameSessionPersistenceService service = new GameSessionPersistenceService(
                runtime, new GameSessionSaveCodec(), repository, CLOCK);
        runtime.close();

        service.listSaves();
        service.deleteSave(SaveId.of("closed-career-runtime"));
        assertEquals(2, repositoryCalls.get());
    }

    private static void setField(Object target, String name, Object value) throws Exception {
        Field field = StockMarketModel.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static List<String> listFileNames(Path directory) throws Exception {
        try (var entries = Files.list(directory)) {
            return entries.map(path -> path.getFileName().toString()).sorted().toList();
        }
    }

    private static void expectCareerRejectedBeforeRepositoryAccess(
            AtomicInteger capabilityChecks, Runnable operation) {
        int checksBefore = capabilityChecks.get();
        try {
            operation.run();
            org.junit.Assert.fail("Career must reject before the repository callback");
        } catch (IllegalStateException expected) {
            assertEquals(IllegalStateException.class, expected.getClass());
            boolean rejectedByCapabilityPreflight = false;
            for (StackTraceElement frame : expected.getStackTrace()) {
                if (GameSessionPersistenceService.class.getName().equals(frame.getClassName())
                        && "assertCareerStorageCapability".equals(frame.getMethodName())) {
                    rejectedByCapabilityPreflight = true;
                    break;
                }
            }
            org.junit.Assert.assertTrue(
                    "active Career must reject from the root check before the external callback",
                    rejectedByCapabilityPreflight);
        }
        assertEquals(checksBefore, capabilityChecks.get());
    }

    private static <T extends Throwable> T expectFailure(Class<T> expected, Runnable action) {
        try {
            action.run();
        } catch (Throwable failure) {
            if (expected.isInstance(failure)) return expected.cast(failure);
            throw new AssertionError(
                    "expected " + expected.getSimpleName() + " but got " + failure, failure);
        }
        throw new AssertionError("expected " + expected.getSimpleName());
    }
}
