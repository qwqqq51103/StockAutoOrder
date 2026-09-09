package StockMainAction.model.core;

/** Immutable aggregated volumes for caller-supplied buy and sell price levels. */
public record OrderBookVolumeSnapshot(int[] buyVolumes, int[] sellVolumes) {
    public OrderBookVolumeSnapshot {
        if (buyVolumes == null || sellVolumes == null) {
            throw new IllegalArgumentException("Volume arrays are required");
        }
        buyVolumes = buyVolumes.clone();
        sellVolumes = sellVolumes.clone();
    }

    @Override
    public int[] buyVolumes() {
        return buyVolumes.clone();
    }

    @Override
    public int[] sellVolumes() {
        return sellVolumes.clone();
    }
}
