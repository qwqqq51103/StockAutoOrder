package StockMainAction.view.main;

import org.jfree.data.xy.XYSeries;

/**
 * Small, testable helper for event-driven technical indicator chart series.
 * The model owns indicator calculation; views only append validated samples.
 */
public final class TechnicalIndicatorSeriesUpdater {
    private TechnicalIndicatorSeriesUpdater() { }

    public static boolean updateTriple(
            int timeStep,
            double first,
            double second,
            double third,
            XYSeries firstSeries,
            XYSeries secondSeries,
            XYSeries thirdSeries,
            int maxPoints) {
        if (!Double.isFinite(first) || !Double.isFinite(second) || !Double.isFinite(third)) {
            return false;
        }
        if (firstSeries == null || secondSeries == null || thirdSeries == null) {
            return false;
        }
        addOrUpdate(firstSeries, timeStep, first, maxPoints);
        addOrUpdate(secondSeries, timeStep, second, maxPoints);
        addOrUpdate(thirdSeries, timeStep, third, maxPoints);
        return true;
    }

    private static void addOrUpdate(XYSeries series, int timeStep, double value, int maxPoints) {
        int safeLimit = Math.max(1, maxPoints);
        if (series.getMaximumItemCount() != safeLimit) {
            series.setMaximumItemCount(safeLimit);
        }

        int itemCount = series.getItemCount();
        int existingIndex = -1;
        if (itemCount > 0 && series.getX(itemCount - 1).intValue() == timeStep) {
            existingIndex = itemCount - 1;
        } else if (itemCount > 0) {
            // XYSeries 在自動排序模式下以 binary search 尋找，避免每個 tick 線性掃描。
            existingIndex = series.indexOf(timeStep);
        }
        if (existingIndex >= 0) {
            series.updateByIndex(existingIndex, value);
        } else {
            series.add(timeStep, value);
        }
    }
}
