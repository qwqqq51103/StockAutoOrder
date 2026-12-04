package StockMainAction.application.intelligence;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import StockMainAction.model.intelligence.MarketSignalType;
import StockMainAction.model.intelligence.activity.ParticipantActivityType;

/**
 * Package-private append-only archive primitive for the trusted Career journal.
 *
 * <p>The trusted Career journal connects this archive to the live producer with
 * a prepared source candidate. Its high-water remains archive-local and is not
 * evidence that a source transition and its archive copy were both committed.</p>
 */
final class CareerPublicIntelligenceTransitionArchive {
    static final int EXPECTED_L1_SOURCE_TYPES = 8;
    static final int EXPECTED_L2_SOURCE_TYPES = 6;
    static final int MAX_REFERENCE_SLOTS_PER_PASS =
            EXPECTED_L1_SOURCE_TYPES + EXPECTED_L2_SOURCE_TYPES;

    enum PassOutcome {
        NONE,
        RESERVED,
        COMPLETED,
        PREVENTED,
        IN_DOUBT
    }

    enum CancellationOutcome {
        PREVENTED,
        IN_DOUBT
    }

    record State(List<PlayerPublicTransitionRecord> entries, long archiveHighWater,
            long lastCompletedPassTick, PassOutcome lastPassOutcome,
            long lastPreparationStamp, long activePassStamp,
            boolean failureAuthorityOutstanding, boolean candidatePending,
            long pendingCandidateSequence, long pendingCandidatePassStamp) {
        State {
            entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
            Objects.requireNonNull(lastPassOutcome, "lastPassOutcome");
            if (archiveHighWater < 0 || lastCompletedPassTick < -1
                    || lastPreparationStamp < 0 || activePassStamp < 0
                    || pendingCandidateSequence < 0
                    || pendingCandidatePassStamp < 0
                    || candidatePending != (pendingCandidateSequence > 0)
                    || candidatePending != (pendingCandidatePassStamp > 0)) {
                throw new IllegalArgumentException("Career transition archive state is invalid");
            }
            if (archiveHighWater != entries.size()) {
                throw new IllegalArgumentException("Career transition archive prefix is invalid");
            }
            long expectedSequence = 1L;
            for (PlayerPublicTransitionRecord entry : entries) {
                if (entry.generation() < 1L || entry.sequence() != expectedSequence) {
                    throw new IllegalArgumentException("Career transition archive entries are invalid");
                }
                expectedSequence = Math.addExact(expectedSequence, 1L);
            }
        }
    }

    /** O(1) internal admission view; unlike State it never copies the archive entries. */
    record Metadata(int archiveSize, long archiveHighWater,
            long lastCompletedPassTick, PassOutcome lastPassOutcome,
            long lastPreparationStamp, long activePassStamp,
            boolean failureAuthorityOutstanding, boolean candidatePending,
            long pendingCandidateSequence, long pendingCandidatePassStamp) { }

    record ReadPage(List<PlayerPublicTransitionRecord> records, Metadata metadata) {
        ReadPage {
            records = List.copyOf(Objects.requireNonNull(records, "records"));
            Objects.requireNonNull(metadata, "metadata");
        }
    }

    static final class Reservation {
        private final CareerPublicIntelligenceTransitionArchive owner;
        private final long preparationStamp;
        private final long baseSequence;
        private final long lastReservedSequence;
        private final int baseArchiveSize;
        private final long baseArchiveHighWater;
        private final int expectedTimeStep;
        private int appendedCount;
        private boolean failureAuthorityIssued;
        private boolean failureAuthorityOutstanding;
        private PassOutcome outcome = PassOutcome.RESERVED;

