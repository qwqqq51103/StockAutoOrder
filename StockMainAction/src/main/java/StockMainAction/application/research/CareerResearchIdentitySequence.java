package StockMainAction.application.research;

import StockMainAction.model.game.CareerId;
import java.util.Objects;
import java.util.function.Function;

/** Root-owned, monotonically increasing identity sequence for Career research. */
public final class CareerResearchIdentitySequence {
    record State(CareerId careerId, long nextSequence) {
        State {
            Objects.requireNonNull(careerId, "careerId");
        }
    }

    private final CareerId careerId;
    private long nextSequence = 1L;

    private CareerResearchIdentitySequence(CareerId careerId) {
        this(careerId, 1L);
    }

    private CareerResearchIdentitySequence(CareerId careerId, long nextSequence) {
        this.careerId = Objects.requireNonNull(careerId, "careerId");
        if (nextSequence < 1L) {
            throw new IllegalArgumentException("nextSequence must be positive");
        }
        this.nextSequence = nextSequence;
    }

    public static CareerResearchIdentitySequence startFor(CareerId careerId) {
        return new CareerResearchIdentitySequence(careerId);
    }

    /** Creates an isolated sequence at a captured owner high-water for detached rebuilding. */
    public static CareerResearchIdentitySequence restoreFor(CareerId careerId,
            long nextSequence,
            StockMainAction.persistence.session.GameSessionRuntime
                    .CareerPlayerResearchOwnerRestorePermit restorePermit) {
        Objects.requireNonNull(restorePermit, "restorePermit");
        CareerResearchIdentitySequence restored =
                new CareerResearchIdentitySequence(careerId, nextSequence);
        restorePermit.bindIdentitySequence(restored, careerId, nextSequence);
        return restored;
    }

    public CareerId careerId() { return careerId; }

    public synchronized boolean matchesState(CareerId expectedCareerId,
            long expectedNextSequence) {
        return careerId.equals(expectedCareerId) && nextSequence == expectedNextSequence;
    }

    public synchronized CareerResearchHypothesisId nextHypothesisId() {
        long sequence = nextSequence;
        long next = Math.incrementExact(sequence);
        CareerResearchHypothesisId result = new CareerResearchHypothesisId(careerId, sequence);
        nextSequence = next;
        return result;
    }

    /**
     * Commits the notebook's hypothesis insertion before advancing this owner sequence.
     * The callback is package-local notebook code and must perform only its prepared map insert.
     */
    synchronized <T> T commitNextHypothesisId(Function<CareerResearchHypothesisId, T> insert) {
        Objects.requireNonNull(insert, "insert");
        long sequence = nextSequence;
        long next = Math.incrementExact(sequence);
        CareerResearchHypothesisId id = new CareerResearchHypothesisId(careerId, sequence);
        T inserted = insert.apply(id);
        nextSequence = next;
        return inserted;
    }

    synchronized State captureStateForOwnerCopy() {
        return new State(careerId, nextSequence);
    }
}
