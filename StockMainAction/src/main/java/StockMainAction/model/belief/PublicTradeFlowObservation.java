package StockMainAction.model.belief;

/** Public trade-flow aggregate. It does not retain transaction identity. */
public record PublicTradeFlowObservation(long tick, int lastTradeVolume, double flowBias) {
    public PublicTradeFlowObservation {
        if (tick < 0 || lastTradeVolume < 0 || !Double.isFinite(flowBias)
                || flowBias < -1.0 || flowBias > 1.0) {
            throw new IllegalArgumentException("invalid public trade-flow observation");
        }
    }
}
