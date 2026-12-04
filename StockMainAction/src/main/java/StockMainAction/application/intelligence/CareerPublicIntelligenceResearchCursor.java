package StockMainAction.application.intelligence;

import StockMainAction.model.game.CareerId;
import java.util.Objects;

/** Opaque detached continuation token issued by the Career research query. */
public final class CareerPublicIntelligenceResearchCursor {
    private final CareerId careerId;
    private final String producerKind;
    private final String producerInstance;
    private final long generation;
    private final long anchorHighWater;
    private final long nextSequenceExclusive;

    CareerPublicIntelligenceResearchCursor(CareerId careerId, String producerKind,
            String producerInstance, long generation, long anchorHighWater,
            long nextSequenceExclusive) {
        this.careerId = Objects.requireNonNull(careerId, "careerId");
        this.producerKind = required(producerKind, "producerKind");
        this.producerInstance = required(producerInstance, "producerInstance");
        if (generation < 1L || anchorHighWater < 0L || nextSequenceExclusive < 1L
                || nextSequenceExclusive > Math.addExact(anchorHighWater, 1L)) {
            throw new IllegalArgumentException("Career public-research cursor is invalid");
        }
        this.generation = generation;
        this.anchorHighWater = anchorHighWater;
        this.nextSequenceExclusive = nextSequenceExclusive;
    }

    public CareerId careerId() {
        return careerId;
    }

    public String producerKind() {
        return producerKind;
    }

    public String producerInstance() {
        return producerInstance;
    }

    public long generation() {
        return generation;
    }

    public long anchorHighWater() {
        return anchorHighWater;
    }

    public long nextSequenceExclusive() {
        return nextSequenceExclusive;
    }

    private static String required(String value, String field) {
        String result = Objects.requireNonNull(value, field).strip();
        if (result.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return result;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof CareerPublicIntelligenceResearchCursor cursor)) return false;
        return generation == cursor.generation && anchorHighWater == cursor.anchorHighWater
                && nextSequenceExclusive == cursor.nextSequenceExclusive
                && careerId.equals(cursor.careerId)
                && producerKind.equals(cursor.producerKind)
                && producerInstance.equals(cursor.producerInstance);
    }

    @Override
    public int hashCode() {
        return Objects.hash(careerId, producerKind, producerInstance, generation,
                anchorHighWater, nextSequenceExclusive);
    }
}
