package StockMainAction.model.belief;

import java.util.List;

/** Aggregated public order-book projection. Individual orders and owners are excluded. */
public record PublicOrderBookObservation(
        long tick,
        double bestBid,
        double bestAsk,
        int bidVolume,
        int askVolume,
        List<PriceLevel> publicLevels) {
    public PublicOrderBookObservation {
        if (tick < 0 || !Double.isFinite(bestBid) || !Double.isFinite(bestAsk)
                || bestBid < 0.0 || bestAsk < 0.0 || bidVolume < 0 || askVolume < 0) {
            throw new IllegalArgumentException("invalid public order-book observation");
        }
        publicLevels = publicLevels == null ? List.of() : List.copyOf(publicLevels);
    }

    public double spread() {
        return bestBid > 0.0 && bestAsk > 0.0 ? Math.max(0.0, bestAsk - bestBid) : 0.0;
    }

    public record PriceLevel(ObservedOrderSide side, double price, int volume) {
        public PriceLevel {
            if (side == null || !Double.isFinite(price) || price < 0.0 || volume < 0) {
                throw new IllegalArgumentException("invalid public price level");
            }
        }
    }
}
