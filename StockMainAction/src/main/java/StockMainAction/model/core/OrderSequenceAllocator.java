package StockMainAction.model.core;

import java.util.Objects;

/**
 * World-owned allocator for order acceptance/time-priority sequences.
 *
 * <p>This class deliberately has no static counter and no internal lock.  Its
 * owner (currently {@link OrderBook}) serializes calls with the engine lock;
 * the mutable field is therefore part of the world's state rather than JVM
 * process state.  A caller that owns an allocator directly must provide its
 * own synchronization.</p>
 */
public final class OrderSequenceAllocator {
    private long lastAllocatedSequence;

    public OrderSequenceAllocator() {
        this(OrderSequenceState.initial());
    }

    public OrderSequenceAllocator(OrderSequenceState initialState) {
        this.lastAllocatedSequence = Objects.requireNonNull(
                initialState, "initialState").lastAllocatedSequence();
    }

    /** Allocates the next positive sequence, failing closed at Long.MAX_VALUE. */
    public long nextSequence() {
        if (lastAllocatedSequence == Long.MAX_VALUE) {
            throw new IllegalStateException(
                    "order sequence exhausted; refusing to wrap around");
        }
        lastAllocatedSequence++;
        return lastAllocatedSequence;
    }

    public long currentSequence() {
        return lastAllocatedSequence;
    }

    public OrderSequenceState captureState() {
        return new OrderSequenceState(lastAllocatedSequence);
    }

    /**
     * Restores a persisted high-water mark into a fresh or compatible owner.
     * The persisted value is authoritative and is never derived from the
     * supplied live-order maximum.
     */
    public void restoreState(OrderSequenceState state) {
        restoreState(state, OrderSequenceState.INITIAL_LAST_ALLOCATED_SEQUENCE);
    }

    /**
     * Restores after checking the largest sequence in the reconstructed
     * working-order set.  A restore cannot rewind an already-used allocator.
     */
    public void restoreState(OrderSequenceState state, long maxLiveSequence) {
        Objects.requireNonNull(state, "state");
        if (maxLiveSequence < OrderSequenceState.INITIAL_LAST_ALLOCATED_SEQUENCE) {
            throw new IllegalArgumentException("maximum live order sequence is invalid");
        }
        if (maxLiveSequence > state.lastAllocatedSequence()) {
            throw new IllegalArgumentException(
                    "persisted order sequence state is behind a working order");
        }
        if (state.lastAllocatedSequence() < lastAllocatedSequence) {
            throw new IllegalStateException(
                    "order sequence restore would rewind an active world");
        }
        lastAllocatedSequence = state.lastAllocatedSequence();
    }
}
