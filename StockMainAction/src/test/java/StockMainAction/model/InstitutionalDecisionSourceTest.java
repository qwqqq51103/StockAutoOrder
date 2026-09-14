package StockMainAction.model;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.game.MarketEventDefinition;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public class InstitutionalDecisionSourceTest {
    @Test
    public void extractionPreservesDrawSequenceAndDoesNotNeedMutableTruth() {
        MarketSnapshot market = new MarketSnapshot(
                3, 10.0, 9.8, 52.0, 0.2, 0.04, 9.9, 10.1,
                100, 120, 20_000_000, 40_000, 20_000_000, 40_000,
                0.0, 0, 0.0, 50.0, 10.0, 1_000, 200, 0.2, "上升");
        AccountSnapshot account = new AccountSnapshot(2_000_000_000L, 0, 40_000, 0);
        InstitutionalDecisionSource.Input input = new InstitutionalDecisionSource.Input(
                InstitutionalTraderAI.Type.FOREIGN, account, market,
                MarketEventDefinition.Effect.none(), price -> 0.01, price -> price);

        Random firstRandom = new Random(20260912L);
        Random secondRandom = new Random(20260912L);
        InstitutionalDecision first = new InstitutionalDecisionSource(
                InstitutionalTraderAI.Type.FOREIGN, firstRandom).assess(input);
        InstitutionalDecision second = new InstitutionalDecisionSource(
                InstitutionalTraderAI.Type.FOREIGN, secondRandom).assess(input);

        assertEquals(first, second);
        assertEquals(firstRandom.nextDouble(), secondRandom.nextDouble(), 0.0);
        assertTrue(first.randomDrawCount() >= 1);
        assertNotNull(first.status());
    }
}
