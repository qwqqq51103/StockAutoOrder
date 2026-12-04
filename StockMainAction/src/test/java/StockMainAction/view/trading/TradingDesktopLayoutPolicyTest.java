package StockMainAction.view.trading;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Dimension;
import org.junit.Test;

public class TradingDesktopLayoutPolicyTest {
    @Test
    public void supportedViewportMatrixUsesStableModes() {
        assertEquals(TradingDesktopLayoutPolicy.Mode.FULL,
                TradingDesktopLayoutPolicy.modeFor(2560, 1440));
        assertEquals(TradingDesktopLayoutPolicy.Mode.FULL,
                TradingDesktopLayoutPolicy.modeFor(1920, 1080));
        assertEquals(TradingDesktopLayoutPolicy.Mode.COMPACT,
                TradingDesktopLayoutPolicy.modeFor(1600, 900));
        assertEquals(TradingDesktopLayoutPolicy.Mode.COMPACT,
                TradingDesktopLayoutPolicy.modeFor(1440, 900));
        assertEquals(TradingDesktopLayoutPolicy.Mode.MINIMUM,
                TradingDesktopLayoutPolicy.modeFor(1366, 768));
    }

    @Test
    public void plansKeepTradingAndDetailWithinBoundedRanges() {
        Dimension[] sizes = {
            new Dimension(2560, 1440),
            new Dimension(1920, 1080),
            new Dimension(1600, 900),
            new Dimension(1440, 900),
            new Dimension(1366, 768)
        };
        for (Dimension size : sizes) {
            TradingDesktopLayoutPolicy.LayoutPlan plan = TradingDesktopLayoutPolicy.planFor(
                    size.width, size.height, TradingDesktopLayoutPolicy.DetailPriority.INTELLIGENCE,
                    null);
            assertTrue(size + ": trading height must be positive", plan.tradingHeight() > 0);
            assertTrue(size + ": detail height must be positive", plan.detailHeight() > 0);
            assertTrue(size + ": divider must fit viewport",
                    plan.dividerLocation() < size.height);
            assertEquals(plan.tradingHeight(), plan.dividerLocation());
        }
    }

    @Test
    public void userDividerIsPreservedOnlyInsideSafeBounds() {
        TradingDesktopLayoutPolicy.LayoutPlan plan = TradingDesktopLayoutPolicy.planFor(
                1440, 900, TradingDesktopLayoutPolicy.DetailPriority.STANDARD, 0.75);
        TradingDesktopLayoutPolicy.LayoutPlan clamped = TradingDesktopLayoutPolicy.planFor(
                1366, 768, TradingDesktopLayoutPolicy.DetailPriority.STANDARD, 0.98);
        assertTrue(plan.detailHeight() > 0);
        assertTrue(clamped.detailHeight() >= 0);
        assertTrue(clamped.tradingHeight() >= 0);
        assertTrue(clamped.detailHeight() >= clamped.minimumDetailHeight()
                || clamped.tradingHeight() <= clamped.minimumTradingHeight());
    }
}
