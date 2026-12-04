package StockMainAction.model.intelligence;

import java.util.Objects;

/** Public participant labels without actor, account, or strategy references. */
public record PublicParticipantFacts(
        String participantId,
        String displayName,
        String category,
        String publicDescription,
        Scope scope) {
    public PublicParticipantFacts {
        participantId = requireText(participantId, "participantId");
        displayName = requireText(displayName, "displayName");
        category = requireText(category, "category");
        publicDescription = publicDescription == null ? "" : publicDescription.strip();
        scope = Objects.requireNonNull(scope, "scope");
        if (scope == Scope.STATIC_WORLD_ROSTER && !publicDescription.isEmpty()) {
            throw new IllegalArgumentException("static roster entries cannot expose descriptions");
        }
    }

    private static String requireText(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }

    public enum Scope {
        CURRENT_SESSION_PUBLIC_IDENTITY,
        STATIC_WORLD_ROSTER
    }
}
