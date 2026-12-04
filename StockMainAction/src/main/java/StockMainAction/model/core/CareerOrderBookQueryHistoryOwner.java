package StockMainAction.model.core;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingDaySnapshot;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.util.qch1.Qch1AllocationBudget;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.RandomAccess;
import java.util.Set;

/** Runtime-only append owner for exact private Career OrderBook consumer projections. */
final class CareerOrderBookQueryHistoryOwner implements AutoCloseable {
    static final class PreparedConsumer {
        private final CareerOrderBookQueryHistoryOwner owner;
        private final long sequence;
        private final long passStamp;
        private final int ordinal;
        private final int reservedQueryCapacity;
        private final CareerPublicActivityLifecycleStamp lifecycleStamp;
        private final String consumerKind;
        private String sourceProfile = "NONE";
        private final Set<CareerOrderBookQueryHistorySnapshot.QueryKind> allowedQueryKinds;
        private long firstQuerySequence = -1;
        private long lastQuerySequence = -1;
        private int queryCount;
        private boolean completed;

        private PreparedConsumer(CareerOrderBookQueryHistoryOwner owner, long sequence,
                long passStamp, int ordinal, int reservedQueryCapacity,
                CareerPublicActivityLifecycleStamp lifecycleStamp, String consumerKind,
                Set<CareerOrderBookQueryHistorySnapshot.QueryKind> allowedQueryKinds) {
            this.owner = owner;
            this.sequence = sequence;
            this.passStamp = passStamp;
            this.ordinal = ordinal;
            this.reservedQueryCapacity = reservedQueryCapacity;
            this.lifecycleStamp = lifecycleStamp;
            this.consumerKind = consumerKind;
            this.allowedQueryKinds = Set.copyOf(allowedQueryKinds);
        }
    }

    private static final class PreparedPass {
        private final long passStamp;
        private final int firstConsumerSequence;
        private final ArrayList<String> expectedConsumerKinds;
        private int nextConsumerIndex;

        private PreparedPass(long passStamp, int firstConsumerSequence,
                List<String> expectedConsumerKinds) {
            this.passStamp = passStamp;
            this.firstConsumerSequence = firstConsumerSequence;
            this.expectedConsumerKinds = new ArrayList<>(expectedConsumerKinds);
        }
    }

    private static final long INTERN_ENTRY_BYTES = 192L;
    private static final long[] EMPTY_ROW_OFFSETS = new long[0];

    private static final class InternReference<T> extends WeakReference<T> {
        private final int hash;
        private Qch1AllocationBudget.Lease entryLease;
        private Qch1AllocationBudget.Lease storageLease;

        private InternReference(T value, ReferenceQueue<T> queue, int hash,
                Qch1AllocationBudget.Lease entryLease,
                Qch1AllocationBudget.Lease storageLease) {
            super(value, queue);
            this.hash = hash;
            this.entryLease = entryLease;
            this.storageLease = storageLease;
        }

        private void release() {
            if (storageLease != null) {
                storageLease.close();
                storageLease = null;
            }
            if (entryLease != null) {
                entryLease.close();
                entryLease = null;
            }
        }
    }

    private static final class TextLeaseBundle implements Qch1AllocationBudget.Lease {
        private Qch1AllocationBudget.Lease first;
        private Qch1AllocationBudget.Lease second;
        private Qch1AllocationBudget.Lease third;

        private void add(Qch1AllocationBudget.Lease lease) {
            Objects.requireNonNull(lease, "lease");
            if (first == null) first = lease;
            else if (second == null) second = lease;
            else if (third == null) third = lease;
            else throw new IllegalStateException("Career order text lease bundle is full");
        }

        @Override
        public void close() {
            Qch1AllocationBudget.Lease a = first;
            Qch1AllocationBudget.Lease b = second;
            Qch1AllocationBudget.Lease c = third;
            first = null;
            second = null;
            third = null;
            closeLease(a);
            closeLease(b);
            closeLease(c);
        }
    }

    private static final class BudgetedOrderInput implements AutoCloseable {
        private final CareerOrderBookQueryHistorySnapshot.OrderInput order;
        private final boolean canonicalText;
        private Qch1AllocationBudget.Lease entryLease;
        private Qch1AllocationBudget.Lease textLease;

        private BudgetedOrderInput(CareerOrderBookQueryHistorySnapshot.OrderInput order,
                boolean canonicalText, Qch1AllocationBudget.Lease entryLease,
                Qch1AllocationBudget.Lease textLease) {
            this.order = Objects.requireNonNull(order, "order");
            this.canonicalText = canonicalText;
            this.entryLease = entryLease;
            this.textLease = textLease;
        }

        private Qch1AllocationBudget.Lease transferEntryLease() {
            Qch1AllocationBudget.Lease lease = entryLease;
            entryLease = null;
            return lease;
        }

        private Qch1AllocationBudget.Lease transferTextLease() {
            Qch1AllocationBudget.Lease lease = textLease;
            textLease = null;
            return lease;
        }

        @Override
        public void close() {
            closeLease(entryLease);
            entryLease = null;
            closeLease(textLease);
            textLease = null;
        }
    }

    private static final class InternBucket<T> implements AutoCloseable {
        private final Qch1AllocationBudget budget;
        private InternReference<T>[] entries;
        private int size;
        private Qch1AllocationBudget.Lease arrayLease;

        private InternBucket(Qch1AllocationBudget budget) {
            this.budget = budget;
        }

        private void ensureCapacity(int required) {
            if (entries != null && entries.length >= required) return;
            int capacity = entries == null ? 4 : entries.length;
            while (capacity < required) capacity = Math.multiplyExact(capacity, 2);
            Qch1AllocationBudget.Lease nextLease = budget.reserve(
                    logicalArrayBytes(capacity, Long.BYTES));
            InternReference<T>[] expanded;
            try {
                @SuppressWarnings("unchecked")
                InternReference<T>[] created = (InternReference<T>[])
                        new InternReference<?>[capacity];
                expanded = created;
                if (entries != null) System.arraycopy(entries, 0, expanded, 0, size);
            } catch (RuntimeException | Error failure) {
                nextLease.close();
                throw failure;
            }
            Qch1AllocationBudget.Lease previousLease = arrayLease;
            entries = expanded;
            arrayLease = nextLease;
            if (previousLease != null) previousLease.close();
        }

        private void add(InternReference<T> reference) {
            ensureCapacity(Math.addExact(size, 1));
            entries[size++] = reference;
        }

        private boolean remove(InternReference<T> reference) {
            for (int index = 0; index < size; index++) {
                if (entries[index] != reference) continue;
                int following = size - index - 1;
                if (following > 0) System.arraycopy(entries, index + 1,
                        entries, index, following);
                entries[--size] = null;
                return true;
            }
            return false;
        }

        @Override
        public void close() {
            if (entries != null) {
                Arrays.fill(entries, null);
                entries = null;
            }
            size = 0;
            if (arrayLease != null) {
                arrayLease.close();
                arrayLease = null;
            }
        }
    }

    private static final class WeakValueInterner<T> implements AutoCloseable {
        private static final int INITIAL_TABLE_CAPACITY = 16;
        private static final int INITIAL_TABLE_THRESHOLD = 12;

        private final Qch1AllocationBudget budget;
        private final ReferenceQueue<T> collected = new ReferenceQueue<>();
        private final Map<Integer, InternBucket<T>> buckets = new HashMap<>();
        private int bucketKeyCount;
        private int tableCapacity;
        private int tableThreshold;
        private Qch1AllocationBudget.Lease tableLease;
        private boolean closed;

        private WeakValueInterner(Qch1AllocationBudget budget) {
            this.budget = Objects.requireNonNull(budget, "budget");
        }

        synchronized T intern(T candidate) {
            return intern(candidate, null, null);
        }

        synchronized T intern(T candidate, Qch1AllocationBudget.Lease storageLease) {
            return intern(candidate, null, storageLease);
        }

        synchronized T intern(T candidate,
                Qch1AllocationBudget.Lease preReservedEntryLease,
                Qch1AllocationBudget.Lease storageLease) {
            Objects.requireNonNull(candidate, "candidate");
            if (closed) {
                closeLease(preReservedEntryLease);
                closeLease(storageLease);
                discardCandidate(candidate);
                throw new IllegalStateException("Career query interner is closed");
            }
            drainCollected();
            int hash = candidate.hashCode();
            InternBucket<T> bucket = buckets.get(hash);
            if (bucket != null) {
                for (int index = 0; index < bucket.size; index++) {
                    InternReference<T> reference = bucket.entries[index];
                    T existing = reference.get();
                    try {
                        if (existing != null && existing.equals(candidate)) {
                            closeLease(preReservedEntryLease);
                            preReservedEntryLease = null;
                            closeLease(storageLease);
                            storageLease = null;
                            discardCandidate(candidate);
                            return existing;
                        }
                    } catch (RuntimeException | Error failure) {
                        closeLease(preReservedEntryLease);
                        closeLease(storageLease);
                        discardCandidate(candidate);
                        throw failure;
                    }
                }
            }

            Qch1AllocationBudget.Lease entryLease = null;
            Qch1AllocationBudget.Lease nextTableLease = null;
            InternBucket<T> stagedBucket = null;
            InternReference<T> reference = null;
            boolean inserted = false;
            try {
                entryLease = preReservedEntryLease != null
                        ? preReservedEntryLease : budget.reserve(INTERN_ENTRY_BYTES);
                preReservedEntryLease = null;
                if (bucket == null) {
                    int nextCapacity = tableCapacityForNextKey();
                    if (nextCapacity != tableCapacity) {
                        nextTableLease = budget.reserve(
                                logicalArrayBytes(nextCapacity, Long.BYTES));
                    }
                    stagedBucket = new InternBucket<>(budget);
                    stagedBucket.ensureCapacity(1);
                    reference = new InternReference<>(candidate, collected, hash,
                            entryLease, storageLease);
                    entryLease = null;
                    storageLease = null;
                    stagedBucket.add(reference);
                    buckets.put(hash, stagedBucket);
                    inserted = true;
                    bucketKeyCount = Math.addExact(bucketKeyCount, 1);
                    if (nextTableLease != null) {
                        Qch1AllocationBudget.Lease previousTableLease = tableLease;
                        tableLease = nextTableLease;
                        nextTableLease = null;
                        tableCapacity = nextCapacity;
                        tableThreshold = Math.multiplyExact(nextCapacity, 3) / 4;
                        closeLease(previousTableLease);
                    }
                    return candidate;
                }

                bucket.ensureCapacity(Math.addExact(bucket.size, 1));
                reference = new InternReference<>(candidate, collected, hash,
                        entryLease, storageLease);
                entryLease = null;
                storageLease = null;
                bucket.add(reference);
                return candidate;
            } catch (RuntimeException | Error failure) {
                closeLease(preReservedEntryLease);
                closeLease(storageLease);
                closeLease(entryLease);
                if (reference != null) reference.release();
                if (stagedBucket != null && !inserted) stagedBucket.close();
                closeLease(nextTableLease);
                discardCandidate(candidate);
                throw failure;
            }
        }

        private int tableCapacityForNextKey() {
            if (tableCapacity == 0) return INITIAL_TABLE_CAPACITY;
            if (bucketKeyCount + 1 <= tableThreshold) return tableCapacity;
            return Math.multiplyExact(tableCapacity, 2);
        }

        private void drainCollected() {
            @SuppressWarnings("unchecked")
            InternReference<T> reference = (InternReference<T>) collected.poll();
            while (reference != null) {
                InternBucket<T> bucket = buckets.get(reference.hash);
                if (bucket != null && bucket.remove(reference) && bucket.size == 0) {
                    buckets.remove(reference.hash);
                    bucketKeyCount--;
                    bucket.close();
                }
                reference.release();
                reference = (InternReference<T>) collected.poll();
            }
        }

        @Override
        public synchronized void close() {
            if (closed) return;
            closed = true;
            for (InternBucket<T> bucket : buckets.values()) {
                for (int index = 0; index < bucket.size; index++) {
                    bucket.entries[index].release();
                }
                bucket.close();
            }
            buckets.clear();
            bucketKeyCount = 0;
            if (tableLease != null) {
                tableLease.close();
                tableLease = null;
            }
            while (collected.poll() != null) { }
        }

        private static void closeLease(Qch1AllocationBudget.Lease lease) {
            if (lease != null) lease.close();
        }

        private static void discardCandidate(Object candidate) {
            if (candidate instanceof CareerOrderBookQueryHistoryOwner.ReturnedOrderList view) {
                view.discard();
            }
        }
    }

