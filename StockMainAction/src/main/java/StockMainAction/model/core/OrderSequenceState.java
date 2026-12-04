package StockMainAction.model.core;

/**
 * Immutable continuation data for an {@link OrderSequenceAllocator}.
 *
 * <p>The value is the last sequence allocated by one live market world.  Zero
 * is the only unallocated/fresh-world value; working orders must always carry
 * a positive sequence.</p>
 */
public record OrderSequenceState(long lastAllocatedSequence) {
    public static final long INITIAL_LAST_ALLOCATED_SEQUENCE = 0L;
    public static final long FIRST_SEQUENCE = 1L;

    public OrderSequenceState {
        if (lastAllocatedSequence < INITIAL_LAST_ALLOCATED_SEQUENCE) {
            throw new IllegalArgumentException(
                    "last allocated order sequence must not be negative");
        }
    }

    public static OrderSequenceState initial() {
        return new OrderSequenceState(INITIAL_LAST_ALLOCATED_SEQUENCE);
    }

    public boolean hasAllocatedSequence() {
        return lastAllocatedSequence > INITIAL_LAST_ALLOCATED_SEQUENCE;
    }
}
