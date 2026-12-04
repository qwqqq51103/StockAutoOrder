package StockMainAction.devtools.uiqa;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;

/** Bounded EDT bridge that avoids blocking the event queue with invokeAndWait. */
final class SwingUiEdt {
    private static final long TIMEOUT_SECONDS = 30L;

    private SwingUiEdt() {
    }

    @FunctionalInterface
    interface Task {
        void run() throws Exception;
    }

    static void runAndWait(Task task) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) {
            task.run();
            return;
        }
        CountDownLatch completed = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        SwingUtilities.invokeLater(() -> {
            try {
                task.run();
            } catch (Throwable ex) {
                failure.set(ex);
            } finally {
                completed.countDown();
            }
        });
        if (!completed.await(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting for Swing EDT");
        }
        Throwable error = failure.get();
        if (error instanceof Exception exception) {
            throw exception;
        }
        if (error != null) {
            throw new Error(error);
        }
    }
}
