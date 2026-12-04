package StockMainAction.util.qch1;

/** Caller-owned accounting hook for QCH1 helper-managed Java arrays. */
@FunctionalInterface
public interface Qch1AllocationBudget {
    /** Reserves {@code bytes} before allocation and returns its lifetime lease. */
    Lease reserve(long bytes);

    @FunctionalInterface
    interface Lease {
        /** Releases this reservation. Implementations should make repeated close harmless. */
        void close();
    }
}
