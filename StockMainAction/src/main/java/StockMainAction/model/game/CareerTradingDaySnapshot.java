package StockMainAction.model.game;

/** Immutable Career trading-day state exposed to model clients. */
public record CareerTradingDaySnapshot(
        int day,
        CareerTradingPhase phase,
        int tradingTicksCompleted,
        long phaseEpoch,
        boolean tradingFrozen,
        String freezeReason) {

    public CareerTradingDaySnapshot {
        if (day < 1) throw new IllegalArgumentException("day must be positive");
        if (phase == null) throw new IllegalArgumentException("phase is required");
        if (tradingTicksCompleted < 0 || tradingTicksCompleted > 1_200) {
            throw new IllegalArgumentException("tradingTicksCompleted must be in [0, 1200]");
        }
        if (phaseEpoch < 0) throw new IllegalArgumentException("phaseEpoch must be non-negative");
        freezeReason = freezeReason == null ? "" : freezeReason;
    }
}
