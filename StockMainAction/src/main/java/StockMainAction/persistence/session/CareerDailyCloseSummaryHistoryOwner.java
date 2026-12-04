package StockMainAction.persistence.session;

import StockMainAction.model.game.CareerCloseResult;
import StockMainAction.model.game.CareerCloseStatus;
import StockMainAction.model.game.CareerCloseSummary;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Root-owned, in-memory confirmed daily close summary history for trusted Career roots. */
final class CareerDailyCloseSummaryHistoryOwner {
    static final int REVISION = 1;
    static final String OWNER_KIND = "CAREER_DAILY_CLOSE_SUMMARY";
    static final String PRODUCER_KIND = "DAILY_CLOSE_SUMMARY";
    static final String STABLE_INSTANCE_ID = "PRIMARY";

    enum Coverage { COMPLETE, INCOMPLETE }
    enum State { READY, PREPARED, RETRY_REQUIRED, IN_DOUBT }

    record Stamp(CareerId careerId, long generation, int day, CareerTradingPhase phase,
            int tradingTicksCompleted, long phaseEpoch, int simulationTick) {
        Stamp {
            Objects.requireNonNull(careerId, "careerId");
            Objects.requireNonNull(phase, "phase");
            if (generation <= 0 || day <= 0 || tradingTicksCompleted < 0
                    || tradingTicksCompleted > 1_200 || phaseEpoch < 0 || simulationTick < 0) {
                throw new IllegalArgumentException("Career close summary stamp is invalid");
            }
        }
    }

    record Entry(long producerSequence, Stamp before, Stamp after, CareerCloseSummary summary) {
        Entry {
            if (producerSequence <= 0) {
                throw new IllegalArgumentException("producer sequence must be positive");
            }
            Objects.requireNonNull(before, "before");
            Objects.requireNonNull(after, "after");
            Objects.requireNonNull(summary, "summary");
            if (summary.day() != before.day() || summary.day() != after.day()) {
                throw new IllegalArgumentException("summary day must match source stamps");
            }
        }
    }

    record Snapshot(String ownerKind, String ownerInstanceId, int revision, String producerKind,
            String producerInstanceId, CareerId careerId, Stamp coverageStart,
            Coverage coverage, long lastAssignedSequence, long confirmedHighWater,
            List<Entry> entries) {
        Snapshot {
            entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
        }
    }

    static final class Reservation {
        private final CareerDailyCloseSummaryHistoryOwner owner;
        private final long sequence;
        private final Stamp before;

        private Reservation(CareerDailyCloseSummaryHistoryOwner owner, long sequence,
                Stamp before) {
            this.owner = owner;
            this.sequence = sequence;
            this.before = before;
        }
    }

    private final CareerId careerId;
    private final long generation;
    private final Stamp coverageStart;
    private List<Entry> entries = List.of();
    private Coverage coverage = Coverage.COMPLETE;
    private State state = State.READY;
    private long lastAssignedSequence;
    private long confirmedHighWater;
    private Reservation activeReservation;

    CareerDailyCloseSummaryHistoryOwner(CareerId careerId, long generation,
            Stamp coverageStart) {
        this.careerId = Objects.requireNonNull(careerId, "careerId");
        this.generation = generation;
        this.coverageStart = Objects.requireNonNull(coverageStart, "coverageStart");
        if (generation <= 0 || !careerId.equals(coverageStart.careerId())
                || generation != coverageStart.generation() || coverageStart.day() != 1
                || coverageStart.phase() != CareerTradingPhase.PRE_MARKET
                || coverageStart.tradingTicksCompleted() != 0) {
            throw new IllegalArgumentException("trusted Career origin stamp is invalid");
        }
    }

    long generation() { return generation; }

    CareerId careerId() { return careerId; }

    Reservation reserve(int expectedDay, Stamp before) {
        Objects.requireNonNull(before, "before");
        if (coverage != Coverage.COMPLETE || state == State.IN_DOUBT
                || state == State.PREPARED || activeReservation != null) {
            throw new IllegalStateException("Career close summary owner is unavailable");
        }
        if (expectedDay != entries.size() + 1 || before.day() != expectedDay
                || !careerId.equals(before.careerId()) || generation != before.generation()
                || before.phase() != CareerTradingPhase.CLOSE_PENDING
                || before.tradingTicksCompleted() != 1_200) {
            throw new IllegalStateException("Career close summary preflight does not match owner");
        }
        long sequence = Math.incrementExact(lastAssignedSequence);
        Reservation reservation = new Reservation(this, sequence, before);
        lastAssignedSequence = sequence;
        activeReservation = reservation;
        state = State.PREPARED;
        return reservation;
    }

    void releaseForRetry(Reservation reservation) {
        requireActive(reservation);
        activeReservation = null;
        state = State.RETRY_REQUIRED;
    }

