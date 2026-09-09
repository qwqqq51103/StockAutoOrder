package StockMainAction.model.game;

public final class RiskOrder {
    public enum State { ACTIVE, PENDING_EXECUTION, TRIGGERED, CANCELED }

    private final String id;
    private final String groupId;
    private final int quantity;
    private final double stopLossPrice;
    private final double takeProfitPrice;
    private final double trailingPercent;
    private final boolean oco;
    private int remainingQuantity;
    private int pendingQuantity;
    private boolean pendingConsumesAllHoldings;
    private double highestPrice;
    private State state = State.ACTIVE;
    private String triggerReason = "";

    public RiskOrder(String id, int quantity, double entryPrice, double stopLossPct,
            double takeProfitPct, double trailingPercent, boolean oco) {
        this(id, id, quantity, entryPrice, stopLossPct, takeProfitPct, trailingPercent, oco);
    }

    RiskOrder(String id, String groupId, int quantity, double entryPrice, double stopLossPct,
            double takeProfitPct, double trailingPercent, boolean oco) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("id is required");
        if (groupId == null || groupId.isBlank()) {
            throw new IllegalArgumentException("groupId is required");
        }
        if (quantity <= 0) throw new IllegalArgumentException("quantity must be positive");
        if (!Double.isFinite(entryPrice) || entryPrice <= 0) {
            throw new IllegalArgumentException("entryPrice must be positive");
        }
        validatePercentage("stopLossPct", stopLossPct, false);
        validatePercentage("takeProfitPct", takeProfitPct, true);
        validatePercentage("trailingPercent", trailingPercent, false);
        if (stopLossPct == 0.0 && takeProfitPct == 0.0 && trailingPercent == 0.0) {
            throw new IllegalArgumentException("至少需要一項風控條件");
        }
        this.id = id;
        this.groupId = groupId;
        this.quantity = quantity;
        this.remainingQuantity = quantity;
        this.stopLossPrice = stopLossPct > 0 ? entryPrice * (1.0 - stopLossPct / 100.0) : 0.0;
        this.takeProfitPrice = takeProfitPct > 0 ? entryPrice * (1.0 + takeProfitPct / 100.0) : 0.0;
        this.trailingPercent = trailingPercent;
        this.oco = oco;
        this.highestPrice = entryPrice;
    }

    private static void validatePercentage(String name, double value, boolean allowOneHundred) {
        double upperBound = allowOneHundred ? Double.POSITIVE_INFINITY : 100.0;
        if (!Double.isFinite(value) || value < 0.0 || value >= upperBound) {
            throw new IllegalArgumentException(name + " is out of range");
        }
    }

    Trigger check(double currentPrice, int holdings) {
        if (state != State.ACTIVE || holdings <= 0 || remainingQuantity <= 0) return null;
        if (!Double.isFinite(currentPrice) || currentPrice <= 0.0) return null;
        highestPrice = Math.max(highestPrice, currentPrice);
        String reason = null;
        if (stopLossPrice > 0 && currentPrice <= stopLossPrice) {
            reason = "停損";
        }
        if (reason == null && trailingPercent > 0) {
            double trailingStop = highestPrice * (1.0 - trailingPercent / 100.0);
            if (currentPrice <= trailingStop) {
                reason = "移動停損";
            }
        }
        if (reason == null && takeProfitPrice > 0 && currentPrice >= takeProfitPrice) {
            reason = "停利";
        }
        if (reason == null) return null;
        state = State.PENDING_EXECUTION;
        triggerReason = reason;
        pendingQuantity = Math.min(remainingQuantity, holdings);
        pendingConsumesAllHoldings = pendingQuantity == holdings;
        return new Trigger(id, reason, pendingQuantity, currentPrice);
    }

    boolean completePending(int filledQuantity) {
        if (state != State.PENDING_EXECUTION) return false;
        int completed = Math.max(0, Math.min(filledQuantity, pendingQuantity));
        remainingQuantity -= completed;
        boolean fullyHandled = completed == pendingQuantity;
        pendingQuantity = 0;
        if (fullyHandled && (remainingQuantity == 0 || pendingConsumesAllHoldings)) {
            remainingQuantity = 0;
            state = State.TRIGGERED;
        } else {
            state = State.ACTIVE;
            triggerReason = completed == 0
                    ? "觸發後未成交，已重新啟用"
                    : "部分成交 " + completed + " 股，剩餘 " + remainingQuantity + " 股";
        }
        pendingConsumesAllHoldings = false;
        return state == State.TRIGGERED;
    }

    void reduceRemainingQuantity(int filledQuantity) {
        if (filledQuantity <= 0 || state == State.TRIGGERED || state == State.CANCELED) return;
        remainingQuantity = Math.max(0, remainingQuantity - filledQuantity);
        if (remainingQuantity == 0) {
            cancel("同組保護股數已售出");
        }
    }

    public void cancel() {
        cancel("手動取消");
    }

    void cancel(String reason) {
        if (state == State.TRIGGERED || state == State.CANCELED) return;
        state = State.CANCELED;
        pendingQuantity = 0;
        pendingConsumesAllHoldings = false;
        triggerReason = reason == null ? "取消" : reason;
    }

    public String getId() { return id; }
    public String getGroupId() { return groupId; }
    public int getQuantity() { return quantity; }
    public int getRemainingQuantity() { return remainingQuantity; }
    public double getStopLossPrice() { return stopLossPrice; }
    public double getTakeProfitPrice() { return takeProfitPrice; }
    public double getTrailingPercent() { return trailingPercent; }
    public double getHighestPrice() { return highestPrice; }
    public boolean isOco() { return oco; }
    public boolean isActive() { return state == State.ACTIVE; }
    public State getState() { return state; }
    public String getTriggerReason() { return triggerReason; }

    public String displayText() {
        String stateText = switch (state) {
            case ACTIVE -> "啟用";
            case PENDING_EXECUTION -> "待成交";
            case TRIGGERED -> "已觸發";
            case CANCELED -> "已取消";
        };
        return String.format("%s %s：%d股 停損 %.2f / 停利 %.2f / 移動 %.1f%%%s",
                stateText, id, remainingQuantity, stopLossPrice, takeProfitPrice, trailingPercent,
                oco ? " / OCO " + groupId : "");
    }

    public record Trigger(String id, String reason, int quantity, double price) { }
}
