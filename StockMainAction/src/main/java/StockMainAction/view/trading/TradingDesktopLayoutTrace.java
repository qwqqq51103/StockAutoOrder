package StockMainAction.view.trading;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Bounded, opt-in, observational trace for native trading-desktop layout work.
 *
 * <p>This class deliberately has no Swing mutation capability.  It only stores
 * immutable samples supplied by the existing UI lifecycle and writes a plain
 * UTF-8 report when explicitly requested by a developer.</p>
 */
public final class TradingDesktopLayoutTrace {
    public static final String ENABLE_PROPERTY = "stockgame.ui.layoutTrace";
    public static final int DEFAULT_CAPACITY = 512;
    public static final int ENABLED_CAPACITY = 2048;

    /** Returns the current JVM property value used by every production trace owner. */
    public static boolean propertyEnabled() {
        return Boolean.getBoolean(ENABLE_PROPERTY);
    }

    public enum EventType {
        INITIAL_REALIZATION,
        INITIAL_RESPONSIVE_LAYOUT,
        WINDOW_RESIZE,
        RESPONSIVE_MODE_CHANGE,
        USER_DIVIDER_PRESS,
        USER_DIVIDER_DRAG,
        USER_DIVIDER_RELEASE,
        TAB_SWITCH,
        TICK_REFRESH_BEFORE,
        TICK_REFRESH_AFTER,
        MARKET_INTELLIGENCE_RENDER_BEFORE,
        MARKET_INTELLIGENCE_RENDER_AFTER,
        ACTIVITY_COUNT_CHANGED,
        RECENT_CHANGES_COUNT_CHANGED,
        VIEWPORT_CHANGED,
        VIEW_POSITION_CHANGED,
        SCROLLBAR_VALUE_CHANGED,
        SCROLLBAR_MODEL_CHANGED,
        SCROLLBAR_ADJUSTING_STARTED,
        SCROLLBAR_ADJUSTING_ENDED,
        SCROLLBAR_REACHED_TOP,
        REFRESH_SCROLL_ANCHOR_CAPTURED,
        REFRESH_SCROLL_ANCHOR_RESTORE_REQUESTED,
        REFRESH_SCROLL_ANCHOR_RESTORED,
        REFRESH_SCROLL_ANCHOR_SKIPPED_USER_NAVIGATION,
        REFRESH_SCROLL_ANCHOR_CLAMPED,
        REFRESH_SCROLL_ANCHOR_STALE_SKIPPED,
        FOCUS_OWNER_CHANGED,
        COMPONENT_RESIZED
    }

    public enum Phase {
        BEFORE,
        AFTER,
        OBSERVATION
    }

    /** Public-information-only correlation values. */
    public record ContentSnapshot(
            long sourceTick,
            int activeL1Signals,
            int recentL1Transitions,
            int activeL2Activities,
            int recentL2Transitions,
            int visiblePrimaryActivities,
            int visibleRecentChanges,
            boolean warmingUp,
            boolean conflict) {

        public ContentSnapshot {
            if (sourceTick < 0) throw new IllegalArgumentException("sourceTick must not be negative");
            if (activeL1Signals < 0 || recentL1Transitions < 0
                    || activeL2Activities < 0 || recentL2Transitions < 0
                    || visiblePrimaryActivities < 0 || visibleRecentChanges < 0) {
                throw new IllegalArgumentException("content counts must not be negative");
            }
        }

        public static ContentSnapshot empty() {
            return new ContentSnapshot(0, 0, 0, 0, 0, 0, 0, false, false);
        }
    }

