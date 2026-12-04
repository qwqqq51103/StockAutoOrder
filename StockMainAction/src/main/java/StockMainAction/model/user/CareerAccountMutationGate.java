package StockMainAction.model.user;

import StockMainAction.model.CareerParticipantAccountCapturePermit;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.account.AccountLedger;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Mutation admission primitive for one Career session. Shared leases protect
 * account and model configuration writes; the exclusive lease is still not a
 * capture permit and does not close other continuation owners.
 */
public final class CareerAccountMutationGate {
    private enum State { OPEN, CHECKPOINT_PENDING, COMMIT_UNKNOWN, RETIRED, GAMEPLAY_ENDED }

    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock(true);
    private volatile CareerHistoryFailureView historyFailureView;
    private volatile boolean gameplayEnded;
    private State state = State.OPEN;
    private boolean captureActive;
    private CheckpointToken activeCheckpoint;

    public MutationLease acquireMutationLease() {
        requireHistoryFailureAdmission();
        MutationLease lease = new MutationLease();
        boolean lockAcquired = false;
        boolean leaseDelivered = false;
        try {
            lock.readLock().lock();
            lockAcquired = true;
            if (isHistoryFailureRejected()) throw historyFailureRejected();
            // A writer may reenter a ReentrantReadWriteLock as a reader. Do not let
            // the capture thread mutate an account while it holds the exclusive lease.
            if (gameplayEnded) {
                throw new MutationNotAdmittedException(State.GAMEPLAY_ENDED);
            }
            if (state != State.OPEN || captureActive) {
                throw new MutationNotAdmittedException(state);
            }
            leaseDelivered = true;
            return lease;
        } finally {
            if (lockAcquired && !leaseDelivered) lock.readLock().unlock();
        }
    }

    /**
     * Acquires the exclusive retirement barrier. Existing shared mutations finish
     * before this method returns; after the lease is released, every later shared
     * or capture admission is rejected permanently.
     *
     * <p>Do not call while holding a shared mutation lease. The owner must release
     * this barrier before acquiring an OrderBook engine lock.</p>
     */
    public RetirementLease acquireRetirementLease() {
        if (lock.getReadHoldCount() > 0) {
            throw new IllegalStateException(
                    "Career retirement cannot upgrade a mutation lease");
        }
        lock.writeLock().lock();
        if (state != State.OPEN || captureActive) {
            State rejectedState = state;
            lock.writeLock().unlock();
            throw new MutationNotAdmittedException(rejectedState);
        }
        state = State.RETIRED;
        return new RetirementLease(Thread.currentThread());
    }

    /** Irreversibly blocks later account writes while preserving owner read captures. */
    public void latchGameplayEnded() {
        if (lock.getReadHoldCount() > 0) {
            throw new IllegalStateException("Career gameplay end cannot upgrade a mutation lease");
        }
        lock.writeLock().lock();
        try {
            if (state != State.OPEN || captureActive) {
                throw new MutationNotAdmittedException(state);
            }
            gameplayEnded = true;
        } finally {
            lock.writeLock().unlock();
        }
    }

    /** Reads the monotone gameplay-ended latch under the account gate's read lock. */
    public boolean isGameplayEndedForModelCapture() {
        lock.readLock().lock();
        try {
            return gameplayEnded;
        } finally {
            lock.readLock().unlock();
        }
    }

    /** One-use model-owned bridge; the caller cannot choose or replace the owner. */
    public void bindHistoryFailureViewFromModel(CareerHistoryFailureView view,
            StockMarketModel.CareerHistoryFailureGateBindPermit permit) {
        Objects.requireNonNull(view, "view");
        Objects.requireNonNull(permit, "permit").consumeFor(this, view);
        if (historyFailureView != null) {
            throw new IllegalStateException("Career history failure view is already bound");
        }
        historyFailureView = view;
    }

    /** Nonblocking write-barrier attempt used only after the shared latch is tripped. */
    public HistoryFailureDrainLease tryAcquireHistoryFailureDrainLease() {
        if (historyFailureView == null || !isHistoryFailureRejected()) {
            throw new IllegalStateException("Career history failure drain is not armed");
        }
        if (!lock.writeLock().tryLock()) return null;
        boolean leaseDelivered = false;
        try {
            if (!isHistoryFailureRejected()) {
                throw new IllegalStateException("Career history failure latch was cleared");
            }
            // Keep allocation inside the protected region so a failure releases
            // the lock, while contended retries allocate no throwaway leases.
            HistoryFailureDrainLease lease = new HistoryFailureDrainLease(Thread.currentThread());
            leaseDelivered = true;
            return lease;
        } finally {
            if (!leaseDelivered) lock.writeLock().unlock();
        }
    }

    /** Signals a temporary or latched rejection from the Career checkpoint gate. */
    public static final class MutationNotAdmittedException extends IllegalStateException {
        private MutationNotAdmittedException(State state) {
            super("Career account mutations are disabled: " + state);
        }
    }

