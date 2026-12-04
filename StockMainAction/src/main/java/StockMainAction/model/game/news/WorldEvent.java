package StockMainAction.model.game.news;

import java.util.Objects;

/** 世界事件真值；不屬於任何已送達新聞的投影。 */
public record WorldEvent(
        String eventId,
        String kind,
        long occurredTick,
        long sequence,
        String truthDescription) {

    public WorldEvent {
        eventId = requireText(eventId, "eventId");
        kind = requireText(kind, "kind");
        truthDescription = requireText(truthDescription, "truthDescription");
        if (occurredTick < 0 || sequence <= 0) {
            throw new IllegalArgumentException("world-event ordering values are invalid");
        }
    }

    private static String requireText(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).trim();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
