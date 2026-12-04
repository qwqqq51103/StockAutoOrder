package StockMainAction.application.research;

/** Player-authored interpretation state; the application never infers it. */
public enum PlayerHypothesisStatus {
    OPEN,
    SUPPORTED,
    CONFIRMED,
    REFUTED,
    MISLEADING,
    INVALIDATED
}
