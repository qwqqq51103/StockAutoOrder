package StockMainAction.model.intelligence;

/** Typed directional meaning of a public signal; it is not an order instruction. */
public enum MarketSignalBias {
    UP,
    DOWN,
    BUY_PRESSURE,
    SELL_PRESSURE,
    BALANCED,
    NEUTRAL,
    UNKNOWN
}

