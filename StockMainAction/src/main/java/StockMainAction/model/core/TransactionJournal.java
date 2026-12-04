package StockMainAction.model.core;

import StockMainAction.model.CareerTransactionHistoryOwnerSnapshot;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Bounded, thread-safe journal of committed transactions. */
public final class TransactionJournal {
    private static final int INITIAL_ARCHIVE_CAPACITY = 10;
    private static final int MAX_ARRAY_SIZE = Integer.MAX_VALUE - 8;
    private final int capacity;
    private Deque<Transaction> transactions;
    private long appendCount;
    private long evictionCount;
    private boolean completeFromFreshBaseline = true;
    private final ArrayList<CareerTransactionHistoryOwnerSnapshot.TransactionHistoryEntry>
            archivedCareerTransactions = new ArrayList<>(INITIAL_ARCHIVE_CAPACITY);
    private Deque<CareerTransactionHistoryOwnerSnapshot.TransactionHistoryEntry>
            retainedCareerTransactions;
    private Set<String> careerTransactionIds = new HashSet<>();
    private int careerTransactionIdsReservedFor;
    private long careerHighWater;
    private long careerReservedHighWater;
    private long careerSettledHighWater;
    private int preparedCareerReservations;
    private boolean careerHistoryComplete = true;

    /** Atomic retained rows and producer-retention evidence for trusted captures. */
    public record CaptureState(List<Transaction> transactions, int capacity,
            long appendCount, long evictionCount, boolean completeFromFreshBaseline,
            List<CareerTransactionHistoryOwnerSnapshot.TransactionHistoryEntry>
                    archivedCareerTransactions,
            List<CareerTransactionHistoryOwnerSnapshot.TransactionHistoryEntry>
                    retainedCareerTransactions,
            long careerHighWater, boolean careerHistoryComplete) {
        public CaptureState {
            transactions = List.copyOf(Objects.requireNonNull(transactions, "transactions"));
            archivedCareerTransactions = List.copyOf(Objects.requireNonNull(
                    archivedCareerTransactions, "archivedCareerTransactions"));
            retainedCareerTransactions = List.copyOf(Objects.requireNonNull(
                    retainedCareerTransactions, "retainedCareerTransactions"));
            if (capacity <= 0 || transactions.size() > capacity
                    || appendCount < transactions.size() || evictionCount < 0
                    || careerHighWater < 0) {
                throw new IllegalArgumentException("transaction journal capture state is invalid");
            }
            if (!archivedCareerTransactions.isEmpty()
                    || !retainedCareerTransactions.isEmpty()
                    || careerHighWater != 0) {
                if (careerHighWater != archivedCareerTransactions.size()
                                + (long) retainedCareerTransactions.size()
                        || transactions.size() != retainedCareerTransactions.size()) {
                    throw new IllegalArgumentException(
                            "Career transaction journal archive metadata is invalid");
                }
            }
        }
    }

    public enum CareerReservationState { PREPARED, SETTLED, APPENDED, RELEASED, IN_DOUBT }

    /** Opaque single-use sequence reserved before a committed Career settlement. */
    public static final class CareerReservation {
        private final TransactionJournal owner;
        private final long sequence;
        private CareerReservationState state = CareerReservationState.PREPARED;

        private CareerReservation(TransactionJournal owner, long sequence) {
            this.owner = owner;
            this.sequence = sequence;
        }

        public long sequence() { return sequence; }
        public CareerReservationState state() { return state; }
    }

