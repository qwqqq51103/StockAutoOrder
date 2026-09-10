package StockMainAction.model;

import java.time.Clock;
import org.junit.Test;
import static org.junit.Assert.*;

public class StartupBotStatusTest {
    @Test public void startupSnapshotsResolveLocalAndAdaptiveBotStatuses() {
        try (StockMarketModel model = new StockMarketModel(42L, Clock.systemUTC())) {
            assertRetailStatuses(model);
            model.configureEliteBots(false, 3);
            assertRetailStatuses(model);
        }
    }

    private void assertRetailStatuses(StockMarketModel model) {
        var retail = model.getTraderSnapshots().stream().filter(s -> "散戶".equals(s.role)).toList();
        assertEquals(15, retail.size());
        for (var snapshot : retail) {
            assertNotNull(snapshot.extra);
            assertFalse(snapshot.extra.isBlank());
        }
    }
}