    Entry confirm(Reservation reservation, Stamp after, CareerCloseSummary summary) {
        requireActive(reservation);
        Objects.requireNonNull(after, "after");
        Objects.requireNonNull(summary, "summary");
        Stamp before = reservation.before;
        long expectedAfterEpoch = Math.incrementExact(before.phaseEpoch());
        if (!careerId.equals(after.careerId()) || generation != after.generation()
                || before.day() != after.day()
                || before.tradingTicksCompleted() != after.tradingTicksCompleted()
                || before.simulationTick() != after.simulationTick()
                || before.phase() != CareerTradingPhase.CLOSE_PENDING
                || after.phase() != CareerTradingPhase.AFTER_MARKET
                || after.phaseEpoch() != expectedAfterEpoch
                || summary.day() != before.day()) {
            throw new IllegalStateException("Career close summary after-stamp mismatch");
        }
        Entry entry = new Entry(reservation.sequence, before, after, summary);
        ArrayList<Entry> next = new ArrayList<>(entries);
        next.add(entry);
        entries = List.copyOf(next);
        confirmedHighWater = reservation.sequence;
        activeReservation = null;
        state = State.READY;
        return entry;
    }

    void latchInDoubt() {
        coverage = Coverage.INCOMPLETE;
        state = State.IN_DOUBT;
    }

    Entry entryForDay(int day) {
        if (day <= 0 || day > entries.size()) return null;
        Entry entry = entries.get(day - 1);
        return entry.summary().day() == day ? entry : null;
    }

    boolean hasPreparedReservation() { return state == State.PREPARED; }

    boolean isInDoubt() { return state == State.IN_DOUBT; }

    Snapshot snapshot() {
        if (state == State.PREPARED || state == State.IN_DOUBT) {
            throw new IllegalStateException("Career close summary owner is not capturable");
        }
        return new Snapshot(OWNER_KIND, STABLE_INSTANCE_ID, REVISION, PRODUCER_KIND,
                STABLE_INSTANCE_ID, careerId, coverageStart, coverage,
                lastAssignedSequence, confirmedHighWater, entries);
    }

    void restoreDetachedSnapshot(Snapshot snapshot,
            GameSessionRuntime.CareerDailyCloseSummaryHistoryRestorePermit restorePermit) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(restorePermit, "restorePermit");
        if (!entries.isEmpty() || coverage != Coverage.COMPLETE || state != State.READY
                || lastAssignedSequence != 0L || confirmedHighWater != 0L
                || activeReservation != null
                || !OWNER_KIND.equals(snapshot.ownerKind())
                || !STABLE_INSTANCE_ID.equals(snapshot.ownerInstanceId())
                || snapshot.revision() != REVISION
                || !PRODUCER_KIND.equals(snapshot.producerKind())
                || !STABLE_INSTANCE_ID.equals(snapshot.producerInstanceId())
                || !careerId.equals(snapshot.careerId())
                || !coverageStart.equals(snapshot.coverageStart())
                || snapshot.coverage() != Coverage.COMPLETE
                || snapshot.lastAssignedSequence() < 0L
                || snapshot.confirmedHighWater() < 0L
                || snapshot.lastAssignedSequence() < snapshot.confirmedHighWater()) {
            throw new IllegalArgumentException("Career close summary restore state is invalid");
        }
        List<Entry> restoredEntries = List.copyOf(snapshot.entries());
        long previousSequence = 0L;
        for (int i = 0; i < restoredEntries.size(); i++) {
            Entry entry = restoredEntries.get(i);
            Stamp before = entry.before();
            Stamp after = entry.after();
            if (entry.producerSequence() <= previousSequence
                    || entry.producerSequence() > snapshot.confirmedHighWater()
                    || entry.summary().day() != i + 1
                    || !careerId.equals(before.careerId())
                    || !careerId.equals(after.careerId())
                    || before.generation() != generation || after.generation() != generation
                    || before.day() != i + 1 || after.day() != i + 1
                    || before.phase() != CareerTradingPhase.CLOSE_PENDING
                    || before.tradingTicksCompleted() != 1_200
                    || after.phase() != CareerTradingPhase.AFTER_MARKET
                    || after.tradingTicksCompleted() != 1_200
                    || before.simulationTick() != after.simulationTick()
                    || after.phaseEpoch() != Math.incrementExact(before.phaseEpoch())) {
                throw new IllegalArgumentException(
                        "Career close summary restore entry is invalid");
            }
            previousSequence = entry.producerSequence();
        }
        long expectedHighWater = restoredEntries.isEmpty() ? 0L
                : restoredEntries.get(restoredEntries.size() - 1).producerSequence();
        if (snapshot.confirmedHighWater() != expectedHighWater) {
            throw new IllegalArgumentException(
                    "Career close summary confirmed high-water is invalid");
        }
        entries = restoredEntries;
        lastAssignedSequence = snapshot.lastAssignedSequence();
        confirmedHighWater = snapshot.confirmedHighWater();
        coverage = snapshot.coverage();
        state = State.READY;
        restorePermit.consumeFor(this, snapshot);
    }

    private void requireActive(Reservation reservation) {
        if (reservation == null || reservation.owner != this
                || activeReservation != reservation || state != State.PREPARED) {
            throw new IllegalStateException("Career close summary reservation is stale");
        }
    }
}
