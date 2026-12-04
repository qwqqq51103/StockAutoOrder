package StockMainAction.application.formal;

import StockMainAction.model.core.OrderSide;
import StockMainAction.persistence.session.SessionGeneration;
import java.util.List;
import java.util.Objects;

/** Detached player-only lifecycle history for one confirmed Career trading day. */
public record CareerPlayerLimitOrderHistoryView(
        SessionGeneration generation,
        int day,
        List<Event> events) {

    public static final String SAFE_REJECTION_MESSAGE =
            "委託未接受或處理失敗，請核對委託狀態";

    public enum EventKind { REJECTED, ACCEPTED, FILL, CANCELLED }

    public enum CancellationSource { MANUAL_SINGLE, CANCEL_ALL, CAREER_CLOSE }

    /**
     * Player-owned LIMIT lifecycle facts. acceptedLimitPrice is the accepted
     * limit price, never an execution price.
     */
    public record Event(
            int intentGroupOrdinal,
            EventKind kind,
            String orderId,
            OrderSide side,
            double submittedPrice,
            int originalQuantity,
            int day,
            long logicalTick,
            Double acceptedLimitPrice,
            Integer fillQuantity,
            Integer remainingQuantity,
            Integer cancelledQuantity,
            CancellationSource cancellationSource,
            String rejectionMessage) {

        public Event {
            if (intentGroupOrdinal <= 0) {
                throw new IllegalArgumentException("intentGroupOrdinal must be positive");
            }
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(side, "side");
            if (orderId != null && orderId.isBlank()) {
                throw new IllegalArgumentException("orderId must not be blank");
            }
            if (!Double.isFinite(submittedPrice) || submittedPrice <= 0.0
                    || originalQuantity <= 0 || day <= 0 || logicalTick < 0) {
                throw new IllegalArgumentException("Career player order event is invalid");
            }

            switch (kind) {
                case REJECTED -> {
                    if (orderId != null || acceptedLimitPrice != null || fillQuantity != null
                            || remainingQuantity != null || cancelledQuantity != null
                            || cancellationSource != null
                            || !SAFE_REJECTION_MESSAGE.equals(rejectionMessage)) {
                        throw new IllegalArgumentException("rejected order projection is invalid");
                    }
                }
                case ACCEPTED -> {
                    requireAcceptedOrder(orderId, acceptedLimitPrice);
                    if (fillQuantity != null || remainingQuantity == null
                            || remainingQuantity != originalQuantity
                            || cancelledQuantity != null || cancellationSource != null
                            || rejectionMessage != null) {
                        throw new IllegalArgumentException("accepted order projection is invalid");
                    }
                }
                case FILL -> {
                    requireAcceptedOrder(orderId, acceptedLimitPrice);
                    if (fillQuantity == null || fillQuantity <= 0
                            || remainingQuantity == null || remainingQuantity < 0
                            || cancelledQuantity != null || cancellationSource != null
                            || rejectionMessage != null) {
                        throw new IllegalArgumentException("fill projection is invalid");
                    }
                }
                case CANCELLED -> {
                    requireAcceptedOrder(orderId, acceptedLimitPrice);
                    if (fillQuantity != null || remainingQuantity != null
                            || cancelledQuantity == null || cancelledQuantity <= 0
                            || cancellationSource == null || rejectionMessage != null) {
                        throw new IllegalArgumentException("cancel projection is invalid");
                    }
                }
            }
        }

        private static void requireAcceptedOrder(String orderId, Double acceptedLimitPrice) {
            if (orderId == null || acceptedLimitPrice == null
                    || !Double.isFinite(acceptedLimitPrice) || acceptedLimitPrice <= 0.0) {
                throw new IllegalArgumentException("accepted player order fields are required");
            }
        }
    }

    public CareerPlayerLimitOrderHistoryView {
        generation = Objects.requireNonNull(generation, "generation");
        if (day <= 0) throw new IllegalArgumentException("day must be positive");
        events = List.copyOf(Objects.requireNonNull(events, "events"));
        for (Event event : events) {
            Objects.requireNonNull(event, "event");
            if (event.day() != day) {
                throw new IllegalArgumentException("event day differs from query day");
            }
        }
    }
}