    /** The caller is responsible for the established model/book lock order. */
    public CaptureLease acquireExclusiveCaptureLease() {
        requireHistoryFailureAdmission();
        if (lock.getReadHoldCount() > 0) {
            throw new IllegalStateException(
                    "Career account capture cannot upgrade a mutation lease");
        }
        lock.writeLock().lock();
        if (isHistoryFailureRejected() || state != State.OPEN || captureActive) {
            State rejectedState = state;
            lock.writeLock().unlock();
            if (isHistoryFailureRejected()) throw historyFailureRejected();
            throw new IllegalStateException("Career account capture is not admitted: " + rejectedState);
        }
        captureActive = true;
        return new CaptureLease(Thread.currentThread());
    }

    /** Verifies capture inventory membership without exposing the account's gate alias. */
    public void assertOwns(UserAccount account) {
        if (account == null || !account.isBoundTo(this)) {
            throw new IllegalStateException("Career capture account is not bound to this session gate");
        }
    }

    /** Call only after the root has revalidated generation, day and step. */
    public void completeCheckpoint(CheckpointToken token) {
        transitionCheckpoint(token, State.OPEN);
    }

    /** A possibly committed write must remain frozen until explicit recovery. */
    public void markCommitUnknown(CheckpointToken token) {
        transitionCheckpoint(token, State.COMMIT_UNKNOWN);
    }

    private void transitionCheckpoint(CheckpointToken token, State next) {
        lock.writeLock().lock();
        try {
            if (captureActive || state != State.CHECKPOINT_PENDING
                    || activeCheckpoint != Objects.requireNonNull(token, "token")) {
                throw new IllegalStateException("invalid or inactive Career checkpoint token");
            }
            activeCheckpoint = null;
            state = next;
        } finally {
            lock.writeLock().unlock();
        }
    }

    public final class MutationLease implements AutoCloseable {
        private boolean active = true;

        @Override
        public void close() {
            if (!active) throw new IllegalStateException("mutation lease is already closed");
            active = false;
            lock.readLock().unlock();
        }
    }

    /** Exclusive, one-shot barrier used only while retiring a Career owner. */
    public final class RetirementLease implements AutoCloseable {
        private final Thread owner;
        private boolean active = true;

        private RetirementLease(Thread owner) {
            this.owner = owner;
        }

        @Override
        public void close() {
            if (!active || owner != Thread.currentThread()) {
                throw new IllegalStateException(
                        "Career retirement lease is inactive or owned by another thread");
            }
            active = false;
            lock.writeLock().unlock();
        }
    }

    /** A successful write tryLock proves every in-flight mutation lease drained. */
    public final class HistoryFailureDrainLease implements AutoCloseable {
        private final Thread owner;
        private boolean active = true;

        private HistoryFailureDrainLease(Thread owner) {
            this.owner = owner;
        }

        @Override
        public void close() {
            if (!active || owner != Thread.currentThread()) {
                throw new IllegalStateException(
                        "Career history failure drain lease is inactive or owned by another thread");
            }
            active = false;
            lock.writeLock().unlock();
        }
    }

    /** Opaque and single-use; it does not expose a lock or an owner. */
    public static final class CheckpointToken {
        private CheckpointToken() { }
    }

    /** Thread-bound lease; not connected to live snapshot capture in E3A.1. */
    public final class CaptureLease implements AutoCloseable {
        private final Thread owner;
        private boolean active = true;

        private CaptureLease(Thread owner) {
            this.owner = owner;
        }

        /** Reads one bound ledger only while the separate owner permit authorizes it. */
        public AccountLedger.CareerOwnerState captureCareerOwnerState(
                UserAccount account, CareerParticipantAccountCapturePermit permit) {
            requireOwner();
            return Objects.requireNonNull(account, "account")
                    .captureCareerOwnerState(this, permit);
        }

        void assertCareerOwnerRead(UserAccount account,
                CareerParticipantAccountCapturePermit permit) {
            requireOwner();
            CareerAccountMutationGate.this.assertOwns(account);
            Objects.requireNonNull(permit, "permit").assertAccountCaptureAllowed(
                    CareerAccountMutationGate.this, this, account);
        }

        public CheckpointToken beginCheckpointPending() {
            requireOwner();
            requireHistoryFailureAdmission();
            if (state != State.OPEN) {
                throw new IllegalStateException("checkpoint is already pending");
            }
            activeCheckpoint = new CheckpointToken();
            state = State.CHECKPOINT_PENDING;
            return activeCheckpoint;
        }

        @Override
        public void close() {
            requireOwner();
            active = false;
            captureActive = false;
            lock.writeLock().unlock();
        }

        private void requireOwner() {
            if (!active || owner != Thread.currentThread()) {
                throw new IllegalStateException("capture lease is inactive or owned by another thread");
            }
        }
    }

    private void requireHistoryFailureAdmission() {
        if (isHistoryFailureRejected()) throw historyFailureRejected();
    }

    private boolean isHistoryFailureRejected() {
        CareerHistoryFailureView view = historyFailureView;
        return view != null && view.isRejected();
    }

    private static IllegalStateException historyFailureRejected() {
        return new IllegalStateException(
                "Career account mutations are disabled after a history failure");
    }
}
