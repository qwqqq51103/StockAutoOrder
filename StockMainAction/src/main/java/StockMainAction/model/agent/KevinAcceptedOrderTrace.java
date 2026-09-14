package StockMainAction.model.agent;

import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.ExecutionStyle;
import StockMainAction.model.strategy.ExecutionUrgency;

/**
 * Bounded lifecycle evidence for an accepted Kevin LIMIT intent.
 *
 * <p>The matching engine and account remain the only owners of order and
 * settlement state.  This record is a read-only observation that is updated
 * only after the existing execution, settlement, or order-book callbacks.</p>
 */
public record KevinAcceptedOrderTrace(
        String orderId,
        int acceptedTick,
        String goalId,
        GoalType goalType,
        OrderSide side,
        OrderType orderType,
        int requestedQuantity,
        double requestedPrice,
        ExecutionUrgency urgency,
        ExecutionStyle style,
        ExecutionProposal.Disposition disposition,
        int sourceSuggestedCooldownTicks,
        int committedCooldownUntilTick,
        boolean fallbackCooldownUsed,
        int firstFillTick,
        int committedFillVolume,
        int terminalTick,
        String terminalState) {

    public KevinAcceptedOrderTrace {
        orderId = normalize(orderId);
        goalId = normalize(goalId);
        side = side == null ? OrderSide.BUY : side;
        orderType = orderType == null ? OrderType.LIMIT : orderType;
        urgency = urgency == null ? ExecutionUrgency.NORMAL : urgency;
        style = style == null ? ExecutionStyle.NORMAL : style;
        disposition = disposition == null ? ExecutionProposal.Disposition.ALLOWED : disposition;
        terminalState = normalize(terminalState);
        if (orderId.isEmpty()) throw new IllegalArgumentException("orderId must not be blank");
        if (acceptedTick < 0 || requestedQuantity <= 0 || sourceSuggestedCooldownTicks < 0
                || committedCooldownUntilTick < 0 || firstFillTick < -1
                || committedFillVolume < 0 || terminalTick < -1) {
            throw new IllegalArgumentException("accepted order trace values are invalid");
        }
        if (!Double.isFinite(requestedPrice) || requestedPrice <= 0.0) {
            throw new IllegalArgumentException("requestedPrice must be positive and finite");
        }
    }

    public KevinAcceptedOrderTrace withCadenceState(
            int cooldownUntilTick, boolean fallbackUsed) {
        return new KevinAcceptedOrderTrace(orderId, acceptedTick, goalId, goalType, side,
                orderType, requestedQuantity, requestedPrice, urgency, style,
                disposition,
                sourceSuggestedCooldownTicks, Math.max(0, cooldownUntilTick),
                fallbackUsed, firstFillTick, committedFillVolume, terminalTick, terminalState);
    }

    public KevinAcceptedOrderTrace withFill(int tick, int volume, boolean fullyFilled) {
        if (volume <= 0) return this;
        int first = firstFillTick < 0 ? tick : Math.min(firstFillTick, tick);
        int total = Math.max(0, committedFillVolume + volume);
        if (fullyFilled) {
            return new KevinAcceptedOrderTrace(orderId, acceptedTick, goalId, goalType, side,
                    orderType, requestedQuantity, requestedPrice, urgency, style,
                    disposition,
                    sourceSuggestedCooldownTicks, committedCooldownUntilTick,
                    fallbackCooldownUsed, first, total, tick, "FILLED");
        }
        return new KevinAcceptedOrderTrace(orderId, acceptedTick, goalId, goalType, side,
                orderType, requestedQuantity, requestedPrice, urgency, style,
                disposition,
                sourceSuggestedCooldownTicks, committedCooldownUntilTick,
                fallbackCooldownUsed, first, total, terminalTick, terminalState);
    }

    public KevinAcceptedOrderTrace withCancelled(int tick) {
        if (terminalTick >= 0 && "FILLED".equals(terminalState)) return this;
        return new KevinAcceptedOrderTrace(orderId, acceptedTick, goalId, goalType, side,
                orderType, requestedQuantity, requestedPrice, urgency, style,
                disposition,
                sourceSuggestedCooldownTicks, committedCooldownUntilTick,
                fallbackCooldownUsed, firstFillTick, committedFillVolume,
                Math.max(acceptedTick, tick), "CANCELLED");
    }

    private static String normalize(String value) {
        String normalized = value == null ? "" : value.strip();
        return normalized.length() <= 160 ? normalized : normalized.substring(0, 160);
    }
}
