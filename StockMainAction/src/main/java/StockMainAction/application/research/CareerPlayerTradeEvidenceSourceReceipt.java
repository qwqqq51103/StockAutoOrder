package StockMainAction.application.research;

import StockMainAction.model.CareerCommittedPlayerTradeHistoryOwnerSnapshot;
import StockMainAction.model.game.CareerId;
import java.util.Objects;

/** Internal same-session identity for an E4.11 Career committed-trade attachment. */
public record CareerPlayerTradeEvidenceSourceReceipt(CareerId careerId,
        long sourceGeneration, String producerKind, String producerInstance,
        long producerSequence) {
    public CareerPlayerTradeEvidenceSourceReceipt {
        Objects.requireNonNull(careerId, "careerId");
        producerKind = Objects.requireNonNull(producerKind, "producerKind").strip();
        producerInstance = Objects.requireNonNull(producerInstance, "producerInstance").strip();
        if (sourceGeneration < 1L
                || !CareerCommittedPlayerTradeHistoryOwnerSnapshot.PRODUCER_KIND
                        .equals(producerKind)
                || !CareerCommittedPlayerTradeHistoryOwnerSnapshot.PRODUCER_INSTANCE
                        .equals(producerInstance)
                || producerSequence < 1L) {
            throw new IllegalArgumentException("Career trade evidence source receipt is invalid");
        }
    }
}
