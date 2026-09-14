package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.agent.NamedAgentAdapter;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.BotPersonality;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.bot.RegimeAwareBotStrategy;
import StockMainAction.model.bot.RetailBotConfig;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/**
 * Phase2B.4F pre-change characterization for the existing Lao Wang route.
 *
 * <p>This test intentionally records the legacy source vocabulary and the
 * actual model/account observations before the candidate route is wired. It
 * is a baseline, not a behavior-tuning test.</p>
 */
public class LaoWangLegacyCharacterizationTest {
    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
    private static final int LAO_INDEX = 2;

    @Test
    public void legacyBindingAndSourceCharacterizationAreExplicit() {
        try (StockMarketModel model = new StockMarketModel(42L, FIXED_CLOCK)) {
            NamedAgentAdapter actor = model.getNamedActor("actor.lao_wang").orElseThrow();
            assertEquals("RetailInvestor3", actor.getLegacyTraderId());
            assertSame(model.getRetailInvestors().get(LAO_INDEX), actor.getDelegate());
            assertEquals("RETAIL_INVESTOR", actor.getLegacyTraderType());

            RegimeAwareBotStrategy source =
                    new RegimeAwareBotStrategy(BotPersonality.CONTRARIAN, LAO_INDEX);
            source.configure(RetailBotConfig.defaults());
            List<BotDecision> decisions = new ArrayList<>();
            for (int tick = 1; tick <= 32; tick++) {
                double price = tick % 4 == 0 ? 96.0 : 100.0 + (tick % 3);
                decisions.add(source.decide(snapshot(tick, price), tick % 5 == 0));
            }

            assertEquals(32, decisions.size());
            assertTrue(decisions.stream().allMatch(decision -> decision != null));
            assertTrue(decisions.stream().allMatch(decision ->
                    decision.confidence() >= 0.0 && decision.confidence() <= 1.0));
            assertTrue(decisions.stream().anyMatch(decision ->
                    decision.action() == BotDecision.Action.HOLD));

            List<String> observations = new ArrayList<>();
            for (int tick = 0; tick < 160; tick++) {
                model.runSimulationTick();
                var lao = model.getRetailInvestors().get(LAO_INDEX);
                int openOrders = countOpenOrders(model, lao);
                long participation = model.getTransactionHistory().stream()
                        .filter(transaction -> transaction.getBuyer() == lao
                                || transaction.getSeller() == lao)
                        .count();
                assertTrue(lao.getAccount().getAvailableFunds() >= 0.0);
                assertTrue(lao.getAccount().getStockInventory() >= 0);
                observations.add(model.getTimeStep() + ":"
                        + lao.getAccount().getAvailableFunds() + ":"
                        + lao.getAccount().getStockInventory() + ":"
                        + openOrders + ":" + participation + ":" + model.getStock().getPrice());
            }

            assertEquals(160, observations.size());
            assertFalse(observations.isEmpty());
            assertNotNull(observations.get(observations.size() - 1));
        }
    }

    private static int countOpenOrders(StockMarketModel model, RetailInvestorAI actor) {
        return (int) java.util.stream.Stream.concat(
                        model.getOrderBook().getBuyOrders().stream(),
                        model.getOrderBook().getSellOrders().stream())
                .filter(order -> order.getTrader() == actor)
                .count();
    }

    private static MarketSnapshot snapshot(int tick, double price) {
        return new MarketSnapshot(
                tick, price, 100.0, 50.0, 1.0, (price - 100.0) / 10.0,
                price - 0.1, price + 0.1, 1_500, 1_000,
                5_000_000.0, 0, 5_000_000.0, 0,
                0.0, 0, 0.1, 55.0, 100.0, 1_000.0, 1_200);
    }
}
