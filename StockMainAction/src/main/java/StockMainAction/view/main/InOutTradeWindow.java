package StockMainAction.view.main;

import StockMainAction.model.core.Transaction;
import java.util.LinkedHashMap;

/** Bounded, deduplicated committed-fill window. Quotes never enter these statistics. */
public final class InOutTradeWindow {
    private final LinkedHashMap<String, Fill> fills = new LinkedHashMap<>();
    private static final int CAPACITY = 600;

    public boolean add(Transaction transaction) {
        if (transaction == null || transaction.getVolume() <= 0 || fills.containsKey(transaction.getId())) return false;
        fills.put(transaction.getId(), new Fill(transaction.isBuyerInitiated(), transaction.getVolume()));
        if (fills.size() > CAPACITY) fills.remove(fills.keySet().iterator().next());
        return true;
    }

    public void clear() { fills.clear(); }

    public Snapshot snapshot(int count) {
        int skip = Math.max(0, fills.size() - Math.max(1, Math.min(CAPACITY, count)));
        long inner = 0, outer = 0;
        int index = 0;
        for (Fill fill : fills.values()) {
            if (index++ < skip) continue;
            if (fill.buyerInitiated()) outer += fill.volume(); else inner += fill.volume();
        }
        return new Snapshot(inner, outer);
    }

    private record Fill(boolean buyerInitiated, int volume) { }
    public record Snapshot(long innerVolume, long outerVolume) {
        public int innerPercent() {
            long total = innerVolume + outerVolume;
            return total == 0 ? 0 : (int) Math.round(innerVolume * 100.0 / total);
        }
    }
}
