package StockMainAction.model.agent;

import java.util.Objects;

/**
 * Immutable public identity metadata for an important market actor.
 *
 * <p>This object deliberately does not own trading state. Cash, holdings,
 * orders, strategy state and account mutations remain on the delegated
 * legacy Trader and its UserAccount.</p>
 */
public record AgentIdentity(
        String agentId,
        String displayName,
        String category,
        String legacyTraderId,
        String legacyTraderType,
        boolean importantActor,
        String publicDescription) {

    public AgentIdentity {
        agentId = requireNonBlank(agentId, "agentId");
        displayName = requireNonBlank(displayName, "displayName");
        category = requireNonBlank(category, "category");
        legacyTraderId = requireNonBlank(legacyTraderId, "legacyTraderId");
        legacyTraderType = requireNonBlank(legacyTraderType, "legacyTraderType");
        publicDescription = requireNonBlank(publicDescription, "publicDescription");
    }

    public String getAgentId() {
        return agentId;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getCategory() {
        return category;
    }

    public String getLegacyTraderId() {
        return legacyTraderId;
    }

    public String getLegacyTraderType() {
        return legacyTraderType;
    }

    public boolean isImportantActor() {
        return importantActor;
    }

    public String getPublicDescription() {
        return publicDescription;
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return normalized;
    }
}
