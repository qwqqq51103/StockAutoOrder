package StockMainAction.model.bot;

public enum MarketRegime {
    TREND_UP("上升趨勢"),
    TREND_DOWN("下降趨勢"),
    RANGE("區間盤整"),
    HIGH_VOLATILITY("高波動"),
    ILLIQUID("流動性不足");

    private final String displayName;

    MarketRegime(String displayName) { this.displayName = displayName; }
    public String displayName() { return displayName; }
}
