package StockMainAction.persistence.session;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.game.CareerCloseStatus;
import StockMainAction.model.game.CareerCloseSummary;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import static org.junit.Assert.*;

public class GameSessionRuntimeCareerDailyCloseSummaryHistoryTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void trustedCloseAppendsOnceAndCrossChecksBeforeAdvance() throws Exception {
        try (GameSessionRuntime root = GameSessionRuntime.createCareer(1_430L, CLOCK)) {
            root.stopAutoPriceFluctuation();
            SessionGeneration generation = root.currentGeneration();
            CareerDailyCloseSummaryHistoryOwner.Snapshot initial =
                    root.captureCareerDailyCloseSummaryHistoryOwnerSnapshot(generation);
            assertEquals(0L, initial.lastAssignedSequence());
            assertEquals(0L, initial.confirmedHighWater());

            forceClosePending(root, 1, 1200, 7L, 1200);
            var close = root.closeCareerTradingDay(generation, 1);
            assertEquals(CareerCloseStatus.COMPLETED, close.status());
            assertEquals(close, root.closeCareerTradingDay(generation, 1));

            CareerDailyCloseSummaryHistoryOwner.Snapshot afterClose =
                    root.captureCareerDailyCloseSummaryHistoryOwnerSnapshot(generation);
            assertEquals(1, afterClose.entries().size());
            assertEquals(1L, afterClose.confirmedHighWater());
            assertEquals(close.summary(), afterClose.entries().get(0).summary());

            root.advanceCareerDay(generation, 1);
            CareerDailyCloseSummaryHistoryOwner.Snapshot nextDay =
                    root.captureCareerDailyCloseSummaryHistoryOwnerSnapshot(generation);
            assertEquals(1, nextDay.entries().size());
            assertEquals(2, root.getCareerTradingDaySnapshot(generation).day());
        }
    }

    @Test
    public void safeRetryConsumesSequenceAndInDoubtHistoryCannotBeCaptured() {
        CareerId careerId = CareerId.newCareer();
        var origin = new CareerDailyCloseSummaryHistoryOwner.Stamp(careerId, 1L, 1,
                CareerTradingPhase.PRE_MARKET, 0, 0L, 0);
        var owner = new CareerDailyCloseSummaryHistoryOwner(careerId, 1L, origin);
        var before = new CareerDailyCloseSummaryHistoryOwner.Stamp(careerId, 1L, 1,
                CareerTradingPhase.CLOSE_PENDING, 1_200, 5L, 1_200);

        var first = owner.reserve(1, before);
        owner.releaseForRetry(first);
        var second = owner.reserve(1, before);
        var after = new CareerDailyCloseSummaryHistoryOwner.Stamp(careerId, 1L, 1,
                CareerTradingPhase.AFTER_MARKET, 1_200, 6L, 1_200);
        owner.confirm(second, after, new CareerCloseSummary(1, 10.0, false));

        var snapshot = owner.snapshot();
        assertEquals(2L, snapshot.lastAssignedSequence());
        assertEquals(2L, snapshot.confirmedHighWater());
        assertEquals(2L, snapshot.entries().get(0).producerSequence());
        try {
            snapshot.entries().clear();
            fail("snapshot entries must be immutable");
        } catch (UnsupportedOperationException expected) {
            // Immutable confirmed prefix.
        }

        owner.latchInDoubt();
        try {
            owner.snapshot();
            fail("in-doubt owner must not be captured");
        } catch (IllegalStateException expected) {
            // Fail closed.
        }
    }

    @Test
    public void trustedInDoubtDuplicateReturnsModelResultWithoutRepeatingActivity()
            throws Exception {
        try (GameSessionRuntime root = GameSessionRuntime.createCareer(1_431L, CLOCK)) {
            root.stopAutoPriceFluctuation();
            SessionGeneration generation = root.currentGeneration();
            StockMarketModel model = modelForTest(root);
            forceClosePending(root, 1, 1_200, 7L, 1_200);

            var completed = root.closeCareerTradingDay(generation, 1);
            assertEquals(CareerCloseStatus.COMPLETED, completed.status());
            Field orderBookField = StockMarketModel.class.getDeclaredField("orderBook");
            orderBookField.setAccessible(true);
            OrderBook orderBook = (OrderBook) orderBookField.get(model);
            Object activityBefore = orderBook.publicMarketActivityFrame();

            setField(model, "careerCloseResult", null);
            var failed = root.closeCareerTradingDay(generation, 1);
            assertEquals(CareerCloseStatus.IN_DOUBT, failed.status());
            var frozen = root.getCareerTradingDaySnapshot(generation);
            assertTrue(frozen.tradingFrozen());
            assertFalse(frozen.freezeReason().isBlank());
            assertEquals(activityBefore, orderBook.publicMarketActivityFrame());

            assertSame(failed, root.closeCareerTradingDay(generation, 1));
            assertEquals(activityBefore, orderBook.publicMarketActivityFrame());
        }
    }

    private static void forceClosePending(GameSessionRuntime root, int day, int ticks,
            long phaseEpoch, int simulationTick) throws Exception {
        StockMarketModel model = modelForTest(root);
        setField(model, "careerDayNumber", day);
        setField(model, "careerTradingPhase", CareerTradingPhase.CLOSE_PENDING);
        setField(model, "careerTradingTicksCompleted", ticks);
        setField(model, "careerPhaseEpoch", phaseEpoch);
        setField(model, "timeStep", simulationTick);
        setField(model, "careerCloseResult", null);
    }

    private static StockMarketModel modelForTest(GameSessionRuntime root) throws Exception {
        Field currentField = GameSessionRuntime.class.getDeclaredField("current");
        currentField.setAccessible(true);
        Object slot = ((AtomicReference<?>) currentField.get(root)).get();
        Field modelField = slot.getClass().getDeclaredField("model");
        modelField.setAccessible(true);
        return (StockMarketModel) modelField.get(slot);
    }

    private static void setField(Object target, String name, Object value) {
        try {
            Field field = StockMarketModel.class.getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
    }
}