    public TransactionJournal(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive");
        }
        this.capacity = capacity;
        this.transactions = new ArrayDeque<>(capacity);
        this.retainedCareerTransactions = new ArrayDeque<>(capacity);
    }

    public synchronized void add(Transaction transaction) {
        Transaction value = Objects.requireNonNull(transaction, "transaction");
        long nextAppendCount = Math.incrementExact(appendCount);
        boolean evicts = transactions.size() == capacity;
        long nextEvictionCount = evicts ? Math.incrementExact(evictionCount) : evictionCount;
        transactions.addLast(value);
        while (transactions.size() > capacity) {
            transactions.removeFirst();
        }
        appendCount = nextAppendCount;
        evictionCount = nextEvictionCount;
    }

    /** Reserves sequence and archive growth before any Career settlement mutation. */
    public synchronized CareerReservation[] prepareCareerBatch(int count) {
        if (count < 0 || preparedCareerReservations < 0) {
            throw new IllegalArgumentException("Career transaction reservation count is invalid");
        }
        if (!careerHistoryComplete) {
            throw new IllegalStateException("Career transaction history is incomplete");
        }
        CareerReservation[] result = new CareerReservation[count];
        if (count == 0) return result;
        if (careerReservedHighWater != careerSettledHighWater
                || preparedCareerReservations != 0) {
            throw new IllegalStateException("Career transaction reservations are unresolved");
        }
        long highWaterAfterBatch = Math.addExact(careerReservedHighWater, count);
        if (highWaterAfterBatch > MAX_ARRAY_SIZE) {
            throw new IllegalStateException("Career transaction history exceeds collection capacity");
        }
        int expectedArchiveSize = (int) Math.min(MAX_ARRAY_SIZE,
                Math.max(0L, highWaterAfterBatch - capacity));
        archivedCareerTransactions.ensureCapacity(expectedArchiveSize);
        ensureCareerTransactionIdCapacity((int) highWaterAfterBatch);
        long firstSequence = Math.addExact(careerReservedHighWater, 1L);
        for (int index = 0; index < count; index++) {
            result[index] = new CareerReservation(this, Math.addExact(firstSequence, index));
        }
        preparedCareerReservations = Math.addExact(preparedCareerReservations, count);
        careerReservedHighWater = highWaterAfterBatch;
        return result;
    }

    public synchronized void markCareerSettled(CareerReservation[] reservations) {
        Objects.requireNonNull(reservations, "reservations");
        int count = 0;
        for (CareerReservation reservation : reservations) {
            if (reservation == null) continue;
            requireCareerReservation(reservation, CareerReservationState.PREPARED);
            count++;
        }
        if (count > preparedCareerReservations) {
            throw new IllegalStateException("Career transaction reservation count differs");
        }
        long expectedSequence = Math.addExact(careerSettledHighWater, 1L);
        for (CareerReservation reservation : reservations) {
            if (reservation == null) continue;
            if (reservation.sequence != expectedSequence++) {
                throw new IllegalStateException("Career transaction reserved sequence is discontinuous");
            }
            reservation.state = CareerReservationState.SETTLED;
        }
        careerSettledHighWater = expectedSequence - 1L;
        preparedCareerReservations -= count;
    }

    public synchronized void releaseCareer(CareerReservation reservation) {
        requireCareerReservation(reservation, CareerReservationState.PREPARED);
        if (preparedCareerReservations <= 0
                || reservation.sequence != careerReservedHighWater) {
            throw new IllegalStateException("Career transaction reservation count differs");
        }
        reservation.state = CareerReservationState.RELEASED;
        preparedCareerReservations--;
        careerReservedHighWater = reservation.sequence - 1L;
    }

    public synchronized void markCareerInDoubt(CareerReservation reservation) {
        requireCareerReservation(reservation, CareerReservationState.PREPARED);
        if (preparedCareerReservations <= 0) {
            throw new IllegalStateException("Career transaction reservation count differs");
        }
        reservation.state = CareerReservationState.IN_DOUBT;
        preparedCareerReservations--;
        careerHistoryComplete = false;
    }

    public synchronized boolean markCareerInDoubtIfPrepared(CareerReservation reservation) {
        if (reservation == null || reservation.owner != this) {
            throw new IllegalStateException("Career transaction reservation is foreign");
        }
        if (reservation.state != CareerReservationState.PREPARED) return false;
        if (preparedCareerReservations <= 0) {
            throw new IllegalStateException("Career transaction reservation count differs");
        }
        reservation.state = CareerReservationState.IN_DOUBT;
        preparedCareerReservations--;
        careerHistoryComplete = false;
        return true;
    }

    /** Commits the immutable value and live active-tail row under one reserved sequence. */
    public synchronized void addCareer(Transaction transaction,
            CareerTransactionHistoryOwnerSnapshot.TransactionValue value,
            CareerReservation reservation) {
        Objects.requireNonNull(transaction, "transaction");
        Objects.requireNonNull(value, "value");
        requireCareerReservation(reservation, CareerReservationState.SETTLED);
        if (value.transactionId().isBlank() || !value.transactionId().equals(transaction.getId())
                || reservation.sequence != appendCount + 1L
                || reservation.sequence != Math.addExact(careerHighWater, 1L)
                || reservation.sequence > careerSettledHighWater) {
            careerHistoryComplete = false;
            throw new IllegalStateException("Career transaction history sequence or identity differs");
        }
        if (careerTransactionIds.contains(value.transactionId())) {
            careerHistoryComplete = false;
            throw new IllegalStateException("Career transaction history has a duplicate id");
        }
        boolean evicts = transactions.size() == capacity;
        long nextAppendCount = Math.incrementExact(appendCount);
        long nextEvictionCount = evicts ? Math.incrementExact(evictionCount) : evictionCount;
        if (evicts) {
            CareerTransactionHistoryOwnerSnapshot.TransactionHistoryEntry oldest =
                    retainedCareerTransactions.peekFirst();
            if (oldest == null || oldest.producerSequence()
                    != reservation.sequence - capacity) {
                careerHistoryComplete = false;
                throw new IllegalStateException("Career transaction tail/archive boundary differs");
            }
            archivedCareerTransactions.add(oldest);
            retainedCareerTransactions.removeFirst();
            transactions.removeFirst();
        }
        transactions.addLast(transaction);
        retainedCareerTransactions.addLast(
                new CareerTransactionHistoryOwnerSnapshot.TransactionHistoryEntry(
                        reservation.sequence, value));
        careerTransactionIds.add(value.transactionId());
        appendCount = nextAppendCount;
        evictionCount = nextEvictionCount;
        careerHighWater = reservation.sequence;
        reservation.state = CareerReservationState.APPENDED;
    }

    public synchronized void markCareerIncomplete() {
        careerHistoryComplete = false;
    }

    public synchronized CaptureState captureState() {
        if (preparedCareerReservations != 0 || careerReservedHighWater != careerHighWater
                || careerSettledHighWater != careerHighWater) {
            throw new IllegalStateException("Career transaction history has an unresolved reservation");
        }
        return new CaptureState(List.copyOf(transactions), capacity,
                appendCount, evictionCount, completeFromFreshBaseline,
                archivedCareerTransactions, List.copyOf(retainedCareerTransactions),
                careerHighWater, careerHistoryComplete);
    }

    public synchronized List<Transaction> all() {
        return List.copyOf(transactions);
    }

    /**
     * Restore-only replacement of the bounded history.  Unlike {@link #add},
     * this does not invoke any model callback or derived-market update.
     */
    public synchronized void restoreAll(List<Transaction> restored) {
        if (restored == null) throw new IllegalArgumentException("transactions are required");
        if (restored.size() > capacity) {
            throw new IllegalArgumentException("restored transaction history exceeds capacity");
        }
        Deque<Transaction> replacement = new ArrayDeque<>(capacity);
        for (Transaction transaction : restored) {
            replacement.addLast(Objects.requireNonNull(transaction, "restored transaction"));
        }
        transactions = replacement;
        appendCount = replacement.size();
        evictionCount = 0;
        completeFromFreshBaseline = false;
        archivedCareerTransactions.clear();
        retainedCareerTransactions.clear();
        careerTransactionIds.clear();
        careerHighWater = 0;
        careerReservedHighWater = 0;
        careerSettledHighWater = 0;
        preparedCareerReservations = 0;
        careerHistoryComplete = false;
    }

    public synchronized void restoreCareerHistory(List<Transaction> restored,
            List<CareerTransactionHistoryOwnerSnapshot.TransactionHistoryEntry> archived,
            List<CareerTransactionHistoryOwnerSnapshot.TransactionHistoryEntry> retained,
            long highWater) {
        Objects.requireNonNull(restored, "restored");
        Objects.requireNonNull(archived, "archived");
        Objects.requireNonNull(retained, "retained");
        if (!transactions.isEmpty() || !archivedCareerTransactions.isEmpty()
                || !retainedCareerTransactions.isEmpty() || preparedCareerReservations != 0
                || restored.size() > capacity || restored.size() != retained.size()
                || highWater != archived.size() + (long) retained.size()) {
            throw new IllegalArgumentException("Career transaction restore state is invalid");
        }
        long expected = 1L;
        for (CareerTransactionHistoryOwnerSnapshot.TransactionHistoryEntry entry : archived) {
            if (entry == null || entry.producerSequence() != expected++) {
                throw new IllegalArgumentException("Career archived transaction prefix is invalid");
            }
        }
        for (CareerTransactionHistoryOwnerSnapshot.TransactionHistoryEntry entry : retained) {
            if (entry == null || entry.producerSequence() != expected++) {
                throw new IllegalArgumentException("Career retained transaction suffix is invalid");
            }
        }
        for (int index = 0; index < restored.size(); index++) {
            transactions.addLast(Objects.requireNonNull(restored.get(index), "restored transaction"));
            CareerTransactionHistoryOwnerSnapshot.TransactionHistoryEntry entry = retained.get(index);
            if (!careerTransactionIds.add(entry.value().transactionId())) {
                throw new IllegalArgumentException("Career transaction restore has a duplicate id");
            }
            retainedCareerTransactions.addLast(entry);
        }
        for (CareerTransactionHistoryOwnerSnapshot.TransactionHistoryEntry entry : archived) {
            if (!careerTransactionIds.add(entry.value().transactionId())) {
                throw new IllegalArgumentException("Career transaction restore has a duplicate id");
            }
        }
        archivedCareerTransactions.addAll(archived);
        careerHighWater = highWater;
        careerReservedHighWater = highWater;
        careerSettledHighWater = highWater;
        appendCount = highWater;
        evictionCount = archived.size();
        completeFromFreshBaseline = true;
        careerHistoryComplete = true;
    }

    public int capacity() {
        return capacity;
    }

    public synchronized List<Transaction> recent(int count) {
        if (count < 0) {
            throw new IllegalArgumentException("count must not be negative");
        }
        if (count == 0 || transactions.isEmpty()) {
            return List.of();
        }
        int skip = Math.max(0, transactions.size() - count);
        ArrayList<Transaction> result = new ArrayList<>(Math.min(count, transactions.size()));
        int index = 0;
        for (Transaction transaction : transactions) {
            if (index++ >= skip) result.add(transaction);
        }
        return List.copyOf(result);
    }

    private void requireCareerReservation(CareerReservation reservation,
            CareerReservationState expected) {
        if (reservation == null || reservation.owner != this || reservation.state != expected) {
            throw new IllegalStateException("Career transaction reservation state is invalid");
        }
    }

    private void ensureCareerTransactionIdCapacity(int expectedSize) {
        if (expectedSize <= careerTransactionIdsReservedFor) return;
        int hashCapacity = hashCapacityForExpectedSize(expectedSize);
        HashSet<String> reserved = new HashSet<>(hashCapacity);
        String sentinel = "\u0000CAREER_ID_CAPACITY";
        reserved.add(sentinel);
        reserved.remove(sentinel);
        reserved.addAll(careerTransactionIds);
        careerTransactionIds = reserved;
        careerTransactionIdsReservedFor = (int) (hashCapacity * 0.75f);
    }

    private static int hashCapacityForExpectedSize(int expectedSize) {
        int tableCapacity = 64;
        while ((long) (tableCapacity * 0.75f) < expectedSize) {
            if (tableCapacity == (1 << 30)) {
                throw new IllegalStateException("Career transaction ID set exceeds capacity");
            }
            tableCapacity <<= 1;
        }
        return tableCapacity;
    }
}
