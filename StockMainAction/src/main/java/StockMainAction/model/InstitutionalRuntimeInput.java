package StockMainAction.model;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.game.MarketEventDefinition;
import java.util.Objects;
import java.util.function.DoubleUnaryOperator;

/**
 * Immutable observation supplied to an institutional named-agent runtime.
 * Goal state is deliberately absent: the runtime owns Goal lifecycle and
 * enriches this observation only after tactical assessment and Goal mapping.
 */
public record InstitutionalRuntimeInput(
        String ownerAgentId,
        MarketSnapshot marketSnapshot,
        AccountSnapshot accountSnapshot,
        MarketEventDefinition.Effect eventEffect,
        int tick,
        InstitutionalOpenOrderSnapshot openOrders,
        DoubleUnaryOperator tickSizeProvider,
        DoubleUnaryOperator priceNormalizer) {

    public InstitutionalRuntimeInput {
        ownerAgentId = requireNonBlank(ownerAgentId, "ownerAgentId");
        marketSnapshot = Objects.requireNonNull(marketSnapshot, "marketSnapshot");
        accountSnapshot = Objects.requireNonNull(accountSnapshot, "accountSnapshot");
        eventEffect = eventEffect == null ? MarketEventDefinition.Effect.none() : eventEffect;
        openOrders = Objects.requireNonNull(openOrders, "openOrders");
        tickSizeProvider = Objects.requireNonNull(tickSizeProvider, "tickSizeProvider");
        priceNormalizer = Objects.requireNonNull(priceNormalizer, "priceNormalizer");
        if (tick < 0 || tick != marketSnapshot.tick()) {
            throw new IllegalArgumentException("institutional input tick is invalid");
        }
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).trim();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
