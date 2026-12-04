package StockMainAction.view.ui;

import javax.swing.SwingUtilities;

/** EDT boundary helper used by UI lifecycle entry points. */
public final class UiThread {
    private UiThread() {
    }

    public static void runOnEdt(Runnable task) {
        if (SwingUtilities.isEventDispatchThread()) task.run();
        else SwingUtilities.invokeLater(task);
    }
}
