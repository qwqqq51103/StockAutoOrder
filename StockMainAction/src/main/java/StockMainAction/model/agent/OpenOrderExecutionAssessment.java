package StockMainAction.model.agent;

import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.ObservedOrderStatus;
import StockMainAction.model.belief.ObservedOrderType;
import java.util.Collection;
import java.util.List;

/**
 * Immutable separation between shadow Goal eligibility and actual submission
 * pressure from Lao Wang's own working orders.
 */
public record OpenOrderExecutionAssessment(
        int activeOwnOrderCount,
        int activeBuyOrderCount,
        int activeSellOrderCount,
        int pendingBuyShares,
        int pendingSellShares,
        boolean legacyCandidateWouldObstruct,
        boolean actualRetailExecutionGateBlocked,
        long terminalRowsObserved,
        long zeroRemainingRowsObserved,
        long foreignRowsIgnored) {

    public OpenOrderExecutionAssessment {
        if (activeOwnOrderCount < 0 || activeBuyOrderCount < 0
                || activeSellOrderCount < 0 || pendingBuyShares < 0
                || pendingSellShares < 0 || terminalRowsObserved < 0
                || zeroRemainingRowsObserved < 0 || foreignRowsIgnored < 0) {
            throw new IllegalArgumentException("open-order assessment values must not be negative");
        }
        if (activeBuyOrderCount + activeSellOrderCount > activeOwnOrderCount) {
            throw new IllegalArgumentException("active order side counts exceed active order count");
        }
    }

    public static OpenOrderExecutionAssessment empty() {
        return new OpenOrderExecutionAssessment(0, 0, 0, 0, 0,
                false, false, 0, 0, 0);
    }

    public static OpenOrderExecutionAssessment from(
            AgentRuntimeContext context,
            Collection<OwnerOpenOrderDiagnostic> suppliedRows) {
        if (context == null) throw new NullPointerException("context");
        List<OwnerOpenOrderDiagnostic> rows = suppliedRows == null
                ? List.of() : suppliedRows.stream().filter(java.util.Objects::nonNull).toList();
        boolean detailProjectionProvided = suppliedRows != null;
        int activeBuy = 0;
        int activeSell = 0;
        int detailActive = 0;
        int detailPendingBuy = 0;
        int detailPendingSell = 0;
        long terminal = 0;
        long zeroRemaining = 0;
        long foreign = 0;
        for (OwnerOpenOrderDiagnostic row : rows) {
            if (!context.agentId().equals(row.ownerAgentId())) {
                foreign++;
                continue;
            }
            if (row.terminal()) terminal++;
            if (row.remainingQuantity() == 0) zeroRemaining++;
            if (!row.working()) continue;
            detailActive++;
            if (row.side() == ObservedOrderSide.BUY) {
                activeBuy++;
                detailPendingBuy = safeAdd(detailPendingBuy, row.remainingQuantity());
            } else if (row.side() == ObservedOrderSide.SELL) {
                activeSell++;
                detailPendingSell = safeAdd(detailPendingSell, row.remainingQuantity());
            }
        }

        AgentRuntimeContext.OpenOrderSummary summary = context.openOrderSummary();
        // A supplied owner-filtered detail cut is authoritative for this
        // actor. A summary-only context remains supported for compatibility
        // callers that do not have the detail projection.
        int active = detailProjectionProvided ? detailActive : summary.openOrderCount();
        int pendingBuy = detailProjectionProvided ? detailPendingBuy : summary.pendingBuyShares();
        int pendingSell = detailProjectionProvided ? detailPendingSell : summary.pendingSellShares();
        return new OpenOrderExecutionAssessment(
                active, Math.min(active, activeBuy), Math.min(active, activeSell),
                pendingBuy, pendingSell, active > 0,
                summary.openOrderCount() >= 3,
                terminal, zeroRemaining, foreign);
    }

    public boolean hasWorkingOwnOrders() {
        return activeOwnOrderCount > 0;
    }

    public int pendingShares() {
        long total = (long) pendingBuyShares + pendingSellShares;
        return total >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
    }

    /**
     * The first implementation's actual Retail pre-decision gate is the
     * existing three-active-order threshold. It is intentionally diagnostic;
     * this record never authorizes or submits an order.
     */
    public String actualGateReasonCode() {
        return actualRetailExecutionGateBlocked
                ? "RETAIL_OPEN_ORDER_GATE_3_PLUS" : "RETAIL_OPEN_ORDER_GATE_CLEAR";
    }

    public static boolean isWorking(
            ObservedOrderStatus status, int remainingQuantity) {
        return status != null && status.working() && remainingQuantity > 0;
    }

    public static String sideLabel(ObservedOrderSide side) {
        return side == null ? ObservedOrderSide.UNKNOWN.name() : side.name();
    }

    public static String typeLabel(ObservedOrderType type) {
        return type == null ? ObservedOrderType.UNKNOWN.name() : type.name();
    }

    private static int safeAdd(int left, int right) {
        long total = (long) left + right;
        return total >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
    }
}
