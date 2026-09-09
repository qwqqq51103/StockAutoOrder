package StockMainAction.model.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.user.UserAccount;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;

public class PersonalStatisticsConcurrencyTest {

    @Test
    public void concurrentTradeWritesAndUiReadsDoNotThrowConcurrentModification() throws Exception {
        PersonalStatistics stats = new PersonalStatistics(new UserAccount(1_000_000, 1_000), null, 1_000_000);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        executor.submit(() -> {
            await(start, failure);
            for (int i = 0; i < 2_000 && failure.get() == null; i++) {
                stats.addTradeRecord("買入", 1, 10.0 + (i % 5));
                stats.addTradeRecord("賣出", 1, 10.5 + (i % 5));
            }
        });

        executor.submit(() -> {
            await(start, failure);
            for (int i = 0; i < 2_000 && failure.get() == null; i++) {
                try {
                    stats.getPayoffRatio();
                    stats.getAverageHoldingMinutes();
                    stats.getTradesByPeriod(PersonalStatistics.StatsPeriod.ALL_TIME);
                    stats.getTradeHistory();
                } catch (Throwable t) {
                    failure.compareAndSet(null, t);
                }
            }
        });

        start.countDown();
        executor.shutdown();
        assertTrue("Concurrent stats test timed out", executor.awaitTermination(10, TimeUnit.SECONDS));
        assertNull(failure.get());
    }

    @Test
    public void payoffAndHoldingDurationAreMaintainedIncrementallyAndReset() {
        MutableClock clock = new MutableClock();
        PersonalStatistics stats = new PersonalStatistics(
                new UserAccount(10_000, 0), null, 10_000, clock);

        stats.addTradeRecord("買入", 1, 10.0);
        clock.advanceMillis(60 * 60_000L);
        stats.addTradeRecord("賣出", 1, 20.0);
        clock.advanceMillis(60 * 60_000L);
        stats.addTradeRecord("買入", 1, 10.0);
        clock.advanceMillis(60 * 60_000L);
        stats.addTradeRecord("賣出", 1, 5.0);

        assertEquals(2.0, stats.getPayoffRatio(), 0.0001);
        assertEquals(60.0, stats.getAverageHoldingMinutes(), 0.0001);

        stats.reset();
        assertEquals(0.0, stats.getPayoffRatio(), 0.0001);
        assertEquals(0.0, stats.getAverageHoldingMinutes(), 0.0001);
    }

    @Test
    public void recentTradeViewIsBoundedNewestFirstWithoutTruncatingExportHistory() {
        MutableClock clock = new MutableClock();
        PersonalStatistics stats = new PersonalStatistics(
                new UserAccount(10_000, 0), null, 10_000, clock);

        for (int i = 1; i <= 600; i++) {
            stats.addTradeRecord("買入", 1, i);
            clock.advanceMillis(1_000L);
        }

        List<PersonalStatistics.TradeRecord> recent
                = stats.getRecentTradesByPeriod(PersonalStatistics.StatsPeriod.ALL_TIME, 500);
        assertEquals(500, recent.size());
        assertEquals(600.0, recent.get(0).getPrice(), 0.0001);
        assertEquals(101.0, recent.get(499).getPrice(), 0.0001);
        assertEquals(600, stats.getTradeHistory().size());
    }

    private static void await(CountDownLatch latch, AtomicReference<Throwable> failure) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            failure.compareAndSet(null, e);
        }
    }

    private static final class MutableClock extends Clock {
        private long millis;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis);
        }

        @Override
        public long millis() {
            return millis;
        }

        private void advanceMillis(long amount) {
            millis += amount;
        }
    }
}
