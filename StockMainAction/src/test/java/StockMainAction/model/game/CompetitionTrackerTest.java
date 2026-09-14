package StockMainAction.model.game;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import StockMainAction.model.StockMarketModel.TraderSnapshot;
import java.util.List;
import org.junit.Test;

public class CompetitionTrackerTest {
    @Test
    public void ranksByReturnWithDrawdownPenaltyAndFindsHuman() {
        CompetitionTracker tracker = new CompetitionTracker();
        tracker.update(List.of(snapshot("PERSONAL", "個人", 1000, 0), snapshot("Bot", "散戶", 1000, 0)));
        tracker.update(List.of(snapshot("PERSONAL", "個人", 900, -10), snapshot("Bot", "散戶", 1100, 10)));
        List<CompetitionStanding> standings = tracker.update(List.of(
                snapshot("PERSONAL", "個人", 950, -5), snapshot("Bot", "散戶", 1050, 5)));

        assertEquals("Bot", standings.get(0).traderId());
        assertTrue(standings.stream().filter(CompetitionStanding::human).findFirst().orElseThrow().maxDrawdownPct() >= 10.0);
    }

    @Test
    public void stableNamedIdentityDoesNotCollideWithLegacyTraderType() {
        CompetitionTracker tracker = new CompetitionTracker();
        List<CompetitionStanding> standings = tracker.update(List.of(
                new TraderSnapshot("RETAIL_INVESTOR", "散戶", 1100, 0, 0, 0,
                        1100, 10, "", "actor.kevin", "Kevin"),
                new TraderSnapshot("RETAIL_INVESTOR", "散戶", 1000, 0, 0, 0,
                        1000, 0, "")));

        assertEquals(2, standings.size());
        assertTrue(standings.stream().anyMatch(value -> "Kevin".equals(value.traderId())));
        assertTrue(standings.stream().anyMatch(value -> "RETAIL_INVESTOR".equals(value.traderId())));
    }

    private static TraderSnapshot snapshot(String id, String role, double assets, double pct) {
        return new TraderSnapshot(id, role, assets, 0, 0, 0, assets, pct, "");
    }
}
