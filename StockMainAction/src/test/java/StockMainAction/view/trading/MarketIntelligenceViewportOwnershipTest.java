package StockMainAction.view.trading;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.intelligence.MarketSignal;
import StockMainAction.model.intelligence.MarketSignalBias;
import StockMainAction.model.intelligence.MarketSignalCondition;
import StockMainAction.model.intelligence.MarketSignalType;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.model.intelligence.SignalEvidence;
import StockMainAction.model.intelligence.SignalEvidenceQuality;
import StockMainAction.model.intelligence.SignalFreshness;
import StockMainAction.model.intelligence.SignalStrength;
import StockMainAction.model.intelligence.activity.ParticipantActivityBias;
import StockMainAction.model.intelligence.activity.ParticipantActivityEvidenceRef;
import StockMainAction.model.intelligence.activity.ParticipantActivityExplanationKey;
import StockMainAction.model.intelligence.activity.ParticipantActivitySignal;
import StockMainAction.model.intelligence.activity.ParticipantActivityType;
import StockMainAction.model.intelligence.activity.ParticipantActivityView;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Point;
import java.util.List;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import org.junit.Test;

/** Tests the explicit ordinary-refresh viewport ownership contract. */
public class MarketIntelligenceViewportOwnershipTest {

    @Test
    public void actualEdtContinuationRestoresTopAfterSyntheticNativeRelocation()
            throws Exception {
        Fixture fixture = createFixture();
        try {
            applyAndDrain(fixture.panel(), 10, 0);
            runOnEdt(() -> {
                JViewport viewport = fixture.panel().scrollPane().getViewport();
                viewport.setViewPosition(new Point(0, 0));
                fixture.panel().apply(market(11), activities(11, 1));
                assertTrue("fixture must expose the proven relocation range",
                        maxY(viewport) >= 261);
                viewport.setViewPosition(new Point(0, 261));
            });
            drainEdt();
            runOnEdt(() -> {
                JViewport viewport = fixture.panel().scrollPane().getViewport();
                assertEquals(0, viewport.getViewPosition().y);
                assertEquals(fixture.panel().scrollPane().getVerticalScrollBar().getMinimum(),
                        fixture.panel().scrollPane().getVerticalScrollBar().getValue());
            });
        } finally {
            dispose(fixture);
        }
    }

    @Test
    public void midAnchorWinsOverSyntheticNativeRelocation() throws Exception {
        Fixture fixture = createFixture();
        try {
            applyAndDrain(fixture.panel(), 20, 1);
            runOnEdt(() -> {
                JViewport viewport = fixture.panel().scrollPane().getViewport();
                viewport.setViewPosition(new Point(0, 300));
                fixture.panel().apply(market(21), activities(21, 0));
                viewport.setViewPosition(new Point(0, 450));
            });
            drainEdt();
            runOnEdt(() -> assertEquals(300,
                    fixture.panel().scrollPane().getViewport().getViewPosition().y));
        } finally {
            dispose(fixture);
        }
    }

    @Test
    public void genuineUserNavigationWinsOverPendingRestore() throws Exception {
        Fixture fixture = createFixture();
        try {
            applyAndDrain(fixture.panel(), 30, 1);
            int[] expectedUserY = new int[1];
            runOnEdt(() -> {
                JViewport viewport = fixture.panel().scrollPane().getViewport();
                viewport.setViewPosition(new Point(0, 300));
                fixture.panel().apply(market(31), activities(31, 0));
                Component view = viewport.getView();
                view.setPreferredSize(new Dimension(
                        Math.max(1, view.getWidth()), viewport.getExtentSize().height + 800));
                view.revalidate();
                layoutAll(fixture.host());
                viewport.setViewPosition(new Point(0, 500));
                int userY = viewport.getViewPosition().y;
                assertTrue("fixture must expose a legal position beyond the anchor", userY > 300);
                expectedUserY[0] = userY;
                fixture.panel().noteExplicitUserNavigation();
                assertEquals(userY, viewport.getViewPosition().y);
            });
            drainEdt();
            runOnEdt(() -> assertEquals(expectedUserY[0],
                    fixture.panel().scrollPane().getViewport().getViewPosition().y));
        } finally {
            dispose(fixture);
        }
    }

