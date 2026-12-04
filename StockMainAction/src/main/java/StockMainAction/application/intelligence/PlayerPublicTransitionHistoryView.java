package StockMainAction.application.intelligence;

import java.util.List;
import java.util.Objects;

/** Immutable read result with explicit retention completeness metadata. */
public record PlayerPublicTransitionHistoryView(
        long generation,
        List<PlayerPublicTransitionRecord> records,
        PlayerPublicTransitionCursor nextCursor,
        boolean historyCompleteSinceCursor,
        long droppedCount,
        long sourceTick) {

    public PlayerPublicTransitionHistoryView {
        if (generation < 1 || droppedCount < 0 || sourceTick < 0) {
            throw new IllegalArgumentException("invalid history view metadata");
        }
        records = records == null ? List.of() : List.copyOf(records);
        nextCursor = Objects.requireNonNull(nextCursor, "nextCursor");
        if (nextCursor.generation() != generation) {
            throw new IllegalArgumentException("next cursor generation mismatch");
        }
        for (PlayerPublicTransitionRecord record : records) {
            Objects.requireNonNull(record, "record");
            if (record.generation() != generation) {
                throw new IllegalArgumentException("record generation mismatch");
            }
        }
    }

    /** Creates an empty, complete history view for a newly bound generation. */
    public static PlayerPublicTransitionHistoryView empty(long generation, long sourceTick) {
        return new PlayerPublicTransitionHistoryView(
                generation, List.of(), PlayerPublicTransitionCursor.atStart(generation),
                true, 0L, sourceTick);
    }
}
