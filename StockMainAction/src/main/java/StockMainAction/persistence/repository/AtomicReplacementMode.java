package StockMainAction.persistence.repository;

/** Actual replacement semantics observed for one file write. */
public enum AtomicReplacementMode {
    ATOMIC_MOVE,
    BEST_EFFORT_ATOMIC_REPLACE
}