    @Test
    public void contentShrinkClampsCapturedAnchorToLegalMaximum() throws Exception {
        Fixture fixture = createFixture();
        try {
            applyAndDrain(fixture.panel(), 40, 1);
            runOnEdt(() -> {
                JViewport viewport = fixture.panel().scrollPane().getViewport();
                Component view = viewport.getView();
                viewport.setViewPosition(new Point(0, 500));
                fixture.panel().apply(market(41), activities(41, 1));
                view.setPreferredSize(new Dimension(
                        Math.max(1, view.getWidth()), viewport.getExtentSize().height + 350));
                view.revalidate();
                layoutAll(fixture.host());
                assertEquals(350, maxY(viewport));
            });
            drainEdt();
            runOnEdt(() -> assertEquals(350,
                    fixture.panel().scrollPane().getViewport().getViewPosition().y));
        } finally {
            dispose(fixture);
        }
    }

    @Test
    public void rapidRefreshesCoalesceToOneCurrentContinuation() throws Exception {
        Fixture fixture = createFixture();
        try {
            applyAndDrain(fixture.panel(), 50, 0);
            long before = fixture.panel().anchorContinuationSchedulesForTest();
            runOnEdt(() -> {
                for (int refresh = 0; refresh < 1000; refresh++) {
                    int count = refresh % 4 == 0 ? 0 : refresh % 3 + 1;
                    fixture.panel().apply(market(51L + refresh),
                            activities(51L + refresh, count));
                }
                assertTrue(fixture.panel().hasPendingRefreshAnchorForTest());
                assertEquals("one queued continuation must own the coalesced burst", before + 1,
                        fixture.panel().anchorContinuationSchedulesForTest());
                fixture.panel().completePendingRefreshAnchorForTest();
                assertFalse(fixture.panel().hasPendingRefreshAnchorForTest());
            });
            drainEdt();
        } finally {
            dispose(fixture);
        }
    }

    @Test
    public void resizeAndRebindBoundariesCancelOldRefreshOwnership() throws Exception {
        Fixture fixture = createFixture();
        try {
            applyAndDrain(fixture.panel(), 60, 1);
            runOnEdt(() -> {
                JViewport viewport = fixture.panel().scrollPane().getViewport();
                viewport.setViewPosition(new Point(0, 300));
                fixture.panel().apply(market(61), activities(61, 0));
                fixture.panel().cancelPendingRefreshAnchor();
                viewport.setViewPosition(new Point(0, 450));
            });
            drainEdt();
            runOnEdt(() -> {
                assertEquals(450, fixture.panel().scrollPane().getViewport()
                        .getViewPosition().y);
                assertFalse(fixture.panel().hasPendingRefreshAnchorForTest());
            });
        } finally {
            dispose(fixture);
        }
    }

    @Test
    public void traceRecordsAnchorOwnershipMarkers() throws Exception {
        Fixture fixture = createFixture();
        try {
            runOnEdt(() -> {
                TradingDesktopLayoutTrace trace = new TradingDesktopLayoutTrace(true, 64);
                trace.setSampleSupplier(() -> sample(fixture.panel()));
                fixture.panel().setLayoutTrace(trace);
                trace.snapshot(TradingDesktopLayoutTrace.EventType.INITIAL_REALIZATION,
                        TradingDesktopLayoutTrace.Phase.OBSERVATION,
                        sample(fixture.panel()), true);
                fixture.panel().apply(market(70), activities(70, 0));
                fixture.panel().completePendingRefreshAnchorForTest();
                fixture.panel().apply(market(71), activities(71, 1));
                fixture.panel().scrollPane().getViewport().setViewPosition(new Point(0, 261));
                fixture.panel().completePendingRefreshAnchorForTest();
                List<TradingDesktopLayoutTrace.Entry> entries = trace.entries();
                assertHasEvent(entries,
                        TradingDesktopLayoutTrace.EventType.REFRESH_SCROLL_ANCHOR_CAPTURED);
                assertHasEvent(entries,
                        TradingDesktopLayoutTrace.EventType.REFRESH_SCROLL_ANCHOR_RESTORE_REQUESTED);
                assertHasEvent(entries,
                        TradingDesktopLayoutTrace.EventType.REFRESH_SCROLL_ANCHOR_RESTORED);
                assertTrue(trace.asText().contains("userGenerationBefore="));
            });
        } finally {
            dispose(fixture);
        }
    }

