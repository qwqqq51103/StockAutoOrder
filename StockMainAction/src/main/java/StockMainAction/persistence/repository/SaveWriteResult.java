package StockMainAction.persistence.repository;

import java.nio.file.Path;
import java.util.Objects;

/** Evidence returned after a save target has been replaced successfully. */
public record SaveWriteResult(
        SaveId saveId,
        Path target,
        long bytes,
        AtomicReplacementMode replacementMode,
        boolean fileForced,
        DirectorySyncMode directorySyncMode) {
    public SaveWriteResult {
        saveId = Objects.requireNonNull(saveId, "saveId");
        target = Objects.requireNonNull(target, "target");
        replacementMode = Objects.requireNonNull(replacementMode, "replacementMode");
        directorySyncMode = Objects.requireNonNull(directorySyncMode, "directorySyncMode");
        if (bytes < 0 || !fileForced) {
            throw new IllegalArgumentException("invalid save write result");
        }
    }
}
