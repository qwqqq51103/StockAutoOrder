package StockMainAction.model.intelligence;

/**
 * Stable, locale-neutral explanation identifiers.  UI translation belongs to a
 * detached presentation adapter, not to the domain signal.
 */
public enum SignalExplanationKey {
    PRICE_RECENT_TREND,
    VOLATILITY_RELATIVE_BASELINE,
    VOLUME_RELATIVE_BASELINE,
    TRADE_FLOW_AGGREGATE,
    ORDER_BOOK_VISIBLE_DEPTH,
    SPREAD_IN_TICKS,
    LIQUIDITY_RELATIVE_BASELINE,
    LARGE_TRADE_RELATIVE_BASELINE
}

