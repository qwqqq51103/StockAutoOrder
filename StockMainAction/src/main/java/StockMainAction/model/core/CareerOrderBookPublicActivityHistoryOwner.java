package StockMainAction.model.core;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingDaySnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Trusted, append-only install-after owner for one OrderBook activity producer. */
final class CareerOrderBookPublicActivityHistoryOwner {
    static final class PreparedAppend {
        private enum State { PREPARED, COMMITTED, RELEASED, IN_DOUBT }
        private final CareerOrderBookPublicActivityHistoryOwner owner;
        private final long sequence;
        private final CareerPublicActivityLifecycleStamp lifecycleStamp;
        private State state = State.PREPARED;

        private PreparedAppend(CareerOrderBookPublicActivityHistoryOwner owner, long sequence,
                CareerPublicActivityLifecycleStamp lifecycleStamp) {
            this.owner = owner;
            this.sequence = sequence;
            this.lifecycleStamp = lifecycleStamp;
        }

        CareerPublicActivityLifecycleStamp lifecycleStamp() { return lifecycleStamp; }
    }

    private final CareerId careerId;
    private final long generation;
    private final CareerPublicActivityLifecycleStamp installStamp;
    private final long baselineSourceSequence;
    private final ArrayList<CareerOrderBookPublicActivityHistorySnapshot.ActivityRecord>
            activities = new ArrayList<>();
    private final boolean restoreOnlyQuarantined;
    private long latestSequence;
    private long lastLogicalTick;
    private long lastPhaseEpoch;
    private int lastDay;
    private int pendingEventCount;
    private boolean inDoubt;
    private Throwable failure;

    CareerOrderBookPublicActivityHistoryOwner(CareerId careerId, long generation,
            CareerPublicActivityLifecycleStamp installStamp,
            long baselineSourceSequence) {
        this(careerId, generation, installStamp, baselineSourceSequence, false);
    }

    private CareerOrderBookPublicActivityHistoryOwner(CareerId careerId, long generation,
            CareerPublicActivityLifecycleStamp installStamp, long baselineSourceSequence,
            boolean restoreOnlyQuarantined) {
        this.careerId = Objects.requireNonNull(careerId, "careerId");
        this.generation = generation;
        this.installStamp = Objects.requireNonNull(installStamp, "installStamp");
        this.baselineSourceSequence = baselineSourceSequence;
        this.restoreOnlyQuarantined = restoreOnlyQuarantined;
        this.latestSequence = baselineSourceSequence;
        this.lastLogicalTick = installStamp.simulationTick();
        this.lastPhaseEpoch = installStamp.phaseEpoch();
        this.lastDay = installStamp.day();
        if (generation <= 0 || baselineSourceSequence < 0) {
            throw new IllegalArgumentException("Career activity history baseline is invalid");
        }
    }

    static CareerOrderBookPublicActivityHistoryOwner restoreQuarantined(
            CareerOrderBookPublicActivityHistorySnapshot snapshot, long targetGeneration) {
        Objects.requireNonNull(snapshot, "snapshot");
        long expectedTargetGeneration;
        try {
            expectedTargetGeneration = Math.addExact(snapshot.generation(), 1L);
        } catch (ArithmeticException overflow) {
            throw new IllegalArgumentException(
                    "Career activity owner generation cannot be advanced", overflow);
        }
        if (targetGeneration != expectedTargetGeneration
                || snapshot.revision() != CareerOrderBookPublicActivityHistorySnapshot.REVISION
                || snapshot.coverage()
                        != CareerOrderBookPublicActivityHistorySnapshot.Coverage.POST_INSTALL_PREFIX
                || snapshot.failureState()
                        != CareerOrderBookPublicActivityHistorySnapshot.FailureState.COMPLETE
                || snapshot.pendingEventCount() != 0) {
            throw new IllegalArgumentException(
                    "Career activity source cannot restore a quarantined target owner");
        }
        CareerPublicActivityLifecycleStamp installStamp = new CareerPublicActivityLifecycleStamp(
                snapshot.installDay(), snapshot.installPhase(),
                snapshot.installTradingTicksCompleted(), snapshot.installPhaseEpoch(),
                snapshot.installSimulationTick());
        CareerOrderBookPublicActivityHistoryOwner restored =
                new CareerOrderBookPublicActivityHistoryOwner(snapshot.careerId(),
                        targetGeneration, installStamp, snapshot.baselineSourceSequence(), true);
        restored.activities.addAll(snapshot.activities());
        restored.latestSequence = snapshot.ownerHighWater();
        if (!snapshot.activities().isEmpty()) {
            CareerPublicActivityLifecycleStamp lastStamp = snapshot.activities()
                    .get(snapshot.activities().size() - 1).lifecycleStamp();
            restored.lastLogicalTick = lastStamp.simulationTick();
            restored.lastPhaseEpoch = lastStamp.phaseEpoch();
            restored.lastDay = lastStamp.day();
        }
        return restored;
    }

