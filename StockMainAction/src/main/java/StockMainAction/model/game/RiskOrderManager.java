package StockMainAction.model.game;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public final class RiskOrderManager {
    private final AtomicInteger nextId = new AtomicInteger(1);
    private final List<RiskOrder> orders = new ArrayList<>();

    public synchronized RiskOrder addBracketOrder(double currentPrice, int holdings,
            int requestedQuantity, double stopLossPct, double takeProfitPct,
            double trailingPct, boolean oco) {
        if (holdings <= 0) throw new IllegalArgumentException("目前沒有可保護持股");
        if (requestedQuantity <= 0) throw new IllegalArgumentException("保護股數必須大於 0");
        int quantity = Math.min(requestedQuantity, holdings);
        String groupId = "RISK-" + nextId.getAndIncrement();
        List<RiskOrder> bracket = new ArrayList<>(2);
        if (stopLossPct > 0.0 || trailingPct > 0.0) {
            bracket.add(new RiskOrder(groupId + "-SL", groupId, quantity, currentPrice,
                    stopLossPct, 0.0, trailingPct, oco));
        }
        if (takeProfitPct > 0.0) {
            bracket.add(new RiskOrder(groupId + "-TP", groupId, quantity, currentPrice,
                    0.0, takeProfitPct, 0.0, oco));
        }
        if (bracket.isEmpty()) {
            throw new IllegalArgumentException("至少需要一項風控條件");
        }
        orders.addAll(bracket);
        return bracket.get(0);
    }

    public synchronized List<RiskOrder.Trigger> evaluate(double currentPrice, int holdings) {
        List<RiskOrder.Trigger> triggers = new ArrayList<>();
        int availableHoldings = Math.max(0, holdings);
        for (RiskOrder order : orders) {
            RiskOrder.Trigger trigger = order.check(currentPrice, availableHoldings);
            if (trigger != null && trigger.quantity() > 0) {
                triggers.add(trigger);
                availableHoldings -= trigger.quantity();
            }
        }
        return triggers;
    }

    /** Completes a trigger after its market-sale attempt. */
    public synchronized void completeTrigger(String orderId, int filledQuantity) {
        RiskOrder triggered = findById(orderId);
        if (triggered == null || triggered.getState() != RiskOrder.State.PENDING_EXECUTION) return;
        int acceptedFill = Math.max(0, Math.min(filledQuantity, triggered.getRemainingQuantity()));
        boolean closed = triggered.completePending(acceptedFill);
        if (closed && triggered.isOco()) {
            for (RiskOrder sibling : orders) {
                if (sibling != triggered && sibling.getGroupId().equals(triggered.getGroupId())) {
                    sibling.cancel("OCO 兄弟委託已觸發：" + triggered.getId());
                }
            }
        } else if (acceptedFill > 0 && triggered.isOco()) {
            for (RiskOrder sibling : orders) {
                if (sibling != triggered && sibling.getGroupId().equals(triggered.getGroupId())) {
                    sibling.reduceRemainingQuantity(acceptedFill);
                }
            }
        }
    }

    private RiskOrder findById(String orderId) {
        if (orderId == null) return null;
        for (RiskOrder order : orders) {
            if (orderId.equals(order.getId())) return order;
        }
        return null;
    }

    public synchronized void cancelAll() {
        for (RiskOrder order : orders) {
            order.cancel();
        }
    }

    public synchronized List<RiskOrder> snapshot() {
        return new ArrayList<>(orders);
    }
}
