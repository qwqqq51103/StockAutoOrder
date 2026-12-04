package StockMainAction.application.research;

import StockMainAction.model.CareerPlayerLimitOrderOwnerSnapshot;
import StockMainAction.model.game.CareerId;
import java.util.Objects;

/** Same-Career owner identity for a trusted cancelled LIMIT lifecycle event. */
public record CareerPlayerOrderEvidenceSourceReceipt(
        CareerId careerId,
        long sourceGeneration,
        String producerKind,
        String producerInstance,
        long producerSequence,
        int day) {
    public CareerPlayerOrderEvidenceSourceReceipt {
        Objects.requireNonNull(careerId, "careerId");
        producerKind = Objects.requireNonNull(producerKind, "producerKind").strip();
        producerInstance = Objects.requireNonNull(producerInstance, "producerInstance").strip();
        if (sourceGeneration < 1
                || !CareerPlayerLimitOrderOwnerSnapshot.PRODUCER_KIND.equals(producerKind)
                || !CareerPlayerLimitOrderOwnerSnapshot.PRODUCER_INSTANCE.equals(producerInstance)
                || producerSequence < 1 || day < 1) {
            throw new IllegalArgumentException("Career order evidence receipt is invalid");
        }
    }
}
