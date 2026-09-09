package StockMainAction.view.main;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import org.jfree.chart.JFreeChart;

/** Owns chart invalidation for one window. */
public final class ChartUpdateCoordinator implements AutoCloseable {
    private final Set<JFreeChart> charts = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Timer timer;
    private final AtomicBoolean dispatchPending = new AtomicBoolean();
    private boolean dirty;
    private volatile boolean closed;

    public ChartUpdateCoordinator(int delayMillis) {
        timer = new Timer(delayMillis, event -> flush());
        timer.setRepeats(false);
    }

    public void register(JFreeChart chart) {
        synchronized (charts) {
            if (chart != null && !closed) charts.add(chart);
        }
    }

    public void unregister(JFreeChart chart) {
        synchronized (charts) {
            charts.remove(chart);
        }
    }

    public void requestFlush() {
        if (closed) return;
        if (SwingUtilities.isEventDispatchThread()) {
            armTimer();
        } else if (dispatchPending.compareAndSet(false, true)) {
            SwingUtilities.invokeLater(() -> {
                dispatchPending.set(false);
                armTimer();
            });
        }
    }

    private void armTimer() {
        if (closed || registeredChartCount() == 0) return;
        dirty = true;
        // Throttle from the first request; continuous input must not postpone painting.
        if (!timer.isRunning()) timer.start();
    }

    public void setDelay(int delayMillis) {
        runOnEdt(() -> {
            timer.setInitialDelay(delayMillis);
            timer.setDelay(delayMillis);
        });
    }

    public int registeredChartCount() {
        synchronized (charts) {
            return charts.size();
        }
    }

    private void flush() {
        if (!dirty || closed) return;
        dirty = false;
        JFreeChart[] snapshot;
        synchronized (charts) {
            snapshot = charts.toArray(new JFreeChart[0]);
        }
        for (JFreeChart chart : snapshot) {
            synchronized (charts) {
                if (closed) return;
                if (!charts.contains(chart)) continue;
            }
            // Listeners may unregister another chart or close this coordinator.
            // Never hold the registry lock while invoking application callbacks.
            chart.fireChartChanged();
        }
    }

    @Override
    public void close() {
        synchronized (charts) {
            closed = true;
            charts.clear();
        }
        runOnEdt(() -> {
            dirty = false;
            timer.stop();
        });
    }

    private static void runOnEdt(Runnable task) {
        if (SwingUtilities.isEventDispatchThread()) task.run();
        else SwingUtilities.invokeLater(task);
    }
}
