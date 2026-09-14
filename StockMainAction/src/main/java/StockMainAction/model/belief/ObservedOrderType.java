package StockMainAction.model.belief;

public enum ObservedOrderType {
    LIMIT,
    MARKET,
    FOK,
    UNKNOWN;

    public static ObservedOrderType fromLabel(String value) {
        if (value == null) return UNKNOWN;
        try { return valueOf(value.strip().toUpperCase(java.util.Locale.ROOT)); }
        catch (IllegalArgumentException ex) { return UNKNOWN; }
    }
}
