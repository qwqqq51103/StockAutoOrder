package StockMainAction.model.belief;

/** Deterministic derived public signals. Indicators remain observation, not belief. */
public record DerivedMarketObservation(long tick, double spreadRatio, double orderBookImbalance) {
    public DerivedMarketObservation {
        if (tick < 0 || !Double.isFinite(spreadRatio) || !Double.isFinite(orderBookImbalance)
                || spreadRatio < 0.0 || orderBookImbalance < -1.0 || orderBookImbalance > 1.0) {
            throw new IllegalArgumentException("invalid derived market observation");
        }
    }
}
