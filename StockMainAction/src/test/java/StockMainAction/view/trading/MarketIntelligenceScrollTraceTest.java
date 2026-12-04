package StockMainAction.view.trading;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.KeyboardFocusManager;
import java.util.List;
import javax.swing.DefaultBoundedRangeModel;
import javax.swing.JScrollBar;
import javax.swing.SwingUtilities;
import org.junit.Test;

/** Targeted tests for the opt-in Market Intelligence scroll diagnostics. */
public class MarketIntelligenceScrollTraceTest {

    @Test
    public void scrollbarModelValueTopAndAdjustingEventsAreObservable() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MarketIntelligencePanel panel = new MarketIntelligencePanel();
            TradingDesktopLayoutTrace trace = new TradingDesktopLayoutTrace(true, 128);
            trace.setSampleSupplier(() -> sample(panel));
            panel.setLayoutTrace(trace);
            trace.snapshot(TradingDesktopLayoutTrace.EventType.INITIAL_REALIZATION,
                    TradingDesktopLayoutTrace.Phase.OBSERVATION, sample(panel), true);

            JScrollBar scrollbar = panel.scrollPane().getVerticalScrollBar();
            scrollbar.setModel(new DefaultBoundedRangeModel(154, 100, 0, 1000));
            scrollbar.setValueIsAdjusting(true);
            scrollbar.setValue(200);
            scrollbar.setValue(0);
            scrollbar.setValueIsAdjusting(false);

            List<TradingDesktopLayoutTrace.Entry> entries = trace.entries();
            assertHasEvent(entries, TradingDesktopLayoutTrace.EventType.SCROLLBAR_MODEL_CHANGED);
            assertHasEvent(entries, TradingDesktopLayoutTrace.EventType.SCROLLBAR_VALUE_CHANGED);
            assertHasEvent(entries,
                    TradingDesktopLayoutTrace.EventType.SCROLLBAR_ADJUSTING_STARTED);
            assertHasEvent(entries,
                    TradingDesktopLayoutTrace.EventType.SCROLLBAR_ADJUSTING_ENDED);
            assertHasEvent(entries, TradingDesktopLayoutTrace.EventType.SCROLLBAR_REACHED_TOP);
            String text = trace.asText();
            assertTrue(text.contains("oldValue=154"));
            assertTrue(text.contains("newValue=0"));
            assertTrue(text.contains("minimum=0"));
            assertTrue(text.contains("maximum=1000"));
            assertTrue(text.contains("extent=100"));
            assertTrue(text.contains("sourceTick=0"));
            assertTrue(text.contains("selectedTab=市場情報"));
            assertTrue(text.contains("primaryActivities=0"));
            panel.disposeTraceListeners();
        });
    }

    @Test
    public void traceListenersAreLazyAndRemovedWithThePanel() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            KeyboardFocusManager focusManager =
                    KeyboardFocusManager.getCurrentKeyboardFocusManager();
            int focusListeners = focusManager.getPropertyChangeListeners("focusOwner").length;
            int permanentListeners =
                    focusManager.getPropertyChangeListeners("permanentFocusOwner").length;

            MarketIntelligencePanel disabled = new MarketIntelligencePanel();
            disabled.setLayoutTrace(new TradingDesktopLayoutTrace(false, 8));
            assertEquals(focusListeners,
                    focusManager.getPropertyChangeListeners("focusOwner").length);
            assertEquals(permanentListeners,
                    focusManager.getPropertyChangeListeners("permanentFocusOwner").length);
            disabled.disposeTraceListeners();

            MarketIntelligencePanel enabled = new MarketIntelligencePanel();
            enabled.setLayoutTrace(new TradingDesktopLayoutTrace(true, 8));
            assertEquals(focusListeners + 1,
                    focusManager.getPropertyChangeListeners("focusOwner").length);
            assertEquals(permanentListeners + 1,
                    focusManager.getPropertyChangeListeners("permanentFocusOwner").length);
            enabled.disposeTraceListeners();
            assertEquals(focusListeners,
                    focusManager.getPropertyChangeListeners("focusOwner").length);
            assertEquals(permanentListeners,
                    focusManager.getPropertyChangeListeners("permanentFocusOwner").length);
        });
    }

    @Test
    public void clearTraceResetsBoundedBufferAndBaseline() {
        TradingDesktopLayoutTrace trace = new TradingDesktopLayoutTrace(true, 4);
        trace.snapshot(TradingDesktopLayoutTrace.EventType.INITIAL_REALIZATION,
                TradingDesktopLayoutTrace.Phase.OBSERVATION, sample(null), true);
        trace.clear();
        assertTrue(trace.entries().isEmpty());
        assertTrue(trace.asText().contains("entries=0"));
    }

    private static void assertHasEvent(
            List<TradingDesktopLayoutTrace.Entry> entries,
            TradingDesktopLayoutTrace.EventType expected) {
        assertTrue("missing event " + expected,
                entries.stream().anyMatch(entry -> entry.event() == expected));
    }

    private static TradingDesktopLayoutTrace.LayoutSample sample(
            MarketIntelligencePanel panel) {
        TradingDesktopLayoutTrace.ContentSnapshot content = panel == null
                ? TradingDesktopLayoutTrace.ContentSnapshot.empty()
                : panel.layoutTraceContent();
        return new TradingDesktopLayoutTrace.LayoutSample(
                content.sourceTick(), SwingUtilities.isEventDispatchThread(), "市場情報", "FULL",
                1280, 720, TradingDesktopLayoutTrace.GeometrySnapshot.empty(), content);
    }
}
