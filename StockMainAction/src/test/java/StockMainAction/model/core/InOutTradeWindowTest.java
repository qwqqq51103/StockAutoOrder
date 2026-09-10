package StockMainAction.model.core;

import StockMainAction.view.main.InOutTradeWindow;

import StockMainAction.model.core.Transaction;
import org.junit.Test;
import static org.junit.Assert.*;

public class InOutTradeWindowTest {
    private Transaction fill(String id, boolean buyer, int volume) {
        Transaction t = new Transaction(id, null, null, 10.0, volume, 1L);
        t.setBuyerInitiated(buyer);
        return t;
    }

    @Test public void weightsCommittedVolumeNotNumberOfTradesAndDeduplicates() {
        InOutTradeWindow window = new InOutTradeWindow();
        assertTrue(window.add(fill("buy", true, 300)));
        assertFalse(window.add(fill("buy", true, 300)));
        window.add(fill("sell", false, 100));
        assertEquals(100, window.snapshot(60).innerVolume());
        assertEquals(300, window.snapshot(60).outerVolume());
        assertEquals(25, window.snapshot(60).innerPercent());
        assertEquals(100, window.snapshot(1).innerPercent());
        window.clear();
        assertEquals(0, window.snapshot(60).innerVolume());
        assertEquals(0, window.snapshot(60).outerVolume());
    }

    @Test public void retainedWindowIsBoundedAndVolumesDoNotOverflowInt() {
        InOutTradeWindow window = new InOutTradeWindow();
        window.add(fill("old", false, 1));
        for (int i = 0; i < 600; i++) window.add(fill("b" + i, true, Integer.MAX_VALUE));
        assertEquals(0, window.snapshot(600).innerVolume());
        assertEquals(600L * Integer.MAX_VALUE, window.snapshot(600).outerVolume());
        assertEquals(0, window.snapshot(600).innerPercent());
    }
}
