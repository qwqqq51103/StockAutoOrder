package StockMainAction.model;

import StockMainAction.model.core.Transaction;
import StockMainAction.model.game.CareerId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Model-private exact source for player-participating Career fills. */
final class CareerCommittedPlayerTradeHistoryOwner {
    static final String PRODUCER_KIND = "PLAYER_COMMITTED_TRADE";
    static final String PRODUCER_INSTANCE = "PLAYER_PRIMARY";
    static final int REVISION = 2;

    enum CoverageStatus { COMPLETE, INCOMPLETE }
    enum ReservationState { PREPARED, SETTLED, PUBLISHED, RELEASED, IN_DOUBT }

    record Entry(long producerSequence, long transactionJournalSequence,
            String transactionId, String symbol,
            boolean playerBuyer, boolean playerSeller, double price, int quantity,
            long timestampMillis, long simulationTick) {
        Entry {
            if (producerSequence <= 0 || transactionJournalSequence <= 0
                    || transactionId == null || transactionId.isBlank()
                    || symbol == null || symbol.isBlank() || !playerBuyer && !playerSeller
                    || !Double.isFinite(price) || price <= 0.0 || quantity <= 0
                    || simulationTick < 0) {
                throw new IllegalArgumentException("invalid Career player trade history entry");
            }
        }
    }

    record Snapshot(CareerId careerId, String producerKind, String producerInstance,
            int revision, long coverageStartTick, long lastSequence,
            CoverageStatus coverageStatus, List<Entry> entries) {
        Snapshot {
            Objects.requireNonNull(careerId, "careerId");
            Objects.requireNonNull(producerKind, "producerKind");
            Objects.requireNonNull(producerInstance, "producerInstance");
            Objects.requireNonNull(coverageStatus, "coverageStatus");
            entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
        }
    }

    static final class Reservation {
        private final CareerCommittedPlayerTradeHistoryOwner owner;
        private final boolean playerBuyer;
        private final boolean playerSeller;
        private ReservationState state = ReservationState.PREPARED;
        private long producerSequence;

        private Reservation(CareerCommittedPlayerTradeHistoryOwner owner,
                boolean playerBuyer, boolean playerSeller) {
            this.owner = owner;
            this.playerBuyer = playerBuyer;
            this.playerSeller = playerSeller;
        }

        ReservationState state() { return state; }
        long producerSequence() { return producerSequence; }
    }

    private final CareerId careerId;
    private final Object trustedRootOrigin;
    private final long coverageStartTick;
    private final ArrayList<Entry> entries = new ArrayList<>(16);
    private long lastSequence;
    private int preparedReservations;
    private CoverageStatus coverageStatus = CoverageStatus.COMPLETE;

    CareerCommittedPlayerTradeHistoryOwner(CareerId careerId, Object trustedRootOrigin,
            long coverageStartTick) {
        this.careerId = Objects.requireNonNull(careerId, "careerId");
        this.trustedRootOrigin = Objects.requireNonNull(trustedRootOrigin, "trustedRootOrigin");
        if (coverageStartTick < 0) throw new IllegalArgumentException("invalid coverage start tick");
        this.coverageStartTick = coverageStartTick;
    }

    boolean authorizesRootClaim(CareerId candidateId, Object origin) {
        return careerId.equals(candidateId) && trustedRootOrigin == origin;
    }

    Reservation[] prepareBatch(boolean[] playerBuyers, boolean[] playerSellers) {
        Objects.requireNonNull(playerBuyers, "playerBuyers");
        Objects.requireNonNull(playerSellers, "playerSellers");
        if (playerBuyers.length != playerSellers.length) {
            throw new IllegalArgumentException("player trade side arrays must match");
        }
        int count = 0;
        for (int i = 0; i < playerBuyers.length; i++) {
            if (playerBuyers[i] || playerSellers[i]) count++;
        }
        Reservation[] reservations = new Reservation[playerBuyers.length];
        if (count == 0) return reservations;
        int requiredReserved = Math.addExact(preparedReservations, count);
        long finalSequence = Math.addExact(lastSequence, requiredReserved);
        entries.ensureCapacity(Math.toIntExact(finalSequence));
        for (int i = 0; i < playerBuyers.length; i++) {
            if (playerBuyers[i] || playerSellers[i]) {
                reservations[i] = new Reservation(this, playerBuyers[i], playerSellers[i]);
            }
        }
        preparedReservations = requiredReserved;
        return reservations;
    }

