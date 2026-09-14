package StockMainAction.model.agent;

import java.util.Objects;

/**
 * Explicit compatibility locator for an actor created by the legacy model.
 *
 * <p>The ordinal is intentionally kept here rather than scattered through
 * StockMarketModel. It is a migration locator only; it is not the stable
 * identity of the actor.</p>
 */
public record LegacyActorBinding(
        Kind kind,
        String legacyTraderId,
        String legacyTraderType,
        int ordinal) {

    public enum Kind {
        MAIN_FORCE,
        MARKET_MAKER,
        INSTITUTIONAL,
        RETAIL
    }

    public LegacyActorBinding {
        kind = Objects.requireNonNull(kind, "kind");
        legacyTraderId = requireNonBlank(legacyTraderId, "legacyTraderId");
        legacyTraderType = requireNonBlank(legacyTraderType, "legacyTraderType");
        if (ordinal <= 0) {
            throw new IllegalArgumentException("ordinal must be positive");
        }
    }

    public static LegacyActorBinding mainForce() {
        return new LegacyActorBinding(Kind.MAIN_FORCE, "MAIN_FORCE", "MAIN_FORCE", 1);
    }

    public static LegacyActorBinding marketMaker(int ordinal) {
        return new LegacyActorBinding(
                Kind.MARKET_MAKER,
                "MarketMaker" + requirePositiveOrdinal(ordinal),
                "MarketBehavior",
                ordinal);
    }

    public static LegacyActorBinding institutional(String traderType, int ordinal) {
        String type = requireNonBlank(traderType, "traderType");
        return new LegacyActorBinding(
                Kind.INSTITUTIONAL,
                type + "_" + requirePositiveOrdinal(ordinal),
                type,
                ordinal);
    }

    public static LegacyActorBinding retail(int ordinal) {
        return new LegacyActorBinding(
                Kind.RETAIL,
                "RetailInvestor" + requirePositiveOrdinal(ordinal),
                "RETAIL_INVESTOR",
                ordinal);
    }

    public Kind getKind() {
        return kind;
    }

    public String getLegacyTraderId() {
        return legacyTraderId;
    }

    public String getLegacyTraderType() {
        return legacyTraderType;
    }

    public int getOrdinal() {
        return ordinal;
    }

    private static int requirePositiveOrdinal(int value) {
        if (value <= 0) {
            throw new IllegalArgumentException("ordinal must be positive");
        }
        return value;
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return normalized;
    }
}
