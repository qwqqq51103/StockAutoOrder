package StockMainAction.model.core;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.intelligence.PublicMarketOrderBookFacts;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Trusted append-only owner for post-mutation anonymous quote/depth states. */
final class CareerOrderBookQuoteDepthHistoryOwner {
    static final class PreparedAppend {
        private enum State { PREPARED, COMMITTED, RELEASED, IN_DOUBT }
        private final CareerOrderBookQuoteDepthHistoryOwner owner;
        private final long sequence;
        private final CareerPublicActivityLifecycleStamp stamp;
        private State state = State.PREPARED;

        private PreparedAppend(CareerOrderBookQuoteDepthHistoryOwner owner,
                long sequence, CareerPublicActivityLifecycleStamp stamp) {
            this.owner = owner;
            this.sequence = sequence;
            this.stamp = stamp;
        }
    }

    private final CareerId careerId;
    private final long generation;
    private final CareerPublicActivityLifecycleStamp installStamp;
    private final int installSimulationTick;
    private final long baselineActivitySequence;
    private final boolean restoreOnlyQuarantined;
    private final CareerOrderBookSlot9LifecycleHandle slot9Handle;
    private final ArrayList<CareerOrderBookQuoteDepthHistorySnapshot.QuoteDepthRecord> records =
            new ArrayList<>();
    private final ArrayList<CareerOrderBookQuoteDepthHistorySnapshot.SummarySegment> summaries =
            new ArrayList<>();
    private CareerOrderBookQuoteDepthHistorySnapshot restoredSnapshot;
    private long latestSequence;
    private long latestActivitySequence;
    private long lastLogicalTick;
    private long lastPhaseEpoch;
    private int lastDay;
    private int pendingCount;
    private boolean inDoubt;
    private Throwable failure;

    CareerOrderBookQuoteDepthHistoryOwner(CareerId careerId, long generation,
            CareerPublicActivityLifecycleStamp installStamp, int installSimulationTick,
            long baselineActivitySequence, double baselineQuotePrice,
            PublicMarketOrderBookFacts baselineFacts,
            CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth baselineRetailQuoteDepth) {
        this(careerId, generation, installStamp, installSimulationTick,
                baselineActivitySequence, baselineQuotePrice, baselineFacts,
                baselineRetailQuoteDepth,
                CareerOrderBookSlot9LifecycleHandle.standalone(careerId, generation,
                        new CareerOrderBookSlot9LifecycleBudget(careerId)), false);
    }

    CareerOrderBookQuoteDepthHistoryOwner(CareerId careerId, long generation,
            CareerPublicActivityLifecycleStamp installStamp, int installSimulationTick,
            long baselineActivitySequence, double baselineQuotePrice,
            PublicMarketOrderBookFacts baselineFacts,
            CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth baselineRetailQuoteDepth,
            CareerOrderBookSlot9LifecycleHandle slot9Handle) {
        this(careerId, generation, installStamp, installSimulationTick,
                baselineActivitySequence, baselineQuotePrice, baselineFacts,
                baselineRetailQuoteDepth, slot9Handle, false);
    }

    private CareerOrderBookQuoteDepthHistoryOwner(CareerId careerId, long generation,
            CareerPublicActivityLifecycleStamp installStamp, int installSimulationTick,
            long baselineActivitySequence, double baselineQuotePrice,
            PublicMarketOrderBookFacts baselineFacts,
            CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth baselineRetailQuoteDepth,
            CareerOrderBookSlot9LifecycleHandle slot9Handle,
            boolean restoreOnlyQuarantined) {
        this.careerId = Objects.requireNonNull(careerId, "careerId");
        this.slot9Handle = Objects.requireNonNull(slot9Handle, "slot9Handle");
        slot9Handle.requireOwner(careerId, generation, restoreOnlyQuarantined);
        this.generation = generation;
        this.installStamp = Objects.requireNonNull(installStamp, "installStamp");
        this.installSimulationTick = installSimulationTick;
        this.baselineActivitySequence = baselineActivitySequence;
        this.restoreOnlyQuarantined = restoreOnlyQuarantined;
        this.latestActivitySequence = baselineActivitySequence;
        this.lastLogicalTick = installSimulationTick;
        this.lastPhaseEpoch = installStamp.phaseEpoch();
        this.lastDay = installStamp.day();
        if (generation <= 0 || installSimulationTick < 0 || baselineActivitySequence < 0) {
            throw new IllegalArgumentException("Career quote/depth history baseline is invalid");
        }
        records.add(new CareerOrderBookQuoteDepthHistorySnapshot.QuoteDepthRecord(
                0, installStamp,
                CareerOrderBookQuoteDepthHistorySnapshot.OperationKind.BASELINE,
                baselineActivitySequence, baselineActivitySequence, List.of(),
                baselineQuotePrice, Objects.requireNonNull(baselineFacts, "baselineFacts"),
                Objects.requireNonNull(baselineRetailQuoteDepth, "baselineRetailQuoteDepth")));
    }