        private Reservation(CareerPublicIntelligenceTransitionArchive owner,
                long preparationStamp, long baseSequence, long lastReservedSequence,
                int baseArchiveSize, long baseArchiveHighWater, int expectedTimeStep) {
            this.owner = owner;
            this.preparationStamp = preparationStamp;
            this.baseSequence = baseSequence;
            this.lastReservedSequence = lastReservedSequence;
            this.baseArchiveSize = baseArchiveSize;
            this.baseArchiveHighWater = baseArchiveHighWater;
            this.expectedTimeStep = expectedTimeStep;
        }

        int reservedReferenceSlots() {
            return MAX_REFERENCE_SLOTS_PER_PASS;
        }

        long firstReservedSequence() {
            return Math.addExact(baseSequence, 1L);
        }

        long lastReservedSequence() {
            return lastReservedSequence;
        }

        int expectedTimeStep() {
            return expectedTimeStep;
        }

        PassOutcome outcome() {
            return outcome;
        }
    }

    private final long generation;
    private final ArrayList<PlayerPublicTransitionRecord> entries = new ArrayList<>();
    private Reservation activeReservation;
    private long archiveHighWater;
    private long lastCompletedPassTick = -1L;
    private long lastPreparationStamp;
    private boolean failureAuthorityOutstanding;
    private PassOutcome lastPassOutcome = PassOutcome.NONE;
    private long pendingCandidateSequence;
    private long pendingCandidatePassStamp;

    CareerPublicIntelligenceTransitionArchive(long generation) {
        if (generation < 1L) {
            throw new IllegalArgumentException("journal generation must be positive");
        }
        this.generation = generation;
    }

    synchronized void restoreCareerOwnerState(State restored) {
        Objects.requireNonNull(restored, "restored");
        if (!entries.isEmpty() || activeReservation != null || archiveHighWater != 0L
                || lastCompletedPassTick != -1L || lastPreparationStamp != 0L
                || failureAuthorityOutstanding || lastPassOutcome != PassOutcome.NONE
                || pendingCandidateSequence != 0L || pendingCandidatePassStamp != 0L
                || restored.activePassStamp() != 0L || restored.failureAuthorityOutstanding()
                || restored.candidatePending() || restored.pendingCandidateSequence() != 0L
                || restored.pendingCandidatePassStamp() != 0L
                || restored.lastPassOutcome() == PassOutcome.RESERVED
                || restored.lastPassOutcome() == PassOutcome.IN_DOUBT) {
            throw new IllegalArgumentException("Career transition archive is not restorable");
        }
        for (PlayerPublicTransitionRecord entry : restored.entries()) {
            if (entry.generation() != generation) {
                throw new IllegalArgumentException(
                        "Career transition archive generation was not rebound");
            }
        }
        entries.addAll(restored.entries());
        archiveHighWater = restored.archiveHighWater();
        lastCompletedPassTick = restored.lastCompletedPassTick();
        lastPassOutcome = restored.lastPassOutcome();
        lastPreparationStamp = restored.lastPreparationStamp();
        failureAuthorityOutstanding = restored.failureAuthorityOutstanding();
        pendingCandidateSequence = restored.pendingCandidateSequence();
        pendingCandidatePassStamp = restored.pendingCandidatePassStamp();
    }

