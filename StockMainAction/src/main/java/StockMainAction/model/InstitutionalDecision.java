package StockMainAction.model;

import StockMainAction.model.core.OrderType;
import java.util.Objects;

/**
 * Immutable, plan-only output of the institutional tactical source.
 *
 * <p>It is a candidate snapshot. It does not own an account, order, price or
 * settlement state, and it never represents a committed fill.</p>
 */
public record InstitutionalDecision(
        Action scoredDirection,
        Action action,
        boolean actionable,
        double score,
        double actionChance,
        double confidence,
        double cashRatio,
        double eventActivity,
        double eventVolumeMultiplier,
        double eventAggression,
        int quantity,
        double quantityRatio,
        OrderType orderType,
        double price,
        int priceOffsetTicks,
        String reason,
        String status,
        int cooldownTicks,
        boolean cooldownCommit,
        boolean eventSuppressed,
        int randomDrawCount) {

    public enum Action { BUY, SELL, HOLD }

    public InstitutionalDecision {
        scoredDirection = scoredDirection == null ? Action.HOLD : scoredDirection;
        action = action == null ? Action.HOLD : action;
        orderType = orderType == null ? OrderType.LIMIT : orderType;
        if (!Double.isFinite(score) || !Double.isFinite(actionChance)
                || !Double.isFinite(confidence) || !Double.isFinite(cashRatio)
                || !Double.isFinite(eventActivity) || !Double.isFinite(eventVolumeMultiplier)
                || !Double.isFinite(eventAggression) || !Double.isFinite(quantityRatio)
                || !Double.isFinite(price)) {
            throw new IllegalArgumentException("institutional decision contains non-finite values");
        }
        if (quantity < 0 || cooldownTicks < 0 || randomDrawCount < 0) {
            throw new IllegalArgumentException("institutional decision counters are invalid");
        }
        if (actionable && (action == Action.HOLD || quantity <= 0)) {
            throw new IllegalArgumentException("actionable decision must have an action and quantity");
        }
        if (!actionable && quantity != 0) {
            throw new IllegalArgumentException("non-actionable decision must not carry quantity");
        }
        if (orderType == OrderType.MARKET && price != 0.0) {
            throw new IllegalArgumentException("market decision price must be zero");
        }
        if (orderType != OrderType.MARKET && actionable && price <= 0.0) {
            throw new IllegalArgumentException("priced decision requires a positive price");
        }
        reason = reason == null ? "" : reason.strip();
        status = status == null ? "" : status;
    }

    public boolean hasIntent() {
        return actionable && action != Action.HOLD && quantity > 0;
    }

    public boolean bullish() {
        return (actionable ? action : scoredDirection) == Action.BUY;
    }

    public boolean bearish() {
        return (actionable ? action : scoredDirection) == Action.SELL;
    }
}