    static CareerOrderBookQuoteDepthHistoryOwner restoreQuarantined(
            CareerOrderBookQuoteDepthHistorySnapshot snapshot, long targetGeneration) {
        return restoreQuarantined(snapshot, targetGeneration,
                CareerOrderBookSlot9LifecycleHandle.standalone(snapshot.careerId(),
                        targetGeneration,
                        new CareerOrderBookSlot9LifecycleBudget(snapshot.careerId())));
    }

    static CareerOrderBookQuoteDepthHistoryOwner restoreQuarantined(
            CareerOrderBookQuoteDepthHistorySnapshot snapshot, long targetGeneration,
            CareerOrderBookSlot9LifecycleHandle slot9Handle) {
        Objects.requireNonNull(snapshot, "snapshot");
        long expectedTargetGeneration;
        try {
            expectedTargetGeneration = Math.addExact(snapshot.generation(), 1L);
        } catch (ArithmeticException overflow) {
            throw new IllegalArgumentException(
                    "Career quote/depth generation cannot be advanced", overflow);
        }
        if (targetGeneration != expectedTargetGeneration
                || snapshot.revision() != CareerOrderBookQuoteDepthHistorySnapshot.REVISION
                || snapshot.coverage()
                        != CareerOrderBookQuoteDepthHistorySnapshot.Coverage.POST_INSTALL_PREFIX
                || snapshot.failureState()
                        != CareerOrderBookQuoteDepthHistorySnapshot.FailureState.COMPLETE
                || snapshot.pendingCount() != 0
                || snapshot.rawRecord(0) == null || !snapshot.compactStorageValid()) {
            throw new IllegalArgumentException(
                    "Career quote/depth source cannot restore a quarantined owner");
        }
        CareerPublicActivityLifecycleStamp installStamp = new CareerPublicActivityLifecycleStamp(
                snapshot.installDay(), snapshot.installPhase(),
                snapshot.installTradingTicksCompleted(), snapshot.installPhaseEpoch(),
                snapshot.installSimulationTick());
        CareerOrderBookQuoteDepthHistorySnapshot.QuoteDepthRecord baseline =
                snapshot.rawRecord(0);
        CareerOrderBookQuoteDepthHistoryOwner restored =
                new CareerOrderBookQuoteDepthHistoryOwner(snapshot.careerId(), targetGeneration,
                        installStamp, snapshot.installSimulationTick(),
                        snapshot.baselineActivitySequence(), baseline.quotePrice(),
                        baseline.facts(), baseline.retailQuoteDepth(), slot9Handle, true);
        restored.records.clear();
        restored.summaries.clear();
        restored.restoredSnapshot = snapshot;
        restored.latestSequence = snapshot.ownerHighWater();
        restored.latestActivitySequence = snapshot.activityHighWater();
        CareerOrderBookQuoteDepthHistorySnapshot.ActivityLink lastLink =
                snapshot.activityLink(snapshot.ownerHighWater());
        if (lastLink == null) {
            throw new IllegalArgumentException(
                    "Career quote/depth source has no final activity link");
        }
        CareerPublicActivityLifecycleStamp lastStamp = lastLink.lifecycleStamp();
        restored.lastLogicalTick = lastStamp.simulationTick();
        restored.lastPhaseEpoch = lastStamp.phaseEpoch();
        restored.lastDay = lastStamp.day();
        return restored;
    }