    /**
     * Targeted geometry values requested by the Phase 3B.3.3 trace contract.
     * Every mutable AWT value is copied at construction time.
     */
    public record GeometrySnapshot(
            Rectangle rootBounds,
            Rectangle bodySplitBounds,
            int bodyDividerLocation,
            Rectangle mainSplitBounds,
            int mainDividerLocation,
            Rectangle tradingWorkspaceBounds,
            Rectangle detailWorkspaceBounds,
            Rectangle detailTabStripBounds,
            Rectangle selectedContentViewportBounds,
            Rectangle marketIntelligenceBounds,
            Rectangle intelligenceScrollBounds,
            Rectangle intelligenceViewportBounds,
            Point intelligenceViewPosition,
            Dimension intelligenceViewportExtent,
            Dimension intelligenceViewSize,
            Rectangle chartBounds,
            Rectangle volumeBounds,
            Rectangle orderBookBounds,
            Rectangle orderEntryBounds,
            Dimension rootMinimum,
            Dimension rootPreferred,
            Dimension bodyMinimum,
            Dimension bodyPreferred,
            Dimension detailMinimum,
            Dimension detailPreferred,
            Dimension intelligenceMinimum,
            Dimension intelligencePreferred) {

        public GeometrySnapshot {
            rootBounds = copy(rootBounds);
            bodySplitBounds = copy(bodySplitBounds);
            mainSplitBounds = copy(mainSplitBounds);
            tradingWorkspaceBounds = copy(tradingWorkspaceBounds);
            detailWorkspaceBounds = copy(detailWorkspaceBounds);
            detailTabStripBounds = copy(detailTabStripBounds);
            selectedContentViewportBounds = copy(selectedContentViewportBounds);
            marketIntelligenceBounds = copy(marketIntelligenceBounds);
            intelligenceScrollBounds = copy(intelligenceScrollBounds);
            intelligenceViewportBounds = copy(intelligenceViewportBounds);
            intelligenceViewPosition = copy(intelligenceViewPosition);
            intelligenceViewportExtent = copy(intelligenceViewportExtent);
            intelligenceViewSize = copy(intelligenceViewSize);
            chartBounds = copy(chartBounds);
            volumeBounds = copy(volumeBounds);
            orderBookBounds = copy(orderBookBounds);
            orderEntryBounds = copy(orderEntryBounds);
            rootMinimum = copy(rootMinimum);
            rootPreferred = copy(rootPreferred);
            bodyMinimum = copy(bodyMinimum);
            bodyPreferred = copy(bodyPreferred);
            detailMinimum = copy(detailMinimum);
            detailPreferred = copy(detailPreferred);
            intelligenceMinimum = copy(intelligenceMinimum);
            intelligencePreferred = copy(intelligencePreferred);
        }

        public static GeometrySnapshot empty() {
            Rectangle rectangle = new Rectangle();
            Dimension dimension = new Dimension();
            return new GeometrySnapshot(
                    rectangle, rectangle, 0, rectangle, 0, rectangle, rectangle,
                    rectangle, rectangle, rectangle, rectangle, rectangle,
                    new Point(), dimension, dimension, rectangle, rectangle,
                    rectangle, rectangle, dimension, dimension, dimension, dimension,
                    dimension, dimension, dimension, dimension);
        }

        private static Rectangle copy(Rectangle value) {
            return value == null ? new Rectangle() : new Rectangle(value);
        }

        private static Point copy(Point value) {
            return value == null ? new Point() : new Point(value);
        }

        private static Dimension copy(Dimension value) {
            return value == null ? new Dimension() : new Dimension(value);
        }
    }

    public record LayoutSample(
            long tick,
            boolean edt,
            String selectedDetailTab,
            String responsiveMode,
            int viewportWidth,
            int viewportHeight,
            GeometrySnapshot geometry,
            ContentSnapshot content) {

        public LayoutSample {
            if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
            selectedDetailTab = selectedDetailTab == null ? "NONE" : selectedDetailTab;
            responsiveMode = responsiveMode == null ? "UNKNOWN" : responsiveMode;
            viewportWidth = Math.max(0, viewportWidth);
            viewportHeight = Math.max(0, viewportHeight);
            geometry = geometry == null ? GeometrySnapshot.empty() : geometry;
            content = content == null ? ContentSnapshot.empty() : content;
        }
    }

    public record Entry(
            long sequence,
            EventType event,
            Phase phase,
            LayoutSample sample,
            String delta) {

        public Entry {
            if (sequence < 0) throw new IllegalArgumentException("sequence must not be negative");
            event = Objects.requireNonNull(event, "event");
            phase = Objects.requireNonNull(phase, "phase");
            sample = Objects.requireNonNull(sample, "sample");
            delta = delta == null ? "" : delta;
        }
    }

    private final boolean enabled;
    private final int capacity;
    private final ArrayDeque<Entry> entries;
    private long sequence;
    private LayoutSample lastSample;
    private Supplier<LayoutSample> sampleSupplier;

    public TradingDesktopLayoutTrace() {
        this(propertyEnabled(), propertyEnabled() ? ENABLED_CAPACITY : DEFAULT_CAPACITY);
    }

    /** Package-private constructor used by bounded-buffer tests. */
    TradingDesktopLayoutTrace(boolean enabled, int capacity) {
        this.enabled = enabled;
        this.capacity = Math.max(1, capacity);
        this.entries = new ArrayDeque<>(this.capacity);
    }

    public boolean enabled() {
        return enabled;
    }

    public int capacity() {
        return capacity;
    }

    public synchronized LayoutSample lastSample() {
        return lastSample;
    }

    public synchronized List<Entry> entries() {
        return List.copyOf(entries);
    }

    /** Explicit developer action; clears both retained entries and its delta baseline. */
    public synchronized void clear() {
        entries.clear();
        sequence = 0L;
        lastSample = null;
    }