    void markSettled(Reservation[] reservations) {
        Objects.requireNonNull(reservations, "reservations");
        int count = 0;
        for (Reservation reservation : reservations) {
            if (reservation == null) continue;
            requireOwnedState(reservation, ReservationState.PREPARED);
            count++;
        }
        if (count > preparedReservations) {
            throw new IllegalStateException("Career player trade reservation count is inconsistent");
        }
        long finalSequence = Math.addExact(lastSequence, count);
        for (Reservation reservation : reservations) {
            if (reservation == null) continue;
            reservation.producerSequence = ++lastSequence;
            reservation.state = ReservationState.SETTLED;
        }
        if (lastSequence != finalSequence) {
            throw new IllegalStateException("Career player trade sequence did not advance exactly");
        }
        preparedReservations -= count;
    }

    void markSettled(Reservation reservation) {
        requireOwnedState(reservation, ReservationState.PREPARED);
        if (preparedReservations <= 0) {
            throw new IllegalStateException("Career player trade reservation count is inconsistent");
        }
        reservation.producerSequence = Math.addExact(lastSequence, 1L);
        lastSequence = reservation.producerSequence;
        reservation.state = ReservationState.SETTLED;
        preparedReservations--;
    }

    void release(Reservation reservation) {
        requireOwnedState(reservation, ReservationState.PREPARED);
        reservation.state = ReservationState.RELEASED;
        preparedReservations--;
    }

    void markInDoubt(Reservation reservation) {
        requireOwnedState(reservation, ReservationState.PREPARED);
        if (preparedReservations <= 0) {
            throw new IllegalStateException("Career player trade reservation count is inconsistent");
        }
        reservation.state = ReservationState.IN_DOUBT;
        preparedReservations--;
        coverageStatus = CoverageStatus.INCOMPLETE;
    }

    boolean markInDoubtIfPrepared(Reservation reservation) {
        if (reservation == null || reservation.owner != this) {
            throw new IllegalStateException("Career player trade reservation is foreign");
        }
        if (reservation.state != ReservationState.PREPARED) return false;
        if (preparedReservations <= 0) {
            throw new IllegalStateException("Career player trade reservation count is inconsistent");
        }
        reservation.state = ReservationState.IN_DOUBT;
        preparedReservations--;
        coverageStatus = CoverageStatus.INCOMPLETE;
        return true;
    }

    void publish(Reservation reservation, Transaction transaction, String symbol,
            long transactionJournalSequence, long logicalTick,
            boolean actualPlayerBuyer, boolean actualPlayerSeller) {
        requireOwnedState(reservation, ReservationState.SETTLED);
        if (transaction == null || reservation.playerBuyer != actualPlayerBuyer
                || reservation.playerSeller != actualPlayerSeller
                || transactionJournalSequence <= 0
                || transaction.getSimulationTick() != logicalTick) {
            throw new IllegalStateException("Career player trade publication does not match reservation");
        }
        Entry entry = new Entry(reservation.producerSequence, transactionJournalSequence,
                transaction.getId(), symbol,
                reservation.playerBuyer, reservation.playerSeller, transaction.getPrice(),
                transaction.getVolume(), transaction.getTimestamp(), logicalTick);
        entries.add(entry);
        reservation.state = ReservationState.PUBLISHED;
    }

