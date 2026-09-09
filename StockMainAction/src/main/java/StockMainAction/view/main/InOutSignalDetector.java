package StockMainAction.view.main;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * 以內外盤連續比例與價格視窗新高/新低偵測方向訊號。
 * 純狀態類別方便單元測試，不直接操作 Swing 或圖表。
 */
public final class InOutSignalDetector {
    public enum Signal { NONE, LONG, SHORT }

    private final Deque<Double> prices = new ArrayDeque<>();
    private int windowSize;
    private int consecutiveRequired;
    private int effectiveThreshold;
    private int consecutiveIn;
    private int consecutiveOut;

    public InOutSignalDetector(int windowSize, int consecutiveRequired, int effectiveThreshold) {
        configure(windowSize, consecutiveRequired, effectiveThreshold);
    }

    public void configure(int windowSize, int consecutiveRequired, int effectiveThreshold) {
        this.windowSize = Math.max(1, windowSize);
        this.consecutiveRequired = Math.max(1, consecutiveRequired);
        this.effectiveThreshold = Math.max(1, Math.min(99, effectiveThreshold));
        trimPrices();
        consecutiveIn = 0;
        consecutiveOut = 0;
    }

    public Signal evaluate(double price, int inPercent, boolean signalsEnabled) {
        if (!Double.isFinite(price)) {
            return Signal.NONE;
        }
        prices.addLast(price);
        trimPrices();

        boolean newHigh = true;
        boolean newLow = true;
        for (double value : prices) {
            newHigh &= price >= value;
            newLow &= price <= value;
        }

        if (inPercent < 0 || inPercent > 100) {
            consecutiveIn = 0;
            consecutiveOut = 0;
            return Signal.NONE;
        }
        int outPercent = 100 - inPercent;
        if (outPercent >= effectiveThreshold) {
            consecutiveOut++;
            consecutiveIn = 0;
        } else if (inPercent >= effectiveThreshold) {
            consecutiveIn++;
            consecutiveOut = 0;
        } else {
            consecutiveIn = 0;
            consecutiveOut = 0;
        }

        if (!signalsEnabled) {
            return Signal.NONE;
        }
        if (consecutiveOut >= consecutiveRequired && newHigh) {
            consecutiveOut = 0;
            return Signal.LONG;
        }
        if (consecutiveIn >= consecutiveRequired && newLow) {
            consecutiveIn = 0;
            return Signal.SHORT;
        }
        return Signal.NONE;
    }

    int priceCount() {
        return prices.size();
    }

    private void trimPrices() {
        while (prices.size() > windowSize) {
            prices.removeFirst();
        }
    }
}
