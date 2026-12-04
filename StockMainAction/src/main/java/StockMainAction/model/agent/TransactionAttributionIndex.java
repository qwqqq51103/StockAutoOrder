package StockMainAction.model.agent;

import StockMainAction.model.CareerTransactionHistoryOwnerSnapshot;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Bounded runtime sidecar for transaction-to-agent attribution.
 *
 * <p>It intentionally mirrors the existing bounded transaction journal
 * instead of introducing a persistent Transaction schema.</p>
 */
public final class TransactionAttributionIndex {
    private final int capacity;
    private final Map<String, TransactionAttribution> entries;
    private long recordCount;
    private long evictionCount;
    private boolean completeFromFreshBaseline = true;
    private final ArrayList<CareerTransactionHistoryOwnerSnapshot.AttributionHistoryEntry>
            archivedCareerEntries;
    private final ArrayList<CareerTransactionHistoryOwnerSnapshot.AttributionHistoryEntry>
            retainedCareerEntries;
    private Set<String> archivedCareerIds = new java.util.HashSet<>();
    private int archivedCareerIdsReservedFor;
    private long careerHighWater;
    private boolean careerHistoryComplete = true;

    /** Atomic retained rows and producer-retention evidence for trusted captures. */
    public record CaptureState(List<TransactionAttribution> entries, int capacity,
            long recordCount, long evictionCount, boolean completeFromFreshBaseline,
            List<CareerTransactionHistoryOwnerSnapshot.AttributionHistoryEntry>
                    archivedCareerEntries,
            List<CareerTransactionHistoryOwnerSnapshot.AttributionHistoryEntry>
                    retainedCareerEntries,
            long careerHighWater, boolean careerHistoryComplete) {
        public CaptureState {
            entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
            archivedCareerEntries = List.copyOf(Objects.requireNonNull(
                    archivedCareerEntries, "archivedCareerEntries"));
            retainedCareerEntries = List.copyOf(Objects.requireNonNull(
                    retainedCareerEntries, "retainedCareerEntries"));
            if (capacity <= 0 || entries.size() > capacity
                    || recordCount < entries.size() || evictionCount < 0
                    || careerHighWater < 0) {
                throw new IllegalArgumentException("transaction attribution capture state is invalid");
            }
            if (!archivedCareerEntries.isEmpty() || !retainedCareerEntries.isEmpty()
                    || careerHighWater != 0) {
                if (careerHighWater != archivedCareerEntries.size()
                                + (long) retainedCareerEntries.size()
                        || entries.size() != retainedCareerEntries.size()) {
                    throw new IllegalArgumentException(
                            "Career attribution archive metadata is invalid");
                }
            }
        }
    }

