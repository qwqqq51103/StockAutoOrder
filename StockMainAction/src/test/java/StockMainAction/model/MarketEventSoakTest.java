package StockMainAction.model;

import StockMainAction.model.game.*;
import StockMainAction.model.core.*;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;

public class MarketEventSoakTest {
    @Test public void eventTransitionCancelsNpcOrdersButNeverPersonalOrders() throws Exception {
        var clock = new RetailMarketSoakTest.TickClock();
        try (var model = new StockMarketModel(99, clock)) {
            model.getMarketEvents().configureAutomation(false, 120);
            double price = model.getOrderBook().adjustPriceToUnit(model.getStock().getPrice() * .95);
            var personal = Order.createLimitBuyOrder(price, 10, model.getUserInvestor());
            var noise = Order.createLimitBuyOrder(price, 10, model.getNoiseTraders().get(0));
            assertTrue(model.getOrderBook().submitBuyOrderResult(personal, model.getStock().getPrice()).accepted());
            var noiseAccount = noise.getTrader().getAccount();
            var beforeNoiseOrder = noiseAccount.snapshot();
            assertTrue(model.getOrderBook().submitBuyOrderResult(noise, model.getStock().getPrice()).accepted());
            var reservedNoiseOrder = noiseAccount.snapshot();
            assertTrue(reservedNoiseOrder.frozenCashCents() > beforeNoiseOrder.frozenCashCents());
            model.getMarketEvents().request("earnings_miss");
            model.advanceMarketEventState();
            var ids = model.getOrderBook().getBuyOrders().stream().map(Order::getId).toList();
            assertTrue("玩家掛單不可被市場事件撤除", ids.contains(personal.getId()));
            assertFalse("受影響的噪音舊掛單應撤除", ids.contains(noise.getId()));
            assertEquals(beforeNoiseOrder.frozenCashCents(), noiseAccount.snapshot().frozenCashCents());
            assertEquals(beforeNoiseOrder.availableCashCents(), noiseAccount.snapshot().availableCashCents());
        }
    }

    @Test public void all24EventsRunFor2400TicksWithoutChangingBaselineOrBalances() throws Exception {
        var clock = new RetailMarketSoakTest.TickClock();
        try (var model = new StockMarketModel(2026, clock)) {
            model.configureEliteBots(false, 3);
            var engine = model.getMarketEvents(); engine.configureAutomation(false, 120);
            var baseline = model.getRetailStrategyConfig();
            int stocks = model.calculateMarketInventory();
            double cash = model.getTraderSnapshots().stream().mapToDouble(s -> s.availableFunds+s.frozenFunds).sum();
            for (var d : engine.definitions()) {
                engine.update(new MarketEventDefinition(d.id(),d.title(),d.description(),true,d.weight(),100,
                        d.phaseSwitchPercent(),d.firstPhase(),d.secondPhase()));
                engine.request(d.id());
                for(int i=0;i<100;i++) {
                    clock.millis += 1000; model.runSimulationTick();
                    SwingUtilities.invokeAndWait(() -> {});
                    assertEquals(d.id(),engine.frame().definition().id());
                    assertEquals(stocks,model.calculateMarketInventory());
                    assertEquals(cash,model.getTraderSnapshots().stream().mapToDouble(s -> s.availableFunds+s.frozenFunds).sum(),.01);
                    assertSame(baseline,model.getRetailStrategyConfig());
                    assertTrue(Double.isFinite(model.getStock().getPrice()) && model.getStock().getPrice()>0);
                    for(var s:model.getTraderSnapshots()) {
                        assertTrue(s.availableFunds >= -.001); assertTrue(s.frozenFunds >= -.001);
                        assertTrue(s.availableStocks >= 0); assertTrue(s.frozenStocks >= 0);
                    }
                }
                System.out.println("EVENT SOAK " + d.title() + " tick=" + model.getTimeStep() + " price=" + model.getStock().getPrice());
            }
            engine.cancel(); clock.millis+=1000; model.runSimulationTick();
            assertNull(engine.frame()); assertSame(baseline,model.getRetailStrategyConfig());
        }
    }
}