    boolean isRestoreOnlyQuarantined() { return restoreOnlyQuarantined; }

    boolean matchesRestoredSnapshot(
            CareerOrderBookPublicActivityHistorySnapshot snapshot, long targetGeneration,
            StockMarketModel.CareerPublicActivityOwnerRestorePermit permit, OrderBook book) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(permit, "permit");
        Objects.requireNonNull(book, "book");
        permit.assertReadbackAllowed(this, book, snapshot, targetGeneration);
        CareerPublicActivityLifecycleStamp expectedLastStamp = installStamp;
        if (!snapshot.activities().isEmpty()) {
            expectedLastStamp = snapshot.activities().get(snapshot.activities().size() - 1)
                    .lifecycleStamp();
        }
        if (!restoreOnlyQuarantined || !careerId.equals(snapshot.careerId())
                || generation != targetGeneration
                || snapshot.generation() == Long.MAX_VALUE
                || generation != snapshot.generation() + 1L
                || installStamp.day() != snapshot.installDay()
                || installStamp.phase() != snapshot.installPhase()
                || installStamp.tradingTicksCompleted()
                        != snapshot.installTradingTicksCompleted()
                || installStamp.phaseEpoch() != snapshot.installPhaseEpoch()
                || installStamp.simulationTick() != snapshot.installSimulationTick()
                || baselineSourceSequence != snapshot.baselineSourceSequence()
                || latestSequence != snapshot.ownerHighWater()
                || lastLogicalTick != expectedLastStamp.simulationTick()
                || lastPhaseEpoch != expectedLastStamp.phaseEpoch()
                || lastDay != expectedLastStamp.day()
                || pendingEventCount != 0 || inDoubt || failure != null
                || activities == snapshot.activities()
                || activities.size() != snapshot.activities().size()) {
            return false;
        }
        for (int index = 0; index < activities.size(); index++) {
            if (!activities.get(index).equals(snapshot.activities().get(index))) return false;
        }
        return true;
    }

    PreparedAppend prepare(PublicMarketActivityJournal.PreparedEvent event,
            CareerPublicActivityLifecycleStamp lifecycleStamp) {
        Objects.requireNonNull(event, "event");
        Objects.requireNonNull(lifecycleStamp, "lifecycleStamp");
        if (restoreOnlyQuarantined) {
            throw new IllegalStateException("Career activity owner is restore-only quarantined");
        }
        long expected = Math.addExact(latestSequence, 1L);
        if (inDoubt || event.sequence() != expected
                || !isStampAdmissible(lifecycleStamp)) {
            throw new IllegalStateException("Career activity history source sequence is not admissible");
        }
        activities.ensureCapacity(Math.addExact(
                Math.addExact(activities.size(), pendingEventCount), 1));
        PreparedAppend prepared = new PreparedAppend(this, expected, lifecycleStamp);
        pendingEventCount = Math.addExact(pendingEventCount, 1);
        return prepared;
    }

    PreparedAppend[] prepareBatch(PublicMarketActivityJournal.PreparedEvent[] sourceEvents,
            CareerPublicActivityLifecycleStamp lifecycleStamp) {
        Objects.requireNonNull(sourceEvents, "sourceEvents");
        Objects.requireNonNull(lifecycleStamp, "lifecycleStamp");
        if (restoreOnlyQuarantined) {
            throw new IllegalStateException("Career activity owner is restore-only quarantined");
        }
        if (inDoubt || !isStampAdmissible(lifecycleStamp)) {
            throw new IllegalStateException("Career activity history is in doubt or stale");
        }
        PreparedAppend[] result = new PreparedAppend[sourceEvents.length];
        long expected = latestSequence;
        for (int index = 0; index < sourceEvents.length; index++) {
            expected = Math.addExact(expected, 1L);
            PublicMarketActivityJournal.PreparedEvent event =
                    Objects.requireNonNull(sourceEvents[index], "source event");
            if (event.sequence() != expected) {
                throw new IllegalStateException(
                        "Career activity history batch sequence is not contiguous");
            }
            result[index] = new PreparedAppend(this, expected, lifecycleStamp);
        }
        activities.ensureCapacity(Math.addExact(
                Math.addExact(activities.size(), pendingEventCount), sourceEvents.length));
        pendingEventCount = Math.addExact(pendingEventCount, sourceEvents.length);
        return result;
    }

    void commit(PreparedAppend prepared, PublicMarketActivityEvent event) {
        Objects.requireNonNull(prepared, "prepared");
        Objects.requireNonNull(event, "event");
        if (restoreOnlyQuarantined || inDoubt || prepared.owner != this
                || prepared.state != PreparedAppend.State.PREPARED
                || prepared.sequence != Math.addExact(latestSequence, 1L)
                || event.sequence() != prepared.sequence
                || event.logicalTick() != prepared.lifecycleStamp.simulationTick()
                || event.logicalTick() < lastLogicalTick
                || !isStampAdmissible(prepared.lifecycleStamp)) {
            throw new IllegalStateException("Career activity history append evidence is invalid");
        }
        activities.add(new CareerOrderBookPublicActivityHistorySnapshot.ActivityRecord(
                event, prepared.lifecycleStamp));
        latestSequence = event.sequence();
        lastLogicalTick = event.logicalTick();
        lastPhaseEpoch = prepared.lifecycleStamp.phaseEpoch();
        lastDay = prepared.lifecycleStamp.day();
        prepared.state = PreparedAppend.State.COMMITTED;
        pendingEventCount--;
    }

    void release(PreparedAppend prepared) {
        if (prepared == null || prepared.owner != this
                || prepared.state != PreparedAppend.State.PREPARED) return;
        prepared.state = PreparedAppend.State.RELEASED;
        pendingEventCount--;
        if (pendingEventCount < 0) {
            pendingEventCount = 0;
            throw new IllegalStateException("Career activity history pending count underflow");
        }
    }

    void markInDoubt(Throwable failure) {
        inDoubt = true;
        if (this.failure == null) this.failure = failure;
    }

    void markInDoubt(PreparedAppend prepared, Throwable failure) {
        if (prepared != null && prepared.owner == this
                && prepared.state == PreparedAppend.State.PREPARED) {
            prepared.state = PreparedAppend.State.IN_DOUBT;
        }
        markInDoubt(failure);
    }

    boolean isInDoubt(PreparedAppend prepared) {
        return prepared != null && prepared.owner == this
                && prepared.state == PreparedAppend.State.IN_DOUBT;
    }

    boolean isInDoubt() { return inDoubt; }
    long latestSequence() { return latestSequence; }
    int pendingEventCount() { return pendingEventCount; }
    long baselineSourceSequence() { return baselineSourceSequence; }

    CareerOrderBookPublicActivityHistorySnapshot snapshot(
            CareerTradingDaySnapshot dayState, int simulationTick,
            long sourceHighWater) {
        Objects.requireNonNull(dayState, "dayState");
        if (restoreOnlyQuarantined || inDoubt || failure != null
                || dayState.tradingFrozen() || pendingEventCount != 0
                || simulationTick < installStamp.simulationTick()
                || sourceHighWater != latestSequence
                || latestSequence < baselineSourceSequence) {
            throw new IllegalStateException("Career OrderBook activity history is unavailable");
        }
        return new CareerOrderBookPublicActivityHistorySnapshot(careerId, generation,
                installStamp.day(), installStamp.phase(),
                installStamp.tradingTicksCompleted(), installStamp.phaseEpoch(),
                installStamp.simulationTick(), baselineSourceSequence, dayState.day(), dayState.phase(),
                dayState.tradingTicksCompleted(), dayState.phaseEpoch(), simulationTick,
                sourceHighWater, latestSequence, pendingEventCount, activities);
    }

    private boolean isStampAdmissible(CareerPublicActivityLifecycleStamp stamp) {
        return stamp.day() >= lastDay && stamp.phaseEpoch() >= lastPhaseEpoch
                && stamp.simulationTick() >= lastLogicalTick
                && stamp.simulationTick() >= installStamp.simulationTick();
    }
}
