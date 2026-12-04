package StockMainAction.model.game;

/** Career market phases that own whether logical trading ticks may advance. */
public enum CareerTradingPhase {
    PRE_MARKET,
    OPEN,
    INTRADAY,
    LATE,
    CLOSE_PENDING,
    AFTER_MARKET;

    public boolean acceptsTrading() {
        return this == OPEN || this == INTRADAY || this == LATE;
    }
}
