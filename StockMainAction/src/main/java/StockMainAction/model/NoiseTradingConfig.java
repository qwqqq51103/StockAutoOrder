package StockMainAction.model;

/** Baseline noise controls; adaptive multipliers apply to these values. */
public record NoiseTradingConfig(boolean enabled, int cooldownMin, int cooldownMax,
        int volumeMin, int volumeMax, double buyProbability, double marketProbability,
        double cancelProbability, double cancelDeviation) {
    public NoiseTradingConfig {
        cooldownMin = Math.max(1, Math.min(500, cooldownMin));
        cooldownMax = Math.max(cooldownMin, Math.min(500, cooldownMax));
        volumeMin = Math.max(1, Math.min(100000, volumeMin));
        volumeMax = Math.max(volumeMin, Math.min(100000, volumeMax));
        buyProbability = bounded(buyProbability, 0, 1, 0.5);
        marketProbability = bounded(marketProbability, 0, 1, 0.5);
        cancelProbability = bounded(cancelProbability, 0, 1, 0.12);
        cancelDeviation = bounded(cancelDeviation, 0.0001, 0.50, 0.015);
    }
    public static NoiseTradingConfig defaults() {
        return new NoiseTradingConfig(true, 1, 3, 10, 200, 0.5, 0.5, 0.12, 0.015);
    }
    private static double bounded(double x, double lo, double hi, double fallback) {
        return Double.isFinite(x) ? Math.max(lo, Math.min(hi, x)) : fallback;
    }
}
