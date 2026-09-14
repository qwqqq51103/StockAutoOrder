package StockMainAction.model.belief;

/** Own-account projection using primitive values only. */
public record OwnAccountObservation(
        long tick,
        long availableCashCents,
        long frozenCashCents,
        int availableStocks,
        int frozenStocks) {
    public OwnAccountObservation {
        if (tick < 0 || availableCashCents < 0 || frozenCashCents < 0
                || availableStocks < 0 || frozenStocks < 0) {
            throw new IllegalArgumentException("invalid own-account observation");
        }
    }

    public long totalCashCents() { return Math.addExact(availableCashCents, frozenCashCents); }
    public int totalStocks() { return Math.addExact(availableStocks, frozenStocks); }
}
