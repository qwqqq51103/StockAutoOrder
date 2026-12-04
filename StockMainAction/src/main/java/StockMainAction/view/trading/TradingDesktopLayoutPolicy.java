package StockMainAction.view.trading;

import java.util.Objects;

/**
 * Presentation-only layout policy for the player trading desktop.
 *
 * <p>The policy deliberately receives viewport measurements and returns a
 * bounded plan.  It does not inspect market state and cannot change any
 * trading semantics.</p>
 */
public final class TradingDesktopLayoutPolicy {
    public enum Mode {
        FULL,
        COMPACT,
        MINIMUM
    }

    public enum DetailPriority {
        STANDARD,
        INTELLIGENCE,
        TABLE
    }

    public record LayoutPlan(
            Mode mode,
            DetailPriority detailPriority,
            int dividerLocation,
            int tradingHeight,
            int detailHeight,
            int minimumTradingHeight,
            int minimumDetailHeight,
            boolean compactControls) {
        public LayoutPlan {
            mode = Objects.requireNonNull(mode, "mode");
            detailPriority = Objects.requireNonNull(detailPriority, "detailPriority");
            if (dividerLocation < 0 || tradingHeight < 0 || detailHeight < 0) {
                throw new IllegalArgumentException("layout heights must not be negative");
            }
        }
    }

    private static final int SPLIT_DIVIDER_SIZE = 7;
    private static final int FULL_MIN_TRADING_HEIGHT = 420;
    private static final int COMPACT_MIN_TRADING_HEIGHT = 360;
    private static final int MINIMUM_MIN_TRADING_HEIGHT = 330;
    private static final int FULL_MIN_DETAIL_HEIGHT = 285;
    // The compact trading surface must still leave enough realized height for
    // both five-level books and the order-entry controls.  The detail area is
    // scrollable, so this bound is intentionally smaller than the full mode
    // allocation rather than allowing dynamic detail content to steal the
    // trading workspace.
    private static final int COMPACT_MIN_DETAIL_HEIGHT = 230;
    // At the smallest supported desktop viewport, the trading workspace has
    // priority.  Keep the tab strip and a scrollable detail viewport alive,
    // while allowing the lower workspace to contract instead of stealing the
    // height required by the five-level books and order entry.
    private static final int MINIMUM_MIN_DETAIL_HEIGHT = 100;

    private TradingDesktopLayoutPolicy() {
    }

    /**
     * Classifies the usable application viewport, not the monitor resolution.
     * The thresholds are intentionally coarse so a few pixels of OS chrome or
     * font metrics cannot cause rapid mode flapping.
     */
    public static Mode modeFor(int width, int height) {
        if (width <= 1_399 || height <= 800) return Mode.MINIMUM;
        if (width < 1_800 || height < 1_000) return Mode.COMPACT;
        return Mode.FULL;
    }

    public static LayoutPlan planFor(
            int width,
            int height,
            DetailPriority priority,
            Double userDividerRatio) {
        int safeWidth = Math.max(1, width);
        int safeHeight = Math.max(1, height);
        DetailPriority safePriority = priority == null ? DetailPriority.STANDARD : priority;
        Mode mode = modeFor(safeWidth, safeHeight);
        int available = Math.max(0, safeHeight - SPLIT_DIVIDER_SIZE);
        int minimumTrading = minimumTrading(mode);
        int minimumDetail = minimumDetail(mode);

        double defaultDetailRatio = switch (mode) {
            case FULL -> 0.42;
            case COMPACT -> 0.40;
            case MINIMUM -> 0.36;
        };
        if (safePriority == DetailPriority.INTELLIGENCE) {
            defaultDetailRatio += mode == Mode.MINIMUM ? 0.04 : 0.03;
        } else if (safePriority == DetailPriority.TABLE) {
            defaultDetailRatio += 0.01;
        }

        int targetDetail = userDividerRatio != null && Double.isFinite(userDividerRatio)
                ? (int) Math.round(available * (1.0 - clamp(userDividerRatio, 0.35, 0.82)))
                : (int) Math.round(available * defaultDetailRatio);
        int detailHeight = clamp(targetDetail, minimumDetail,
                Math.max(minimumDetail, available - minimumTrading));
        int tradingHeight = Math.max(0, available - detailHeight);

        // At extremely small host sizes the two safe minimums cannot both fit.
        // Preserve the trading surface first, while still returning a bounded
        // detail area that can scroll progressively.
        if (tradingHeight < minimumTrading) {
            tradingHeight = Math.min(available, minimumTrading);
            detailHeight = Math.max(0, available - tradingHeight);
        }
        return new LayoutPlan(mode, safePriority, tradingHeight, tradingHeight,
                detailHeight, minimumTrading, minimumDetail, mode != Mode.FULL);
    }

    public static int splitDividerSize() {
        return SPLIT_DIVIDER_SIZE;
    }

    private static int minimumTrading(Mode mode) {
        return switch (mode) {
            case FULL -> FULL_MIN_TRADING_HEIGHT;
            case COMPACT -> COMPACT_MIN_TRADING_HEIGHT;
            case MINIMUM -> MINIMUM_MIN_TRADING_HEIGHT;
        };
    }

    private static int minimumDetail(Mode mode) {
        return switch (mode) {
            case FULL -> FULL_MIN_DETAIL_HEIGHT;
            case COMPACT -> COMPACT_MIN_DETAIL_HEIGHT;
            case MINIMUM -> MINIMUM_MIN_DETAIL_HEIGHT;
        };
    }

    private static int clamp(int value, int minimum, int maximum) {
        if (maximum < minimum) return Math.max(0, maximum);
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
