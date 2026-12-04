package StockMainAction.view.trading;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;

/** Focused contract tests for the opt-in native layout trace. */
public class TradingDesktopLayoutTraceTest {

    @Test
    public void traceIsDisabledUnlessExplicitlyEnabled() {
        TradingDesktopLayoutTrace trace = new TradingDesktopLayoutTrace(false, 8);

        trace.snapshot(TradingDesktopLayoutTrace.EventType.INITIAL_REALIZATION,
                TradingDesktopLayoutTrace.Phase.OBSERVATION, sample(0), true);

        assertFalse(trace.enabled());
        assertTrue(trace.entries().isEmpty());
    }

    @Test
    public void systemPropertyIsTheExplicitEnablementPath() {
        String previous = System.getProperty(TradingDesktopLayoutTrace.ENABLE_PROPERTY);
        try {
            System.setProperty(TradingDesktopLayoutTrace.ENABLE_PROPERTY, "true");
            TradingDesktopLayoutTrace enabled = new TradingDesktopLayoutTrace();
            assertTrue(enabled.enabled());
            assertEquals(TradingDesktopLayoutTrace.ENABLED_CAPACITY, enabled.capacity());
        } finally {
            if (previous == null) System.clearProperty(TradingDesktopLayoutTrace.ENABLE_PROPERTY);
            else System.setProperty(TradingDesktopLayoutTrace.ENABLE_PROPERTY, previous);
        }
    }

    @Test
    public void clearRemovesEntriesAndDeltaBaseline() {
        TradingDesktopLayoutTrace trace = new TradingDesktopLayoutTrace(true, 3);
        trace.snapshot(TradingDesktopLayoutTrace.EventType.INITIAL_REALIZATION,
                TradingDesktopLayoutTrace.Phase.OBSERVATION, sample(0), true);
        trace.clear();

        assertTrue(trace.entries().isEmpty());
        assertEquals(null, trace.lastSample());
        assertTrue(trace.asText().contains("entries=0"));
    }

    @Test
    public void snapshotsAreChangeBasedAndBounded() {
        TradingDesktopLayoutTrace trace = new TradingDesktopLayoutTrace(true, 3);
        trace.snapshot(TradingDesktopLayoutTrace.EventType.INITIAL_REALIZATION,
                TradingDesktopLayoutTrace.Phase.OBSERVATION, sample(0), true);
        trace.snapshot(TradingDesktopLayoutTrace.EventType.COMPONENT_RESIZED,
                TradingDesktopLayoutTrace.Phase.OBSERVATION, sample(0));
        for (int offset = 1; offset <= 5; offset++) {
            trace.snapshot(TradingDesktopLayoutTrace.EventType.COMPONENT_RESIZED,
                    TradingDesktopLayoutTrace.Phase.OBSERVATION, sample(offset), true);
        }

        List<TradingDesktopLayoutTrace.Entry> entries = trace.entries();
        assertEquals(3, entries.size());
        assertTrue(entries.get(0).sequence() > 0);
        assertTrue(entries.get(2).delta().contains("body.divider"));
    }

    @Test
    public void viewportMarkerUsesFreshGeometryWithoutChangingDeltaBaseline() {
        TradingDesktopLayoutTrace trace = new TradingDesktopLayoutTrace(true, 8);
        AtomicReference<TradingDesktopLayoutTrace.LayoutSample> supplied =
                new AtomicReference<>(sample(0));
        trace.setSampleSupplier(supplied::get);
        trace.snapshot(TradingDesktopLayoutTrace.EventType.INITIAL_REALIZATION,
                TradingDesktopLayoutTrace.Phase.OBSERVATION, sample(0), true);

        supplied.set(sample(1));
        trace.marker(TradingDesktopLayoutTrace.EventType.VIEW_POSITION_CHANGED,
                "viewport changed", content(1));

        assertEquals(sample(0), trace.lastSample());
        assertEquals(2, trace.entries().size());
        assertEquals(sample(1).geometry().intelligenceViewPosition(),
                trace.entries().get(1).sample().geometry().intelligenceViewPosition());
    }

    @Test
    public void traceCopiesMutableAwtValuesAndDoesNotMutateThem() {
        Rectangle root = new Rectangle(1, 2, 300, 200);
        TradingDesktopLayoutTrace.GeometrySnapshot geometry = geometry(root, 9);
        TradingDesktopLayoutTrace.LayoutSample sample = new TradingDesktopLayoutTrace.LayoutSample(
                0, true, "市場情報", "FULL", 300, 200, geometry, content(0));
        TradingDesktopLayoutTrace trace = new TradingDesktopLayoutTrace(true, 8);
        trace.snapshot(TradingDesktopLayoutTrace.EventType.INITIAL_REALIZATION,
                TradingDesktopLayoutTrace.Phase.OBSERVATION, sample, true);

        root.setBounds(99, 99, 1, 1);

        assertNotNull(trace.lastSample());
        assertEquals(new Rectangle(1, 2, 300, 200),
                trace.lastSample().geometry().rootBounds());
    }

    private static TradingDesktopLayoutTrace.LayoutSample sample(long tick) {
        return new TradingDesktopLayoutTrace.LayoutSample(
                tick, true, "市場情報", "FULL", 1280, 720,
                geometry(new Rectangle(0, 0, 1280 + (int) tick, 720), 40 + (int) tick),
                content(tick));
    }

    private static TradingDesktopLayoutTrace.ContentSnapshot content(long tick) {
        return new TradingDesktopLayoutTrace.ContentSnapshot(
                tick, 1, 2, (int) tick, 0, (int) tick, (int) tick,
                tick == 0, tick % 2 == 1);
    }

    private static TradingDesktopLayoutTrace.GeometrySnapshot geometry(
            Rectangle root, int divider) {
        Rectangle empty = new Rectangle();
        Dimension emptySize = new Dimension();
        return new TradingDesktopLayoutTrace.GeometrySnapshot(
                root, new Rectangle(0, 0, root.width, root.height), divider,
                new Rectangle(0, 0, root.width, 400), 600,
                new Rectangle(0, 0, 800, 400), new Rectangle(0, 410, 1280, 300),
                new Rectangle(0, 410, 1280, 34), new Rectangle(0, 450, 1280, 250),
                new Rectangle(0, 0, 1280, 300), new Rectangle(0, 0, 1280, 300),
                new Rectangle(0, 0, 1260, 280), new Point(0, divider),
                new Dimension(1260, 280), new Dimension(1260, 600),
                new Rectangle(0, 0, 800, 400), empty,
                new Rectangle(800, 0, 200, 400), new Rectangle(1000, 0, 280, 400),
                emptySize, new Dimension(root.width, root.height), emptySize,
                new Dimension(root.width, root.height), emptySize,
                new Dimension(1280, 300), emptySize, new Dimension(1280, 600));
    }
}
