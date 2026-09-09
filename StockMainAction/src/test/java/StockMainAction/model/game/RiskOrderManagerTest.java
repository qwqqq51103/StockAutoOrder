package StockMainAction.model.game;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public class RiskOrderManagerTest {
    @Test
    public void ocoBracketCreatesSiblingLegsAndCancelsOtherLegAfterFill() {
        RiskOrderManager manager = new RiskOrderManager();
        manager.addBracketOrder(100.0, 500, 300, 5.0, 10.0, 2.0, true);

        List<RiskOrder> orders = manager.snapshot();
        assertEquals(2, orders.size());
        assertEquals(orders.get(0).getGroupId(), orders.get(1).getGroupId());

        RiskOrder.Trigger trigger = manager.evaluate(94.0, 500).get(0);
        assertEquals("RISK-1-SL", trigger.id());
        assertEquals(RiskOrder.State.PENDING_EXECUTION, orders.get(0).getState());
        assertTrue(manager.evaluate(93.0, 500).isEmpty());

        manager.completeTrigger(trigger.id(), 300);

        assertEquals(RiskOrder.State.TRIGGERED, orders.get(0).getState());
        assertEquals(RiskOrder.State.CANCELED, orders.get(1).getState());
        assertTrue(orders.get(1).getTriggerReason().contains("OCO"));
        assertTrue(manager.evaluate(120.0, 500).isEmpty());
    }

    @Test
    public void rejectedExecutionRearmsTriggeredLegAndKeepsSiblingActive() {
        RiskOrderManager manager = new RiskOrderManager();
        manager.addBracketOrder(100.0, 500, 300, 5.0, 10.0, 0.0, true);

        RiskOrder.Trigger first = manager.evaluate(94.0, 500).get(0);
        manager.completeTrigger(first.id(), 0);

        List<RiskOrder> orders = manager.snapshot();
        assertTrue(orders.get(0).isActive());
        assertTrue(orders.get(1).isActive());
        assertTrue(orders.get(0).getTriggerReason().contains("重新啟用"));
        assertEquals(1, manager.evaluate(93.0, 500).size());
    }

    @Test
    public void partialFillReducesBothOcoLegsAndRetainsProtection() {
        RiskOrderManager manager = new RiskOrderManager();
        manager.addBracketOrder(100.0, 500, 300, 5.0, 10.0, 0.0, true);

        RiskOrder.Trigger first = manager.evaluate(94.0, 500).get(0);
        manager.completeTrigger(first.id(), 100);

        List<RiskOrder> orders = manager.snapshot();
        assertEquals(200, orders.get(0).getRemainingQuantity());
        assertEquals(200, orders.get(1).getRemainingQuantity());
        assertTrue(orders.get(0).isActive());
        assertTrue(orders.get(1).isActive());

        RiskOrder.Trigger second = manager.evaluate(93.0, 400).get(0);
        assertEquals(200, second.quantity());
        manager.completeTrigger(second.id(), 200);
        assertEquals(RiskOrder.State.TRIGGERED, orders.get(0).getState());
        assertEquals(RiskOrder.State.CANCELED, orders.get(1).getState());
    }

    @Test
    public void nonOcoLegsRemainIndependent() {
        RiskOrderManager manager = new RiskOrderManager();
        manager.addBracketOrder(100.0, 500, 200, 5.0, 10.0, 0.0, false);

        RiskOrder.Trigger stop = manager.evaluate(94.0, 500).get(0);
        manager.completeTrigger(stop.id(), 200);

        List<RiskOrder> orders = manager.snapshot();
        assertEquals(RiskOrder.State.TRIGGERED, orders.get(0).getState());
        assertTrue(orders.get(1).isActive());
        RiskOrder.Trigger takeProfit = manager.evaluate(111.0, 300).get(0);
        assertEquals("RISK-1-TP", takeProfit.id());
    }

    @Test
    public void invalidOrEmptyConditionsAreRejected() {
        RiskOrderManager manager = new RiskOrderManager();
        assertIllegalArgument(() -> manager.addBracketOrder(100.0, 100, 0,
                5.0, 10.0, 0.0, true));
        assertIllegalArgument(() -> manager.addBracketOrder(100.0, 100, 100,
                0.0, 0.0, 0.0, true));
        assertIllegalArgument(() -> manager.addBracketOrder(100.0, 100, 100,
                100.0, 0.0, 0.0, true));
        assertIllegalArgument(() -> manager.addBracketOrder(Double.NaN, 100, 100,
                5.0, 10.0, 0.0, true));
    }

    private static void assertIllegalArgument(Runnable action) {
        boolean thrown = false;
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            thrown = true;
        }
        assertTrue(thrown);
    }
}
