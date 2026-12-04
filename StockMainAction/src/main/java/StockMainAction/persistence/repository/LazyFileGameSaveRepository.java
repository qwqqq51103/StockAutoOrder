package StockMainAction.persistence.repository;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Defers V1 save-directory creation until the first repository operation.
 * Application persistence gates can therefore reject unsupported sessions
 * before constructing the filesystem-backed repository.
 */
public final class LazyFileGameSaveRepository implements GameSaveRepository {
    private final Path saveDirectory;
    private volatile FileGameSaveRepository delegate;

    public LazyFileGameSaveRepository(Path saveDirectory) {
        this.saveDirectory = Objects.requireNonNull(saveDirectory, "saveDirectory");
    }

    @Override
    public SaveWriteResult save(SaveId saveId, byte[] contents) {
        return delegate().save(saveId, contents);
    }

    @Override
    public byte[] load(SaveId saveId) {
        return delegate().load(saveId);
    }

    @Override
    public List<SaveId> listSaveIds() {
        return delegate().listSaveIds();
    }

    @Override
    public void delete(SaveId saveId) {
        delegate().delete(saveId);
    }

    private FileGameSaveRepository delegate() {
        FileGameSaveRepository current = delegate;
        if (current != null) return current;
        synchronized (this) {
            current = delegate;
            if (current == null) {
                current = new FileGameSaveRepository(saveDirectory);
                delegate = current;
            }
            return current;
        }
    }
}
