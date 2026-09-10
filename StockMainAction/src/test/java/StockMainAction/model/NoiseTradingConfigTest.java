package StockMainAction.model;

import StockMainAction.model.core.*;
import StockMainAction.model.user.UserAccount;
import java.time.Clock;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class NoiseTradingConfigTest {
    @Test public void liveBaselineChangesActualOrdersAndCanPauseNewOrders() {
        try (StockMarketModel model = new StockMarketModel(42L, Clock.systemUTC())) {
            Trader counterparty = new Trader() {
                private final UserAccount account = new UserAccount(100000, 10000);
                public UserAccount getAccount() { return account; }
                public String getTraderType() { return "test"; }
                public void updateAfterTransaction(String side, int volume, double price) {}
                public void updateAverageCostPrice(String side, int volume, double price) {}
            };
            OrderBook book = model.getOrderBook();
            book.submitBuyOrder(Order.createLimitBuyOrder(9.9, 1000, counterparty), 10);
            book.submitSellOrder(Order.createLimitSellOrder(10.1, 1000, counterparty), 10);
            NoiseTraderAI bot = new NoiseTraderAI(10000, 100, "noise-test", model,
                    book, model.getStock(), new Random(1));
            bot.setAdaptiveEnabled(false);
            bot.setTradingConfig(new NoiseTradingConfig(true, 1, 1, 37, 37, 1, 0, 0, 0.015));
            bot.makeDecision();
            assertEquals(37, book.getBuyOrders().stream().filter(o -> o.getTrader() == bot)
                    .mapToInt(Order::getVolume).sum());
            bot.setTradingConfig(new NoiseTradingConfig(false, 1, 1, 200, 200, 1, 0, 0, 0.015));
            for (int i = 0; i < 20; i++) bot.makeDecision();
            assertEquals(37, book.getBuyOrders().stream().filter(o -> o.getTrader() == bot)
                    .mapToInt(Order::getVolume).sum());
        }
    }
}
