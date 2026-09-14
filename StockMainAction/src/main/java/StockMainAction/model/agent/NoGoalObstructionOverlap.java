package StockMainAction.model.agent;

/** Bounded overlap evidence between one NO_GOAL episode and open orders. */
public record NoGoalObstructionOverlap(
        int startTick,
        int endTick,
        int duration,
        int obstructionTicks,
        double obstructionOverlapRatio,
        boolean openAtSnapshot) {

    public NoGoalObstructionOverlap {
        if (startTick < 0 || endTick < startTick || duration < 1
                || obstructionTicks < 0 || obstructionTicks > duration
                || !Double.isFinite(obstructionOverlapRatio)
                || obstructionOverlapRatio < 0.0 || obstructionOverlapRatio > 1.0) {
            throw new IllegalArgumentException("invalid NO_GOAL obstruction overlap");
        }
        if (duration != endTick - startTick + 1
                || Math.abs(obstructionOverlapRatio - ((double) obstructionTicks / duration)) > 1e-9) {
            throw new IllegalArgumentException("NO_GOAL overlap metrics are inconsistent");
        }
    }
}
