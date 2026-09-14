package StockMainAction.model.strategy;

/** Concrete aggressiveness used when a proposal becomes an existing OrderIntent. */
public enum ExecutionStyle {
    PASSIVE,
    NORMAL,
    AGGRESSIVE,
    DEFENSIVE
}
