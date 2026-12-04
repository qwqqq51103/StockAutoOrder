package StockMainAction.persistence.repository;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Same-JVM durable file repository for V1 saves.
 *
 * <p>Each slot is serialized by a per-slot lock.  The write path is
 * same-directory temp file, file force, then replace.  Cross-JVM locking is
 * intentionally not claimed by V1.</p>
 */
public final class FileGameSaveRepository implements GameSaveRepository {
    public static final long DEFAULT_MAX_SAVE_BYTES = 64L * 1024L * 1024L;

    private final Path saveDirectory;
    private final Path normalizedDirectory;
    private final long maxSaveBytes;
    private final ConcurrentMap<SaveId, ReentrantLock> slotLocks = new ConcurrentHashMap<>();

    /* Package-private test hook; it runs after force and before replacement. */
    private volatile RuntimeException beforeReplaceFailure;
    private volatile Runnable beforeReplaceHook;

    public FileGameSaveRepository(Path saveDirectory) {
        this(saveDirectory, DEFAULT_MAX_SAVE_BYTES);
    }

    public FileGameSaveRepository(Path saveDirectory, long maxSaveBytes) {
        this.saveDirectory = Objects.requireNonNull(saveDirectory, "saveDirectory").toAbsolutePath()
                .normalize();
        this.normalizedDirectory = this.saveDirectory;
        if (maxSaveBytes <= 0) throw new IllegalArgumentException("maxSaveBytes must be positive");
        this.maxSaveBytes = maxSaveBytes;
        try {
            Files.createDirectories(this.saveDirectory);
        } catch (IOException exception) {
            throw new SaveRepositoryException(SaveRepositoryException.Code.DIRECTORY_FAILED,
                    "cannot create save directory", exception);
        }
    }

    public Path saveDirectory() {
        return saveDirectory;
    }

    public long maxSaveBytes() {
        return maxSaveBytes;
    }

    @Override
    public SaveWriteResult save(SaveId saveId, byte[] contents) {
        SaveId id = requireSaveId(saveId);
        byte[] bytes = Objects.requireNonNull(contents, "contents");
        if (bytes.length > maxSaveBytes) {
            throw new SaveRepositoryException(SaveRepositoryException.Code.SAVE_TOO_LARGE,
                    "save exceeds repository limit: " + bytes.length);
        }
        ReentrantLock lock = slotLocks.computeIfAbsent(id, ignored -> new ReentrantLock(true));
        lock.lock();
        Path temporary = null;
        try {
            Path target = checkedTarget(id);
            Files.createDirectories(saveDirectory);
            temporary = Files.createTempFile(saveDirectory, "." + id.value() + ".", ".tmp");
            try (FileChannel channel = FileChannel.open(temporary,
                    StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                writeFully(channel, bytes);
                channel.force(true);
            }
            Runnable hook = beforeReplaceHook;
            if (hook != null) hook.run();
            RuntimeException injected = beforeReplaceFailure;
            if (injected != null) throw injected;

            AtomicReplacementMode replacementMode;
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
                replacementMode = AtomicReplacementMode.ATOMIC_MOVE;
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
                replacementMode = AtomicReplacementMode.BEST_EFFORT_ATOMIC_REPLACE;
            }
            temporary = null;
            DirectorySyncMode directorySync = forceDirectoryBestEffort();
            return new SaveWriteResult(id, target, bytes.length, replacementMode,
                    true, directorySync);
        } catch (SaveRepositoryException exception) {
            throw exception;
        } catch (AtomicMoveNotSupportedException exception) {
            throw new SaveRepositoryException(SaveRepositoryException.Code.ATOMIC_REPLACE_FAILED,
                    "atomic replacement failed", exception);
        } catch (IOException exception) {
            throw new SaveRepositoryException(SaveRepositoryException.Code.WRITE_FAILED,
                    "save write failed", exception);
        } catch (RuntimeException exception) {
            throw new SaveRepositoryException(SaveRepositoryException.Code.WRITE_FAILED,
                    "save write failed", exception);
        } finally {
            deleteOwnedTemporary(temporary);
            lock.unlock();
        }
    }