    /** Package-private observation seam; the supplier must not mutate Swing. */
    synchronized void setSampleSupplier(Supplier<LayoutSample> supplier) {
        sampleSupplier = supplier;
    }

    /** Records a snapshot only when a meaningful sample delta exists. */
    public void snapshot(EventType event, Phase phase, LayoutSample sample) {
        snapshot(event, phase, sample, false);
    }

    /** Records a snapshot, optionally retaining an explicit lifecycle marker. */
    public synchronized void snapshot(
            EventType event, Phase phase, LayoutSample sample, boolean force) {
        if (!enabled) return;
        Objects.requireNonNull(event, "event");
        Objects.requireNonNull(phase, "phase");
        LayoutSample next = Objects.requireNonNull(sample, "sample");
        String delta = describeDelta(lastSample, next);
        if (!force && lastSample != null && delta.isBlank()) return;
        append(new Entry(sequence++, event, phase, next,
                delta.isBlank() ? "NO_GEOMETRY_OR_CONTENT_DELTA" : delta));
        lastSample = next;
    }

    /**
     * Records a typed event without changing the baseline used for delta
     * detection.  This is used around Market Intelligence content mutation.
     */
    public synchronized void marker(EventType event, String detail, ContentSnapshot content) {
        if (!enabled) return;
        Objects.requireNonNull(event, "event");
        LayoutSample supplied = sampleSupplier == null ? null : sampleSupplier.get();
        LayoutSample base = supplied == null ? lastSample : supplied;
        if (base == null) return;
        ContentSnapshot nextContent = content == null ? base.content() : content;
        LayoutSample markerSample = new LayoutSample(
                nextContent.sourceTick(), base.edt(), base.selectedDetailTab(),
                base.responsiveMode(), base.viewportWidth(), base.viewportHeight(),
                base.geometry(), nextContent);
        String markerDetail = detail == null || detail.isBlank() ? "explicit marker" : detail;
        append(new Entry(sequence++, event, Phase.OBSERVATION, markerSample,
                markerDetail
                        + " sourceTick=" + markerSample.tick()
                        + " selectedTab=" + markerSample.selectedDetailTab()
                        + " primaryActivities="
                        + markerSample.content().visiblePrimaryActivities()));
    }

    public synchronized String asText() {
        StringBuilder output = new StringBuilder();
        output.append("# StockMainAction trading desktop layout trace\n")
                .append("enabled=").append(enabled)
                .append(" capacity=").append(capacity)
                .append(" entries=").append(entries.size()).append('\n');
        for (Entry entry : entries) {
            LayoutSample sample = entry.sample();
            output.append(entry.sequence()).append(' ')
                    .append(entry.event()).append(' ')
                    .append(entry.phase()).append(' ')
                    .append("tick=").append(sample.tick())
                    .append(" edt=").append(sample.edt())
                    .append(" tab=").append(sample.selectedDetailTab())
                    .append(" mode=").append(sample.responsiveMode())
                    .append(" viewport=").append(sample.viewportWidth())
                    .append('x').append(sample.viewportHeight())
                    .append(" geometry={").append(formatGeometry(sample.geometry())).append('}')
                    .append(" content={").append(formatContent(sample.content())).append('}')
                    .append(" delta=").append(entry.delta())
                    .append('\n');
        }
        return output.toString();
    }

    /** Explicit developer action; tracing never writes continuously. */
    public synchronized void exportTo(Path target) throws IOException {
        Objects.requireNonNull(target, "target");
        Path absolute = target.toAbsolutePath().normalize();
        Path parent = absolute.getParent();
        if (parent != null) Files.createDirectories(parent);
        Files.writeString(absolute, asText(), StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE);
    }

    private void append(Entry entry) {
        while (entries.size() >= capacity) entries.removeFirst();
        entries.addLast(entry);
    }

    private static String describeDelta(LayoutSample previous, LayoutSample next) {
        if (previous == null) return "INITIAL_SAMPLE";
        Map<String, String> before = flattened(previous);
        Map<String, String> after = flattened(next);
        List<String> changes = new ArrayList<>();
        for (Map.Entry<String, String> field : after.entrySet()) {
            String oldValue = before.get(field.getKey());
            if (!Objects.equals(oldValue, field.getValue())) {
                changes.add(field.getKey() + " " + oldValue + " -> " + field.getValue());
            }
        }
        return String.join(", ", changes);
    }