    synchronized Reservation reserveEligibleTick(
            long nextSequence, int currentTimeStep, long preparationStamp) {
        if (nextSequence < 0L || currentTimeStep < 0 || preparationStamp <= 0L) {
            throw new IllegalArgumentException("Career transition preflight identity is invalid");
        }
        if (MarketSignalType.values().length != EXPECTED_L1_SOURCE_TYPES
                || ParticipantActivityType.values().length != EXPECTED_L2_SOURCE_TYPES) {
            throw new IllegalStateException(
                    "Career transition source vocabulary no longer matches 8+6 preflight slots");
        }
        if (activeReservation != null || lastPassOutcome == PassOutcome.IN_DOUBT
                || pendingCandidateSequence != 0L || preparationStamp <= lastPreparationStamp) {
            throw new IllegalStateException("Career transition archive is not available");
        }
        if (nextSequence != archiveHighWater || entries.size() != archiveHighWater) {
            throw new IllegalStateException("Career transition source/archive prefix is not aligned");
        }

        int requiredCapacity = checkedRequiredCapacity(entries.size());
        long lastReservedSequence = checkedLastReservedSequence(nextSequence);
        int expectedTimeStep = checkedNextTimeStep(currentTimeStep);
        Reservation reservation = new Reservation(this, preparationStamp, nextSequence,
                lastReservedSequence, entries.size(), archiveHighWater, expectedTimeStep);

        // This may grow storage, but it does not change entries, sequence or coverage.
        entries.ensureCapacity(requiredCapacity);
        activeReservation = reservation;
        lastPreparationStamp = preparationStamp;
        lastPassOutcome = PassOutcome.RESERVED;
        return reservation;
    }

    synchronized void markFailureAuthorityIssued(Reservation reservation) {
        requireActive(reservation);
        if (reservation.failureAuthorityIssued || reservation.failureAuthorityOutstanding) {
            throw new IllegalStateException("Career transition failure authority was already issued");
        }
        reservation.failureAuthorityIssued = true;
        reservation.failureAuthorityOutstanding = true;
        failureAuthorityOutstanding = true;
    }

    synchronized void markFailureAuthorityRevoked(Reservation reservation) {
        requireActive(reservation);
        reservation.failureAuthorityOutstanding = false;
        failureAuthorityOutstanding = false;
    }

    synchronized void prepareCandidate(Reservation reservation, long sequence) {
        requireActive(reservation);
        if (pendingCandidateSequence != 0L || sequence <= reservation.baseSequence
                || sequence > reservation.lastReservedSequence
                || sequence != Math.addExact(reservation.baseSequence,
                        Math.addExact((long) reservation.appendedCount, 1L))) {
            throw new IllegalStateException("Career transition candidate is outside its reservation");
        }
        pendingCandidateSequence = sequence;
        pendingCandidatePassStamp = reservation.preparationStamp;
    }

    synchronized void appendArchiveCandidate(
            Reservation reservation, PlayerPublicTransitionRecord record) {
        requireActive(reservation);
        Objects.requireNonNull(record, "record");
        if (pendingCandidateSequence == 0L
                || pendingCandidatePassStamp != reservation.preparationStamp
                || record.generation() != generation
                || record.sequence() != pendingCandidateSequence
                || record.sequence() != Math.addExact(archiveHighWater, 1L)) {
            throw new IllegalStateException("Career transition archive candidate is stale");
        }
        try {
            entries.add(record);
        } catch (RuntimeException | Error appendFailure) {
            markInDoubt(reservation);
            throw appendFailure;
        }
        archiveHighWater = record.sequence();
        reservation.appendedCount++;
        pendingCandidateSequence = 0L;
        pendingCandidatePassStamp = 0L;
    }

    synchronized void completePass(Reservation reservation, int completedTimeStep) {
        requireActive(reservation);
        if (pendingCandidateSequence != 0L
                || completedTimeStep != reservation.expectedTimeStep
                || reservation.failureAuthorityOutstanding) {
            throw new IllegalStateException("Career transition archive pass cannot complete");
        }
        reservation.outcome = PassOutcome.COMPLETED;
        activeReservation = null;
        lastCompletedPassTick = completedTimeStep;
        lastPassOutcome = PassOutcome.COMPLETED;
    }

    synchronized CancellationOutcome cancelUnconsumedReservation(
            Reservation reservation, long currentNextSequence) {
        requireActive(reservation);
        boolean unchanged = pendingCandidateSequence == 0L
                && pendingCandidatePassStamp == 0L
                && reservation.appendedCount == 0
                && entries.size() == reservation.baseArchiveSize
                && archiveHighWater == reservation.baseArchiveHighWater
                && currentNextSequence == reservation.baseSequence
                && !reservation.failureAuthorityOutstanding;
        if (!unchanged) {
            markInDoubt(reservation);
            return CancellationOutcome.IN_DOUBT;
        }
        reservation.outcome = PassOutcome.PREVENTED;
        activeReservation = null;
        lastPassOutcome = PassOutcome.PREVENTED;
        return CancellationOutcome.PREVENTED;
    }

