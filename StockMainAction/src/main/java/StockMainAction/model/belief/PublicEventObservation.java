package StockMainAction.model.belief;

/**
 * Delivered public event projection. Raw Effect/Impact, target-specific
 * intensity, future events and undelivered events are intentionally absent.
 */
public record PublicEventObservation(
        long tick,
        String publicLabel,
        String category,
        boolean delivered,
        String boundedSummary) {
    public PublicEventObservation {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        publicLabel = publicLabel == null ? "" : publicLabel.strip();
        category = category == null ? "NONE" : category.strip();
        boundedSummary = boundedSummary == null ? "" : boundedSummary.strip();
    }
}
