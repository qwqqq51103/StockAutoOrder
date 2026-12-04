package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.game.news.DeliveredNews;
import StockMainAction.model.game.news.NewsDeliveryPlan;
import StockMainAction.model.game.news.NewsItem;
import StockMainAction.model.game.news.NewsRecipientId;
import java.util.List;
import org.junit.Test;

public class StatefulNewsDeliveryRuntimeTest {
    @Test
    public void deliversByTickAndRecipientWithoutUsingGlobalSequenceCursor() {
        NewsRecipientId player = new NewsRecipientId("player");
        NewsRecipientId blackShark = new NewsRecipientId("actor.black_shark");
        StatefulNewsDeliveryRuntime runtime = new StatefulNewsDeliveryRuntime(List.of(
                plan(player, "tick-zero", 0, 10),
                plan(player, "player-late-sequence", 4, 9),
                plan(player, "player-early-sequence", 4, 2),
                plan(player, "player-next-tick-low-sequence", 5, 1),
                plan(blackShark, "actor-before-player", 3, 7)));

        assertEquals(List.of(), runtime.deliveredTo(player));
        runtime.advanceTo(0);
        assertEquals(List.of("tick-zero"), ids(runtime.deliveredTo(player)));
        runtime.advanceTo(3);
        assertEquals(List.of("tick-zero"), ids(runtime.deliveredTo(player)));
        assertEquals(List.of("actor-before-player"), ids(runtime.deliveredTo(blackShark)));

        runtime.advanceTo(4);
        assertEquals(List.of("tick-zero", "player-early-sequence", "player-late-sequence"),
                ids(runtime.deliveredTo(player)));
        runtime.advanceTo(5);
        assertEquals(List.of("tick-zero", "player-early-sequence", "player-late-sequence",
                        "player-next-tick-low-sequence"),
                ids(runtime.deliveredTo(player)));

        List<DeliveredNews> delivered = runtime.deliveredTo(player);
        runtime.advanceTo(5);
        assertEquals(delivered, runtime.deliveredTo(player));
        try {
            delivered.clear();
            fail("delivered projection must be immutable");
        } catch (UnsupportedOperationException expected) {
            // Expected: callers cannot mutate the runtime's projection.
        }
    }

    @Test
    public void rejectsTimeReversalAndDuplicateOrderingKeys() {
        NewsRecipientId player = new NewsRecipientId("player");
        StatefulNewsDeliveryRuntime runtime = new StatefulNewsDeliveryRuntime(
                List.of(plan(player, "one", 2, 1)));
        runtime.advanceTo(3);
        expectFailure(() -> runtime.advanceTo(2));

        try {
            new StatefulNewsDeliveryRuntime(List.of(
                    plan(player, "one", 2, 1), plan(player, "two", 2, 1)));
            fail("duplicate recipient delivery ordering key must be rejected");
        } catch (IllegalArgumentException expected) {
            // Expected from the canonical delivery contract validation.
        }
    }

    @Test
    public void enqueueIsIdempotentOnlyForTheSameCompletePlan() {
        NewsRecipientId player = new NewsRecipientId("player");
        StatefulNewsDeliveryRuntime runtime = new StatefulNewsDeliveryRuntime(List.of());
        NewsDeliveryPlan accepted = plan(player, "same-key", 1, 1);
        NewsDeliveryPlan conflict = new NewsDeliveryPlan(player,
                new NewsItem("same-key", "different-source", "different claim",
                        NewsItem.StatementType.REPORT, 0),
                1, 1);
        NewsDeliveryPlan authoredTickConflict = new NewsDeliveryPlan(player,
                new NewsItem("same-key", "test-source", "test claim same-key",
                        NewsItem.StatementType.REPORT, 1),
                1, 1);

        assertTrue(runtime.enqueue(accepted, 0));
        assertFalse(runtime.enqueue(accepted, 0));
        expectFailure(() -> runtime.enqueue(conflict, 0));
        expectFailure(() -> runtime.enqueue(authoredTickConflict, 0));
        assertEquals(-1, runtime.lastAdvancedTick());
        assertEquals(List.of(), runtime.deliveredTo(player));

        runtime.advanceTo(0);
        assertEquals(List.of(), ids(runtime.deliveredTo(player)));
        assertFalse(runtime.enqueue(accepted, 0));
        expectFailure(() -> runtime.enqueue(conflict, 0));
        expectFailure(() -> runtime.enqueue(authoredTickConflict, 0));
        runtime.advanceTo(1);
        assertEquals(List.of("same-key"), ids(runtime.deliveredTo(player)));
        assertFalse(runtime.enqueue(accepted, 1));
        assertEquals(List.of("same-key"), ids(runtime.deliveredTo(player)));
    }

