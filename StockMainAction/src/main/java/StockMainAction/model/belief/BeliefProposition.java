package StockMainAction.model.belief;

import java.util.Objects;

/** Versioned proposition identity; runtime evidence never replaces it with a raw string. */
public record BeliefProposition(String namespace, String propositionId, String category, int version) {
    public BeliefProposition {
        namespace = requireNonBlank(namespace, "namespace");
        propositionId = requireNonBlank(propositionId, "propositionId");
        category = requireNonBlank(category, "category");
        if (version <= 0) throw new IllegalArgumentException("version must be positive");
    }

    public String qualifiedId() {
        return namespace + "." + propositionId + ".v" + version;
    }

    @Override
    public String toString() { return qualifiedId(); }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
