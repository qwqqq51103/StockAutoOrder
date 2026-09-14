package StockMainAction.model.agent;

import StockMainAction.model.bot.MarketSnapshot;

/** Runtime-only immutable risk evaluation trace for Kevin validation. */
public record KevinRiskTrace(
        int tick,
        String goalId,
        GoalState goalState,
        RiskRecoveryPolicy.State state,
        RiskRecoveryPolicy.Cause cause,
        boolean riskActive,
        boolean defensiveRequired,
        boolean recoverySafe,
        boolean resolved,
        boolean fallbackActive,
        int stableTicks,
        int pauseAgeTicks,
        double stopDistance,
        double price,
        double averageCost,
        double volatility,
        int totalStocks,
        int openOrderCount,
        double positionRatio,
        double unrealizedReturn) {

    public KevinRiskTrace {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        goalId = goalId == null ? "" : goalId.strip();
        state = java.util.Objects.requireNonNull(state, "state");
        cause = java.util.Objects.requireNonNull(cause, "cause");
        if (stableTicks < 0 || pauseAgeTicks < 0 || totalStocks < 0 || openOrderCount < 0) {
            throw new IllegalArgumentException("risk trace counters are invalid");
        }
        if (!Double.isFinite(stopDistance) || stopDistance < 0.0) {
            throw new IllegalArgumentException("stopDistance is invalid");
        }
    }

    public static KevinRiskTrace from(
            int tick,
            String goalId,
            GoalState goalState,
            RiskRecoveryPolicy.Evaluation evaluation,
            MarketSnapshot snapshot) {
        return new KevinRiskTrace(
                tick,
                goalId,
                goalState,
                evaluation.state(),
                evaluation.cause(),
                evaluation.riskActive(),
                evaluation.defensiveRequired(),
                evaluation.recoverySafe(),
                evaluation.resolved(),
                evaluation.fallbackActive(),
                evaluation.stableTicks(),
                evaluation.pauseAgeTicks(),
                evaluation.stopDistance(),
                finiteOrNaN(snapshot.price()),
                finiteOrNaN(snapshot.averageCost()),
                finiteOrNaN(snapshot.volatility()),
                Math.max(0, snapshot.totalStocks()),
                Math.max(0, snapshot.openOrderCount()),
                finiteOrNaN(snapshot.positionRatio()),
                finiteOrNaN(snapshot.unrealizedReturn()));
    }

    private static double finiteOrNaN(double value) {
        return Double.isFinite(value) ? value : Double.NaN;
    }
}
