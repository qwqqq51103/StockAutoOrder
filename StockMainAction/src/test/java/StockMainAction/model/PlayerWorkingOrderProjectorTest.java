package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.core.Trader;
import StockMainAction.model.intelligence.PlayerWorkingOrdersFacts;
import StockMainAction.model.user.UserAccount;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Random;
import org.junit.Test;

public class PlayerWorkingOrderProjectorTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void projectionFiltersOwnersAndInactiveOrdersThenSortsBothSidesBySequence() {
        PersonalAI player = new PersonalAI(
                10_000, "player", null, null, null, new Random(7));
        Trader npc = new TestTrader("npc");
        Order npcBuy = workingOrder("npc-buy", OrderSide.BUY, npc,
                1, OrderStatus.OPEN, 2, 2);
        Order npcSell = workingOrder("npc-sell", OrderSide.SELL, npc,
                2, OrderStatus.NEW, 1, 1);
        Order playerSellOpen = workingOrder("player-sell-open", OrderSide.SELL, player,
                3, OrderStatus.OPEN, 2, 2);
        Order playerBuyPartial = workingOrder("player-buy-partial", OrderSide.BUY, player,
                4, OrderStatus.PARTIALLY_FILLED, 5, 2);
        Order playerSellNew = workingOrder("player-sell-new", OrderSide.SELL, player,
                6, OrderStatus.NEW, 1, 1);
        Order playerBuyOpen = workingOrder("player-buy-open", OrderSide.BUY, player,
                7, OrderStatus.OPEN, 4, 4);
        Order cancelledPlayerBuy;
        try (OrderBook cancellationBook = new OrderBook(null, CLOCK)) {
            cancelledPlayerBuy = new Order(
                    OrderSide.BUY, 20, 1, player, false, OrderType.LIMIT, CLOCK);
            cancellationBook.submitBuyOrderResult(cancelledPlayerBuy, 20);
            assertTrue(cancellationBook.cancelOrder(cancelledPlayerBuy.getId()));
            assertEquals(OrderStatus.CANCELLED, cancelledPlayerBuy.getStatus());
        }

        PlayerWorkingOrdersFacts facts = PlayerWorkingOrderProjector.project(
                List.of(npcBuy, playerBuyPartial, playerBuyOpen, cancelledPlayerBuy),
                List.of(npcSell, playerSellOpen, playerSellNew), player);

        assertEquals(List.of("player-sell-open", "player-buy-partial",
                        "player-sell-new", "player-buy-open"),
                facts.workingOrders().stream()
                        .map(PlayerWorkingOrdersFacts.WorkingOrder::orderId)
                        .toList());
        assertEquals(List.of(3L, 4L, 6L, 7L), facts.workingOrders().stream()
                .map(PlayerWorkingOrdersFacts.WorkingOrder::sequence)
                .toList());
        assertEquals(OrderStatus.PARTIALLY_FILLED, facts.workingOrders().get(1).status());
        assertEquals(5, facts.workingOrders().get(1).originalVolume());
        assertEquals(2, facts.workingOrders().get(1).remainingVolume());
        assertFalse(facts.workingOrders().stream()
                .anyMatch(order -> order.orderId().startsWith("npc-")
                        || order.orderId().equals(cancelledPlayerBuy.getId())));
    }

    private static Order workingOrder(String id, OrderSide side, Trader owner,
            long sequence, OrderStatus status, int original, int remaining) {
        return Order.restoreWorkingOrder(id, side, 50, original, remaining, owner,
                false, OrderType.LIMIT, CLOCK, sequence, 0, status);
    }

    private static final class TestTrader implements Trader {
        private final UserAccount account = new UserAccount(10_000, 10);
        private final String type;

        private TestTrader(String type) {
            this.type = type;
        }

        @Override public UserAccount getAccount() { return account; }
        @Override public String getTraderType() { return type; }
        @Override public void updateAfterTransaction(String side, int volume, double price) { }
        @Override public void updateAverageCostPrice(String side, int volume, double price) { }
    }
}
