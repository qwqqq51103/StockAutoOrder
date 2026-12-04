package StockMainAction.model.intelligence;

import java.util.List;
import java.util.Objects;

/**
 * Detached formal-query result. Public depth and the current player's private
 * orders remain separate projections from the same pair of side copies.
 * Career's legacy best-volume fields mirror the public aggregated best level;
 * Legacy and Sandbox preserve their historical first-order quantity meaning.
 * In Career, use the public side availability to interpret those values.
 */
public record FormalTradingOrderBookFacts(
        PublicMarketOrderBookFacts publicBook,
        PlayerWorkingOrdersFacts playerWorkingOrders,
        FactAvailability playerWorkingOrdersAvailability,
        long legacyBestBidVolume,
        long legacyBestAskVolume) {
    public FormalTradingOrderBookFacts {
        publicBook = Objects.requireNonNull(publicBook, "publicBook");
        playerWorkingOrders = Objects.requireNonNull(playerWorkingOrders, "playerWorkingOrders");
        playerWorkingOrdersAvailability = Objects.requireNonNull(
                playerWorkingOrdersAvailability, "playerWorkingOrdersAvailability");
        if (playerWorkingOrdersAvailability == FactAvailability.UNAVAILABLE
                && !playerWorkingOrders.workingOrders().isEmpty()) {
            throw new IllegalArgumentException("unavailable player orders cannot expose partial values");
        }
        if (legacyBestBidVolume < 0 || legacyBestAskVolume < 0) {
            throw new IllegalArgumentException("legacy best-price quantities must not be negative");
        }
    }

    public static FormalTradingOrderBookFacts unavailable() {
        return new FormalTradingOrderBookFacts(PublicMarketOrderBookFacts.unavailable(),
                new PlayerWorkingOrdersFacts(List.of()), FactAvailability.UNAVAILABLE, 0, 0);
    }
}