    private static Fixture createFixture() throws Exception {
        final Fixture[] result = new Fixture[1];
        runOnEdt(() -> {
            MarketIntelligencePanel panel = new MarketIntelligencePanel();
            panel.setResponsiveMode(TradingDesktopLayoutPolicy.Mode.MINIMUM);
            JPanel host = new JPanel(new BorderLayout());
            host.add(panel, BorderLayout.CENTER);
            host.setSize(420, 280);
            layoutAll(host);
            result[0] = new Fixture(panel, host);
        });
        return result[0];
    }

    private static void applyAndDrain(MarketIntelligencePanel panel, long tick, int count)
            throws Exception {
        runOnEdt(() -> panel.apply(market(tick), activities(tick, count)));
        drainEdt();
    }

    private static void dispose(Fixture fixture) throws Exception {
        if (fixture != null) runOnEdt(fixture.panel()::dispose);
    }

    private static void drainEdt() throws Exception {
        for (int index = 0; index < 3; index++) {
            SwingUtilities.invokeAndWait(() -> { });
        }
    }

    private static void runOnEdt(ThrowingAction action) throws Exception {
        final Throwable[] failure = new Throwable[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                action.run();
            } catch (Throwable throwable) {
                failure[0] = throwable;
            }
        });
        if (failure[0] != null) {
            if (failure[0] instanceof Exception exception) throw exception;
            if (failure[0] instanceof Error error) throw error;
            throw new AssertionError(failure[0]);
        }
    }

    private static int maxY(JViewport viewport) {
        return Math.max(0, viewport.getViewSize().height - viewport.getExtentSize().height);
    }

    private static void layoutAll(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container childContainer) layoutAll(childContainer);
        }
    }

    private static void assertHasEvent(
            List<TradingDesktopLayoutTrace.Entry> entries,
            TradingDesktopLayoutTrace.EventType expected) {
        assertTrue("missing event " + expected,
                entries.stream().anyMatch(entry -> entry.event() == expected));
    }

    private static TradingDesktopLayoutTrace.LayoutSample sample(
            MarketIntelligencePanel panel) {
        TradingDesktopLayoutTrace.ContentSnapshot content = panel.layoutTraceContent();
        return new TradingDesktopLayoutTrace.LayoutSample(
                content.sourceTick(), SwingUtilities.isEventDispatchThread(), "市場情報", "MINIMUM",
                420, 280, TradingDesktopLayoutTrace.GeometrySnapshot.empty(), content);
    }

    private static PublicMarketIntelligenceView market(long tick) {
        MarketSignal signal = new MarketSignal(
                MarketSignalType.PRICE_TREND, tick, tick, tick, tick + 30,
                SignalFreshness.CURRENT, MarketSignalBias.UP,
                MarketSignalCondition.NORMAL, SignalStrength.MODERATE,
                SignalEvidenceQuality.HIGH,
                StockMainAction.model.intelligence.SignalExplanationKey.PRICE_RECENT_TREND,
                new SignalEvidence(tick, tick, 1));
        return new PublicMarketIntelligenceView(tick, "台積電", List.of(signal),
                List.of(signal), List.of(), List.of(), 1);
    }

    private static ParticipantActivityView activities(long tick, int count) {
        return new ParticipantActivityView(tick,
                count == 0 ? List.of() : List.of(activity(tick)),
                count == 0 ? List.of() : List.of(activity(tick)),
                List.of(), List.of(), count);
    }

    private static ParticipantActivitySignal activity(long tick) {
        return new ParticipantActivitySignal(
                ParticipantActivityType.LARGE_CAPITAL_ACTIVITY,
                ParticipantActivityBias.BUY_SIDE, SignalStrength.STRONG,
                SignalEvidenceQuality.HIGH,
                StockMainAction.model.intelligence.activity.ParticipantAttributionLevel.UNKNOWN,
                tick, tick, tick + 30, SignalFreshness.CURRENT,
                List.of(new ParticipantActivityEvidenceRef(
                        MarketSignalType.PRICE_TREND, tick, MarketSignalBias.UP,
                        MarketSignalCondition.NORMAL, SignalStrength.STRONG,
                        SignalEvidenceQuality.HIGH)),
                ParticipantActivityExplanationKey.LARGE_CAPITAL_PUBLIC_PRESSURE);
    }

    private record Fixture(MarketIntelligencePanel panel, JPanel host) {
    }

    @FunctionalInterface
    private interface ThrowingAction {
        void run() throws Throwable;
    }
}