    @Test
    public void dynamicEnqueueCannotBackfillPastSchedulerTicks() {
        NewsRecipientId player = new NewsRecipientId("player");
        StatefulNewsDeliveryRuntime runtime = new StatefulNewsDeliveryRuntime(List.of());
        runtime.advanceTo(10);

        expectFailure(() -> runtime.enqueue(plan(player, "closed-scheduler", 11, 1), 10));
        expectFailure(() -> runtime.enqueue(plan(player, "late", 11, 1), 15));
        expectFailure(() -> runtime.enqueue(plan(player, "negative", 16, 2), -1));
        assertEquals(10, runtime.lastAdvancedTick());
        assertEquals(List.of(), runtime.deliveredTo(player));

        assertTrue(runtime.enqueue(plan(player, "accepted-after-rejections", 11, 3), 11));
        runtime.advanceTo(11);
        assertEquals(List.of("accepted-after-rejections"), ids(runtime.deliveredTo(player)));
    }

    @Test
    public void oneOpenSchedulerTickMustBeClosedBeforeEnqueueOrAdvanceCanMoveOn() {
        NewsRecipientId player = new NewsRecipientId("player");
        StatefulNewsDeliveryRuntime runtime = new StatefulNewsDeliveryRuntime(List.of());
        runtime.advanceTo(2);

        assertTrue(runtime.enqueue(plan(player, "scheduled-five", 5, 1), 3));
        assertTrue(runtime.enqueue(plan(player, "scheduled-six", 6, 2), 3));
        expectFailure(() -> runtime.enqueue(
                plan(player, "scheduler-before-delivery", 2, 3), 3));
        runtime.advanceTo(2);
        assertEquals(2, runtime.lastAdvancedTick());
        assertEquals(List.of(), runtime.deliveredTo(player));
        expectFailure(() -> runtime.enqueue(plan(player, "other-open-tick", 6, 4), 4));
        expectFailure(() -> runtime.advanceTo(4));
        assertEquals(2, runtime.lastAdvancedTick());

        runtime.advanceTo(3);
        expectFailure(() -> runtime.enqueue(plan(player, "closed-tick", 3, 5), 3));
        assertTrue(runtime.enqueue(plan(player, "next-tick", 4, 6), 4));
        runtime.advanceTo(4);

        assertEquals(List.of("next-tick"), ids(runtime.deliveredTo(player)));
        runtime.advanceTo(4);
        assertEquals(List.of("next-tick"), ids(runtime.deliveredTo(player)));
    }

    @Test
    public void sameNewsIdWithDifferentOrderingKeysRemainsDistinctTransport() {
        NewsRecipientId player = new NewsRecipientId("player");
        StatefulNewsDeliveryRuntime runtime = new StatefulNewsDeliveryRuntime(List.of());
        NewsDeliveryPlan first = plan(player, "same-news", 1, 1);
        NewsDeliveryPlan second = plan(player, "same-news", 2, 2);

        assertTrue(runtime.enqueue(first, 0));
        assertTrue(runtime.enqueue(second, 0));
        runtime.advanceTo(0);
        runtime.advanceTo(2);

        assertEquals(List.of("same-news", "same-news"), ids(runtime.deliveredTo(player)));
    }

    private static NewsDeliveryPlan plan(
            NewsRecipientId recipient, String newsId, long tick, long sequence) {
        NewsItem news = new NewsItem(newsId, "test-source", "test claim " + newsId,
                NewsItem.StatementType.REPORT, 0);
        return new NewsDeliveryPlan(recipient, news, tick, sequence);
    }

    private static List<String> ids(List<DeliveredNews> messages) {
        return messages.stream().map(DeliveredNews::newsId).toList();
    }

    private static void expectFailure(Runnable operation) {
        try {
            operation.run();
            fail("operation must fail closed");
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }
}
