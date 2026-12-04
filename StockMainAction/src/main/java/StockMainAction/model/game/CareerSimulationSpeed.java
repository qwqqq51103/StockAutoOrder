package StockMainAction.model.game;

/** Career scheduler speeds; they change wall-clock pacing only. */
public enum CareerSimulationSpeed {
    PAUSED(0),
    NORMAL(1_000),
    FAST(500),
    TURBO(250);

    private final int periodMillis;

    CareerSimulationSpeed(int periodMillis) {
        this.periodMillis = periodMillis;
    }

    public int getPeriodMillis() {
        return periodMillis;
    }

    public boolean isPaused() {
        return this == PAUSED;
    }
}
