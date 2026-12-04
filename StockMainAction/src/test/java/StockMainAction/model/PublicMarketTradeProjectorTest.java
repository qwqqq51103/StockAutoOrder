package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import StockMainAction.model.core.Transaction;
import StockMainAction.model.intelligence.PublicMarketTradeFacts;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class PublicMarketTradeProjectorTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-12T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void projectsLatestBoundedWindowAsImmutableScalarFacts() {
        List<Transaction> transactions = new ArrayList<>();
        for (int index = 0; index < PublicMarketTradeFacts.LIMIT + 2; index++) {
            transactions.add(transaction(index));
        }

        PublicMarketTradeFacts facts = PublicMarketTradeProjector.project(transactions);

        assertEquals(PublicMarketTradeFacts.LIMIT, facts.trades().size());
        assertEquals(102.0, facts.trades().get(0).price(), 0.0);
        assertEquals(100.0 + PublicMarketTradeFacts.LIMIT + 1.0,
                facts.trades().get(facts.trades().size() - 1).price(), 0.0);
        try {
            facts.trades().add(new PublicMarketTradeFacts.TradeSample(1.0, 1, 1, false));
            fail("projected trade list must be immutable");
        } catch (UnsupportedOperationException expected) {
            // Expected: the detached facts list cannot be mutated by a consumer.
        }
    }

    private static Transaction transaction(int index) {
        return Transaction.restoreDetached(new Transaction.DetachedState(
                "trade-" + index,
                index,
                -1,
                100.0 + index,
                index + 1,
                "LIMIT_ORDER",
                "LIMIT_ORDER",
                "PERSONAL",
                100.0 + index,
                100.0 + index,
                0.0,
                0.0,
                index + 1,
                index + 1,
                true,
                null,
                100.0,
                100.0 + index,
                index % 2 == 0,
                "continuous",
                index,
                null,
                null,
                null,
                null), CLOCK);
    }
}
