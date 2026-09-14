package StockMainAction.model.agent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Optional;
import org.junit.Test;

public class TransactionAttributionIndexTest {
    @Test
    public void indexIsBoundedAndKeepsNewestAttribution() {
        TransactionAttributionIndex index = new TransactionAttributionIndex(2);
        index.record(new TransactionAttribution("one", Optional.of("actor.kevin"), Optional.empty()));
        index.record(new TransactionAttribution("two", Optional.empty(), Optional.of("actor.alpha_trading")));
        index.record(new TransactionAttribution("three", Optional.of("actor.lao_wang"), Optional.empty()));

        assertEquals(2, index.size());
        assertFalse(index.find("one").isPresent());
        assertEquals("actor.alpha_trading",
                index.find("two").orElseThrow().sellerAgentId().orElseThrow());
        assertTrue(index.find("three").orElseThrow().hasNamedParticipant());
    }
}
