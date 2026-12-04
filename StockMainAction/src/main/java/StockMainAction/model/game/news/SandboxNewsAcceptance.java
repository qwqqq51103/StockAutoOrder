package StockMainAction.model.game.news;

import java.util.Objects;
import java.util.Optional;

/** Stable receipt returned for a newly accepted or idempotently replayed command. */
public record SandboxNewsAcceptance(
        String commandId,
        String newsId,
        Optional<String> worldEventId,
        long publishTick,
        long sequence) {

    public SandboxNewsAcceptance {
        commandId = requireText(commandId, "commandId");
        newsId = requireText(newsId, "newsId");
        worldEventId = Objects.requireNonNull(worldEventId, "worldEventId")
                .map(value -> requireText(value, "worldEventId"));
        if (publishTick < 0 || sequence <= 0) {
            throw new IllegalArgumentException("acceptance ordering values are invalid");
        }
    }

    private static String requireText(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).trim();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
