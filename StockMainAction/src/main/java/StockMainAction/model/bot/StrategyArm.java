package StockMainAction.model.bot;

public enum StrategyArm {
    TREND("趨勢"),
    MEAN_REVERSION("均值回歸"),
    BREAKOUT("突破"),
    LIQUIDITY("流動性");

    private final String displayName;

    StrategyArm(String displayName) { this.displayName = displayName; }
    public String displayName() { return displayName; }
}