    @Override
    public byte[] load(SaveId saveId) {
        SaveId id = requireSaveId(saveId);
        ReentrantLock lock = slotLocks.computeIfAbsent(id, ignored -> new ReentrantLock(true));
        lock.lock();
        try {
            Path target = checkedTarget(id);
            if (!Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
                throw new SaveRepositoryException(SaveRepositoryException.Code.SAVE_NOT_FOUND,
                        "save does not exist: " + id.value());
            }
            if (Files.isSymbolicLink(target)) {
                throw new SaveRepositoryException(SaveRepositoryException.Code.PATH_ESCAPE,
                        "symbolic-link save target is not allowed");
            }
            long size = Files.size(target);
            if (size > maxSaveBytes) {
                throw new SaveRepositoryException(SaveRepositoryException.Code.SAVE_TOO_LARGE,
                        "save exceeds repository limit: " + size);
            }
            if (size > Integer.MAX_VALUE) {
                throw new SaveRepositoryException(SaveRepositoryException.Code.SAVE_TOO_LARGE,
                        "save cannot be represented in memory: " + size);
            }
            return Files.readAllBytes(target);
        } catch (SaveRepositoryException exception) {
            throw exception;
        } catch (IOException exception) {
            throw new SaveRepositoryException(SaveRepositoryException.Code.READ_FAILED,
                    "save read failed", exception);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public List<SaveId> listSaveIds() {
        try (var paths = Files.list(saveDirectory)) {
            List<SaveId> result = new ArrayList<>();
            paths.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    .map(path -> path.getFileName().toString())
                    .filter(name -> name.endsWith(".save.json"))
                    .map(name -> name.substring(0, name.length() - ".save.json".length()))
                    .forEach(name -> {
                        try {
                            result.add(SaveId.of(name));
                        } catch (IllegalArgumentException ignored) {
                            // Files outside the bounded slot vocabulary are
                            // not exposed as loadable inventory entries.
                        }
                    });
            result.sort(Comparator.comparing(SaveId::value));
            return List.copyOf(result);
        } catch (IOException exception) {
            throw new SaveRepositoryException(SaveRepositoryException.Code.READ_FAILED,
                    "save inventory could not be read", exception);
        }
    }

    @Override
    public void delete(SaveId saveId) {
        SaveId id = requireSaveId(saveId);
        ReentrantLock lock = slotLocks.computeIfAbsent(id, ignored -> new ReentrantLock(true));
        lock.lock();
        try {
            Path target = checkedTarget(id);
            if (!Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
                throw new SaveRepositoryException(SaveRepositoryException.Code.SAVE_NOT_FOUND,
                        "save does not exist: " + id.value());
            }
            if (Files.isSymbolicLink(target)) {
                throw new SaveRepositoryException(SaveRepositoryException.Code.PATH_ESCAPE,
                        "symbolic-link save target is not allowed");
            }
            Files.delete(target);
            forceDirectoryBestEffort();
        } catch (SaveRepositoryException exception) {
            throw exception;
        } catch (IOException exception) {
            throw new SaveRepositoryException(SaveRepositoryException.Code.WRITE_FAILED,
                    "save delete failed", exception);
        } finally {
            lock.unlock();
        }
    }

    /** Test-only failure injection point; no production code sets it. */
    void failBeforeReplaceForTests(RuntimeException failure) {
        beforeReplaceFailure = failure;
    }

    /** Test-only barrier; it is never installed by production callers. */
    void beforeReplaceHookForTests(Runnable hook) {
        beforeReplaceHook = hook;
    }

    private SaveId requireSaveId(SaveId id) {
        try {
            return Objects.requireNonNull(id, "saveId");
        } catch (RuntimeException exception) {
            throw new SaveRepositoryException(SaveRepositoryException.Code.INVALID_SAVE_ID,
                    "save id is required", exception);
        }
    }

    private Path checkedTarget(SaveId id) {
        Path target = normalizedDirectory.resolve(id.fileName()).normalize();
        if (!target.getParent().equals(normalizedDirectory)
                || !target.startsWith(normalizedDirectory)) {
            throw new SaveRepositoryException(SaveRepositoryException.Code.PATH_ESCAPE,
                    "save target escapes repository directory");
        }
        return target;
    }

    private static void writeFully(FileChannel channel, byte[] bytes) throws IOException {
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        while (buffer.hasRemaining()) channel.write(buffer);
    }

    private DirectorySyncMode forceDirectoryBestEffort() {
        try (FileChannel channel = FileChannel.open(saveDirectory, StandardOpenOption.READ)) {
            channel.force(true);
            return DirectorySyncMode.FORCED;
        } catch (IOException | UnsupportedOperationException exception) {
            return DirectorySyncMode.PLATFORM_LIMITED;
        }
    }

    private static void deleteOwnedTemporary(Path temporary) {
        if (temporary == null) return;
        try {
            Files.deleteIfExists(temporary);
        } catch (IOException ignored) {
            // The target was never replaced if this is a pre-rename failure.
            // A later bounded cleanup can remove an orphaned own-temp file.
        }
    }
}
