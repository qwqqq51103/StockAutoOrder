package StockMainAction.model.belief;

/** Own execution/submission projection; no order or transaction identity is retained. */
public record OwnExecutionObservation(
        long tick,
        OwnExecutionKind kind,
        ObservedOrderSide side,
        ObservedOrderType type,
        double price,
        int volume,
        boolean accepted,
        String reason) {
    public OwnExecutionObservation {
        if (tick < 0 || kind == null || side == null || type == null || !Double.isFinite(price)
                || price < 0.0 || volume <= 0) {
            throw new IllegalArgumentException("invalid own execution observation");
        }
        reason = reason == null ? "" : reason.strip();
    }
}
