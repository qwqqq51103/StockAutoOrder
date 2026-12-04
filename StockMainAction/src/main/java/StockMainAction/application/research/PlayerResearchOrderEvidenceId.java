package StockMainAction.application.research;

import java.util.Objects;

/** Opaque notebook-issued identity used to remove one attached order fact. */
public final class PlayerResearchOrderEvidenceId {
    private final long generation;
    private final long sequence;

    private PlayerResearchOrderEvidenceId(long generation, long sequence) {
        if (generation < 1 || sequence < 1) {
            throw new IllegalArgumentException("invalid order evidence identity");
        }
        this.generation = generation;
        this.sequence = sequence;
    }

    static PlayerResearchOrderEvidenceId issue(long generation, long sequence) {
        return new PlayerResearchOrderEvidenceId(generation, sequence);
    }

    public long generation() { return generation; }
    long sequence() { return sequence; }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof PlayerResearchOrderEvidenceId id
                && generation == id.generation && sequence == id.sequence;
    }

    @Override
    public int hashCode() { return Objects.hash(generation, sequence); }
}