    /** Lazy public list backed by immutable QUERY event row offsets and bounded REF links. */
    private final class ReturnedOrderList extends AbstractList<
            CareerOrderBookQueryHistorySnapshot.OrderInput>
            implements RandomAccess, CareerOrderBookQueryHistorySnapshot.TrustedOrderList {
        private final CareerOrderBookQueryHistoryEventStream backingStream = eventStream;
        private final long[] rowOffsets;
        private final long rowsEnd;
        private final int count;
        private final List<CareerOrderBookQueryHistorySnapshot.OrderInput> referenceSource;
        private final int prefixCount;
        private final int suffixCount;
        private final int contentHash;
        private final boolean canonicalText;

        private ReturnedOrderList(long[] rowOffsets, long rowsEnd, int count,
                List<CareerOrderBookQueryHistorySnapshot.OrderInput> referenceSource,
                int prefixCount, int suffixCount, int contentHash, boolean canonicalText) {
            this.rowOffsets = Objects.requireNonNull(rowOffsets, "rowOffsets");
            this.rowsEnd = rowsEnd;
            this.count = count;
            this.referenceSource = referenceSource;
            this.prefixCount = prefixCount;
            this.suffixCount = suffixCount;
            this.contentHash = contentHash;
            this.canonicalText = canonicalText;
            int middleCount = rowOffsets.length;
            if (count <= 0 || prefixCount < 0 || suffixCount < 0
                    || prefixCount + suffixCount + middleCount != count
                    || ((prefixCount != 0 || suffixCount != 0) && referenceSource == null)
                    || (referenceSource != null
                            && prefixCount + suffixCount > referenceSource.size())
                    || (middleCount == 0 ? rowsEnd < 0L
                            : rowOffsets[0] < 0L || rowsEnd < rowOffsets[middleCount - 1])) {
                throw new IllegalArgumentException("Career returned-order view is invalid");
            }
        }

        @Override public CareerOrderBookQueryHistorySnapshot.OrderInput get(int index) {
            Objects.checkIndex(index, count);
            int middleIndex = index - prefixCount;
            if (middleIndex < 0) return referenceSource.get(index);
            if (middleIndex < rowOffsets.length) {
                return internOrder(readMiddleRow(middleIndex));
            }
            int suffixIndex = index - prefixCount - rowOffsets.length;
            return referenceSource.get(referenceSource.size() - suffixCount + suffixIndex);
        }

        private BudgetedOrderInput rawRow(int index) {
            Objects.checkIndex(index, count);
            int middleIndex = index - prefixCount;
            if (middleIndex < 0) return referencedRawRow(index);
            if (middleIndex < rowOffsets.length) return readMiddleRow(middleIndex);
            int suffixIndex = index - prefixCount - rowOffsets.length;
            return referencedRawRow(referenceSource.size() - suffixCount + suffixIndex);
        }

        private BudgetedOrderInput referencedRawRow(int index) {
            if (referenceSource instanceof CareerOrderBookQueryHistoryOwner.ReturnedOrderList view) {
                return view.rawRow(index);
            }
            return new BudgetedOrderInput(referenceSource.get(index), true, null, null);
        }

        private BudgetedOrderInput readMiddleRow(int middleIndex) {
            long start = rowOffsets[middleIndex];
            long end = middleIndex + 1 < rowOffsets.length
                    ? rowOffsets[middleIndex + 1] : rowsEnd;
            BudgetedOrderInput decoded = null;
            try (DataInputStream input = eventStream.openRawInput(start, end - start)) {
                decoded = readBudgetedOrderInput(input);
                if (input.read() != -1) {
                    throw new IOException("Career query order row has trailing bytes");
                }
                BudgetedOrderInput result = decoded;
                decoded = null;
                return result;
            } catch (IOException failure) {
                if (decoded != null) decoded.close();
                throw new IllegalStateException(
                        "Career returned-order row cannot be read", failure);
            } catch (RuntimeException | Error failure) {
                if (decoded != null) decoded.close();
                throw failure;
            }
        }

        @Override public int size() { return count; }

        @Override public int hashCode() { return contentHash; }

        private long rowStart(int index) {
            Objects.checkIndex(index, count);
            int middleIndex = index - prefixCount;
            if (middleIndex < 0) return referencedRowStart(index);
            if (middleIndex < rowOffsets.length) return rowOffsets[middleIndex];
            int suffixIndex = index - prefixCount - rowOffsets.length;
            return referencedRowStart(referenceSource.size() - suffixCount + suffixIndex);
        }

        private long rowEnd(int index) {
            Objects.checkIndex(index, count);
            int middleIndex = index - prefixCount;
            if (middleIndex < 0) return referencedRowEnd(index);
            if (middleIndex < rowOffsets.length) {
                return middleIndex + 1 < rowOffsets.length
                        ? rowOffsets[middleIndex + 1] : rowsEnd;
            }
            int suffixIndex = index - prefixCount - rowOffsets.length;
            return referencedRowEnd(referenceSource.size() - suffixCount + suffixIndex);
        }

        private long referencedRowStart(int index) {
            if (referenceSource instanceof CareerOrderBookQueryHistoryOwner.ReturnedOrderList view) {
                return view.rowStart(index);
            }
            throw new IllegalStateException("Career returned-order reference is not event-backed");
        }

        private long referencedRowEnd(int index) {
            if (referenceSource instanceof CareerOrderBookQueryHistoryOwner.ReturnedOrderList view) {
                return view.rowEnd(index);
            }
            throw new IllegalStateException("Career returned-order reference is not event-backed");
        }

        private long encodedBytes(int fromIndex, int toIndex) {
            long total = 0L;
            for (int index = fromIndex; index < toIndex; index++) {
                try (BudgetedOrderInput decoded = rawRow(index)) {
                    if (decoded.canonicalText) {
                        total = Math.addExact(total, rowEnd(index) - rowStart(index));
                    } else {
                        total = Math.addExact(total, orderInputEncodedBytes(decoded.order));
                    }
                }
            }
            return total;
        }

        private int rowHash(int index) {
            try (BudgetedOrderInput decoded = rawRow(index)) {
                return decoded.order.hashCode();
            }
        }

        private boolean sameRow(int index, ReturnedOrderList other, int otherIndex,
                CareerOrderBookQueryHistoryEventStream.RawRangeComparator comparison) {
            if (backingStream == other.backingStream && canonicalText
                    && other.canonicalText && comparison != null) {
                long leftStart = rowStart(index);
                long leftLength = rowEnd(index) - leftStart;
                long rightStart = other.rowStart(otherIndex);
                long rightLength = other.rowEnd(otherIndex) - rightStart;
                return leftLength == rightLength && (leftLength == 0L
                        || comparison.same(leftStart, rightStart, leftLength));
            }
            try (BudgetedOrderInput left = rawRow(index);
                    BudgetedOrderInput right = other.rawRow(otherIndex)) {
                return sameOrderRawBits(left.order, right.order);
            }
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof List<?> list) || list.size() != count) return false;
            if (other instanceof CareerOrderBookQueryHistoryOwner.ReturnedOrderList view) {
                if (count == 0) return true;
                if (backingStream != view.backingStream) {
                    for (int index = 0; index < count; index++) {
                        if (!sameRow(index, view, index, null)) return false;
                    }
                    return true;
                }
                try (CareerOrderBookQueryHistoryEventStream.RawRangeComparator comparison =
                        backingStream.openRawRangeComparator()) {
                    for (int index = 0; index < count; index++) {
                        if (!sameRow(index, view, index, comparison)) return false;
                    }
                    return true;
                }
            }
            return super.equals(other);
        }

        private void discard() {
            Arrays.fill(rowOffsets, 0L);
        }
    }

    private final CareerId careerId;
    private final long generation;
    private final int installSimulationTick;
    private final boolean restoreOnlyQuarantined;
    private final CareerOrderBookSlot9LifecycleHandle slot9Handle;
    private final CareerOrderBookQueryHistoryEventStream eventStream;
    private final WeakValueInterner<CareerOrderBookQueryHistorySnapshot.OrderInput>
            orderInputInterner;
    private final WeakValueInterner<ReturnedOrderList> returnedOrderInterner;
    private final List<CareerOrderBookQueryHistorySnapshot.QueryRecord> queries;
    private final List<CareerOrderBookQueryHistorySnapshot.ConsumerRecord> consumers;
    private final List<CareerOrderBookQueryHistorySnapshot.PassRecord> passes;
    private final Map<List<String>, Integer> passManifestIndexes = new HashMap<>();
    private final List<List<String>> passManifestValues = new ArrayList<>();
    private CareerOrderBookQueryHistorySnapshot quarantinedSnapshot;
    private PreparedConsumer active;
    private PreparedPass activePass;
    private long lastPassStamp;
    private boolean inDoubt;
    private Throwable failure;

    CareerOrderBookQueryHistoryOwner(CareerId careerId, long generation,
            int installSimulationTick) {
        this(careerId, generation, installSimulationTick,
                CareerOrderBookSlot9LifecycleHandle.standalone(careerId, generation,
                        new CareerOrderBookSlot9LifecycleBudget(careerId)), false);
    }

    CareerOrderBookQueryHistoryOwner(CareerId careerId, long generation,
            int installSimulationTick, CareerOrderBookSlot9LifecycleHandle slot9Handle) {
        this(careerId, generation, installSimulationTick, slot9Handle, false);
    }

    private CareerOrderBookQueryHistoryOwner(CareerId careerId, long generation,
            int installSimulationTick, CareerOrderBookSlot9LifecycleHandle slot9Handle,
            boolean restoreOnlyQuarantined) {
        this(careerId, generation, installSimulationTick, slot9Handle,
                restoreOnlyQuarantined,
                new CareerOrderBookQueryHistoryEventStream(slot9Handle.pool()));
    }

    private CareerOrderBookQueryHistoryOwner(CareerId careerId, long generation,
            int installSimulationTick, CareerOrderBookSlot9LifecycleHandle slot9Handle,
            boolean restoreOnlyQuarantined,
            CareerOrderBookQueryHistoryEventStream eventStream) {
        this(careerId, generation, installSimulationTick, slot9Handle,
                restoreOnlyQuarantined, eventStream, List.of());
    }

    private CareerOrderBookQueryHistoryOwner(CareerId careerId, long generation,
            int installSimulationTick, CareerOrderBookSlot9LifecycleHandle slot9Handle,
            boolean restoreOnlyQuarantined,
            CareerOrderBookQueryHistoryEventStream eventStream,
            List<List<String>> manifestValues) {
        this.careerId = Objects.requireNonNull(careerId, "careerId");
        this.slot9Handle = Objects.requireNonNull(slot9Handle, "slot9Handle");
        if (generation <= 0 || installSimulationTick < 0) {
            throw new IllegalArgumentException("Career query-history baseline is invalid");
        }
        slot9Handle.requireOwner(careerId, generation, restoreOnlyQuarantined);
        this.generation = generation;
        this.installSimulationTick = installSimulationTick;
        this.restoreOnlyQuarantined = restoreOnlyQuarantined;
        this.eventStream = Objects.requireNonNull(eventStream, "eventStream");
        this.orderInputInterner = new WeakValueInterner<>(slot9Handle.pool());
        this.returnedOrderInterner = new WeakValueInterner<>(slot9Handle.pool());
        this.queries = eventStream.locatedView(
                CareerOrderBookQueryHistoryEventStream.Type.QUERY,
                this::readQueryRecord);
        this.consumers = eventStream.view(CareerOrderBookQueryHistoryEventStream.Type.CONSUMER,
                this::readConsumerRecord);
        this.passes = eventStream.view(CareerOrderBookQueryHistoryEventStream.Type.PASS,
                this::readPassRecord);
        for (List<String> manifest : Objects.requireNonNull(
                manifestValues, "manifestValues")) {
            List<String> canonical = Objects.requireNonNull(manifest, "manifest");
            int index = passManifestValues.size();
            if (canonical.isEmpty() || canonical.stream().anyMatch(
                    kind -> kind == null || kind.isBlank())
                    || passManifestIndexes.putIfAbsent(canonical, index) != null) {
                throw new IllegalArgumentException(
                        "Career query snapshot manifest table is invalid");
            }
            passManifestValues.add(canonical);
        }
    }

    static CareerOrderBookQueryHistoryOwner snapshotReader(CareerId careerId,
            long generation, int installSimulationTick,
            CareerOrderBookSlot9LifecycleHandle slot9Handle,
            CareerOrderBookQueryHistoryEventStream frozenStream) {
        return snapshotReader(careerId, generation, installSimulationTick, slot9Handle,
                frozenStream, List.of());
    }

    static CareerOrderBookQueryHistoryOwner snapshotReader(CareerId careerId,
            long generation, int installSimulationTick,
            CareerOrderBookSlot9LifecycleHandle slot9Handle,
            CareerOrderBookQueryHistoryEventStream frozenStream,
            List<List<String>> manifestValues) {
        return new CareerOrderBookQueryHistoryOwner(careerId, generation,
                installSimulationTick, slot9Handle, false, frozenStream, manifestValues);
    }

    static CareerOrderBookQueryHistoryOwner restoreQuarantined(
            CareerOrderBookQueryHistorySnapshot snapshot, long targetGeneration,
            int installSimulationTick) {
        return restoreQuarantined(snapshot, targetGeneration, installSimulationTick,
                CareerOrderBookSlot9LifecycleHandle.standalone(snapshot.careerId(),
                        targetGeneration,
                        new CareerOrderBookSlot9LifecycleBudget(snapshot.careerId())));
    }

    static CareerOrderBookQueryHistoryOwner restoreQuarantined(
            CareerOrderBookQueryHistorySnapshot snapshot, long targetGeneration,
            int installSimulationTick, CareerOrderBookSlot9LifecycleHandle slot9Handle) {
        Objects.requireNonNull(snapshot, "snapshot");
        long expectedTargetGeneration;
        try {
            expectedTargetGeneration = Math.addExact(snapshot.generation(), 1L);
        } catch (ArithmeticException overflow) {
            throw new IllegalArgumentException(
                    "Career query-history generation cannot be advanced", overflow);
        }
        if (targetGeneration != expectedTargetGeneration
                || snapshot.revision() != CareerOrderBookQueryHistorySnapshot.REVISION
                || snapshot.coverage()
                        != CareerOrderBookQueryHistorySnapshot.Coverage.POST_INSTALL_PREFIX
                || snapshot.failureState()
                        != CareerOrderBookQueryHistorySnapshot.FailureState.COMPLETE
                || snapshot.pendingCount() != 0
                || snapshot.simulationTick() < installSimulationTick) {
            throw new IllegalArgumentException(
                    "Career query-history source cannot restore a quarantined owner");
        }
        CareerOrderBookQueryHistoryOwner restored = new CareerOrderBookQueryHistoryOwner(
                snapshot.careerId(), targetGeneration, installSimulationTick,
                slot9Handle, true);
        restored.quarantinedSnapshot = snapshot;
        restored.lastPassStamp = snapshot.passes().isEmpty() ? 0L
                : snapshot.passes().get(snapshot.passes().size() - 1).passStamp();
        return restored;
    }

    boolean isRestoreOnlyQuarantined() { return restoreOnlyQuarantined; }

    boolean matchesRestoredSnapshot(CareerOrderBookQueryHistorySnapshot snapshot,
            long targetGeneration, int expectedInstallSimulationTick) {
        Objects.requireNonNull(snapshot, "snapshot");
        if (restoreOnlyQuarantined) {
            return quarantinedSnapshot != null
                    && quarantinedSnapshot.careerId().equals(snapshot.careerId())
                    && quarantinedSnapshot != snapshot
                    && snapshot.generation() != Long.MAX_VALUE
                    && generation == targetGeneration
                    && generation == snapshot.generation() + 1L
                    && installSimulationTick == expectedInstallSimulationTick
                    && snapshot.simulationTick() >= installSimulationTick
                    && quarantinedSnapshot.hasSameCompactValues(snapshot)
                    && lastPassStamp == (snapshot.passes().isEmpty() ? 0L
                            : snapshot.passes().get(snapshot.passes().size() - 1).passStamp())
                    && consumers.isEmpty() && passes.isEmpty() && queries.isEmpty()
                    && active == null && activePass == null && !inDoubt && failure == null;
        }
        return false;
    }

    void beginPass(long passStamp, List<String> expectedConsumerKinds) {
        ensureNotRestoreOnlyQuarantined();
        List<String> expected = List.copyOf(Objects.requireNonNull(
                expectedConsumerKinds, "expectedConsumerKinds"));
        if (inDoubt || active != null || activePass != null || passStamp <= lastPassStamp
                || expected.isEmpty()
                || expected.stream().anyMatch(kind -> kind == null || kind.isBlank())) {
            throw new IllegalStateException("Career OrderBook query pass cannot begin");
        }
        eventStream.ensureCapacity(CareerOrderBookQueryHistoryEventStream.Type.PASS,
                Math.addExact(passes.size(), 1));
        activePass = new PreparedPass(passStamp, consumers.size(), expected);
        lastPassStamp = passStamp;
    }

    void appendExpectedConsumers(long passStamp, List<String> consumerKinds) {
        ensureNotRestoreOnlyQuarantined();
        List<String> additions = List.copyOf(Objects.requireNonNull(
                consumerKinds, "consumerKinds"));
        if (inDoubt || activePass == null || activePass.passStamp != passStamp
                || active != null
                || activePass.firstConsumerSequence + activePass.nextConsumerIndex
                        != consumers.size()
                || additions.isEmpty()
                || additions.stream().anyMatch(kind -> kind == null || kind.isBlank())) {
            throw new IllegalStateException(
                    "Career OrderBook query pass cannot append expected consumers");
        }
        activePass.expectedConsumerKinds.ensureCapacity(Math.addExact(
                activePass.expectedConsumerKinds.size(), additions.size()));
        activePass.expectedConsumerKinds.addAll(additions);
    }

    void completePass(long passStamp) {
        ensureNotRestoreOnlyQuarantined();
        if (inDoubt || activePass == null || activePass.passStamp != passStamp
                || active != null
                || activePass.nextConsumerIndex != activePass.expectedConsumerKinds.size()
                || activePass.firstConsumerSequence + activePass.nextConsumerIndex
                        != consumers.size()) {
            throw new IllegalStateException(
                    "Career OrderBook query pass did not complete its expected consumers");
        }
        List<String> expectedKinds = List.copyOf(activePass.expectedConsumerKinds);
        Integer existingManifest = passManifestIndexes.get(expectedKinds);
        int manifestIndex = existingManifest == null
                ? passManifestIndexes.size() : existingManifest;
        CareerOrderBookQueryHistorySnapshot.PassRecord record =
                new CareerOrderBookQueryHistorySnapshot.PassRecord(
                        passes.size(), activePass.passStamp, activePass.firstConsumerSequence,
                        expectedKinds.size(), manifestIndex, expectedKinds, false);
        try {
            eventStream.append(CareerOrderBookQueryHistoryEventStream.Type.PASS,
                    output -> writePassRecord(output, record));
            if (existingManifest == null) {
                passManifestIndexes.put(expectedKinds, manifestIndex);
                passManifestValues.add(expectedKinds);
            }
            activePass = null;
        } catch (RuntimeException | Error appendFailure) {
            inDoubt = true;
            if (failure == null) failure = appendFailure;
            throw appendFailure;
        }
    }

    PreparedConsumer begin(long passStamp, CareerPublicActivityLifecycleStamp lifecycleStamp,
            String consumerKind, int reservedQueryCapacity) {
        ensureNotRestoreOnlyQuarantined();
        Objects.requireNonNull(lifecycleStamp, "lifecycleStamp");
        String kind = Objects.requireNonNull(consumerKind, "consumerKind").strip();
        if (inDoubt || active != null || activePass == null
                || activePass.passStamp != passStamp
                || activePass.nextConsumerIndex >= activePass.expectedConsumerKinds.size()
                || !activePass.expectedConsumerKinds.get(activePass.nextConsumerIndex).equals(kind)
                || reservedQueryCapacity < 0
                || lifecycleStamp.simulationTick() < installSimulationTick || kind.isEmpty()) {
            throw new IllegalStateException("Career OrderBook query history cannot begin consumer");
        }
        eventStream.ensureCapacity(CareerOrderBookQueryHistoryEventStream.Type.CONSUMER,
                Math.addExact(consumers.size(), 1));
        eventStream.ensureCapacity(CareerOrderBookQueryHistoryEventStream.Type.QUERY,
                Math.addExact(queries.size(), reservedQueryCapacity));
        Set<CareerOrderBookQueryHistorySnapshot.QueryKind> allowedQueryKinds =
                allowedQueryKinds(kind);
        int ordinal = activePass.nextConsumerIndex;
        PreparedConsumer prepared = new PreparedConsumer(this, consumers.size(), passStamp,
                ordinal, reservedQueryCapacity, lifecycleStamp, kind, allowedQueryKinds);
        active = prepared;
        return prepared;
    }

    void recordOrders(PreparedConsumer consumer, long quoteDepthSourceSequence,
            CareerOrderBookQueryHistorySnapshot.QueryKind kind, OrderSide side,
            int countLimit, double predicatePrice, double tolerance, String traderType,
            String callsite, List<Order> returnedOrders) {
        ensureQueryKindAllowed(consumer, kind);
        ensureQueryCapacityAvailable(consumer);
        List<CareerOrderBookQueryHistorySnapshot.OrderInput> projection =
                new OrderInputProjection(Objects.requireNonNull(returnedOrders,
                        "returnedOrders"));
        append(consumer, quoteDepthSourceSequence, kind, side, countLimit,
                predicatePrice, tolerance, traderType, callsite, projection, 0);
    }

    void recordVolume(PreparedConsumer consumer, long quoteDepthSourceSequence,
            CareerOrderBookQueryHistorySnapshot.QueryKind kind, OrderSide side,
            double predicatePrice, double tolerance, List<Order> returnedOrders,
            int intResult) {
        ensureQueryKindAllowed(consumer, kind);
        ensureQueryCapacityAvailable(consumer);
        List<CareerOrderBookQueryHistorySnapshot.OrderInput> projection =
                new OrderInputProjection(Objects.requireNonNull(returnedOrders,
                        "returnedOrders"));
        append(consumer, quoteDepthSourceSequence, kind, side, 0,
                predicatePrice, tolerance, "", "", projection, intResult);
    }

    private static final class OrderInputProjection extends AbstractList<
            CareerOrderBookQueryHistorySnapshot.OrderInput> implements RandomAccess,
            CareerOrderBookQueryHistorySnapshot.TrustedOrderList {
        private final List<Order> source;

        private OrderInputProjection(List<Order> source) {
            this.source = source;
        }

        @Override
        public CareerOrderBookQueryHistorySnapshot.OrderInput get(int index) {
            Order order = source.get(index);
            return new CareerOrderBookQueryHistorySnapshot.OrderInput(order.getId(),
                    order.getSequence(), order.getTrader().getTraderType(),
                    order.getTrader().getDisplayName(), order.getSide(), order.getOrderType(),
                    order.getStatus(), order.getPrice(), order.getOriginalVolume(),
                    order.getVolume(), order.getTimestamp(), order.getLogicalPlacementTick(),
                    order.isSimulation());
        }

        @Override public int size() { return source.size(); }
    }

    void append(PreparedConsumer consumer, long quoteDepthSourceSequence,
            CareerOrderBookQueryHistorySnapshot.QueryKind kind, OrderSide side,
            int countLimit, double predicatePrice, double tolerance, String traderType,
            String callsite,
            List<CareerOrderBookQueryHistorySnapshot.OrderInput> projection, int intResult) {
        ensureQueryCapacityAvailable(consumer);
        long sequence = queries.size();
        int ordinal = consumer.queryCount;
        CareerOrderBookQueryHistorySnapshot.QueryRecord record =
                new CareerOrderBookQueryHistorySnapshot.QueryRecord(sequence,
                consumer.sequence, ordinal, quoteDepthSourceSequence, kind, side, countLimit,
                predicatePrice, tolerance, traderType, callsite, projection, intResult);
        VectorEncoding vectorEncoding;
        try (CareerOrderBookQueryHistoryEventStream.ReadSession ignored =
                eventStream.openReadSession()) {
            vectorEncoding = chooseVectorEncoding(sequence, projection);
        }
        eventStream.append(CareerOrderBookQueryHistoryEventStream.Type.QUERY,
                output -> writeQueryRecord(output, record, vectorEncoding));
        if (consumer.queryCount == 0) consumer.firstQuerySequence = sequence;
        consumer.lastQuerySequence = sequence;
        consumer.queryCount = Math.addExact(consumer.queryCount, 1);
    }

    private static void writePassRecord(DataOutputStream output,
            CareerOrderBookQueryHistorySnapshot.PassRecord record) throws IOException {
        output.writeLong(record.sequence());
        output.writeLong(record.passStamp());
        output.writeInt(record.firstConsumerSequence());
        output.writeInt(record.consumerCount());
        output.writeInt(record.manifestIndex());
        output.writeInt(record.expectedConsumerKinds().size());
        for (String kind : record.expectedConsumerKinds()) writeUtf8(output, kind);
    }

    private static void writeConsumerRecord(DataOutputStream output,
            CareerOrderBookQueryHistorySnapshot.ConsumerRecord record) throws IOException {
        output.writeLong(record.sequence());
        output.writeLong(record.passStamp());
        output.writeInt(record.ordinal());
        CareerPublicActivityLifecycleStamp stamp = record.lifecycleStamp();
        output.writeInt(stamp.day());
        output.writeByte(CareerOrderBookQueryHistorySoA.phaseCode(stamp.phase()));
        output.writeInt(stamp.tradingTicksCompleted());
        output.writeLong(stamp.phaseEpoch());
        output.writeInt(stamp.simulationTick());
        writeUtf8(output, record.consumerKind());
        writeUtf8(output, record.sourceProfile());
        output.writeInt(record.reservedQueryCapacity());
        output.writeLong(record.firstQuerySequence());
        output.writeLong(record.lastQuerySequence());
        output.writeInt(record.queryCount());
    }

    private static void writeQueryRecord(DataOutputStream output,
            CareerOrderBookQueryHistorySnapshot.QueryRecord record,
            VectorEncoding vectorEncoding) throws IOException {
        output.writeLong(record.sequence());
        output.writeLong(record.consumerSequence());
        output.writeInt(record.ordinal());
        output.writeLong(record.quoteDepthSourceSequence());
        output.writeByte(CareerOrderBookQueryHistorySoA.queryKindCode(record.kind()));
        output.writeByte(CareerOrderBookQueryHistorySoA.sideCode(record.side()));
        output.writeInt(record.countLimit());
        output.writeLong(Double.doubleToRawLongBits(record.predicatePrice()));
        output.writeLong(Double.doubleToRawLongBits(record.tolerance()));
        writeUtf8(output, record.traderType());
        writeUtf8(output, record.callsite());
        output.writeInt(record.intResult());
        List<CareerOrderBookQueryHistorySnapshot.OrderInput> orders = record.returnedOrders();
        output.writeInt(orders.size());
        output.writeByte(vectorEncoding.referenceDistance == 0 ? 0 : 1);
        if (vectorEncoding.referenceDistance == 0) {
            for (CareerOrderBookQueryHistorySnapshot.OrderInput order : orders) {
                writeOrderInput(output, order);
            }
        } else {
            output.writeByte(vectorEncoding.referenceDistance);
            output.writeInt(vectorEncoding.prefixLength);
            output.writeInt(vectorEncoding.suffixLength);
            int middleCount = orders.size() - vectorEncoding.prefixLength
                    - vectorEncoding.suffixLength;
            output.writeInt(middleCount);
            int end = orders.size() - vectorEncoding.suffixLength;
            for (int index = vectorEncoding.prefixLength; index < end; index++) {
                writeOrderInput(output, orders.get(index));
            }
        }
    }

    private static void writeOrderInput(DataOutputStream output,
            CareerOrderBookQueryHistorySnapshot.OrderInput order) throws IOException {
        writeUtf8(output, order.id());
        output.writeLong(order.sequence());
        writeUtf8(output, order.traderType());
        writeUtf8(output, order.traderDisplayName());
        output.writeByte(CareerOrderBookQueryHistorySoA.sideCode(order.side()));
        output.writeByte(CareerOrderBookQueryHistorySoA.orderTypeCode(order.orderType()));
        output.writeByte(CareerOrderBookQueryHistorySoA.orderStatusCode(order.status()));
        output.writeLong(Double.doubleToRawLongBits(order.price()));
        output.writeInt(order.originalVolume());
        output.writeInt(order.remainingVolume());
        output.writeLong(order.timestamp());
        output.writeLong(order.logicalPlacementTick());
        output.writeByte(order.simulation() ? 1 : 0);
    }

    private CareerOrderBookQueryHistorySnapshot.PassRecord readPassRecord(
            DataInputStream input) throws IOException {
        long sequence = input.readLong();
        long passStamp = input.readLong();
        int firstConsumerSequence = input.readInt();
        int consumerCount = input.readInt();
        int manifestIndex = input.readInt();
        int kindCount = input.readInt();
        if (kindCount <= 0 || kindCount > input.available() / 4) {
            throw new IllegalArgumentException("Career query pass manifest count is invalid");
        }
        List<String> kinds = new ArrayList<>(kindCount);
        for (int index = 0; index < kindCount; index++) kinds.add(readUtf8(input));
        List<String> immutableKinds = List.copyOf(kinds);
        Integer canonicalIndex = passManifestIndexes.get(immutableKinds);
        List<String> canonicalKinds;
        if (canonicalIndex == null) {
            canonicalIndex = passManifestValues.size();
            if (canonicalIndex != manifestIndex) {
                throw new IllegalArgumentException(
                        "Career query pass manifest index is not canonical");
            }
            canonicalKinds = immutableKinds;
            passManifestIndexes.put(canonicalKinds, canonicalIndex);
            passManifestValues.add(canonicalKinds);
        } else if (canonicalIndex != manifestIndex
                || manifestIndex < 0 || manifestIndex >= passManifestValues.size()) {
            throw new IllegalArgumentException("Career query pass manifest index is not canonical");
        } else {
            canonicalKinds = passManifestValues.get(manifestIndex);
        }
        return new CareerOrderBookQueryHistorySnapshot.PassRecord(sequence, passStamp,
                firstConsumerSequence, consumerCount, manifestIndex, canonicalKinds, false);
    }

    private CareerOrderBookQueryHistorySnapshot.ConsumerRecord readConsumerRecord(
            DataInputStream input) throws IOException {
        long sequence = input.readLong();
        long passStamp = input.readLong();
        int ordinal = input.readInt();
        int day = input.readInt();
        CareerTradingPhase phase = CareerOrderBookQueryHistorySoA.phase(input.readUnsignedByte());
        int tradingTicks = input.readInt();
        long phaseEpoch = input.readLong();
        int simulationTick = input.readInt();
        CareerPublicActivityLifecycleStamp stamp = new CareerPublicActivityLifecycleStamp(
                day, phase, tradingTicks, phaseEpoch, simulationTick);
        String consumerKind = readUtf8(input);
        String sourceProfile = readUtf8(input);
        int reservedQueryCapacity = input.readInt();
        long firstQuerySequence = input.readLong();
        long lastQuerySequence = input.readLong();
        int queryCount = input.readInt();
        return new CareerOrderBookQueryHistorySnapshot.ConsumerRecord(sequence, passStamp,
                ordinal, stamp, consumerKind, sourceProfile, reservedQueryCapacity,
                firstQuerySequence, lastQuerySequence, queryCount);
    }

    private CareerOrderBookQueryHistorySnapshot.QueryRecord readQueryRecord(
            DataInputStream input, CareerOrderBookQueryHistoryEventStream.EventLocation location)
            throws IOException {
        long sequence = input.readLong();
        long consumerSequence = input.readLong();
        int ordinal = input.readInt();
        long quoteDepthSourceSequence = input.readLong();
        CareerOrderBookQueryHistorySnapshot.QueryKind kind =
                CareerOrderBookQueryHistorySoA.queryKind(input.readUnsignedByte());
        OrderSide side = CareerOrderBookQueryHistorySoA.side(input.readUnsignedByte());
        int countLimit = input.readInt();
        double predicatePrice = Double.longBitsToDouble(input.readLong());
        double tolerance = Double.longBitsToDouble(input.readLong());
        String traderType = readUtf8(input);
        String callsite = readUtf8(input);
        int intResult = input.readInt();
        int orderCount = input.readInt();
        if (orderCount < 0 || orderCount > Integer.MAX_VALUE / 56) {
            throw new IllegalArgumentException("Career query result vector count is invalid");
        }
        int mode = input.readUnsignedByte();
        List<CareerOrderBookQueryHistorySnapshot.OrderInput> returned;
        VectorEncoding encodedVector;
        Qch1AllocationBudget.Lease rowOffsetsLease = null;
        Qch1AllocationBudget.Lease viewEntryLease = null;
        long[] rowOffsets = null;
        try {
            if (mode == 0) {
                if (orderCount > input.available() / 56) {
                    throw new IllegalArgumentException("Career raw query vector is truncated");
                }
                if (orderCount == 0) {
                    returned = List.of();
                } else {
                    rowOffsetsLease = reserveRowOffsets(orderCount);
                    rowOffsets = new long[orderCount];
                    int contentHash = 1;
                    boolean canonicalText = true;
                    for (int index = 0; index < orderCount; index++) {
                        rowOffsets[index] = location.position();
                        try (BudgetedOrderInput decoded = readBudgetedOrderInput(input)) {
                            contentHash = appendOrderHash(contentHash, decoded.order);
                            canonicalText &= decoded.canonicalText;
                        }
                    }
                    viewEntryLease = Objects.requireNonNull(
                            slot9Handle.pool().reserve(INTERN_ENTRY_BYTES),
                            "returned-order view entry lease");
                    returned = new ReturnedOrderList(rowOffsets, location.position(),
                            orderCount, null, 0, 0, contentHash, canonicalText);
                }
                encodedVector = VectorEncoding.raw();
            } else if (mode == 1) {
                int distance = input.readUnsignedByte();
                int prefixLength = input.readInt();
                int suffixLength = input.readInt();
                int middleCount = input.readInt();
                long priorSequence = Math.subtractExact(sequence, distance);
                if (distance < 1 || distance > 4 || priorSequence < 0L
                        || priorSequence / 16L != sequence / 16L
                        || prefixLength < 0 || suffixLength < 0
                        || middleCount < 0
                        || Math.addExact(Math.addExact(prefixLength, suffixLength), middleCount)
                                != orderCount) {
                    throw new IllegalArgumentException(
                            "Career query vector reference is invalid");
                }
                CareerOrderBookQueryHistorySnapshot.QueryRecord prior =
                        queries.get(Math.toIntExact(priorSequence));
                List<CareerOrderBookQueryHistorySnapshot.OrderInput> priorOrders =
                        prior.returnedOrders();
                if (Math.addExact(prefixLength, suffixLength) > priorOrders.size()) {
                    throw new IllegalArgumentException(
                            "Career query vector reference exceeds source");
                }
                if (orderCount > Math.addExact((long) priorOrders.size(),
                        input.available() / 56L)) {
                    throw new IllegalArgumentException(
                            "Career referenced query vector is oversized");
                }
                if (prefixLength == orderCount && middleCount == 0) {
                    returned = priorOrders;
                } else if (orderCount == 0) {
                    returned = List.of();
                } else {
                    if (middleCount > 0) {
                        rowOffsetsLease = reserveRowOffsets(middleCount);
                        rowOffsets = new long[middleCount];
                    } else {
                        rowOffsets = EMPTY_ROW_OFFSETS;
                    }
                    int contentHash = 1;
                    boolean canonicalText = listCanonicalText(priorOrders);
                    for (int index = 0; index < prefixLength; index++) {
                        contentHash = appendOrderHash(contentHash, priorOrders, index);
                    }
                    if (middleCount > input.available() / 56) {
                        throw new IllegalArgumentException(
                                "Career referenced query vector is truncated");
                    }
                    for (int index = 0; index < middleCount; index++) {
                        rowOffsets[index] = location.position();
                        try (BudgetedOrderInput decoded = readBudgetedOrderInput(input)) {
                            contentHash = appendOrderHash(contentHash, decoded.order);
                            canonicalText &= decoded.canonicalText;
                        }
                    }
                    for (int index = priorOrders.size() - suffixLength;
                            index < priorOrders.size(); index++) {
                        contentHash = appendOrderHash(contentHash, priorOrders, index);
                    }
                    viewEntryLease = Objects.requireNonNull(
                            slot9Handle.pool().reserve(INTERN_ENTRY_BYTES),
                            "returned-order view entry lease");
                    returned = new ReturnedOrderList(rowOffsets, location.position(), orderCount,
                            priorOrders, prefixLength, suffixLength, contentHash, canonicalText);
                }
                encodedVector = new VectorEncoding(distance, prefixLength, suffixLength);
            } else {
                throw new IllegalArgumentException("Career query vector mode is unsupported");
            }

            VectorEncoding canonical = chooseVectorEncoding(sequence, returned);
            if (!canonical.equals(encodedVector)) {
                throw new IllegalArgumentException(
                        "Career query vector encoding is not canonical");
            }
            if (returned instanceof ReturnedOrderList view) {
                Qch1AllocationBudget.Lease transferredEntry = viewEntryLease;
                viewEntryLease = null;
                Qch1AllocationBudget.Lease transferred = rowOffsetsLease;
                rowOffsetsLease = null;
                returned = returnedOrderInterner.intern(
                        view, transferredEntry, transferred);
                rowOffsets = null;
            }
            return new CareerOrderBookQueryHistorySnapshot.QueryRecord(sequence,
                    consumerSequence, ordinal, quoteDepthSourceSequence, kind, side, countLimit,
                    predicatePrice, tolerance, traderType, callsite, returned, intResult);
        } catch (IOException | RuntimeException | Error failure) {
            if (rowOffsets != null && rowOffsets != EMPTY_ROW_OFFSETS) {
                Arrays.fill(rowOffsets, 0L);
            }
            if (viewEntryLease != null) viewEntryLease.close();
            if (rowOffsetsLease != null) rowOffsetsLease.close();
            throw failure;
        }
    }

    private BudgetedOrderInput readBudgetedOrderInput(DataInputStream input)
            throws IOException {
        Qch1AllocationBudget.Lease entryLease = Objects.requireNonNull(
                slot9Handle.pool().reserve(INTERN_ENTRY_BYTES), "OrderInput entry lease");
        TextLeaseBundle textLease = null;
        try {
            textLease = new TextLeaseBundle();
            String id = readBudgetedUtf8(input, textLease);
            long sequence = input.readLong();
            String traderType = readBudgetedUtf8(input, textLease);
            String displayName = readBudgetedUtf8(input, textLease);
            OrderSide side = CareerOrderBookQueryHistorySoA.side(input.readUnsignedByte());
            OrderType orderType = CareerOrderBookQueryHistorySoA.orderType(input.readUnsignedByte());
            OrderStatus status = CareerOrderBookQueryHistorySoA.orderStatus(
                    input.readUnsignedByte());
            double price = Double.longBitsToDouble(input.readLong());
            int originalVolume = input.readInt();
            int remainingVolume = input.readInt();
            long timestamp = input.readLong();
            long logicalPlacementTick = input.readLong();
            int simulationCode = input.readUnsignedByte();
            if (simulationCode > 1) {
                throw new IllegalArgumentException(
                        "Career query order simulation flag is invalid");
            }
            boolean canonicalText = hasNoStripWhitespace(id)
                    && hasNoStripWhitespace(displayName);
            long normalizationScratchBytes = 0L;
            if (!hasNoStripWhitespace(id)) {
                normalizationScratchBytes = Math.addExact(normalizationScratchBytes,
                        textViewBytes(id));
            }
            if (!hasNoStripWhitespace(displayName)) {
                normalizationScratchBytes = Math.addExact(normalizationScratchBytes,
                        textViewBytes(displayName));
            }
            Qch1AllocationBudget.Lease normalizationScratchLease = null;
            try {
                if (normalizationScratchBytes > 0L) {
                    normalizationScratchLease = Objects.requireNonNull(
                            slot9Handle.pool().reserve(normalizationScratchBytes),
                            "text-normalization scratch lease");
                }
                CareerOrderBookQueryHistorySnapshot.OrderInput order =
                        new CareerOrderBookQueryHistorySnapshot.OrderInput(id, sequence,
                                traderType, displayName, side, orderType, status, price,
                                originalVolume, remainingVolume, timestamp,
                                logicalPlacementTick, simulationCode == 1);
                BudgetedOrderInput result = new BudgetedOrderInput(order, canonicalText,
                        entryLease, textLease);
                entryLease = null;
                textLease = null;
                return result;
            } finally {
                closeLease(normalizationScratchLease);
            }
        } catch (IOException | RuntimeException | Error failure) {
            closeLease(entryLease);
            if (textLease != null) textLease.close();
            throw failure;
        }
    }

    private String readBudgetedUtf8(DataInputStream input, TextLeaseBundle textLease)
            throws IOException {
        int byteLength = input.readInt();
        if (byteLength < 0 || byteLength > 1_048_576 || byteLength > input.available()) {
            throw new IllegalArgumentException("Career query event UTF-8 length is invalid");
        }
        long viewBytes = Math.addExact(64L, Math.multiplyExact(2L, (long) byteLength));
        Qch1AllocationBudget.Lease textViewLease = Objects.requireNonNull(
                slot9Handle.pool().reserve(viewBytes), "text-view lease");
        try {
            textLease.add(textViewLease);
        } catch (RuntimeException | Error failure) {
            textViewLease.close();
            throw failure;
        }
        Qch1AllocationBudget.Lease scratchLease = Objects.requireNonNull(
                slot9Handle.pool().reserve(viewBytes), "UTF-8 scratch lease");
        try {
            return decodeUtf8Body(input, byteLength);
        } finally {
            scratchLease.close();
        }
    }

    private static boolean hasNoStripWhitespace(String value) {
        return value.isEmpty() || (!Character.isWhitespace(value.codePointAt(0))
                && !Character.isWhitespace(value.codePointBefore(value.length())));
    }

    private static long textViewBytes(String value) {
        return Math.addExact(64L, Math.multiplyExact(2L,
                (long) strictUtf8Length(value)));
    }

    private static long orderInputEncodedBytes(
            CareerOrderBookQueryHistorySnapshot.OrderInput order) {
        long total = 56L;
        total = Math.addExact(total, strictUtf8Length(order.id()));
        total = Math.addExact(total, strictUtf8Length(order.traderType()));
        return Math.addExact(total, strictUtf8Length(order.traderDisplayName()));
    }

    private static boolean listCanonicalText(
            List<CareerOrderBookQueryHistorySnapshot.OrderInput> orders) {
        return !(orders instanceof CareerOrderBookQueryHistoryOwner.ReturnedOrderList view)
                || view.canonicalText;
    }

    private Qch1AllocationBudget.Lease reserveRowOffsets(int count) {
        if (count <= 0) throw new IllegalArgumentException("Career row-offset count is invalid");
        return Objects.requireNonNull(slot9Handle.pool().reserve(
                logicalArrayBytes(count, Long.BYTES)), "row-offset lease");
    }

    private static long logicalArrayBytes(int capacity, int width) {
        if (capacity < 0 || width <= 0) {
            throw new IllegalArgumentException("Career logical array dimensions are invalid");
        }
        long unaligned = Math.addExact(32L,
                Math.multiplyExact((long) capacity, (long) width));
        return Math.addExact(unaligned, 7L) & ~7L;
    }

    private CareerOrderBookQueryHistorySnapshot.OrderInput internOrder(
            BudgetedOrderInput candidate) {
        Objects.requireNonNull(candidate, "candidate");
        Qch1AllocationBudget.Lease entryLease = candidate.transferEntryLease();
        Qch1AllocationBudget.Lease textLease = candidate.transferTextLease();
        try {
            return orderInputInterner.intern(candidate.order, entryLease, textLease);
        } finally {
            candidate.close();
        }
    }

    private static void closeLease(Qch1AllocationBudget.Lease lease) {
        if (lease != null) lease.close();
    }

    private static int appendOrderHash(int hash,
            CareerOrderBookQueryHistorySnapshot.OrderInput order) {
        return 31 * hash + Objects.requireNonNull(order, "order").hashCode();
    }

    private static int appendOrderHash(int hash,
            List<CareerOrderBookQueryHistorySnapshot.OrderInput> orders, int index) {
        if (orders instanceof CareerOrderBookQueryHistoryOwner.ReturnedOrderList view) {
            return 31 * hash + view.rowHash(index);
        }
        return appendOrderHash(hash, orders.get(index));
    }

    private VectorEncoding chooseVectorEncoding(long sequence,
            List<CareerOrderBookQueryHistorySnapshot.OrderInput> returned) {
        long rawBytes = vectorRowsBytes(returned, 0, returned.size());
        long bestEncodedBytes = Math.addExact(5L, rawBytes);
        VectorEncoding best = VectorEncoding.raw();
        int lookback = (int) Math.min(4L, sequence % 16L);
        CareerOrderBookQueryHistoryEventStream.RawRangeComparator comparison =
                returned instanceof CareerOrderBookQueryHistoryOwner.ReturnedOrderList
                        && returned.size() > 0 && lookback > 0
                                ? eventStream.openRawRangeComparator() : null;
        try {
            for (int distance = 1; distance <= lookback; distance++) {
            CareerOrderBookQueryHistorySnapshot.QueryRecord previous =
                    queries.get(Math.toIntExact(sequence - distance));
            List<CareerOrderBookQueryHistorySnapshot.OrderInput> prior =
                    previous.returnedOrders();
            int maximum = Math.min(returned.size(), prior.size());
            int prefixLength = 0;
            while (prefixLength < maximum && sameOrderAt(
                    returned, prefixLength, prior, prefixLength, comparison)) {
                prefixLength++;
            }
            int suffixLength = 0;
            while (prefixLength + suffixLength < maximum
                    && sameOrderAt(returned, returned.size() - suffixLength - 1,
                            prior, prior.size() - suffixLength - 1, comparison)) {
                suffixLength++;
            }
            if (prefixLength + suffixLength == 0) continue;
            long middleBytes = vectorRowsBytes(returned, prefixLength,
                    returned.size() - suffixLength);
            long encodedBytes = Math.addExact(18L, middleBytes);
            if (encodedBytes < bestEncodedBytes) {
                bestEncodedBytes = encodedBytes;
                best = new VectorEncoding(distance, prefixLength, suffixLength);
            }
        }
        return best;
        } finally {
            if (comparison != null) comparison.close();
        }
    }

    private static long vectorRowsBytes(
            List<CareerOrderBookQueryHistorySnapshot.OrderInput> orders,
            int fromIndex, int toIndex) {
        if (orders instanceof CareerOrderBookQueryHistoryOwner.ReturnedOrderList view) {
            return view.encodedBytes(fromIndex, toIndex);
        }
        long total = 0L;
        for (int index = fromIndex; index < toIndex; index++) {
            CareerOrderBookQueryHistorySnapshot.OrderInput order = orders.get(index);
            total = Math.addExact(total, 56L);
            total = Math.addExact(total, strictUtf8Length(order.id()));
            total = Math.addExact(total, strictUtf8Length(order.traderType()));
            total = Math.addExact(total, strictUtf8Length(order.traderDisplayName()));
        }
        return total;
    }

    private static boolean sameOrderAt(
            List<CareerOrderBookQueryHistorySnapshot.OrderInput> left, int leftIndex,
            List<CareerOrderBookQueryHistorySnapshot.OrderInput> right, int rightIndex,
            CareerOrderBookQueryHistoryEventStream.RawRangeComparator comparison) {
        if (left instanceof CareerOrderBookQueryHistoryOwner.ReturnedOrderList leftView
                && right instanceof CareerOrderBookQueryHistoryOwner.ReturnedOrderList rightView) {
            return leftView.sameRow(leftIndex, rightView, rightIndex, comparison);
        }
        BudgetedOrderInput leftOrder = left
                instanceof CareerOrderBookQueryHistoryOwner.ReturnedOrderList view
                        ? view.rawRow(leftIndex)
                        : new BudgetedOrderInput(left.get(leftIndex), true, null, null);
        BudgetedOrderInput rightOrder = right
                instanceof CareerOrderBookQueryHistoryOwner.ReturnedOrderList view
                        ? view.rawRow(rightIndex)
                        : new BudgetedOrderInput(right.get(rightIndex), true, null, null);
        try (leftOrder; rightOrder) {
            return sameOrderRawBits(leftOrder.order, rightOrder.order);
        }
    }

    private static boolean sameOrderRawBits(
            CareerOrderBookQueryHistorySnapshot.OrderInput left,
            CareerOrderBookQueryHistorySnapshot.OrderInput right) {
        return left.id().equals(right.id()) && left.sequence() == right.sequence()
                && left.traderType().equals(right.traderType())
                && left.traderDisplayName().equals(right.traderDisplayName())
                && left.side() == right.side() && left.orderType() == right.orderType()
                && left.status() == right.status()
                && Double.doubleToRawLongBits(left.price())
                        == Double.doubleToRawLongBits(right.price())
                && left.originalVolume() == right.originalVolume()
                && left.remainingVolume() == right.remainingVolume()
                && left.timestamp() == right.timestamp()
                && left.logicalPlacementTick() == right.logicalPlacementTick()
                && left.simulation() == right.simulation();
    }

    private static void writeUtf8(DataOutputStream output, String value) throws IOException {
        Objects.requireNonNull(value, "value");
        int byteLength = strictUtf8Length(value);
        if (byteLength > 1_048_576) {
            throw new IllegalArgumentException("Career query event text is too long");
        }
        output.writeInt(byteLength);
        for (int index = 0; index < value.length(); index++) {
            int codePoint = value.charAt(index);
            if (Character.isHighSurrogate((char) codePoint)) {
                codePoint = Character.toCodePoint(value.charAt(index), value.charAt(++index));
            }
            if (codePoint <= 0x7f) {
                output.writeByte(codePoint);
            } else if (codePoint <= 0x7ff) {
                output.writeByte(0xc0 | (codePoint >>> 6));
                output.writeByte(0x80 | (codePoint & 0x3f));
            } else if (codePoint <= 0xffff) {
                output.writeByte(0xe0 | (codePoint >>> 12));
                output.writeByte(0x80 | ((codePoint >>> 6) & 0x3f));
                output.writeByte(0x80 | (codePoint & 0x3f));
            } else {
                output.writeByte(0xf0 | (codePoint >>> 18));
                output.writeByte(0x80 | ((codePoint >>> 12) & 0x3f));
                output.writeByte(0x80 | ((codePoint >>> 6) & 0x3f));
                output.writeByte(0x80 | (codePoint & 0x3f));
            }
        }
    }

    private static int strictUtf8Length(String value) {
        Objects.requireNonNull(value, "value");
        long byteLength = 0L;
        for (int index = 0; index < value.length(); index++) {
            char current = value.charAt(index);
            if (current <= 0x7f) {
                byteLength++;
            } else if (current <= 0x7ff) {
                byteLength += 2L;
            } else if (Character.isHighSurrogate(current)) {
                if (index + 1 >= value.length()
                        || !Character.isLowSurrogate(value.charAt(index + 1))) {
                    throw new IllegalArgumentException("Career query event text is malformed UTF-16");
                }
                index++;
                byteLength += 4L;
            } else if (Character.isLowSurrogate(current)) {
                throw new IllegalArgumentException("Career query event text is malformed UTF-16");
            } else {
                byteLength += 3L;
            }
            if (byteLength > Integer.MAX_VALUE) {
                throw new IllegalArgumentException("Career query event text length overflowed");
            }
        }
        return Math.toIntExact(byteLength);
    }

    private static String readUtf8(DataInputStream input) throws IOException {
        int byteLength = input.readInt();
        if (byteLength < 0 || byteLength > 1_048_576 || byteLength > input.available()) {
            throw new IllegalArgumentException("Career query event UTF-8 length is invalid");
        }
        return decodeUtf8Body(input, byteLength);
    }

    private static String decodeUtf8Body(DataInputStream input, int byteLength)
            throws IOException {
        StringBuilder value = new StringBuilder(Math.min(byteLength, 4096));
        int consumed = 0;
        while (consumed < byteLength) {
            int first = input.readUnsignedByte();
            consumed++;
            int codePoint;
            if (first <= 0x7f) {
                codePoint = first;
            } else if (first >= 0xc2 && first <= 0xdf) {
                int second = readContinuation(input);
                consumed++;
                codePoint = ((first & 0x1f) << 6) | (second & 0x3f);
            } else if (first >= 0xe0 && first <= 0xef) {
                int second = readContinuation(input);
                int third = readContinuation(input);
                consumed += 2;
                if (first == 0xe0 && second < 0xa0 || first == 0xed && second >= 0xa0) {
                    throw new IllegalArgumentException("Career query event UTF-8 is noncanonical");
                }
                codePoint = ((first & 0x0f) << 12) | ((second & 0x3f) << 6)
                        | (third & 0x3f);
            } else if (first >= 0xf0 && first <= 0xf4) {
                int second = readContinuation(input);
                int third = readContinuation(input);
                int fourth = readContinuation(input);
                consumed += 3;
                if (first == 0xf0 && second < 0x90 || first == 0xf4 && second > 0x8f) {
                    throw new IllegalArgumentException("Career query event UTF-8 is noncanonical");
                }
                codePoint = ((first & 0x07) << 18) | ((second & 0x3f) << 12)
                        | ((third & 0x3f) << 6) | (fourth & 0x3f);
            } else {
                throw new IllegalArgumentException("Career query event UTF-8 lead byte is invalid");
            }
            if (consumed > byteLength) {
                throw new IllegalArgumentException("Career query event UTF-8 ended mid-codepoint");
            }
            if (codePoint <= 0xffff) {
                value.append((char) codePoint);
            } else {
                int supplementary = codePoint - 0x10000;
                value.append((char) (0xd800 | (supplementary >>> 10)));
                value.append((char) (0xdc00 | (supplementary & 0x3ff)));
            }
        }
        return value.toString();
    }

    private static int readContinuation(DataInputStream input) throws IOException {
        int next = input.readUnsignedByte();
        if ((next & 0xc0) != 0x80) {
            throw new IllegalArgumentException("Career query event UTF-8 continuation is invalid");
        }
        return next;
    }

    private record VectorEncoding(int referenceDistance, int prefixLength, int suffixLength) {
        private VectorEncoding {
            if (referenceDistance < 0 || prefixLength < 0 || suffixLength < 0) {
                throw new IllegalArgumentException("Career query vector encoding is invalid");
            }
        }

        private static VectorEncoding raw() { return new VectorEncoding(0, 0, 0); }
    }

    void complete(PreparedConsumer consumer, String sourceProfile) {
        requireActive(consumer);
        if (activePass == null || consumer.passStamp != activePass.passStamp
                || consumer.ordinal != activePass.nextConsumerIndex) {
            throw new IllegalStateException("Career OrderBook query pass order is invalid");
        }
        consumer.sourceProfile = Objects.requireNonNull(sourceProfile, "sourceProfile").strip();
        if (consumer.sourceProfile.isEmpty()) {
            throw new IllegalStateException("Career OrderBook consumer source profile is empty");
        }
        try (CareerOrderBookQueryHistoryEventStream.ReadSession ignored =
                eventStream.openReadSession()) {
            requireAllowedQuerySequence(consumer);
        }
        CareerOrderBookQueryHistorySnapshot.ConsumerRecord record =
                new CareerOrderBookQueryHistorySnapshot.ConsumerRecord(
                        consumer.sequence, consumer.passStamp, consumer.ordinal,
                        consumer.lifecycleStamp, consumer.consumerKind, consumer.sourceProfile,
                        consumer.reservedQueryCapacity, consumer.firstQuerySequence,
                        consumer.lastQuerySequence, consumer.queryCount);
        try {
            eventStream.append(CareerOrderBookQueryHistoryEventStream.Type.CONSUMER,
                    output -> writeConsumerRecord(output, record));
        } catch (RuntimeException | Error appendFailure) {
            inDoubt = true;
            if (failure == null) failure = appendFailure;
            throw appendFailure;
        }
        consumer.completed = true;
        active = null;
        activePass.nextConsumerIndex = Math.addExact(activePass.nextConsumerIndex, 1);
    }

    private void requireAllowedQuerySequence(PreparedConsumer consumer) {
        if (consumer.consumerKind.startsWith("INSTITUTIONAL:")) {
            if (!matchesInstitutionalQueryPairs(consumer)) {
                throw new IllegalStateException(
                        "Career institutional OrderBook query sequence differs from its source groups");
            }
            return;
        }
        if (consumer.consumerKind.equals("MAIN_FORCE:1")) {
            if (!matchesMainForceQueryGroups(consumer)) {
                throw new IllegalStateException(
                        "Career MainForce OrderBook query groups differ from their source callsites");
            }
            return;
        }
        List<List<CareerOrderBookQueryHistorySnapshot.QueryKind>> admitted =
                allowedQuerySequences(consumer.consumerKind);
        if (admitted == null) return;
        for (List<CareerOrderBookQueryHistorySnapshot.QueryKind> expected : admitted) {
            if (consumer.queryCount != expected.size()) continue;
            boolean matches = true;
            for (int ordinal = 0; ordinal < expected.size(); ordinal++) {
                long sequence = Math.addExact(consumer.firstQuerySequence, ordinal);
                CareerOrderBookQueryHistorySnapshot.QueryRecord actual = queries.get(
                        Math.toIntExact(sequence));
                if (actual.sequence() != sequence
                        || actual.consumerSequence() != consumer.sequence
                        || actual.ordinal() != ordinal || actual.kind() != expected.get(ordinal)) {
                    matches = false;
                    break;
                }
            }
            if (matches && matchesQueryProjectionParameters(consumer, expected)) return;
        }
        throw new IllegalStateException(
                "Career OrderBook consumer query source differs from its admitted branches");
    }

    private boolean matchesQueryProjectionParameters(PreparedConsumer consumer,
            List<CareerOrderBookQueryHistorySnapshot.QueryKind> expected) {
        if (consumer.consumerKind.startsWith("MARKET_MAKER:")) {
            int[] topDepths = {10, 10, 5, 5, 5, 5, 1, 1};
            if (consumer.queryCount != 10) return false;
            for (int ordinal = 0; ordinal < expected.size(); ordinal++) {
                CareerOrderBookQueryHistorySnapshot.QueryRecord actual = queries.get(
                        Math.toIntExact(Math.addExact(consumer.firstQuerySequence, ordinal)));
                int expectedLimit = ordinal < topDepths.length ? topDepths[ordinal] : 0;
                if (actual.countLimit() != expectedLimit) return false;
            }
            return true;
        }
        if (consumer.consumerKind.startsWith("NOISE_TRADER:")) {
            String profilePrefix = "NOISE_TRADER:";
            if (!consumer.sourceProfile.startsWith(profilePrefix)) return false;
            String expectedTraderType = consumer.sourceProfile.substring(profilePrefix.length());
            if (expectedTraderType.isBlank()) return false;
            for (int ordinal = 0; ordinal < expected.size(); ordinal++) {
                CareerOrderBookQueryHistorySnapshot.QueryRecord actual = queries.get(
                        Math.toIntExact(Math.addExact(consumer.firstQuerySequence, ordinal)));
                int expectedLimit = ordinal < 2 ? 1 : 0;
                if (actual.countLimit() != expectedLimit) return false;
                if ((actual.kind()
                        == CareerOrderBookQueryHistorySnapshot.QueryKind.BUY_ORDERS_BY_TRADER_TYPE
                        || actual.kind()
                        == CareerOrderBookQueryHistorySnapshot.QueryKind.SELL_ORDERS_BY_TRADER_TYPE)
                        && !actual.traderType().equals(expectedTraderType)) return false;
            }
        }
        if (consumer.consumerKind.startsWith("RETAIL_DECISION:")) {
            return matchesRetailDecisionCallsites(consumer, expected.size());
        }
        return true;
    }

    private boolean matchesRetailDecisionCallsites(PreparedConsumer consumer, int count) {
        String staleBuy = OrderBook.CareerOrderBookQueryCallsite
                .RETAIL_DECISION_STALE_CANCEL_BUY.name();
        String staleSell = OrderBook.CareerOrderBookQueryCallsite
                .RETAIL_DECISION_STALE_CANCEL_SELL.name();
        String refreshBuy = OrderBook.CareerOrderBookQueryCallsite
                .RETAIL_DECISION_REFRESH_OWN_BUY.name();
        String refreshSell = OrderBook.CareerOrderBookQueryCallsite
                .RETAIL_DECISION_REFRESH_OWN_SELL.name();
        String pendingBuy = OrderBook.CareerOrderBookQueryCallsite
                .RETAIL_DECISION_PENDING_BUY.name();
        return switch (count) {
            case 0 -> true;
            case 1 -> queryCallsite(consumer, 0).equals(pendingBuy);
            case 2 -> matchesRetailPair(consumer, 0, staleBuy, staleSell)
                    || matchesRetailPair(consumer, 0, refreshBuy, refreshSell);
            case 3 -> matchesRetailPair(consumer, 0, staleBuy, staleSell)
                            && queryCallsite(consumer, 2).equals(pendingBuy)
                    || matchesRetailPair(consumer, 0, refreshBuy, refreshSell)
                            && queryCallsite(consumer, 2).equals(pendingBuy);
            case 4 -> matchesRetailPair(consumer, 0, staleBuy, staleSell)
                    && matchesRetailPair(consumer, 2, refreshBuy, refreshSell);
            case 5 -> matchesRetailPair(consumer, 0, staleBuy, staleSell)
                    && matchesRetailPair(consumer, 2, refreshBuy, refreshSell)
                    && queryCallsite(consumer, 4).equals(pendingBuy);
            default -> false;
        };
    }

    private boolean matchesRetailPair(PreparedConsumer consumer, int ordinal,
            String expectedBuy, String expectedSell) {
        return queryCallsite(consumer, ordinal).equals(expectedBuy)
                && queryCallsite(consumer, ordinal + 1).equals(expectedSell);
    }

    private String queryCallsite(PreparedConsumer consumer, int ordinal) {
        return queries.get(Math.toIntExact(Math.addExact(
                consumer.firstQuerySequence, ordinal))).callsite();
    }

    private boolean matchesInstitutionalQueryPairs(PreparedConsumer consumer) {
        if ((consumer.queryCount & 1) != 0) return false;
        int institutionalIndex = institutionalIndex(consumer.consumerKind);
        if (institutionalIndex < 0 || institutionalIndex > 6) {
            return false;
        }
        if ((institutionalIndex == 0 || institutionalIndex == 2)
                && !matchesNamedInstitutionalQueryGrammar(consumer, institutionalIndex == 0)) {
            return false;
        }
        if (institutionalIndex != 0 && institutionalIndex != 2
                && !matchesRegularInstitutionalFallback(consumer)) {
            return false;
        }
        CareerOrderBookQueryHistorySnapshot.QueryKind buy =
                CareerOrderBookQueryHistorySnapshot.QueryKind.BUY_ORDERS;
        CareerOrderBookQueryHistorySnapshot.QueryKind sell =
                CareerOrderBookQueryHistorySnapshot.QueryKind.SELL_ORDERS;
        CareerOrderBookQueryHistorySnapshot.QueryKind topBuy =
                CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_BUY_ORDERS;
        CareerOrderBookQueryHistorySnapshot.QueryKind topSell =
                CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_SELL_ORDERS;
        for (int ordinal = 0; ordinal < consumer.queryCount; ordinal += 2) {
            long sequence = Math.addExact(consumer.firstQuerySequence, ordinal);
            CareerOrderBookQueryHistorySnapshot.QueryRecord first = queries.get(
                    Math.toIntExact(sequence));
            CareerOrderBookQueryHistorySnapshot.QueryRecord second = queries.get(
                    Math.toIntExact(Math.addExact(sequence, 1)));
            if (first.sequence() != sequence || second.sequence() != Math.addExact(sequence, 1)
                    || first.consumerSequence() != consumer.sequence
                    || second.consumerSequence() != consumer.sequence
                    || first.ordinal() != ordinal || second.ordinal() != ordinal + 1) {
                return false;
            }
            boolean fullBookPair = first.kind() == buy && second.kind() == sell;
            boolean topBookPair = first.kind() == topBuy && second.kind() == topSell;
            if (!fullBookPair && !topBookPair) return false;
            if (topBookPair) {
                // Every trusted Career institutional snapshot requests exactly
                // the best bid and ask. A different depth would be an unlisted
                // source projection even though the query kinds still match.
                if (first.countLimit() != 1 || second.countLimit() != 1 || ordinal < 2) {
                    return false;
                }
                CareerOrderBookQueryHistorySnapshot.QueryRecord previousBuy = queries.get(
                        Math.toIntExact(sequence - 2));
                CareerOrderBookQueryHistorySnapshot.QueryRecord previousSell = queries.get(
                        Math.toIntExact(sequence - 1));
                if (previousBuy.kind() != buy || previousSell.kind() != sell) return false;
            }
        }
        return true;
    }

    private boolean matchesNamedInstitutionalQueryGrammar(
            PreparedConsumer consumer, boolean blackShark) {
        CareerOrderBookQueryHistorySnapshot.QueryKind buy =
                CareerOrderBookQueryHistorySnapshot.QueryKind.BUY_ORDERS;
        CareerOrderBookQueryHistorySnapshot.QueryKind sell =
                CareerOrderBookQueryHistorySnapshot.QueryKind.SELL_ORDERS;
        CareerOrderBookQueryHistorySnapshot.QueryKind topBuy =
                CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_BUY_ORDERS;
        CareerOrderBookQueryHistorySnapshot.QueryKind topSell =
                CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_SELL_ORDERS;
        List<CareerOrderBookQueryHistorySnapshot.QueryKind> fullPair = List.of(buy, sell);
        List<CareerOrderBookQueryHistorySnapshot.QueryKind> input = concat(
                fullPair, List.of(topBuy, topSell));

        String[] profile = consumer.sourceProfile.split(":", -1);
        String expectedActor = blackShark ? "BLACK_SHARK" : "YONGSHENG";
        if (profile.length != 4 || !expectedActor.equals(profile[0])) return false;
        boolean candidateSupplier;
        boolean beliefPrefix;
        boolean goalShadowSuffix;
        if (blackShark) {
            candidateSupplier = "CANDIDATE".equals(profile[1])
                    || "GOAL_AWARE".equals(profile[1]);
            if (!candidateSupplier && !"LEGACY".equals(profile[1])) return false;
            beliefPrefix = "BELIEF".equals(profile[2]);
            if (!beliefPrefix && !"NO_BELIEF".equals(profile[2])) return false;
            goalShadowSuffix = "GOAL_SHADOW".equals(profile[3]);
            if (!goalShadowSuffix && !"NO_GOAL_SHADOW".equals(profile[3])) return false;
            if (goalShadowSuffix && !beliefPrefix) return false;
            if ("GOAL_AWARE".equals(profile[1])
                    && (!beliefPrefix || goalShadowSuffix)) return false;
        } else {
            candidateSupplier = "CANDIDATE".equals(profile[1]);
            if (!candidateSupplier && !"LEGACY".equals(profile[1])) return false;
            if (!"NONE".equals(profile[2]) || !"NONE".equals(profile[3])) return false;
            beliefPrefix = false;
            goalShadowSuffix = false;
        }

        List<List<CareerOrderBookQueryHistorySnapshot.QueryKind>> sourceCycles = List.of(
                concat(fullPair, fullPair),
                concat(concat(fullPair, fullPair), input),
                concat(concat(concat(fullPair, fullPair), fullPair), input),
                concat(input, concat(fullPair, fullPair)),
                concat(input, concat(concat(fullPair, fullPair), input)),
                concat(input, concat(concat(concat(fullPair, fullPair), fullPair), input)));
        int firstCycle = candidateSupplier ? 3 : 0;
        for (int index = firstCycle; index < firstCycle + 3; index++) {
            List<CareerOrderBookQueryHistorySnapshot.QueryKind> expected = sourceCycles.get(index);
            if (beliefPrefix) expected = concat(input, expected);
            if (goalShadowSuffix) expected = concat(expected, input);
            if (matchesInstitutionalQueryKinds(consumer, expected)) return true;
        }
        return false;
    }

    private boolean matchesInstitutionalQueryKinds(PreparedConsumer consumer,
            List<CareerOrderBookQueryHistorySnapshot.QueryKind> expected) {
        if (consumer.queryCount != expected.size()) return false;
        for (int ordinal = 0; ordinal < expected.size(); ordinal++) {
            CareerOrderBookQueryHistorySnapshot.QueryRecord query = queries.get(
                    Math.toIntExact(Math.addExact(consumer.firstQuerySequence, ordinal)));
            if (query.kind() != expected.get(ordinal)) return false;
        }
        return true;
    }

    private static int institutionalIndex(String consumerKind) {
        String prefix = "INSTITUTIONAL:";
        if (consumerKind == null || !consumerKind.startsWith(prefix)) return -1;
        try {
            String suffix = consumerKind.substring(prefix.length());
            int index = Integer.parseInt(suffix);
            return Integer.toString(index).equals(suffix) ? index : -1;
        } catch (NumberFormatException invalidIndex) {
            return -1;
        }
    }

    private boolean matchesRegularInstitutionalFallback(PreparedConsumer consumer) {
        if (consumer.queryCount != 4 && consumer.queryCount != 8
                && consumer.queryCount != 10) return false;
        CareerOrderBookQueryHistorySnapshot.QueryKind buy =
                CareerOrderBookQueryHistorySnapshot.QueryKind.BUY_ORDERS;
        CareerOrderBookQueryHistorySnapshot.QueryKind sell =
                CareerOrderBookQueryHistorySnapshot.QueryKind.SELL_ORDERS;
        for (int ordinal = 0; ordinal < consumer.queryCount; ordinal += 2) {
            CareerOrderBookQueryHistorySnapshot.QueryRecord first = queries.get(
                    Math.toIntExact(Math.addExact(consumer.firstQuerySequence, ordinal)));
            CareerOrderBookQueryHistorySnapshot.QueryRecord second = queries.get(
                    Math.toIntExact(Math.addExact(consumer.firstQuerySequence, ordinal + 1L)));
            boolean finalTopPair = consumer.queryCount > 4
                    && ordinal == consumer.queryCount - 2;
            CareerOrderBookQueryHistorySnapshot.QueryKind expectedBuy = finalTopPair
                    ? CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_BUY_ORDERS : buy;
            CareerOrderBookQueryHistorySnapshot.QueryKind expectedSell = finalTopPair
                    ? CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_SELL_ORDERS : sell;
            if (first.kind() != expectedBuy || second.kind() != expectedSell) {
                return false;
            }
        }
        return true;
    }

    private boolean matchesMainForceQueryGroups(PreparedConsumer consumer) {
        CareerOrderBookQueryHistorySnapshot.QueryKind buy =
                CareerOrderBookQueryHistorySnapshot.QueryKind.BUY_ORDERS;
        CareerOrderBookQueryHistorySnapshot.QueryKind sell =
                CareerOrderBookQueryHistorySnapshot.QueryKind.SELL_ORDERS;
        CareerOrderBookQueryHistorySnapshot.QueryKind topBuy =
                CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_BUY_ORDERS;
        CareerOrderBookQueryHistorySnapshot.QueryKind topSell =
                CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_SELL_ORDERS;
        for (int ordinal = 0; ordinal < consumer.queryCount; ordinal++) {
            CareerOrderBookQueryHistorySnapshot.QueryRecord actual =
                    mainForceQuery(consumer, ordinal);
            long expectedSequence = Math.addExact(consumer.firstQuerySequence, ordinal);
            if (actual.sequence() != expectedSequence
                    || actual.consumerSequence() != consumer.sequence
                    || actual.ordinal() != ordinal) return false;
        }
        int firstTop = findMainForceKind(consumer, topBuy, 0);
        if (firstTop < 0) return matchesMainForceEventEarlyReturn(consumer);
        if (!matchesMainForceTopPair(consumer, firstTop)) return false;
        if (firstTop != 0 && (firstTop != 2
                || mainForceQuery(consumer, 0).kind() != buy
                || mainForceQuery(consumer, 1).kind() != sell)) return false;

        int tailStart = firstTop + 2;
        boolean hasPostExecutionTopPair = tailStart + 1 < consumer.queryCount
                && mainForceQuery(consumer, tailStart).kind() == topBuy;
        if (hasPostExecutionTopPair) {
            if (!matchesMainForceTopPair(consumer, tailStart)) return false;
            tailStart += 2;
            int tailCount = consumer.queryCount - tailStart;
            return tailCount == 0 || tailCount == 1
                    && mainForceQuery(consumer, tailStart).kind() == sell;
        }
        int tailCount = consumer.queryCount - tailStart;
        if (tailCount == 0) return true;
        if (tailCount != 1) return false;
        CareerOrderBookQueryHistorySnapshot.QueryKind tailKind =
                mainForceQuery(consumer, tailStart).kind();
        return tailKind == buy || tailKind == sell
                || tailKind == CareerOrderBookQueryHistorySnapshot.QueryKind.AVAILABLE_BUY_VOLUME
                || tailKind == CareerOrderBookQueryHistorySnapshot.QueryKind.AVAILABLE_SELL_VOLUME;
    }

    private CareerOrderBookQueryHistorySnapshot.QueryRecord mainForceQuery(
            PreparedConsumer consumer, int ordinal) {
        return queries.get(Math.toIntExact(Math.addExact(
                consumer.firstQuerySequence, ordinal)));
    }

    private int findMainForceKind(PreparedConsumer consumer,
            CareerOrderBookQueryHistorySnapshot.QueryKind kind, int startOrdinal) {
        for (int ordinal = startOrdinal; ordinal < consumer.queryCount; ordinal++) {
            CareerOrderBookQueryHistorySnapshot.QueryKind actual =
                    mainForceQuery(consumer, ordinal).kind();
            if (actual == kind) return ordinal;
            if (actual == CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_SELL_ORDERS) {
                return -1;
            }
        }
        return -1;
    }

    private boolean matchesMainForceTopPair(PreparedConsumer consumer, int ordinal) {
        if (ordinal + 1 >= consumer.queryCount) return false;
        CareerOrderBookQueryHistorySnapshot.QueryRecord first =
                mainForceQuery(consumer, ordinal);
        CareerOrderBookQueryHistorySnapshot.QueryRecord second =
                mainForceQuery(consumer, ordinal + 1);
        return first.kind() == CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_BUY_ORDERS
                && second.kind() == CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_SELL_ORDERS
                && first.countLimit() == 5 && second.countLimit() == 5;
    }

    private boolean matchesMainForceEventEarlyReturn(PreparedConsumer consumer) {
        if (consumer.queryCount == 0) return true;
        CareerOrderBookQueryHistorySnapshot.QueryKind buy =
                CareerOrderBookQueryHistorySnapshot.QueryKind.BUY_ORDERS;
        CareerOrderBookQueryHistorySnapshot.QueryKind sell =
                CareerOrderBookQueryHistorySnapshot.QueryKind.SELL_ORDERS;
        CareerOrderBookQueryHistorySnapshot.QueryKind availableBuy =
                CareerOrderBookQueryHistorySnapshot.QueryKind.AVAILABLE_BUY_VOLUME;
        CareerOrderBookQueryHistorySnapshot.QueryKind availableSell =
                CareerOrderBookQueryHistorySnapshot.QueryKind.AVAILABLE_SELL_VOLUME;
        if (consumer.queryCount == 1) {
            CareerOrderBookQueryHistorySnapshot.QueryRecord only = queries.get(
                    Math.toIntExact(consumer.firstQuerySequence));
            return only.kind() == availableBuy || only.kind() == availableSell;
        }
        if (consumer.queryCount == 2) {
            return queries.get(Math.toIntExact(consumer.firstQuerySequence)).kind() == buy
                    && queries.get(Math.toIntExact(Math.addExact(
                            consumer.firstQuerySequence, 1))).kind() == sell;
        }
        if (consumer.queryCount == 3) {
            long first = consumer.firstQuerySequence;
            CareerOrderBookQueryHistorySnapshot.QueryKind firstKind = queries.get(
                    Math.toIntExact(first)).kind();
            CareerOrderBookQueryHistorySnapshot.QueryKind secondKind = queries.get(
                    Math.toIntExact(Math.addExact(first, 1))).kind();
            CareerOrderBookQueryHistorySnapshot.QueryKind thirdKind = queries.get(
                    Math.toIntExact(Math.addExact(first, 2))).kind();
            return firstKind == buy && secondKind == sell
                    && (thirdKind == availableBuy || thirdKind == availableSell);
        }
        return false;
    }

    private static List<List<CareerOrderBookQueryHistorySnapshot.QueryKind>> allowedQuerySequences(
            String consumerKind) {
        CareerOrderBookQueryHistorySnapshot.QueryKind buy =
                CareerOrderBookQueryHistorySnapshot.QueryKind.BUY_ORDERS;
        CareerOrderBookQueryHistorySnapshot.QueryKind sell =
                CareerOrderBookQueryHistorySnapshot.QueryKind.SELL_ORDERS;
        CareerOrderBookQueryHistorySnapshot.QueryKind topBuy =
                CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_BUY_ORDERS;
        CareerOrderBookQueryHistorySnapshot.QueryKind topSell =
                CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_SELL_ORDERS;
        CareerOrderBookQueryHistorySnapshot.QueryKind filteredBuy =
                CareerOrderBookQueryHistorySnapshot.QueryKind.BUY_ORDERS_BY_TRADER_TYPE;
        CareerOrderBookQueryHistorySnapshot.QueryKind filteredSell =
                CareerOrderBookQueryHistorySnapshot.QueryKind.SELL_ORDERS_BY_TRADER_TYPE;
        if (consumerKind.startsWith("RETAIL_MAINTENANCE:")
                || consumerKind.equals("RETAIL_SHARED_FRAME_PREPARATION")
                || consumerKind.equals("BLACK_SHARK_POST_SETTLEMENT")
                || consumerKind.equals("YONGSHENG_POST_SETTLEMENT")
                || consumerKind.equals("KEVIN_POST_SETTLEMENT")
                || consumerKind.equals("LAO_WANG_POST_SETTLEMENT")) {
            return List.of(List.of(buy, sell));
        }
        if (consumerKind.startsWith("MARKET_MAKER:")) {
            List<CareerOrderBookQueryHistorySnapshot.QueryKind> base = List.of(
                    topBuy, topSell, topBuy, topSell, topBuy, topSell, topBuy, topSell);
            return List.of(concat(base, List.of(buy, sell)));
        }
        if (consumerKind.startsWith("NOISE_TRADER:")) {
            List<CareerOrderBookQueryHistorySnapshot.QueryKind> base = List.of(topBuy, topSell);
            List<CareerOrderBookQueryHistorySnapshot.QueryKind> baselineCancel =
                    concat(base, List.of(buy, sell));
            List<CareerOrderBookQueryHistorySnapshot.QueryKind> adaptiveCancel =
                    concat(base, List.of(filteredBuy, filteredSell));
            return List.of(List.of(), base, baselineCancel, adaptiveCancel,
                    concat(baselineCancel, List.of(filteredBuy, filteredSell)));
        }
        if (consumerKind.startsWith("RETAIL_DECISION:")) {
            List<CareerOrderBookQueryHistorySnapshot.QueryKind> oneMaintenancePair =
                    List.of(buy, sell);
            List<CareerOrderBookQueryHistorySnapshot.QueryKind> twoMaintenancePairs =
                    concat(oneMaintenancePair, oneMaintenancePair);
            return List.of(List.of(), List.of(buy), oneMaintenancePair,
                    concat(oneMaintenancePair, List.of(buy)), twoMaintenancePairs,
                    concat(twoMaintenancePairs, List.of(buy)));
        }
        return null;
    }

    private static <T> List<T> concat(List<T> left, List<T> right) {
        ArrayList<T> combined = new ArrayList<>(left.size() + right.size());
        combined.addAll(left);
        combined.addAll(right);
        return List.copyOf(combined);
    }

    void markInDoubt(PreparedConsumer consumer, Throwable cause) {
        ensureNotRestoreOnlyQuarantined();
        if (consumer != null && consumer.owner == this) active = null;
        activePass = null;
        inDoubt = true;
        if (failure == null) failure = cause;
    }

    boolean isInDoubt() {
        return inDoubt || failure != null;
    }

    boolean isRetailDecisionConsumer(PreparedConsumer consumer) {
        return consumer != null && consumer.owner == this && active == consumer
                && consumer.consumerKind.startsWith("RETAIL_DECISION:");
    }

    CareerOrderBookQueryHistorySnapshot snapshot(CareerTradingDaySnapshot dayState,
            int simulationTick, long quoteDepthSourceHighWater) {
        ensureNotRestoreOnlyQuarantined();
        Objects.requireNonNull(dayState, "dayState");
        if (inDoubt || failure != null || active != null || activePass != null
                || simulationTick < installSimulationTick) {
            throw new IllegalStateException("Career OrderBook query history is incomplete");
        }
        CareerOrderBookQueryHistoryEventStream frozen = eventStream.freeze();
        try {
            CareerOrderBookQueryHistoryOwner reader = snapshotReader(careerId, generation,
                    installSimulationTick, slot9Handle, frozen, passManifestValues);
            return CareerOrderBookQueryHistorySnapshot.fromEventStream(careerId, generation,
                    dayState, simulationTick, quoteDepthSourceHighWater, frozen, reader);
        } catch (RuntimeException | Error failure) {
            frozen.close();
            throw failure;
        }
    }

    private void requireActive(PreparedConsumer consumer) {
        if (restoreOnlyQuarantined || inDoubt || consumer == null || consumer.owner != this
                || active != consumer
                || consumer.completed) {
            throw new IllegalStateException("Career OrderBook query consumer is not active");
        }
    }

    private void ensureNotRestoreOnlyQuarantined() {
        if (restoreOnlyQuarantined) {
            throw new IllegalStateException(
                    "Career OrderBook query owner is restore-only quarantined");
        }
    }

    boolean isInstitutionalConsumer(PreparedConsumer consumer) {
        requireActive(consumer);
        return consumer.consumerKind.startsWith("INSTITUTIONAL:");
    }

    List<CareerOrderBookQueryHistorySnapshot.PassRecord> passesView() { return passes; }

    List<CareerOrderBookQueryHistorySnapshot.ConsumerRecord> consumersView() {
        return consumers;
    }

    List<CareerOrderBookQueryHistorySnapshot.QueryRecord> queriesView() { return queries; }

    @Override
    public void close() {
        eventStream.close();
        returnedOrderInterner.close();
        orderInputInterner.close();
    }

    private void ensureQueryKindAllowed(PreparedConsumer consumer,
            CareerOrderBookQueryHistorySnapshot.QueryKind queryKind) {
        requireActive(consumer);
        if (queryKind == null || !consumer.allowedQueryKinds.contains(queryKind)) {
            throw new IllegalStateException("Career OrderBook query kind is not admitted for "
                    + consumer.consumerKind);
        }
    }

    private static Set<CareerOrderBookQueryHistorySnapshot.QueryKind> allowedQueryKinds(
            String consumerKind) {
        Set<CareerOrderBookQueryHistorySnapshot.QueryKind> fullBook = Set.of(
                CareerOrderBookQueryHistorySnapshot.QueryKind.BUY_ORDERS,
                CareerOrderBookQueryHistorySnapshot.QueryKind.SELL_ORDERS);
        if (consumerKind.startsWith("MARKET_MAKER:")) {
            return Set.of(CareerOrderBookQueryHistorySnapshot.QueryKind.BUY_ORDERS,
                    CareerOrderBookQueryHistorySnapshot.QueryKind.SELL_ORDERS,
                    CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_BUY_ORDERS,
                    CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_SELL_ORDERS);
        }
        if (consumerKind.startsWith("NOISE_TRADER:")) {
            return Set.of(CareerOrderBookQueryHistorySnapshot.QueryKind.BUY_ORDERS,
                    CareerOrderBookQueryHistorySnapshot.QueryKind.SELL_ORDERS,
                    CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_BUY_ORDERS,
                    CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_SELL_ORDERS,
                    CareerOrderBookQueryHistorySnapshot.QueryKind.BUY_ORDERS_BY_TRADER_TYPE,
                    CareerOrderBookQueryHistorySnapshot.QueryKind.SELL_ORDERS_BY_TRADER_TYPE);
        }
        if (consumerKind.startsWith("INSTITUTIONAL:")) {
            return Set.of(CareerOrderBookQueryHistorySnapshot.QueryKind.BUY_ORDERS,
                    CareerOrderBookQueryHistorySnapshot.QueryKind.SELL_ORDERS,
                    CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_BUY_ORDERS,
                    CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_SELL_ORDERS);
        }
        if (consumerKind.startsWith("RETAIL_MAINTENANCE:")
                || consumerKind.equals("RETAIL_SHARED_FRAME_PREPARATION")
                || consumerKind.startsWith("RETAIL_DECISION:")) {
            return fullBook;
        }
        if (consumerKind.equals("MAIN_FORCE:1")) {
            return Set.of(CareerOrderBookQueryHistorySnapshot.QueryKind.BUY_ORDERS,
                    CareerOrderBookQueryHistorySnapshot.QueryKind.SELL_ORDERS,
                    CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_BUY_ORDERS,
                    CareerOrderBookQueryHistorySnapshot.QueryKind.TOP_SELL_ORDERS,
                    CareerOrderBookQueryHistorySnapshot.QueryKind.AVAILABLE_BUY_VOLUME,
                    CareerOrderBookQueryHistorySnapshot.QueryKind.AVAILABLE_SELL_VOLUME);
        }
        if (consumerKind.equals("BLACK_SHARK_POST_SETTLEMENT")
                || consumerKind.equals("YONGSHENG_POST_SETTLEMENT")
                || consumerKind.equals("KEVIN_POST_SETTLEMENT")
                || consumerKind.equals("LAO_WANG_POST_SETTLEMENT")) {
            return fullBook;
        }
        throw new IllegalStateException(
                "Career OrderBook consumer has no query-kind roster: " + consumerKind);
    }

    private void ensureQueryCapacityAvailable(PreparedConsumer consumer) {
        requireActive(consumer);
        if (consumer.queryCount >= consumer.reservedQueryCapacity) {
            throw new IllegalStateException(
                    "Career OrderBook query consumer exceeded its pre-reserved capacity");
        }
    }
}