    public TransactionAttributionIndex(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive");
        }
        this.capacity = capacity;
        this.archivedCareerEntries = new ArrayList<>(Math.min(capacity, 10));
        this.retainedCareerEntries = new ArrayList<>(capacity);
        int mapCapacity = hashCapacityForExpectedSize(capacity);
        LinkedHashMap<String, TransactionAttribution> preallocated =
                new LinkedHashMap<>(mapCapacity);
        String sentinel = "\u0000CAREER_ATTRIBUTION_CAPACITY";
        preallocated.put(sentinel, null);
        preallocated.remove(sentinel);
        this.entries = preallocated;
    }

    public synchronized void record(TransactionAttribution attribution) {
        TransactionAttribution value = Objects.requireNonNull(attribution, "attribution");
        long nextRecordCount = Math.incrementExact(recordCount);
        String transactionId = value.getTransactionId();
        boolean insertNew = !transactionId.isBlank() && !entries.containsKey(transactionId);
        boolean evicts = insertNew && entries.size() == capacity;
        long nextEvictionCount = evicts ? Math.incrementExact(evictionCount) : evictionCount;
        if (!transactionId.isBlank()) {
            entries.remove(transactionId);
            entries.put(transactionId, value);
        }
        while (entries.size() > capacity) {
            entries.remove(entries.keySet().iterator().next());
        }
        recordCount = nextRecordCount;
        evictionCount = nextEvictionCount;
    }

    /** Reserves archive backing capacity before an irreversible Career settlement. */
    public synchronized void prepareCareerCapacity(long reservedHighWater) {
        if (reservedHighWater < careerHighWater) {
            throw new IllegalArgumentException("Career attribution high-water is invalid");
        }
        if (!careerHistoryComplete) {
            throw new IllegalStateException("Career attribution history is incomplete");
        }
        int archiveCapacity = (int) Math.min(Integer.MAX_VALUE - 8L,
                Math.max(0L, reservedHighWater - capacity));
        archivedCareerEntries.ensureCapacity(archiveCapacity);
        ensureArchivedCareerIdCapacity(archiveCapacity);
        retainedCareerEntries.ensureCapacity((int) Math.min(
                capacity, entries.size() + (reservedHighWater - careerHighWater)));
    }

    /** Records Career attribution against the common transaction-journal sequence. */
    public synchronized void recordCareer(TransactionAttribution attribution, long sequence) {
        TransactionAttribution value = Objects.requireNonNull(attribution, "attribution");
        String transactionId = value.getTransactionId();
        if (transactionId == null || transactionId.isBlank()
                || sequence != Math.addExact(careerHighWater, 1L)
                || entries.containsKey(transactionId)
                || archivedCareerIds.contains(transactionId)) {
            careerHistoryComplete = false;
            throw new IllegalStateException("Career transaction attribution identity differs");
        }
        long nextRecordCount = Math.incrementExact(recordCount);
        boolean evicts = entries.size() == capacity;
        long nextEvictionCount = evicts ? Math.incrementExact(evictionCount) : evictionCount;
        if (evicts) {
            CareerTransactionHistoryOwnerSnapshot.AttributionHistoryEntry oldest =
                    retainedCareerEntries.isEmpty() ? null : retainedCareerEntries.get(0);
            if (oldest == null || oldest.producerSequence() != sequence - capacity) {
                careerHistoryComplete = false;
                throw new IllegalStateException("Career attribution tail/archive boundary differs");
            }
            archivedCareerEntries.add(oldest);
            archivedCareerIds.add(oldest.value().transactionId());
            retainedCareerEntries.remove(0);
            String oldestId = entries.keySet().iterator().next();
            if (!oldestId.equals(oldest.value().transactionId())) {
                careerHistoryComplete = false;
                throw new IllegalStateException("Career attribution insertion order differs");
            }
            entries.remove(oldestId);
        }
        entries.put(transactionId, value);
        retainedCareerEntries.add(new CareerTransactionHistoryOwnerSnapshot.AttributionHistoryEntry(
                sequence, new CareerTransactionHistoryOwnerSnapshot.AttributionValue(
                        transactionId, value.getBuyerAgentId(), value.getSellerAgentId())));
        careerHighWater = sequence;
        recordCount = nextRecordCount;
        evictionCount = nextEvictionCount;
    }

    public synchronized void markCareerIncomplete() {
        careerHistoryComplete = false;
    }

    public synchronized Optional<TransactionAttribution> find(String transactionId) {
        return transactionId == null
                ? Optional.empty()
                : Optional.ofNullable(entries.get(transactionId));
    }

    public synchronized List<TransactionAttribution> all() {
        return List.copyOf(new ArrayList<>(entries.values()));
    }

    public synchronized CaptureState captureState() {
        return new CaptureState(List.copyOf(entries.values()), capacity,
                recordCount, evictionCount, completeFromFreshBaseline,
                archivedCareerEntries, retainedCareerEntries, careerHighWater,
                careerHistoryComplete);
    }

    /** Restore-only replacement preserving the captured insertion order exactly. */
    public synchronized void restoreAll(List<TransactionAttribution> restored) {
        if (restored == null || restored.size() > capacity) {
            throw new IllegalArgumentException("restored attribution history exceeds capacity");
        }
        LinkedHashMap<String, TransactionAttribution> replacement = new LinkedHashMap<>();
        for (TransactionAttribution attribution : restored) {
            TransactionAttribution value = Objects.requireNonNull(attribution, "attribution");
            String transactionId = value.getTransactionId();
            if (transactionId.isBlank() || replacement.putIfAbsent(transactionId, value) != null) {
                throw new IllegalArgumentException(
                        "restored attribution history has an empty or duplicate transaction id");
            }
        }
        entries.clear();
        entries.putAll(replacement);
        recordCount = entries.size();
        evictionCount = 0;
        completeFromFreshBaseline = false;
        archivedCareerEntries.clear();
        retainedCareerEntries.clear();
        archivedCareerIds.clear();
        careerHighWater = 0;
        careerHistoryComplete = false;
    }

    public synchronized int size() {
        return entries.size();
    }

    public int capacity() {
        return capacity;
    }

    public synchronized void clear() {
        entries.clear();
        recordCount = 0;
        evictionCount = 0;
        completeFromFreshBaseline = true;
        archivedCareerEntries.clear();
        retainedCareerEntries.clear();
        archivedCareerIds.clear();
        careerHighWater = 0;
        careerHistoryComplete = true;
    }

    private void ensureArchivedCareerIdCapacity(int expectedSize) {
        if (expectedSize <= archivedCareerIdsReservedFor) return;
        int hashCapacity = hashCapacityForExpectedSize(expectedSize);
        java.util.HashSet<String> reserved = new java.util.HashSet<>(hashCapacity);
        String sentinel = "\u0000CAREER_ARCHIVE_ID_CAPACITY";
        reserved.add(sentinel);
        reserved.remove(sentinel);
        reserved.addAll(archivedCareerIds);
        archivedCareerIds = reserved;
        archivedCareerIdsReservedFor = (int) (hashCapacity * 0.75f);
    }

    private static int hashCapacityForExpectedSize(long expectedSize) {
        if (expectedSize > Integer.MAX_VALUE - 8L) {
            throw new IllegalStateException(
                    "Career attribution history exceeds collection capacity");
        }
        int tableCapacity = 64;
        while ((long) (tableCapacity * 0.75f) < expectedSize) {
            if (tableCapacity == (1 << 30)) {
                throw new IllegalStateException("Career attribution index exceeds capacity");
            }
            tableCapacity <<= 1;
        }
        return tableCapacity;
    }

    public synchronized void restoreCareerHistory(
            List<TransactionAttribution> restored,
            List<CareerTransactionHistoryOwnerSnapshot.AttributionHistoryEntry> archived,
            List<CareerTransactionHistoryOwnerSnapshot.AttributionHistoryEntry> retained,
            long highWater) {
        Objects.requireNonNull(restored, "restored");
        Objects.requireNonNull(archived, "archived");
        Objects.requireNonNull(retained, "retained");
        if (!entries.isEmpty() || !archivedCareerEntries.isEmpty()
                || !retainedCareerEntries.isEmpty() || restored.size() > capacity
                || restored.size() != retained.size()
                || highWater != archived.size() + (long) retained.size()) {
            throw new IllegalArgumentException("Career attribution restore state is invalid");
        }
        ensureArchivedCareerIdCapacity(archived.size());
        long expected = 1L;
        java.util.HashSet<String> ids = new java.util.HashSet<>();
        for (CareerTransactionHistoryOwnerSnapshot.AttributionHistoryEntry entry : archived) {
            if (entry == null || entry.producerSequence() != expected++
                    || !ids.add(entry.value().transactionId())) {
                throw new IllegalArgumentException("Career archived attribution prefix is invalid");
            }
        }
        archivedCareerIds.addAll(ids);
        for (int index = 0; index < retained.size(); index++) {
            CareerTransactionHistoryOwnerSnapshot.AttributionHistoryEntry entry = retained.get(index);
            TransactionAttribution attribution = Objects.requireNonNull(
                    restored.get(index), "restored attribution");
            if (entry == null || entry.producerSequence() != expected++
                    || !ids.add(entry.value().transactionId())
                    || !attribution.getTransactionId().equals(entry.value().transactionId())) {
                throw new IllegalArgumentException("Career retained attribution suffix is invalid");
            }
            entries.put(attribution.getTransactionId(), attribution);
        }
        archivedCareerEntries.addAll(archived);
        retainedCareerEntries.addAll(retained);
        careerHighWater = highWater;
        recordCount = highWater;
        evictionCount = archived.size();
        completeFromFreshBaseline = true;
        careerHistoryComplete = true;
    }
}
