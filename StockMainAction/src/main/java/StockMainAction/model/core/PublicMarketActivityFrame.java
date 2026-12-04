package StockMainAction.model.core;

import java.util.List;
import java.util.Objects;

/** Immutable bounded snapshot of the public activity retained by one OrderBook. */
public record PublicMarketActivityFrame(
        List<PublicMarketActivityEvent> events,
        long latestSequence,
        long droppedEventCount,
        long lastDroppedTick,
        long earliestCompleteTick) {

    public PublicMarketActivityFrame(List<PublicMarketActivityEvent> events,
            long latestSequence, long droppedEventCount, long lastDroppedTick) {
        this(events, latestSequence, droppedEventCount, lastDroppedTick, 0);
    }

    public PublicMarketActivityFrame {
        events = events == null ? List.of() : List.copyOf(events);
        if (events.size() > PublicMarketActivityJournal.MAX_EVENTS
                || latestSequence < 0 || droppedEventCount < 0 || lastDroppedTick < -1
                || earliestCompleteTick < 0
                || (droppedEventCount == 0 && lastDroppedTick != -1)
                || (droppedEventCount > 0 && lastDroppedTick < 0)) {
            throw new IllegalArgumentException("invalid public market activity frame metadata");
        }
        long previousSequence = 0;
        for (PublicMarketActivityEvent event : events) {
            Objects.requireNonNull(event, "event");
            if (event.sequence() <= previousSequence || event.sequence() > latestSequence) {
                throw new IllegalArgumentException("public activity events are not ordered");
            }
            previousSequence = event.sequence();
        }
    }

    public static PublicMarketActivityFrame empty() {
        return new PublicMarketActivityFrame(List.of(), 0, 0, -1, 0);
    }

    public long firstRetainedSequence() {
        return events.isEmpty() ? 0 : events.get(0).sequence();
    }

    public long firstRetainedTick() {
        return events.isEmpty() ? -1 : events.get(0).logicalTick();
    }

    /** Whether all activity at or after a requested logical tick is still represented. */
    public boolean isCompleteFromTick(long firstTick) {
        if (firstTick < 0) throw new IllegalArgumentException("firstTick must not be negative");
        return firstTick >= earliestCompleteTick
                && (droppedEventCount == 0 || lastDroppedTick < firstTick);
    }
}
