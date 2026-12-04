package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.application.formal.PlayerTradeHistorySnapshot;
import StockMainAction.application.research.PlayerTradeCounterpartyLabelStatus;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.core.TransactionJournal;
import StockMainAction.model.core.Trader;
import StockMainAction.model.game.GameMode;
import StockMainAction.model.testing.CareerModelTestAccess;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

/** Career must not expose unapproved counterparty labels through player-private history. */
public class StockMarketModelCareerTradeHistoryPrivacyTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-12T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void careerHidesCounterpartyNamesButLegacyKeepsDisplayLabels() throws Exception {
        try (StockMarketModel career = StockMarketModel.createCareerSession(8101L, CLOCK);
                GameSessionRuntime careerRuntime = new GameSessionRuntime(career)) {
            Trader player = CareerModelTestAccess.allTraders(career).stream()
                    .filter(PersonalAI.class::isInstance)
                    .findFirst().orElseThrow();
            Trader seller = CareerModelTestAccess.marketMaker(career, 0);
            appendSyntheticRecord(career, player, seller);

            SessionGeneration generation = careerRuntime.currentGeneration();
            PlayerTradeHistorySnapshot formal = careerRuntime.readPlayerTradeHistory(generation);
            assertEquals(1, formal.trades().size());
            var trade = formal.trades().get(0);
            assertEquals("未記錄身分", trade.counterparty());
            assertEquals(OrderSide.BUY, trade.playerSide());
            assertEquals(CareerModelTestAccess.stock(career).getPrice(), trade.price(), 0.0);
            assertEquals(2, trade.volume());
            assertEquals(100L, trade.timestamp());
            assertEquals(1L, trade.simulationTick());

            var research = careerRuntime.readPlayerResearchWorkspace(generation);
            assertEquals(1, research.availablePlayerTradeEvidence().size());
            assertEquals("未記錄身分",
                    research.availablePlayerTradeEvidence().get(0).counterpartyLabel());
            assertEquals(PlayerTradeCounterpartyLabelStatus.UNKNOWN,
                    research.availablePlayerTradeEvidence().get(0).counterpartyLabelStatus());
        }

        try (StockMarketModel legacy = new StockMarketModel(8102L, CLOCK);
                GameSessionRuntime legacyRuntime = new GameSessionRuntime(legacy)) {
            assertDisplayLabelPreserved(legacy, legacyRuntime);
        }

        try (StockMarketModel sandbox = StockMarketModel.createProductionSession(
                    8103L, CLOCK, GameMode.SANDBOX);
                GameSessionRuntime sandboxRuntime = new GameSessionRuntime(sandbox)) {
            assertDisplayLabelPreserved(sandbox, sandboxRuntime);
        }
    }

    private static void assertDisplayLabelPreserved(
            StockMarketModel model, GameSessionRuntime runtime) throws Exception {
        Trader player = model.getUserInvestor();
        Trader seller = model.getMarketMakers().get(0);
        appendSyntheticRecord(model, player, seller);
        SessionGeneration generation = runtime.currentGeneration();

        var formal = runtime.readPlayerTradeHistory(generation);
        assertEquals(1, formal.trades().size());
        assertEquals(seller.getDisplayName(), formal.trades().get(0).counterparty());
        var research = runtime.readPlayerResearchWorkspace(generation);
        assertEquals(seller.getDisplayName(),
                research.availablePlayerTradeEvidence().get(0).counterpartyLabel());
        assertEquals(PlayerTradeCounterpartyLabelStatus.UNVERIFIED,
                research.availablePlayerTradeEvidence().get(0).counterpartyLabelStatus());
        assertTrue(research.availablePlayerTradeEvidence().get(0).counterpartyLabel().length() > 0);
    }

    private static void appendSyntheticRecord(
            StockMarketModel model, Trader buyer, Trader seller) throws Exception {
        double price = CareerModelTestAccess.stock(model).getPrice();
        Order buy = Order.createLimitBuyOrder(price, 2, buyer);
        Order sell = Order.createLimitSellOrder(price, 2, seller);
        Transaction transaction = new Transaction("privacy-fixture", buy, sell, price, 2, 100L, CLOCK);
        transaction.bindSimulationTick(1L);

        Field field = StockMarketModel.class.getDeclaredField("transactionJournal");
        field.setAccessible(true);
        ((TransactionJournal) field.get(model)).add(transaction);
    }
}