    synchronized void markInDoubt(Reservation reservation) {
        requireActive(reservation);
        reservation.outcome = PassOutcome.IN_DOUBT;
        activeReservation = null;
        lastPassOutcome = PassOutcome.IN_DOUBT;
    }

    synchronized State snapshot() {
        return new State(entries, archiveHighWater, lastCompletedPassTick, lastPassOutcome,
                lastPreparationStamp,
                activeReservation == null ? 0L : activeReservation.preparationStamp,
                failureAuthorityOutstanding,
                pendingCandidateSequence != 0L, pendingCandidateSequence,
                pendingCandidatePassStamp);
    }

    synchronized Metadata metadata() {
        return new Metadata(entries.size(), archiveHighWater, lastCompletedPassTick,
                lastPassOutcome, lastPreparationStamp,
                activeReservation == null ? 0L : activeReservation.preparationStamp,
                failureAuthorityOutstanding, pendingCandidateSequence != 0L,
                pendingCandidateSequence, pendingCandidatePassStamp);
    }

    synchronized ReadPage readPage(long anchorHighWater, long nextSequenceExclusive,
            int pageSize) {
        if (pageSize < 1 || pageSize > CareerPublicIntelligenceResearchPage.MAX_PAGE_SIZE
                || archiveHighWater != entries.size()
                || anchorHighWater < 0L || anchorHighWater > archiveHighWater
                || nextSequenceExclusive < 1L
                || nextSequenceExclusive > Math.addExact(anchorHighWater, 1L)) {
            throw new IllegalArgumentException("Career transition archive cursor is invalid");
        }
        long upperSequence = Math.min(anchorHighWater, nextSequenceExclusive - 1L);
        if (upperSequence == 0L) return new ReadPage(List.of(), metadata());

        long lowerSequence = Math.max(1L, upperSequence - pageSize + 1L);
        List<PlayerPublicTransitionRecord> page = new ArrayList<>();
        for (long sequence = upperSequence; sequence >= lowerSequence; sequence--) {
            page.add(entries.get(Math.toIntExact(sequence - 1L)));
        }
        return new ReadPage(page, metadata());
    }

    synchronized PlayerPublicTransitionRecord findConfirmed(long sequence,
            long confirmedHighWater) {
        if (archiveHighWater != entries.size() || sequence < 1L
                || sequence > confirmedHighWater || sequence > archiveHighWater) {
            return null;
        }
        return entries.get(Math.toIntExact(sequence - 1L));
    }

    static int checkedRequiredCapacity(int archiveSize) {
        if (archiveSize < 0) throw new IllegalArgumentException("archive size is negative");
        return Math.addExact(archiveSize, MAX_REFERENCE_SLOTS_PER_PASS);
    }

    static long checkedLastReservedSequence(long nextSequence) {
        if (nextSequence < 0L) throw new IllegalArgumentException("sequence is negative");
        return Math.addExact(nextSequence, (long) MAX_REFERENCE_SLOTS_PER_PASS);
    }

    static int checkedNextTimeStep(int currentTimeStep) {
        if (currentTimeStep < 0) throw new IllegalArgumentException("time step is negative");
        return Math.addExact(currentTimeStep, 1);
    }

    private void requireActive(Reservation reservation) {
        if (reservation == null || reservation.owner != this
                || reservation != activeReservation
                || reservation.outcome != PassOutcome.RESERVED) {
            throw new IllegalStateException("Career transition archive reservation is inactive");
        }
    }
}
