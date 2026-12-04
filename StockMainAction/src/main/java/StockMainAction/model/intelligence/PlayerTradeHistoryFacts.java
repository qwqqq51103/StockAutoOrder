package StockMainAction.model.intelligence;

import java.util.List;
import java.util.Objects;

/** Detached, bounded facts for the current player's own recorded trades. */
public record PlayerTradeHistoryFacts(List<Entry> entries) {
    public static final int LIMIT = 100;

    public PlayerTradeHistoryFacts {
        entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
        for (Entry entry : entries) Objects.requireNonNull(entry, "entry");
        if (entries.size() > LIMIT) {
            throw new IllegalArgumentException("player trade window exceeds its bound");
        }
    }

    /** Identity flags preserve the existing research rule without exposing owners. */
    public record Entry(
            String transactionId,
            boolean projectionBuyer,
            boolean projectionSeller,
            boolean liveBuyerIsPlayer,
            boolean liveSellerIsPlayer,
            boolean restored,
            double price,
            int volume,
            long timestamp,
            long simulationTick,
            String buyerName,
            String sellerName) { }
}
