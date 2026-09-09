package StockMainAction.view.main;

import org.jfree.data.xy.XYSeries;

import javax.swing.SwingUtilities;
import java.util.function.Consumer;
import java.util.function.BooleanSupplier;

/**
 * Testable chart-data lifecycle bridge used by MainView.
 *
 * <p>MainView receives indicator updates from controller/model paths that are not guaranteed
 * to run on the Swing EDT. This helper centralizes the rule: mutate chart series only on EDT,
 * flush only when a valid sample was written, and never partially write invalid triples.</p>
 */
public final class MainViewChartLifecycle {
    private MainViewChartLifecycle() {
    }

    public static void updateIndicatorTripleOnEdt(
            int timeStep,
            double first,
            double second,
            double third,
            XYSeries firstSeries,
            XYSeries secondSeries,
            XYSeries thirdSeries,
            int maxPoints,
            Runnable flush,
            Consumer<Exception> failureHandler) {
        updateIndicatorTripleOnEdt(timeStep, first, second, third,
                firstSeries, secondSeries, thirdSeries, maxPoints, flush, failureHandler, () -> true);
    }

    public static void updateIndicatorTripleOnEdt(
            int timeStep, double first, double second, double third,
            XYSeries firstSeries, XYSeries secondSeries, XYSeries thirdSeries,
            int maxPoints, Runnable flush, Consumer<Exception> failureHandler,
            BooleanSupplier active) {
        if (!active.getAsBoolean()) return;
        Runnable update = () -> {
            // Recheck on EDT: the window may have closed while this task was queued.
            if (!active.getAsBoolean()) return;
            try {
                boolean changed = TechnicalIndicatorSeriesUpdater.updateTriple(
                        timeStep,
                        first,
                        second,
                        third,
                        firstSeries,
                        secondSeries,
                        thirdSeries,
                        maxPoints);
                if (changed && flush != null) {
                    flush.run();
                }
            } catch (Exception ex) {
                if (failureHandler != null) {
                    failureHandler.accept(ex);
                }
            }
        };
        if (SwingUtilities.isEventDispatchThread()) {
            update.run();
        } else {
            SwingUtilities.invokeLater(update);
        }
    }
}
