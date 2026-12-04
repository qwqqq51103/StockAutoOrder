package StockMainAction.model.intelligence.activity;

/** Direction of the observable activity pattern, never an actor instruction. */
public enum ParticipantActivityBias {
    BUY_SIDE,
    SELL_SIDE,
    TWO_SIDED,
    MIXED,
    NEUTRAL,
    UNKNOWN
}