    boolean isRestoreOnlyQuarantined() { return restoreOnlyQuarantined; }

    boolean matchesRestoredSnapshot(CareerOrderBookQuoteDepthHistorySnapshot snapshot,
            long targetGeneration) {
        Objects.requireNonNull(snapshot, "snapshot");
        CareerOrderBookQuoteDepthHistorySnapshot.ActivityLink last =
                snapshot.activityLink(snapshot.ownerHighWater());
        if (last == null) return false;
        return restoreOnlyQuarantined && careerId.equals(snapshot.careerId())
                && snapshot.generation() != Long.MAX_VALUE
                && generation == targetGeneration && generation == snapshot.generation() + 1L
                && installStamp.day() == snapshot.installDay()
                && installStamp.phase() == snapshot.installPhase()
                && installStamp.tradingTicksCompleted()
                        == snapshot.installTradingTicksCompleted()
                && installStamp.phaseEpoch() == snapshot.installPhaseEpoch()
                && installStamp.simulationTick() == snapshot.installSimulationTick()
                && installSimulationTick == snapshot.installSimulationTick()
                && baselineActivitySequence == snapshot.baselineActivitySequence()
                && latestSequence == snapshot.ownerHighWater()
                && latestActivitySequence == snapshot.activityHighWater()
                && lastLogicalTick == last.lifecycleStamp().simulationTick()
                && lastPhaseEpoch == last.lifecycleStamp().phaseEpoch()
                && lastDay == last.lifecycleStamp().day()
                && pendingCount == 0 && !inDoubt && failure == null
                && restoredSnapshot != null && restoredSnapshot.compactRowsEqual(snapshot)
                && snapshot.compactStorageValid()
                && records.isEmpty() && summaries.isEmpty();
    }

    PreparedAppend prepare(CareerPublicActivityLifecycleStamp stamp,
            long expectedFirstActivitySequence) {
        ensureNotRestoreOnlyQuarantined();
        Objects.requireNonNull(stamp, "stamp");
        if (inDoubt || pendingCount != 0 || expectedFirstActivitySequence != latestActivitySequence + 1
                || !isStampAdmissible(stamp)) {
            throw new IllegalStateException("Career quote/depth history is not admissible");
        }
        long nextSequence = Math.addExact(latestSequence, 1L);
        records.ensureCapacity(Math.addExact(records.size(), 1));
        int nextPendingCount = Math.addExact(pendingCount, 1);
        PreparedAppend prepared = new PreparedAppend(this, nextSequence, stamp);
        pendingCount = nextPendingCount;
        return prepared;
    }

    void commit(PreparedAppend prepared, CareerOrderBookQuoteDepthHistorySnapshot.OperationKind kind,
            long firstActivitySequence, long lastActivitySequence,
            List<PublicMarketActivityEvent.Kind> activityKinds,
            double quotePrice, PublicMarketOrderBookFacts facts,
            CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth retailQuoteDepth) {
        ensureNotRestoreOnlyQuarantined();
        Objects.requireNonNull(prepared, "prepared");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(activityKinds, "activityKinds");
        Objects.requireNonNull(facts, "facts");
        Objects.requireNonNull(retailQuoteDepth, "retailQuoteDepth");
        if (inDoubt || prepared.owner != this || prepared.state != PreparedAppend.State.PREPARED
                || prepared.sequence != latestSequence + 1
                || prepared.stamp.simulationTick() < lastLogicalTick
                || !isStampAdmissible(prepared.stamp)
                || firstActivitySequence != latestActivitySequence + 1
                || lastActivitySequence < firstActivitySequence
                || activityKinds.isEmpty()
                || lastActivitySequence - firstActivitySequence + 1 != activityKinds.size()) {
            throw new IllegalStateException("Career quote/depth append evidence is invalid");
        }
        records.add(new CareerOrderBookQuoteDepthHistorySnapshot.QuoteDepthRecord(
                prepared.sequence, prepared.stamp, kind, firstActivitySequence,
                lastActivitySequence, activityKinds, quotePrice, facts, retailQuoteDepth));
        latestSequence = prepared.sequence;
        latestActivitySequence = lastActivitySequence;
        lastLogicalTick = prepared.stamp.simulationTick();
        lastPhaseEpoch = prepared.stamp.phaseEpoch();
        lastDay = prepared.stamp.day();
        prepared.state = PreparedAppend.State.COMMITTED;
        pendingCount--;
    }

