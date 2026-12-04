package StockMainAction.model.intelligence;

import java.util.List;
import java.util.Objects;

/**
 * Bounded scalar trade observations copied by the model for public market
 * intelligence. No transaction, order, trader, or account reference escapes.
 */
public record PublicMarketTradeFacts(
        List<TradeSample> trades,
        FactAvailability availability,
        PublicMarketFactFrame.FactCoverage coverage) {
    public static final int LIMIT = PublicMarketFactFrame.MAX_HISTORY;

    public PublicMarketTradeFacts(List<TradeSample> trades) {
        this(trades, FactAvailability.AVAILABLE,
                PublicMarketFactFrame.FactCoverage.RECENT_BOUNDED_WINDOW_ONLY);
    }

    public static PublicMarketTradeFacts unavailable() {
        return new PublicMarketTradeFacts(List.of(), FactAvailability.UNAVAILABLE,
                PublicMarketFactFrame.FactCoverage.UNAVAILABLE);
    }

    public PublicMarketTradeFacts {
        trades = List.copyOf(Objects.requireNonNull(trades, "trades"));
        availability = Objects.requireNonNull(availability, "availability");
        coverage = Objects.requireNonNull(coverage, "coverage");
        if (trades.size() > LIMIT) {
            throw new IllegalArgumentException("trade facts exceed bounded history");
        }
        for (TradeSample trade : trades) Objects.requireNonNull(trade, "trade");
        if (availability == FactAvailability.AVAILABLE
                ? coverage != PublicMarketFactFrame.FactCoverage.RECENT_BOUNDED_WINDOW_ONLY
                : !trades.isEmpty() || coverage != PublicMarketFactFrame.FactCoverage.UNAVAILABLE) {
            throw new IllegalArgumentException("trade facts coverage does not match availability");
        }
    }

    public record TradeSample(
            double price,
            int volume,
            int actualVolume,
            boolean buyerInitiated) {
    }
}
