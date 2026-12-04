package StockMainAction.application.research;

import StockMainAction.model.core.OrderSide;
import java.util.Objects;

/** Detached immutable copy of one cancelled Career player LIMIT order. */
public record PlayerResearchOrderEvidenceSnapshot(
        long sourceGeneration,
        String orderId,
        String symbol,
        OrderSide playerSide,
        double submittedLimitPrice,
        double acceptedLimitPrice,
        int cancelledQuantity,
        int day,
        long logicalTick,
        CancellationSource cancellationSource) {
    public enum CancellationSource { MANUAL_SINGLE, CANCEL_ALL, CAREER_CLOSE }

    public PlayerResearchOrderEvidenceSnapshot {
        if (sourceGeneration < 1 || !Double.isFinite(submittedLimitPrice)
                || submittedLimitPrice <= 0 || !Double.isFinite(acceptedLimitPrice)
                || acceptedLimitPrice <= 0 || cancelledQuantity <= 0 || day < 1
                || logicalTick < 0) {
            throw new IllegalArgumentException("invalid player order evidence snapshot");
        }
        orderId = required(orderId, "orderId");
        symbol = required(symbol, "symbol");
        playerSide = Objects.requireNonNull(playerSide, "playerSide");
        cancellationSource = Objects.requireNonNull(cancellationSource, "cancellationSource");
    }

    private static String required(String value, String name) {
        String result = Objects.requireNonNull(value, name).strip();
        if (result.isEmpty()) throw new IllegalArgumentException(name + " is required");
        return result;
    }
}
