package StockMainAction.model.game.news;

/** 採納的 Sandbox 事件／消息原型。 */
public enum NewsArchetype {
    CONFIRMED_POSITIVE_FUNDAMENTAL,
    CONFIRMED_NEGATIVE_FUNDAMENTAL,
    MARKET_RUMOR,
    LIQUIDITY_SQUEEZE,
    /** Compatibility sentinel for pre-typed D.1 fixtures; production commands reject it. */
    UNSPECIFIED
}
