package StockMainAction.model.belief;

import java.util.Objects;

/**
 * Stable belief subject identity. Display text is deliberately excluded from
 * equality and hashing so localisation or UI labels cannot change belief
 * ownership.
 */
public final class BeliefSubject implements Comparable<BeliefSubject> {
    private final BeliefSubjectKind kind;
    private final String stableKey;
    private final String displayLabel;

    private BeliefSubject(BeliefSubjectKind kind, String stableKey, String displayLabel) {
        this.kind = Objects.requireNonNull(kind, "kind");
        this.stableKey = requireNonBlank(stableKey, "stableKey");
        this.displayLabel = displayLabel == null || displayLabel.isBlank()
                ? this.stableKey : displayLabel.strip();
    }

    public static BeliefSubject of(BeliefSubjectKind kind, String stableKey) {
        return new BeliefSubject(kind, stableKey, stableKey);
    }

    public static BeliefSubject of(BeliefSubjectKind kind, String stableKey, String displayLabel) {
        return new BeliefSubject(kind, stableKey, displayLabel);
    }

    public static BeliefSubject market() {
        return of(BeliefSubjectKind.MARKET, "market");
    }

    public BeliefSubjectKind kind() { return kind; }
    public String stableKey() { return stableKey; }
    public String displayLabel() { return displayLabel; }

    @Override
    public int compareTo(BeliefSubject other) {
        int kindOrder = kind.name().compareTo(other.kind.name());
        return kindOrder != 0 ? kindOrder : stableKey.compareTo(other.stableKey);
    }

    @Override
    public boolean equals(Object value) {
        if (this == value) return true;
        if (!(value instanceof BeliefSubject other)) return false;
        return kind == other.kind && stableKey.equals(other.stableKey);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, stableKey);
    }

    @Override
    public String toString() {
        return kind.name().toLowerCase(java.util.Locale.ROOT) + ":" + stableKey;
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
