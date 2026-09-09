package StockMainAction.view.main;

import org.junit.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;

public class PendingChartUpdateQueueTest {
    @Test
    public void closeDiscardsSamplesAndRejectsLaterUpdates() {
        PendingChartUpdateQueue<Integer> queue = new PendingChartUpdateQueue<>(1);
        queue.enqueue(1, null);
        queue.close();
        queue.enqueue(2, () -> { throw new AssertionError("closed queue must not flush"); });
        assertEquals(List.of(), queue.drain());
        assertEquals(0, queue.size());
    }

    @Test
    public void closeWhileProducerWaitsForBackpressureDoesNotRepopulateQueue() throws Exception {
        PendingChartUpdateQueue<Integer> queue = new PendingChartUpdateQueue<>(1);
        queue.enqueue(1, null);
        java.util.concurrent.CountDownLatch flushing = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicReference<Throwable> failure = new java.util.concurrent.atomic.AtomicReference<>();
        Thread producer = new Thread(() -> {
            try {
                queue.enqueue(2, () -> {
                    flushing.countDown();
                    try {
                        if (!release.await(2, java.util.concurrent.TimeUnit.SECONDS)) {
                            throw new AssertionError("producer was not released");
                        }
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        throw new AssertionError(ex);
                    }
                });
            } catch (Throwable ex) {
                failure.set(ex);
            }
        });
        producer.start();
        try {
            org.junit.Assert.assertTrue(flushing.await(2, java.util.concurrent.TimeUnit.SECONDS));
            queue.close();
        } finally {
            release.countDown();
            producer.join(2_000);
        }
        org.junit.Assert.assertFalse(producer.isAlive());
        org.junit.Assert.assertNull(failure.get());
        assertEquals(0, queue.size());
    }

    @Test
    public void enqueueAndDrainPreservesOrderAndClearsQueue() {
        PendingChartUpdateQueue<String> queue = new PendingChartUpdateQueue<>(10);

        queue.enqueue("a", null);
        queue.enqueue("b", null);

        assertEquals(2, queue.size());
        assertEquals(List.of("a", "b"), queue.drain());
        assertEquals(0, queue.size());
    }

    @Test
    public void enqueueInvokesBackpressureFlushWhenFull() {
        PendingChartUpdateQueue<String> queue = new PendingChartUpdateQueue<>(1);
        AtomicInteger flushCount = new AtomicInteger();

        queue.enqueue("a", null);
        queue.enqueue("b", () -> {
            flushCount.incrementAndGet();
            queue.drain();
        });

        assertEquals(1, flushCount.get());
        assertEquals(List.of("b"), queue.drain());
    }

    @Test
    public void clearEmptiesQueue() {
        PendingChartUpdateQueue<Integer> queue = new PendingChartUpdateQueue<>(2);
        queue.enqueue(1, null);

        queue.clear();

        assertEquals(0, queue.size());
    }
}
