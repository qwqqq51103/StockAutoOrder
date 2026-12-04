package StockMainAction.model.game;

/** Public facts captured when a Career trading day successfully closes. */
public record CareerCloseSummary(int day, double referencePrice, boolean hadTrade) {
    public CareerCloseSummary {
        if (day < 1) throw new IllegalArgumentException("day must be positive");
        if (!Double.isFinite(referencePrice) || referencePrice <= 0.0) {
            throw new IllegalArgumentException("referencePrice must be finite and positive");
        }
    }
}
