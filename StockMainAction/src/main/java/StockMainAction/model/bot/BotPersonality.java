package StockMainAction.model.bot;

public enum BotPersonality {
    BALANCED(1.00, StrategyArm.TREND),
    TREND_HUNTER(1.10, StrategyArm.TREND),
    CONTRARIAN(0.90, StrategyArm.MEAN_REVERSION),
    BREAKOUT_SCOUT(1.05, StrategyArm.BREAKOUT),
    LIQUIDITY_TRADER(0.80, StrategyArm.LIQUIDITY);

    private final double riskMultiplier;
    private final StrategyArm preferredArm;

    BotPersonality(double riskMultiplier, StrategyArm preferredArm) {
        this.riskMultiplier = riskMultiplier;
        this.preferredArm = preferredArm;
    }

    public double riskMultiplier() { return riskMultiplier; }
    public StrategyArm preferredArm() { return preferredArm; }

    public static BotPersonality forIndex(int index) {
        BotPersonality[] values = values();
        return values[Math.floorMod(index, values.length)];
    }
}
