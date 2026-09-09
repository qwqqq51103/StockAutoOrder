package StockMainAction.view.swing;

import static org.junit.Assert.assertEquals;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.SwingUtilities;
import org.junit.Test;

public class UiUpdateCoordinatorTest {
    @Test
    public void closeDuringBatchCancelsRemainingWork() throws Exception {
        UiUpdateCoordinator coordinator = new UiUpdateCoordinator(1_000);
        AtomicInteger executions = new AtomicInteger();
        try {
            SwingUtilities.invokeAndWait(() -> {
                coordinator.submit("close", coordinator::close);
                coordinator.submit("price", executions::incrementAndGet);
                coordinator.flush();
            });
            assertEquals(0, executions.get());
        } finally {
            coordinator.close();
        }
    }

    @Test
    public void continuousInputStillFlushesOnEdt() throws Exception {
        UiUpdateCoordinator coordinator = new UiUpdateCoordinator(80);
        java.util.concurrent.CountDownLatch updated = new java.util.concurrent.CountDownLatch(1);
        javax.swing.Timer producer = new javax.swing.Timer(5,
                event -> coordinator.submit("price", () -> {
                    org.junit.Assert.assertTrue(SwingUtilities.isEventDispatchThread());
                    updated.countDown();
                }));
        try {
            SwingUtilities.invokeAndWait(producer::start);
            org.junit.Assert.assertTrue("UI updates were starved by continuous input",
                    updated.await(2, java.util.concurrent.TimeUnit.SECONDS));
        } finally {
            SwingUtilities.invokeAndWait(() -> {
                producer.stop();
                coordinator.close();
            });
        }
    }

    @Test
    public void keepsOnlyLatestUpdatePerKeyAndFlushesOnEdt() throws Exception {
        UiUpdateCoordinator coordinator = new UiUpdateCoordinator(1_000);
        AtomicInteger value = new AtomicInteger();
        AtomicInteger executions = new AtomicInteger();
        coordinator.submit("price", () -> { value.set(1); executions.incrementAndGet(); });
        coordinator.submit("price", () -> { value.set(2); executions.incrementAndGet(); });
        SwingUtilities.invokeAndWait(coordinator::flush);
        assertEquals(2, value.get());
        assertEquals(1, executions.get());
        assertEquals(0, coordinator.pendingCount());
        coordinator.close();
    }

    @Test
    public void closeDropsPendingWork() throws Exception {
        UiUpdateCoordinator coordinator = new UiUpdateCoordinator(1_000);
        AtomicInteger executions = new AtomicInteger();
        coordinator.submit("state", executions::incrementAndGet);
        coordinator.close();
        SwingUtilities.invokeAndWait(coordinator::flush);
        assertEquals(0, executions.get());
    }

    @Test
    public void highFrequencySubmissionRemainsBoundedAndUsesLatestValues() throws Exception {
        UiUpdateCoordinator coordinator = new UiUpdateCoordinator(1_000);
        AtomicInteger latest = new AtomicInteger();
        AtomicInteger executions = new AtomicInteger();
        for (int index = 0; index < 100_000; index++) {
            int value = index;
            coordinator.submit("price", () -> { latest.set(value); executions.incrementAndGet(); });
            coordinator.submit("volume", () -> executions.incrementAndGet());
        }
        assertEquals(2, coordinator.pendingCount());
        SwingUtilities.invokeAndWait(coordinator::flush);
        assertEquals(99_999, latest.get());
        assertEquals(2, executions.get());
        coordinator.close();
    }
}
