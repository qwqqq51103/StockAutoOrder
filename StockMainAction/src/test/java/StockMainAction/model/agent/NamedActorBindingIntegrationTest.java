package StockMainAction.model.agent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.Trader;
import StockMainAction.model.user.UserAccount;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.Test;

public class NamedActorBindingIntegrationTest {
    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void modelBindsExactlySixNamedActorsToExistingTradersAndAccounts() {
        try (StockMarketModel model = new StockMarketModel(42L, FIXED_CLOCK)) {
            List<NamedAgentAdapter> actors = model.getNamedActors();

            assertEquals(6, actors.size());
            assertSame(model.getMainForce(),
                    model.getNamedActor("actor.lin_guo_xiong").orElseThrow().getDelegate());
            assertSame(model.getInstitutionalInvestors().get(0),
                    model.getNamedActor("actor.black_shark_capital").orElseThrow().getDelegate());
            assertSame(model.getInstitutionalInvestors().get(2),
                    model.getNamedActor("actor.yongsheng_investment").orElseThrow().getDelegate());
            assertSame(model.getMarketMakers().get(0),
                    model.getNamedActor("actor.alpha_trading").orElseThrow().getDelegate());
            assertSame(model.getRetailInvestors().get(3),
                    model.getNamedActor("actor.kevin").orElseThrow().getDelegate());
            assertSame(model.getRetailInvestors().get(2),
                    model.getNamedActor("actor.lao_wang").orElseThrow().getDelegate());

            Set<UserAccount> accounts = Collections.newSetFromMap(new IdentityHashMap<>());
            for (NamedAgentAdapter actor : actors) {
                assertSame(actor.getDelegate().getAccount(), actor.getAccount());
                assertTrue(accounts.add(actor.getAccount()));
                assertSame(actor.getIdentity(),
                        model.getActorIdentityResolver().resolve(actor.getDelegate()).orElseThrow());
            }

            List<StockMarketModel.TraderSnapshot> snapshots = model.getTraderSnapshots();
            for (NamedAgentAdapter actor : actors) {
                StockMarketModel.TraderSnapshot snapshot = snapshots.stream()
                        .filter(value -> actor.getAgentId().equals(value.agentId))
                        .findFirst()
                        .orElseThrow();
                assertEquals(actor.getDisplayName(), snapshot.publicDisplayName);
                assertNotNull(snapshot.traderType);
            }
            assertTrue(snapshots.stream()
                    .anyMatch(snapshot -> snapshot.agentId == null
                            && "RETAIL_INVESTOR".equals(snapshot.traderType)));
        }
    }

    @Test
    public void sameSeedProducesSameIdentityAndInitialPublicProjection() {
        try (StockMarketModel first = new StockMarketModel(99L, FIXED_CLOCK);
                StockMarketModel second = new StockMarketModel(99L, FIXED_CLOCK)) {
            assertEquals(
                    first.getNamedActors().stream()
                            .map(actor -> actor.getAgentId() + ":" + actor.getLegacyTraderId())
                            .collect(Collectors.toList()),
                    second.getNamedActors().stream()
                            .map(actor -> actor.getAgentId() + ":" + actor.getLegacyTraderId())
                            .collect(Collectors.toList()));

            List<StockMarketModel.TraderSnapshot> firstSnapshots = first.getTraderSnapshots();
            List<StockMarketModel.TraderSnapshot> secondSnapshots = second.getTraderSnapshots();
            for (String agentId : List.of(
                    "actor.lin_guo_xiong",
                    "actor.black_shark_capital",
                    "actor.yongsheng_investment",
                    "actor.alpha_trading",
                    "actor.kevin",
                    "actor.lao_wang")) {
                StockMarketModel.TraderSnapshot left = firstSnapshots.stream()
                        .filter(snapshot -> agentId.equals(snapshot.agentId))
                        .findFirst().orElseThrow();
                StockMarketModel.TraderSnapshot right = secondSnapshots.stream()
                        .filter(snapshot -> agentId.equals(snapshot.agentId))
                        .findFirst().orElseThrow();
                assertEquals(left.totalAssets, right.totalAssets, 0.0);
                assertEquals(left.publicDisplayName, right.publicDisplayName);
            }
        }
    }

    @Test
    public void committedTradeGetsRuntimeNamedActorAttributionWithoutChangingTransaction() {
        try (StockMarketModel model = new StockMarketModel(42L, FIXED_CLOCK)) {
            Trader buyer = model.getNamedActor("actor.kevin").orElseThrow().getDelegate();
            Trader seller = model.getNamedActor("actor.alpha_trading").orElseThrow().getDelegate();
            OrderBook orderBook = model.getOrderBook();

            orderBook.submitSellOrder(Order.createLimitSellOrder(10, 1, seller), 10);
            assertEquals(1, orderBook.getSellOrders().size());
            orderBook.marketBuy(buyer, 1);

            var transaction = model.getRecentTransactions(1).get(0);
            TransactionAttribution attribution = model.getTransactionAttribution(transaction.getId())
                    .orElseThrow();
            assertEquals("actor.kevin", attribution.buyerAgentId().orElseThrow());
            assertEquals("actor.alpha_trading", attribution.sellerAgentId().orElseThrow());
            assertSame(buyer, transaction.getBuyer());
            assertSame(seller, transaction.getSeller());
            assertNotNull(transaction.getBuyerName());
            assertNotNull(transaction.getSellerName());
        }
    }

    @Test
    public void backgroundParticipantHasEmptyNamedAttribution() {
        try (StockMarketModel model = new StockMarketModel(42L, FIXED_CLOCK)) {
            Trader buyer = model.getRetailInvestors().get(0);
            Trader seller = model.getMarketMakers().get(1);
            model.getOrderBook().submitSellOrder(
                    Order.createLimitSellOrder(10, 1, seller), 10);
            model.getOrderBook().marketBuy(buyer, 1);

            TransactionAttribution attribution = model.getTransactionAttribution(
                    model.getRecentTransactions(1).get(0).getId()).orElseThrow();
            assertFalse(attribution.buyerAgentId().isPresent());
            assertFalse(attribution.sellerAgentId().isPresent());
        }
    }
}