    long producerSequence(Reservation reservation) {
        if (reservation == null || reservation.owner != this
                || (reservation.state != ReservationState.SETTLED
                && reservation.state != ReservationState.PUBLISHED)
                || reservation.producerSequence <= 0) {
            throw new IllegalStateException("Career player trade reservation has no sequence");
        }
        return reservation.producerSequence;
    }

    void markIncomplete() {
        coverageStatus = CoverageStatus.INCOMPLETE;
    }

    Snapshot captureSnapshotUnderEngineLock() {
        if (preparedReservations != 0) {
            throw new IllegalStateException(
                    "Career player trade history has an unsettled reservation");
        }
        if (coverageStatus != CoverageStatus.COMPLETE || lastSequence != entries.size()) {
            throw new IllegalStateException(
                    "Career player trade history coverage or sequence is incomplete");
        }
        long expectedSequence = 1L;
        for (Entry entry : entries) {
            if (entry == null || entry.producerSequence() != expectedSequence) {
                throw new IllegalStateException(
                        "Career player trade history sequence is not continuous");
            }
            expectedSequence = Math.addExact(expectedSequence, 1L);
        }
        return new Snapshot(careerId, PRODUCER_KIND, PRODUCER_INSTANCE, REVISION,
                coverageStartTick, lastSequence, coverageStatus, entries);
    }

    void restoreDetachedSnapshot(CareerCommittedPlayerTradeHistoryOwnerSnapshot snapshot,
            long simulationTick, String expectedSymbol) {
        Objects.requireNonNull(snapshot, "snapshot");
        Objects.requireNonNull(expectedSymbol, "expectedSymbol");
        if (preparedReservations != 0 || !entries.isEmpty() || lastSequence != 0L
                || coverageStatus != CoverageStatus.COMPLETE
                || !careerId.equals(snapshot.captureIdentity().careerId())
                || snapshot.revision() != REVISION
                || !PRODUCER_KIND.equals(snapshot.producerKind())
                || !PRODUCER_INSTANCE.equals(snapshot.producerInstance())
                || snapshot.coverageStartTick() != coverageStartTick
                || snapshot.lastSequence() != snapshot.entries().size()
                || snapshot.ownerCoverage()
                        != CareerCommittedPlayerTradeHistoryOwnerSnapshot.OwnerCoverage.COMPLETE
                || simulationTick < 0L) {
            throw new IllegalArgumentException(
                    "Career committed player-trade restore state is invalid");
        }
        ArrayList<Entry> restoredEntries = new ArrayList<>(snapshot.entries().size());
        long expectedSequence = 1L;
        for (CareerCommittedPlayerTradeHistoryOwnerSnapshot.Entry entry : snapshot.entries()) {
            if (entry == null || entry.producerSequence() != expectedSequence
                    || !expectedSymbol.equals(entry.symbol())
                    || entry.simulationTick() > simulationTick) {
                throw new IllegalArgumentException(
                        "Career committed player-trade restore entry is invalid");
            }
            restoredEntries.add(new Entry(entry.producerSequence(),
                    entry.transactionJournalSequence(), entry.transactionId(),
                    entry.symbol(), entry.playerBuyer(), entry.playerSeller(), entry.price(),
                    entry.quantity(), entry.timestampMillis(), entry.simulationTick()));
            expectedSequence = Math.incrementExact(expectedSequence);
        }
        entries.ensureCapacity(restoredEntries.size());
        entries.addAll(restoredEntries);
        lastSequence = snapshot.lastSequence();
        if (preparedReservations != 0 || coverageStatus != CoverageStatus.COMPLETE
                || coverageStartTick != snapshot.coverageStartTick()
                || lastSequence != snapshot.lastSequence()
                || !entries.equals(restoredEntries)) {
            throw new IllegalStateException(
                    "Career committed player-trade target readback failed");
        }
    }

    private void requireOwnedState(Reservation reservation, ReservationState expected) {
        if (reservation == null || reservation.owner != this || reservation.state != expected) {
            throw new IllegalStateException("Career player trade reservation state is invalid");
        }
    }
}
