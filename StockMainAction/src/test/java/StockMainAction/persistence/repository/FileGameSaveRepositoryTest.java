package StockMainAction.persistence.repository;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Filesystem repository atomicity, bounds, and same-slot serialization. */
public class FileGameSaveRepositoryTest {
    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void firstSaveOverwriteAndTempCleanup() throws Exception {
        Path directory = temporaryFolder.newFolder("saves").toPath();
        FileGameSaveRepository repository = new FileGameSaveRepository(directory);
        SaveId id = SaveId.of("slot-1");

        SaveWriteResult first = repository.save(id, bytes("old"));
        SaveWriteResult second = repository.save(id, bytes("new"));

        assertArrayEquals(bytes("new"), repository.load(id));
        assertEquals(3L, second.bytes());
        assertTrue(second.fileForced());
        assertTrue(Files.exists(directory.resolve(id.fileName())));
        assertEquals(0L, Files.list(directory)
                .filter(path -> path.getFileName().toString().endsWith(".tmp"))
                .count());
        assertTrue(first.replacementMode() != null);
    }

    @Test
    public void failureBeforeReplacePreservesOldSaveAndCleansOwnTemp() throws Exception {
        Path directory = temporaryFolder.newFolder("failure").toPath();
        FileGameSaveRepository repository = new FileGameSaveRepository(directory);
        SaveId id = SaveId.of("slot-1");
        repository.save(id, bytes("old"));
        repository.failBeforeReplaceForTests(new IllegalStateException("injected"));
        try {
            repository.save(id, bytes("new"));
            fail("expected injected failure");
        } catch (SaveRepositoryException expected) {
            assertEquals(SaveRepositoryException.Code.WRITE_FAILED, expected.code());
        } finally {
            repository.failBeforeReplaceForTests(null);
        }
        assertArrayEquals(bytes("old"), repository.load(id));
        assertEquals(0L, Files.list(directory)
                .filter(path -> path.getFileName().toString().endsWith(".tmp"))
                .count());
    }

    @Test
    public void sameSlotConcurrentSavesAndLoadRaceObserveCompleteOldOrNewBytes() throws Exception {
        Path directory = temporaryFolder.newFolder("concurrent").toPath();
        FileGameSaveRepository repository = new FileGameSaveRepository(directory);
        SaveId id = SaveId.of("slot-1");
        byte[] oldBytes = bytes("old-value");
        byte[] left = bytes("left-value");
        byte[] right = bytes("right-value");
        repository.save(id, oldBytes);

        CountDownLatch saveEntered = new CountDownLatch(1);
        CountDownLatch releaseSave = new CountDownLatch(1);
        repository.beforeReplaceHookForTests(() -> {
            saveEntered.countDown();
            await(releaseSave);
        });
        ExecutorService executor = Executors.newFixedThreadPool(3);
        try {
            Future<SaveWriteResult> saving = executor.submit(() -> repository.save(id, left));
            assertTrue(saveEntered.await(5, TimeUnit.SECONDS));
            Future<byte[]> loading = executor.submit(() -> repository.load(id));
            Future<SaveWriteResult> competingSave = executor.submit(() -> repository.save(id, right));
            releaseSave.countDown();

            byte[] duringRace = loading.get(5, TimeUnit.SECONDS);
            saving.get(5, TimeUnit.SECONDS);
            competingSave.get(5, TimeUnit.SECONDS);
            assertTrue(java.util.Arrays.equals(oldBytes, duringRace)
                    || java.util.Arrays.equals(left, duringRace)
                    || java.util.Arrays.equals(right, duringRace));
            byte[] finalBytes = repository.load(id);
            assertTrue(java.util.Arrays.equals(left, finalBytes)
                    || java.util.Arrays.equals(right, finalBytes));
        } finally {
            repository.beforeReplaceHookForTests(null);
            releaseSave.countDown();
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    @Test
    public void invalidIdMissingSaveAndOversizedSaveAreTypedFailures() throws Exception {
        try {
            SaveId.of("../escape");
            fail("expected path traversal rejection");
        } catch (IllegalArgumentException expected) {
            // bounded token validation
        }
        Path directory = temporaryFolder.newFolder("bounds").toPath();
        FileGameSaveRepository repository = new FileGameSaveRepository(directory, 4);
        try {
            repository.load(SaveId.of("missing"));
            fail("expected missing save");
        } catch (SaveRepositoryException exception) {
            assertEquals(SaveRepositoryException.Code.SAVE_NOT_FOUND, exception.code());
        }
        try {
            repository.save(SaveId.of("large"), bytes("12345"));
            fail("expected oversized save");
        } catch (SaveRepositoryException exception) {
            assertEquals(SaveRepositoryException.Code.SAVE_TOO_LARGE, exception.code());
        }
    }

    @Test
    public void listsBoundedSaveIdsAndDeletesOnlySelectedSlot() throws Exception {
        Path directory = temporaryFolder.newFolder("inventory").toPath();
        FileGameSaveRepository repository = new FileGameSaveRepository(directory);
        repository.save(SaveId.of("older"), bytes("old"));
        repository.save(SaveId.of("newer"), bytes("new"));
        Files.writeString(directory.resolve("not-a-save.txt"), "ignored");

        assertEquals(java.util.List.of(SaveId.of("newer"), SaveId.of("older")),
                repository.listSaveIds());
        repository.delete(SaveId.of("older"));
        assertArrayEquals(bytes("new"), repository.load(SaveId.of("newer")));
        try {
            repository.load(SaveId.of("older"));
            fail("expected deleted save to be missing");
        } catch (SaveRepositoryException exception) {
            assertEquals(SaveRepositoryException.Code.SAVE_NOT_FOUND, exception.code());
        }
    }

    private static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) throw new AssertionError("barrier timeout");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError(exception);
        }
    }
}
