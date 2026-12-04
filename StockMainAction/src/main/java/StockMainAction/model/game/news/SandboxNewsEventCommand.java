package StockMainAction.model.game.news;

import java.util.Objects;
import java.util.Optional;

/** Explicit Sandbox command that publishes one claim and optionally one world event. */
public record SandboxNewsEventCommand(
        String commandId,
        NewsArchetype archetype,
        Optional<WorldEventDraft> worldEvent,
        String newsId,
        NewsSourceClass sourceClass,
        String claim,
        NewsClaimPolarity claimPolarity,
        NewsItem.StatementType statementType) {

    public SandboxNewsEventCommand {
        commandId = requireText(commandId, "commandId");
        archetype = Objects.requireNonNull(archetype, "archetype");
        worldEvent = Objects.requireNonNull(worldEvent, "worldEvent");
        newsId = requireText(newsId, "newsId");
        sourceClass = Objects.requireNonNull(sourceClass, "sourceClass");
        claim = requireText(claim, "claim");
        claimPolarity = Objects.requireNonNull(claimPolarity, "claimPolarity");
        statementType = Objects.requireNonNull(statementType, "statementType");
    }

    private static String requireText(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).trim();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }

    public record WorldEventDraft(String eventId, String kind, String truthDescription) {
        public WorldEventDraft {
            eventId = requireText(eventId, "eventId");
            kind = requireText(kind, "kind");
            truthDescription = requireText(truthDescription, "truthDescription");
        }
    }
}
