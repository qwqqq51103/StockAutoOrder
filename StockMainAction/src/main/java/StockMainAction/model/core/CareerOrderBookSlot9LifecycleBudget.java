package StockMainAction.model.core;

import StockMainAction.model.game.CareerId;
import StockMainAction.util.qch1.Qch1AllocationBudget;
import java.util.Objects;

/** One allocation pool shared by a Career OrderBook slot-9 lifecycle. */
final class CareerOrderBookSlot9LifecycleBudget implements Qch1AllocationBudget {
    static final long MAX_BYTES = 256L * 1024 * 1024;

    private final CareerId careerId;
    private final long maximumBytes;
    private long usedBytes;

    CareerOrderBookSlot9LifecycleBudget(CareerId careerId) {
        this(careerId, MAX_BYTES);
    }

    CareerOrderBookSlot9LifecycleBudget(CareerId careerId, long maximumBytes) {
        this.careerId = Objects.requireNonNull(careerId, "careerId");
        if (maximumBytes <= 0 || maximumBytes > MAX_BYTES) {
            throw new IllegalArgumentException("Career slot-9 budget identity is invalid");
        }
        this.maximumBytes = maximumBytes;
    }

    CareerId careerId() { return careerId; }

    synchronized long usedBytes() { return usedBytes; }

    synchronized long remainingBytes() { return maximumBytes - usedBytes; }

    @Override
    public synchronized Lease reserve(long bytes) {
        if (bytes <= 0L || bytes > maximumBytes - usedBytes) {
            throw new IllegalStateException("Career slot-9 logical budget exceeded");
        }
        long nextUsedBytes = Math.addExact(usedBytes, bytes);
        Reservation reservation = new Reservation(this, bytes);
        usedBytes = nextUsedBytes;
        return reservation;
    }

    private synchronized void release(long bytes) {
        if (bytes <= 0L || bytes > usedBytes) {
            throw new IllegalStateException("Career slot-9 budget release is invalid");
        }
        usedBytes -= bytes;
    }

    private static final class Reservation implements Lease {
        private CareerOrderBookSlot9LifecycleBudget owner;
        private final long bytes;

        private Reservation(CareerOrderBookSlot9LifecycleBudget owner, long bytes) {
            this.owner = owner;
            this.bytes = bytes;
        }

        @Override
        public synchronized void close() {
            if (owner == null) return;
            CareerOrderBookSlot9LifecycleBudget prior = owner;
            owner = null;
            prior.release(bytes);
        }
    }
}
