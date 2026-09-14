package StockMainAction.view;

import static org.junit.Assert.assertEquals;

import StockMainAction.model.StockMarketModel.TraderSnapshot;
import org.junit.Test;

public class MainViewNamedActorProjectionTest {
    @Test
    public void namedActorUsesPublicNameAndLegacyActorUsesFallback() {
        TraderSnapshot named = new TraderSnapshot(
                "RETAIL_INVESTOR", "散戶", 1000, 0, 0, 0,
                1000, 0, "", "actor.kevin", "Kevin");
        TraderSnapshot legacy = new TraderSnapshot(
                "RETAIL_INVESTOR", "散戶", 1000, 0, 0, 0,
                1000, 0, "");

        assertEquals("Kevin", MainView.participantDisplayName(named));
        assertEquals("RETAIL_INVESTOR", MainView.participantDisplayName(legacy));
    }
}
