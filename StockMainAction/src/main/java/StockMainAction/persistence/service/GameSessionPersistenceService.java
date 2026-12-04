package StockMainAction.persistence.service;

import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.codec.SaveCodecException;
import StockMainAction.persistence.repository.CareerStorageCapability;
import StockMainAction.persistence.repository.GameSaveRepository;
import StockMainAction.persistence.repository.SaveId;
import StockMainAction.persistence.repository.SaveWriteResult;
import StockMainAction.persistence.restore.DetachedRestoredGameSession;
import StockMainAction.persistence.restore.GameSessionSnapshotRestoreService;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * V1 orchestration for durable save/load.  Capture and final publish are
 * runtime-owned lifecycle boundaries; codec and repository work happen after
 * capture and before publish, outside the live gameplay lock.
 */
public final class GameSessionPersistenceService {
    private final GameSessionRuntime runtime;
    private final GameSessionSaveCodec codec;
    private final GameSaveRepository repository;
    private final Clock clock;

    public GameSessionPersistenceService(GameSessionRuntime runtime,
            GameSessionSaveCodec codec, GameSaveRepository repository, Clock clock) {
        this.runtime = Objects.requireNonNull(runtime, "runtime");
        this.codec = Objects.requireNonNull(codec, "codec");
        this.repository = Objects.requireNonNull(repository, "repository");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Captures at the runtime boundary, then encodes and writes after that
     * boundary has been released.  A successful result means the final target
     * file has been replaced.
     */
    public SaveResult save(SaveId saveId) {
        return save(saveId, (String) null);
    }

    /** Save with optional player-facing display metadata. */
    public SaveResult save(SaveId saveId, String displayName) {
        assertCareerStorageCapability();
        SaveId id = Objects.requireNonNull(saveId, "saveId");
        GameSessionSnapshot snapshot = runtime.captureSnapshot();
        GameSessionSaveCodec.EncodedSave encoded = codec.encode(snapshot, id, clock.instant(), displayName);
        SaveWriteResult write = repository.save(id, encoded.bytes());
        return new SaveResult(id, snapshot, encoded, write);
    }

    /** Generation-bound save used by the formal command gateway. */
    public SaveResult save(SaveId saveId, SessionGeneration expectedGeneration) {
        return save(saveId, null, expectedGeneration);
    }

    /** Generation-bound save with optional player-facing display metadata. */
    public SaveResult save(SaveId saveId, String displayName,
            SessionGeneration expectedGeneration) {
        assertCareerStorageCapability();
        SaveId id = Objects.requireNonNull(saveId, "saveId");
        SessionGeneration expected = Objects.requireNonNull(expectedGeneration, "expectedGeneration");
        GameSessionSnapshot snapshot = runtime.captureSnapshot(expected);
        GameSessionSaveCodec.EncodedSave encoded = codec.encode(snapshot, id, clock.instant(), displayName);
        SaveWriteResult write = repository.save(id, encoded.bytes());
        return new SaveResult(id, snapshot, encoded, write);
    }

    public SaveResult save(String saveId) {
        return save(SaveId.of(saveId));
    }

    public SaveResult save(String saveId, String displayName) {
        return save(SaveId.of(saveId), displayName);
    }

    /**
     * Lists save metadata without restoring or publishing any game session.
     * A malformed or unsupported slot remains visible as a bounded,
     * non-loadable inventory entry so one bad file cannot break the manager.
     */
    public List<SaveInventoryEntry> listSaves() {
        assertCareerStorageCapability();
        runtime.assertCurrentCareerPersistenceUnsupported();
        List<SaveInventoryEntry> result = new ArrayList<>();
        for (SaveId id : repository.listSaveIds()) {
            try {
                GameSessionSaveCodec.SaveMetadata metadata = codec.inspect(repository.load(id));
                result.add(metadata.snapshotSchemaVersion() == GameSessionSnapshot.SCHEMA_VERSION
                        ? SaveInventoryEntry.available(metadata)
                        : SaveInventoryEntry.inspectedButUnsupported(metadata));
            } catch (SaveCodecException exception) {
                result.add(SaveInventoryEntry.unreadable(id,
                        isUnsupported(exception) ? SaveInventoryStatus.UNSUPPORTED
                                : SaveInventoryStatus.UNREADABLE));
            } catch (RuntimeException exception) {
                result.add(SaveInventoryEntry.unreadable(id, SaveInventoryStatus.UNREADABLE));
            }
        }
        result.sort(Comparator
                .comparing(SaveInventoryEntry::savedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(entry -> entry.saveId().value()));
        return List.copyOf(result);
    }

    /** Deletes only the selected durable slot; the live runtime is untouched. */
    public void deleteSave(SaveId saveId) {
        assertCareerStorageCapability();
        SaveId id = Objects.requireNonNull(saveId, "saveId");
        runtime.assertCurrentCareerPersistenceUnsupported();
        repository.delete(id);
    }

    /** Reads and validates a save without touching any live runtime. */
    public GameSessionSaveCodec.DecodedSave read(SaveId saveId) {
        assertCareerStorageCapability();
        runtime.assertCurrentSessionPersistenceAllowed();
        return codec.decode(repository.load(Objects.requireNonNull(saveId, "saveId")));
    }

    /**
     * Reads and reconstructs detached state outside the live root lock, then
     * publishes only if the root generation is still the one observed before
     * disk I/O.  Any failure before publish leaves the live world untouched.
     */
    public LoadResult loadAndPublish(SaveId saveId) {
        assertCareerStorageCapability();
        SaveId id = Objects.requireNonNull(saveId, "saveId");
        runtime.assertCurrentSessionPersistenceAllowed();
        SessionGeneration expectedGeneration = runtime.currentGeneration();
        GameSessionSaveCodec.DecodedSave decoded = codec.decode(repository.load(id));
        DetachedRestoredGameSession detached = null;
        try {
            detached = GameSessionSnapshotRestoreService.restore(decoded.snapshot(), clock);
            SessionGeneration publishedGeneration = runtime.publish(detached, expectedGeneration);
            detached = null;
            return new LoadResult(id, decoded, publishedGeneration);
        } finally {
            if (detached != null) detached.close();
        }
    }

    /** Reads and publishes only against the caller's observed generation. */
    public LoadResult loadAndPublish(SaveId saveId, SessionGeneration expectedGeneration) {
        return loadAndPublish(saveId, expectedGeneration, -1L);
    }

    /** Loads only if the research revision confirmed by the player is unchanged. */
    public LoadResult loadAndPublish(SaveId saveId, SessionGeneration expectedGeneration,
            long expectedResearchRevision) {
        assertCareerStorageCapability();
        SaveId id = Objects.requireNonNull(saveId, "saveId");
        SessionGeneration expected = Objects.requireNonNull(expectedGeneration, "expectedGeneration");
        if (expectedResearchRevision < -1L) {
            throw new IllegalArgumentException("invalid expected research revision");
        }
        runtime.assertCurrentSessionPersistenceAllowed();
        GameSessionSaveCodec.DecodedSave decoded = codec.decode(repository.load(id));
        DetachedRestoredGameSession detached = null;
        try {
            detached = GameSessionSnapshotRestoreService.restore(decoded.snapshot(), clock);
            SessionGeneration publishedGeneration = expectedResearchRevision < 0
                    ? runtime.publish(detached, expected)
                    : runtime.publish(detached, expected, expectedResearchRevision);
            detached = null;
            return new LoadResult(id, decoded, publishedGeneration);
        } finally {
            if (detached != null) detached.close();
        }
    }

    public LoadResult loadAndPublish(String saveId) {
        return loadAndPublish(SaveId.of(saveId));
    }

    private void assertCareerStorageCapability() {
        // Decide from the live root before calling an externally supplied repository.
        // A repository override must not probe disk or self-assert STRICT_DURABLE for Career.
        runtime.assertCurrentCareerPersistenceUnsupported();
        CareerStorageCapability capability = Objects.requireNonNull(
                repository.careerStorageCapability(), "repository Career storage capability");
        runtime.assertCareerStorageCapability(capability);
    }

    private static boolean isUnsupported(SaveCodecException exception) {
        return exception.code() == SaveCodecException.Code.UNSUPPORTED_ENVELOPE_VERSION
                || exception.code() == SaveCodecException.Code.UNSUPPORTED_SNAPSHOT_VERSION;
    }

    public record SaveResult(
            SaveId saveId,
            GameSessionSnapshot snapshot,
            GameSessionSaveCodec.EncodedSave encoded,
            SaveWriteResult write) {
        public SaveResult {
            saveId = Objects.requireNonNull(saveId, "saveId");
            snapshot = Objects.requireNonNull(snapshot, "snapshot");
            encoded = Objects.requireNonNull(encoded, "encoded");
            write = Objects.requireNonNull(write, "write");
        }
    }

    public record LoadResult(
            SaveId saveId,
            GameSessionSaveCodec.DecodedSave decoded,
            SessionGeneration publishedGeneration) {
        public LoadResult {
            saveId = Objects.requireNonNull(saveId, "saveId");
            decoded = Objects.requireNonNull(decoded, "decoded");
            publishedGeneration = Objects.requireNonNull(publishedGeneration, "publishedGeneration");
        }
    }

    public enum SaveInventoryStatus {
        AVAILABLE,
        UNREADABLE,
        UNSUPPORTED
    }

    /** Detached persistence-side inventory projection; no live domain references. */
    public record SaveInventoryEntry(
            SaveId saveId,
            String displayName,
            Instant savedAt,
            long logicalTick,
            String symbol,
            String activeMode,
            double playerTotalAssets,
            int snapshotSchemaVersion,
            SaveInventoryStatus status) {
        public SaveInventoryEntry {
            saveId = Objects.requireNonNull(saveId, "saveId");
            displayName = displayName == null ? "" : displayName.strip();
            symbol = symbol == null ? "" : symbol.strip();
            activeMode = activeMode == null ? "" : activeMode.strip();
            status = Objects.requireNonNull(status, "status");
            if (status == SaveInventoryStatus.AVAILABLE) {
                Objects.requireNonNull(savedAt, "savedAt");
                if (logicalTick < 0 || snapshotSchemaVersion <= 0
                        || !Double.isFinite(playerTotalAssets)
                        && !Double.isNaN(playerTotalAssets)) {
                    throw new IllegalArgumentException("invalid available save metadata");
                }
            }
        }

        private static SaveInventoryEntry available(GameSessionSaveCodec.SaveMetadata metadata) {
            return new SaveInventoryEntry(metadata.saveId(), metadata.displayName(), metadata.savedAt(),
                    metadata.logicalTick(), metadata.symbol(), metadata.activeMode(),
                    metadata.playerTotalAssets(), metadata.snapshotSchemaVersion(),
                    SaveInventoryStatus.AVAILABLE);
        }

        private static SaveInventoryEntry inspectedButUnsupported(
                GameSessionSaveCodec.SaveMetadata metadata) {
            return new SaveInventoryEntry(metadata.saveId(), metadata.displayName(), metadata.savedAt(),
                    metadata.logicalTick(), metadata.symbol(), metadata.activeMode(),
                    metadata.playerTotalAssets(), metadata.snapshotSchemaVersion(),
                    SaveInventoryStatus.UNSUPPORTED);
        }

        private static SaveInventoryEntry unreadable(SaveId saveId, SaveInventoryStatus status) {
            return new SaveInventoryEntry(saveId, "", null, -1, "", "", Double.NaN, 0, status);
        }
    }
}
