package StockMainAction.model.agent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Bounded runtime sidecar for transaction-to-agent attribution.
 *
 * <p>It intentionally mirrors the existing bounded transaction journal
 * instead of introducing a persistent Transaction schema.</p>
 */
public final class TransactionAttributionIndex {
    private final int capacity;
    private final Map<String, TransactionAttribution> entries = new LinkedHashMap<>();

    public TransactionAttributionIndex(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive");
        }
        this.capacity = capacity;
    }

    public synchronized void record(TransactionAttribution attribution) {
        TransactionAttribution value = Objects.requireNonNull(attribution, "attribution");
        if (value.getTransactionId().isBlank()) {
            return;
        }
        entries.remove(value.getTransactionId());
        entries.put(value.getTransactionId(), value);
        while (entries.size() > capacity) {
            entries.remove(entries.keySet().iterator().next());
        }
    }

    public synchronized Optional<TransactionAttribution> find(String transactionId) {
        return transactionId == null
                ? Optional.empty()
                : Optional.ofNullable(entries.get(transactionId));
    }

    public synchronized List<TransactionAttribution> all() {
        return List.copyOf(new ArrayList<>(entries.values()));
    }

    public synchronized int size() {
        return entries.size();
    }

    public synchronized void clear() {
        entries.clear();
    }
}