    private static Map<String, String> flattened(LayoutSample sample) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("tick", Long.toString(sample.tick()));
        values.put("edt", Boolean.toString(sample.edt()));
        values.put("tab", sample.selectedDetailTab());
        values.put("mode", sample.responsiveMode());
        values.put("viewport.width", Integer.toString(sample.viewportWidth()));
        values.put("viewport.height", Integer.toString(sample.viewportHeight()));
        GeometrySnapshot geometry = sample.geometry();
        values.put("root.bounds", format(geometry.rootBounds()));
        values.put("body.bounds", format(geometry.bodySplitBounds()));
        values.put("body.divider", Integer.toString(geometry.bodyDividerLocation()));
        values.put("main.bounds", format(geometry.mainSplitBounds()));
        values.put("main.divider", Integer.toString(geometry.mainDividerLocation()));
        values.put("trading.bounds", format(geometry.tradingWorkspaceBounds()));
        values.put("detail.bounds", format(geometry.detailWorkspaceBounds()));
        values.put("detail.tabs", format(geometry.detailTabStripBounds()));
        values.put("detail.selectedContent", format(geometry.selectedContentViewportBounds()));
        values.put("intelligence.bounds", format(geometry.marketIntelligenceBounds()));
        values.put("intelligence.scroll", format(geometry.intelligenceScrollBounds()));
        values.put("intelligence.viewport", format(geometry.intelligenceViewportBounds()));
        values.put("intelligence.viewPosition", format(geometry.intelligenceViewPosition()));
        values.put("intelligence.extent", format(geometry.intelligenceViewportExtent()));
        values.put("intelligence.viewSize", format(geometry.intelligenceViewSize()));
        values.put("chart.bounds", format(geometry.chartBounds()));
        values.put("volume.bounds", format(geometry.volumeBounds()));
        values.put("orderBook.bounds", format(geometry.orderBookBounds()));
        values.put("orderEntry.bounds", format(geometry.orderEntryBounds()));
        values.put("root.minimum", format(geometry.rootMinimum()));
        values.put("root.preferred", format(geometry.rootPreferred()));
        values.put("body.minimum", format(geometry.bodyMinimum()));
        values.put("body.preferred", format(geometry.bodyPreferred()));
        values.put("detail.minimum", format(geometry.detailMinimum()));
        values.put("detail.preferred", format(geometry.detailPreferred()));
        values.put("intelligence.minimum", format(geometry.intelligenceMinimum()));
        values.put("intelligence.preferred", format(geometry.intelligencePreferred()));
        ContentSnapshot content = sample.content();
        values.put("content.sourceTick", Long.toString(content.sourceTick()));
        values.put("content.activeL1", Integer.toString(content.activeL1Signals()));
        values.put("content.recentL1", Integer.toString(content.recentL1Transitions()));
        values.put("content.activeL2", Integer.toString(content.activeL2Activities()));
        values.put("content.recentL2", Integer.toString(content.recentL2Transitions()));
        values.put("content.primaryActivities", Integer.toString(content.visiblePrimaryActivities()));
        values.put("content.recentChanges", Integer.toString(content.visibleRecentChanges()));
        values.put("content.warmingUp", Boolean.toString(content.warmingUp()));
        values.put("content.conflict", Boolean.toString(content.conflict()));
        return values;
    }

    private static String formatGeometry(GeometrySnapshot geometry) {
        return "root=" + format(geometry.rootBounds())
                + ";body=" + format(geometry.bodySplitBounds())
                + ";bodyDivider=" + geometry.bodyDividerLocation()
                + ";main=" + format(geometry.mainSplitBounds())
                + ";mainDivider=" + geometry.mainDividerLocation()
                + ";detail=" + format(geometry.detailWorkspaceBounds())
                + ";intelScroll=" + format(geometry.intelligenceScrollBounds())
                + ";intelViewport=" + format(geometry.intelligenceViewportBounds())
                + ";viewPosition=" + format(geometry.intelligenceViewPosition())
                + ";viewSize=" + format(geometry.intelligenceViewSize())
                + ";chart=" + format(geometry.chartBounds())
                + ";orderBook=" + format(geometry.orderBookBounds())
                + ";orderEntry=" + format(geometry.orderEntryBounds());
    }

    private static String formatContent(ContentSnapshot content) {
        return "sourceTick=" + content.sourceTick()
                + ";activeL1=" + content.activeL1Signals()
                + ";recentL1=" + content.recentL1Transitions()
                + ";activeL2=" + content.activeL2Activities()
                + ";recentL2=" + content.recentL2Transitions()
                + ";primaryActivities=" + content.visiblePrimaryActivities()
                + ";recentChanges=" + content.visibleRecentChanges()
                + ";warmingUp=" + content.warmingUp()
                + ";conflict=" + content.conflict();
    }

    private static String format(Rectangle value) {
        return value.x + "," + value.y + "," + value.width + "," + value.height;
    }

    private static String format(Point value) {
        return value.x + "," + value.y;
    }

    private static String format(Dimension value) {
        return value.width + "x" + value.height;
    }
}
