package StockMainAction.persistence.repository;

import java.util.List;

/**
 * Durable byte-oriented save boundary.  This interface deliberately knows
 * nothing about the game domain or snapshot DTOs.
 */
public interface GameSaveRepository {
    /**
     * Returns the Career durability capability for this repository target.
     * Implementations must answer from in-memory configuration only: this
     * method runs before any read, write, directory creation, or target probe.
     */
    default CareerStorageCapability careerStorageCapability() {
        return CareerStorageCapability.UNSUPPORTED;
    }

    SaveWriteResult save(SaveId saveId, byte[] contents);

    byte[] load(SaveId saveId);

    /**
     * Returns the bounded save-slot identifiers that are present in this
     * repository.  Implementations must not restore or publish a game session
     * while listing slots.
     *
     * <p>The default keeps existing test and compatibility repositories
     * source-compatible; the production file repository provides the
     * capability.</p>
     */
    default List<SaveId> listSaveIds() {
        throw new UnsupportedOperationException("save inventory is not supported");
    }

    /**
     * Deletes one save slot without touching the live session.  Production
     * callers should use the application/persistence facade rather than this
     * byte-oriented boundary directly.
     */
    default void delete(SaveId saveId) {
        throw new UnsupportedOperationException("save deletion is not supported");
    }
}
