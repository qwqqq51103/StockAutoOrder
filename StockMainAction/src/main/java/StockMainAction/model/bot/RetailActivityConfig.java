package StockMainAction.model.bot;

/** Activity controls; portfolio safety limits remain independent. */
public record RetailActivityConfig(double signalScale, int maxCooldownTicks,
        int recoveryTicks, int orderLifetimeTicks, double largeOrderProbability,
        double largeBuyMin, double largeBuyMax) {
    public RetailActivityConfig {
        signalScale = bounded(signalScale, 0.25, 2, 1);
        maxCooldownTicks = Math.max(1, Math.min(1000, maxCooldownTicks));
        recoveryTicks = Math.max(30, Math.min(5000, recoveryTicks));
        orderLifetimeTicks = Math.max(1, Math.min(1000, orderLifetimeTicks));
        largeOrderProbability = bounded(largeOrderProbability, 0, 1, 0.22);
        largeBuyMin = bounded(largeBuyMin, 0.005, 0.015, 0.005);
        largeBuyMax = bounded(largeBuyMax, largeBuyMin, 0.015, 0.015);
    }
    public static RetailActivityConfig defaults() {
        return new RetailActivityConfig(1, 30, 180, 30, 0.22, 0.005, 0.015);
    }
    private static double bounded(double x, double lo, double hi, double fallback) {
        return Double.isFinite(x) ? Math.max(lo, Math.min(hi, x)) : fallback;
    }
}