    void release(PreparedAppend prepared) {
        if (prepared == null || prepared.owner != this
                || prepared.state != PreparedAppend.State.PREPARED) return;
        prepared.state = PreparedAppend.State.RELEASED;
        pendingCount--;
        if (pendingCount < 0) {
            pendingCount = 0;
            throw new IllegalStateException("Career quote/depth pending count underflow");
        }
    }

    void markInDoubt(PreparedAppend prepared, Throwable failure) {
        ensureNotRestoreOnlyQuarantined();
        if (prepared != null && prepared.owner == this
                && prepared.state == PreparedAppend.State.PREPARED) {
            prepared.state = PreparedAppend.State.IN_DOUBT;
        }
        inDoubt = true;
        if (this.failure == null) this.failure = failure;
    }

    boolean isInDoubt() { return inDoubt; }

    CareerCurrentQuoteDepthSource currentSource() {
        if (restoreOnlyQuarantined || inDoubt || failure != null || pendingCount != 0 || records.isEmpty()
                || latestSequence < 0) {
            return CareerCurrentQuoteDepthSource.unknown();
        }
        CareerOrderBookQuoteDepthHistorySnapshot.QuoteDepthRecord latest =
                rawRecord(latestSequence);
        if (latest == null) return CareerCurrentQuoteDepthSource.unknown();
        if (latest.sequence() != latestSequence) return CareerCurrentQuoteDepthSource.unknown();
        return CareerCurrentQuoteDepthSource.exact(careerId, generation,
                latestSequence, latest.facts(), latest.retailQuoteDepth());
    }

    CareerOrderBookQuoteDepthHistorySnapshot snapshot(
            StockMainAction.model.game.CareerTradingDaySnapshot dayState,
            int simulationTick, long activityHighWater,
            CareerOrderBookQueryHistorySnapshot queryHistory) {
        try {
            ensureNotRestoreOnlyQuarantined();
            Objects.requireNonNull(dayState, "dayState");
            Objects.requireNonNull(queryHistory, "queryHistory");
            if (inDoubt || failure != null || dayState.tradingFrozen() || pendingCount != 0
                    || simulationTick < installSimulationTick
                    || latestActivitySequence != activityHighWater) {
                throw new IllegalStateException("Career quote/depth history is unavailable");
            }
        } catch (RuntimeException | Error failure) {
            try {
                if (queryHistory != null) queryHistory.close();
            } catch (RuntimeException | Error cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
            throw failure;
        }
        return CareerOrderBookQuoteDepthHistorySnapshot.fromOwnerRows(careerId, generation,
                installStamp, installSimulationTick, baselineActivitySequence,
                dayState, simulationTick, activityHighWater, latestSequence,
                pendingCount, records, summaries, queryHistory, slot9Handle.pool());
    }

    private CareerOrderBookQuoteDepthHistorySnapshot.QuoteDepthRecord rawRecord(long sequence) {
        if (restoredSnapshot != null) return restoredSnapshot.rawRecord(sequence);
        int low = 0;
        int high = records.size() - 1;
        while (low <= high) {
            int middle = (low + high) >>> 1;
            CareerOrderBookQuoteDepthHistorySnapshot.QuoteDepthRecord record = records.get(middle);
            int compared = Long.compare(record.sequence(), sequence);
            if (compared == 0) return record;
            if (compared < 0) low = middle + 1;
            else high = middle - 1;
        }
        return null;
    }

    private void ensureNotRestoreOnlyQuarantined() {
        if (restoreOnlyQuarantined) {
            throw new IllegalStateException(
                    "Career quote/depth owner is restore-only quarantined");
        }
    }

    private boolean isStampAdmissible(CareerPublicActivityLifecycleStamp stamp) {
        return stamp.day() >= lastDay && stamp.phaseEpoch() >= lastPhaseEpoch
                && stamp.simulationTick() >= lastLogicalTick
                && stamp.simulationTick() >= installSimulationTick;
    }
}
