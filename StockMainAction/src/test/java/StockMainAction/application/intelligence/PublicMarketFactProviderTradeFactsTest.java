package StockMainAction.application.intelligence;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.intelligence.PublicMarketFactFrame;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.Test;

public class PublicMarketFactProviderTradeFactsTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-12T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void providerPreservesCommittedPriceVolumeAndDirectionProjection() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            model.addTransaction(transaction(
                    "actual-volume", 101.25, 9, 4, true));
            model.addTransaction(transaction(
                    "fallback-volume", 100.75, 7, 0, false));

            PublicMarketFactFrame frame = new PublicMarketFactProvider().capture(model);

            assertEquals(List.of(4, 7), frame.volume().recentVolumes());
            assertEquals(List.of(
                    new PublicMarketFactFrame.TradeFlowSample(true, 4),
                    new PublicMarketFactFrame.TradeFlowSample(false, 7)),
                    frame.tradeFlow().committedSamples());
            assertEquals(7, frame.volume().lastTradeVolume());
            assertTrue(frame.price().recentPrices().contains(101.25));
            assertTrue(frame.price().recentPrices().contains(100.75));
        }
    }

    private static Transaction transaction(
            String id, double price, int volume, int actualVolume, boolean buyerInitiated) {
        return Transaction.restoreDetached(new Transaction.DetachedState(
                id,
                1L,
                -1L,
                price,
                volume,
                "MARKET_BUY",
                "MARKET_ORDER",
                "PERSONAL",
                price,
                price,
                0.0,
                0.0,
                volume,
                actualVolume,
                actualVolume == volume,
                null,
                price,
                price,
                buyerInitiated,
                "continuous",
                -1L,
                null,
                null,
                null,
                null), CLOCK);
    }
}
