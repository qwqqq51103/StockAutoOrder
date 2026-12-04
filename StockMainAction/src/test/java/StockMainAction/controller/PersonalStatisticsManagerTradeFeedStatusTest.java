package StockMainAction.controller;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.user.UserAccount;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;

public class PersonalStatisticsManagerTradeFeedStatusTest {

    @Test
    public void statusReflectsBoundFeedAndRemainsIncompleteAfterLocalFailure() {
        PersonalStatisticsManager manager = new PersonalStatisticsManager(
                new UserAccount(100_000.0, 0), 100_000.0);
        AtomicBoolean feedMayBeIncomplete = new AtomicBoolean();
        manager.bindTradeFeedStatus(feedMayBeIncomplete::get);

        assertFalse(manager.hasIncompleteTradeStatistics());
        feedMayBeIncomplete.set(true);
        assertTrue(manager.hasIncompleteTradeStatistics());
        feedMayBeIncomplete.set(false);
        assertFalse(manager.hasIncompleteTradeStatistics());

        manager.markTradeStatisticsIncomplete();
        assertTrue(manager.hasIncompleteTradeStatistics());
    }
}
