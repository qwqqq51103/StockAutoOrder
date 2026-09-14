package StockMainAction.model.belief;

public enum ObservedOrderStatus {
    NEW,
    OPEN,
    PARTIALLY_FILLED,
    FILLED,
    CANCELLED,
    REJECTED,
    UNKNOWN;

    /** Statuses that can still have a positive remaining quantity in the book. */
    public boolean working() {
        return this == NEW || this == OPEN || this == PARTIALLY_FILLED;
    }

    public boolean terminal() {
        return this == FILLED || this == CANCELLED || this == REJECTED;
    }

    public static ObservedOrderStatus fromLabel(String value) {
        if (value == null) return UNKNOWN;
        try { return valueOf(value.strip().toUpperCase(java.util.Locale.ROOT)); }
        catch (IllegalArgumentException ex) { return UNKNOWN; }
    }
}
