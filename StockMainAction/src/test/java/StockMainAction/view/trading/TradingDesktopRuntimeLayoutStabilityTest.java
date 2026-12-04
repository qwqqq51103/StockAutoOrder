package StockMainAction.view.trading;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.application.formal.FormalTradingCommandGateway;
import StockMainAction.application.formal.FormalTradingQueryFacade;
import StockMainAction.application.formal.FormalTradingWorkspaceView;
import StockMainAction.model.StockMarketModel;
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
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.repository.FileGameSaveRepository;
import StockMainAction.persistence.service.GameSessionPersistenceService;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.view.main.MainDashboardStrip;
import StockMainAction.view.main.MainWindowShell;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * Runtime layout regression for content-driven SplitPane instability.
 *
 * <p>The test deliberately changes only detached public presentation data. It
 * must not change the realized outer geometry or invoke the responsive policy
 * again while the viewport is unchanged.</p>
 */
public class TradingDesktopRuntimeLayoutStabilityTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);
    private static final Dimension[] VIEWPORTS = {
        new Dimension(1920, 1080),
        new Dimension(1600, 900),
        new Dimension(1366, 768)
    };

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void dynamicActivityAndHistoryDoNotMoveOuterGeometry() throws Exception {
        Path directory = temporaryFolder.newFolder("runtime-layout-saves").toPath();
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            runtime.runSimulationTick();
            FormalTradingQueryFacade query = new FormalTradingQueryFacade(runtime);
            FormalTradingWorkspaceView base = query.readWorkspace();
            GameSessionPersistenceService persistence = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(),
                    new FileGameSaveRepository(directory), CLOCK);

            SwingUtilities.invokeAndWait(() -> {
                TradingDesktopPanel panel = new TradingDesktopPanel(
                        runtime, query, new FormalTradingCommandGateway(runtime, persistence));
                try {
                    for (Dimension viewport : VIEWPORTS) {
                        JPanel host = productionHost(panel, viewport);
                        layoutAll(host);
                        panel.applyResponsiveLayoutForTest();
                        layoutAll(host);
                        selectIntelligence(panel);
                        panel.applyResponsiveLayoutForTest();
                        layoutAll(host);

                        TradingDesktopPanel.LayoutDiagnostics initial =
                                panel.layoutDiagnosticsForTest();
                        assertUsable(viewport, initial);
                        int propertyListeners = panel.bodySplitPane()
                                .getPropertyChangeListeners().length;

                        for (int activityCount : List.of(0, 1, 3, 0, 3)) {
                            FormalTradingWorkspaceView state = workspace(base, activityCount, 0);
                            panel.applyWorkspaceForTest(state);
                            layoutAll(host);
                            panel.applyResponsiveLayoutForTest();
                            layoutAll(host);
                            assertSameOuterGeometry(viewport, initial,
                                    panel.layoutDiagnosticsForTest());
                        }

                        for (int recentCount : List.of(0, 8, 0, 8)) {
                            panel.applyWorkspaceForTest(workspace(base, 3, recentCount));
                            layoutAll(host);
                            panel.applyResponsiveLayoutForTest();
                            layoutAll(host);
                            assertSameOuterGeometry(viewport, initial,
                                    panel.layoutDiagnosticsForTest());
                        }

                        TradingDesktopPanel.LayoutDiagnostics beforeLoop =
                                panel.layoutDiagnosticsForTest();
                        for (int refresh = 0; refresh < 100; refresh++) {
                            int activities = refresh % 4 == 0 ? 0 : refresh % 3 + 1;
                            int history = refresh % 5 == 0 ? 8 : refresh % 4;
                            panel.applyWorkspaceForTest(workspace(base, activities, history));
                            layoutAll(host);
                            assertSameOuterGeometry(viewport, beforeLoop,
                                    panel.layoutDiagnosticsForTest());
                        }
                        TradingDesktopPanel.LayoutDiagnostics afterLoop =
                                panel.layoutDiagnosticsForTest();
                        assertEquals("content refresh must not re-apply responsive policy",
                                beforeLoop.responsiveApplications(),
                                afterLoop.responsiveApplications());
                        assertEquals("content refresh must not assign divider",
                                beforeLoop.dividerAssignments(), afterLoop.dividerAssignments());
                        assertEquals("listener count must remain stable",
                                propertyListeners,
                                panel.bodySplitPane().getPropertyChangeListeners().length);

                        int userDivider = Math.max(
                                initial.bodyBounds().y + 360,
                                initial.dividerLocation() + 24);
                        panel.setUserDividerLocationForTest(userDivider);
                        layoutAll(host);
                        TradingDesktopPanel.LayoutDiagnostics userPosition =
                                panel.layoutDiagnosticsForTest();
                        assertTrue("test divider must enter user override",
                                userPosition.userOverride());
                        int preservedDivider = userPosition.dividerLocation();
                        for (int refresh = 0; refresh < 20; refresh++) {
                            panel.applyWorkspaceForTest(workspace(base, refresh % 4, 8));
                            layoutAll(host);
                            panel.applyResponsiveLayoutForTest();
                            layoutAll(host);
                            assertEquals("user divider must survive refresh", preservedDivider,
                                    panel.layoutDiagnosticsForTest().dividerLocation());
                        }

                        host.setSize(resized(viewport));
                        layoutAll(host);
                        panel.applyResponsiveLayoutForTest();
                        layoutAll(host);
                        TradingDesktopPanel.LayoutDiagnostics resized =
                                panel.layoutDiagnosticsForTest();
                        assertUsable(resized(viewport), resized);
                        assertTrue("resize must clamp divider inside realized body",
                                resized.dividerLocation() >= 0
                                        && resized.dividerLocation() <= resized.bodyBounds().height);
                        assertTrue("user override remains explicit after resize",
                                resized.userOverride());

                        for (int tab : List.of(0, 3, 1, 3)) {
                            selectTab(panel, tab);
                            panel.applyResponsiveLayoutForTest();
                            layoutAll(host);
                            assertEquals("tab switch must not move explicit divider",
                                    resized.dividerLocation(),
                                    panel.layoutDiagnosticsForTest().dividerLocation());
                        }
                    }
                } finally {
                    panel.close();
                }
            });
        }
    }

    @Test
    public void activityChurnPreservesScrolledViewportAndStablePresentationTree() throws Exception {
        Path directory = temporaryFolder.newFolder("viewport-stability-saves").toPath();
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            runtime.runSimulationTick();
            FormalTradingQueryFacade query = new FormalTradingQueryFacade(runtime);
            FormalTradingWorkspaceView base = query.readWorkspace();
            GameSessionPersistenceService persistence = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(),
                    new FileGameSaveRepository(directory), CLOCK);

            SwingUtilities.invokeAndWait(() -> {
                TradingDesktopPanel panel = new TradingDesktopPanel(
                        runtime, query, new FormalTradingCommandGateway(runtime, persistence));
                try {
                    JPanel host = productionHost(panel, new Dimension(1920, 1080));
                    layoutAll(host);
                    panel.applyResponsiveLayoutForTest();
                    layoutAll(host);
                    selectIntelligence(panel);
                    panel.applyResponsiveLayoutForTest();
                    layoutAll(host);

                    panel.applyWorkspaceForTest(workspace(base, 1, 8));
                    layoutAll(host);
                    JScrollPane scroll = (JScrollPane) findComponent(
                            panel, "market-intelligence-scroll");
                    JViewport viewport = scroll.getViewport();
                    JComponent content = findComponent(panel, "market-intelligence-content");
                    TradingDesktopPanel.LayoutDiagnostics baseline =
                            panel.layoutDiagnosticsForTest();
                    int maxY = Math.max(0, viewport.getViewSize().height
                            - viewport.getExtentSize().height);
                    assertTrue("fixture must expose a scrollable intelligence view", maxY > 0);
                    viewport.setViewPosition(new Point(0, Math.min(300, maxY)));
                    layoutAll(host);
                    Point logicalPosition = new Point(viewport.getViewPosition());
                    Dimension viewSize = new Dimension(viewport.getViewSize());
                    Dimension extent = new Dimension(viewport.getExtentSize());
                    int componentCount = countComponents(content);
                    int directChildCount = content.getComponentCount();
                    int listenerCount = viewport.getChangeListeners().length;

                    for (int activityCount : List.of(0, 1, 2, 0, 1, 0)) {
                        panel.applyWorkspaceForTest(workspace(base, activityCount, 8));
                        layoutAll(host);
                        assertSameOuterGeometry(new Dimension(1920, 1080), baseline,
                                panel.layoutDiagnosticsForTest());
                        assertEquals("activity churn must preserve viewport extent",
                                extent, viewport.getExtentSize());
                        assertEquals("activity churn must preserve bounded view size",
                                viewSize, viewport.getViewSize());
                        assertEquals("activity churn must preserve user scroll position",
                                logicalPosition, viewport.getViewPosition());
                        assertEquals("stable content tree must keep direct children",
                                directChildCount, content.getComponentCount());
                        assertEquals("stable content tree must keep component count",
                                componentCount, countComponents(content));
                        assertEquals("viewport listener count must remain stable",
                                listenerCount, viewport.getChangeListeners().length);
                    }

                    for (int refresh = 0; refresh < 500; refresh++) {
                        int activities = refresh % 5 == 0 ? 0 : refresh % 4;
                        int recent = refresh % 7 == 0 ? 0 : refresh % 9;
                        panel.applyWorkspaceForTest(workspace(base, activities, recent));
                        layoutAll(host);
                        assertSameOuterGeometry(new Dimension(1920, 1080), baseline,
                                panel.layoutDiagnosticsForTest());
                        assertEquals("500 refreshes must preserve viewport position",
                                logicalPosition, viewport.getViewPosition());
                        assertEquals("500 refreshes must not grow the component tree",
                                componentCount, countComponents(content));
                        assertEquals("500 refreshes must not grow viewport listeners",
                                listenerCount, viewport.getChangeListeners().length);
                    }
                } finally {
                    panel.close();
                }
            });
        }
    }

    private static void assertSameOuterGeometry(
            Dimension viewport,
            TradingDesktopPanel.LayoutDiagnostics expected,
            TradingDesktopPanel.LayoutDiagnostics actual) {
        assertEquals(viewport + ": body bounds", expected.bodyBounds(), actual.bodyBounds());
        assertEquals(viewport + ": divider", expected.dividerLocation(), actual.dividerLocation());
        assertEquals(viewport + ": trading bounds", expected.tradingBounds(), actual.tradingBounds());
        assertEquals(viewport + ": detail bounds", expected.detailBounds(), actual.detailBounds());
        assertEquals(viewport + ": chart bounds", expected.chartBounds(), actual.chartBounds());
        assertEquals(viewport + ": order entry bounds",
                expected.orderEntryBounds(), actual.orderEntryBounds());
        assertEquals(viewport + ": detail tab bounds",
                expected.detailTabBounds(), actual.detailTabBounds());
        assertTrue(viewport + ": detail must remain visible",
                actual.detailBounds().width > 0 && actual.detailBounds().height > 0);
        assertTrue(viewport + ": chart must remain visible",
                actual.chartBounds().width > 0 && actual.chartBounds().height > 0);
        assertTrue(viewport + ": order entry must remain visible",
                actual.orderEntryBounds().width > 0 && actual.orderEntryBounds().height > 0);
    }

    private static void assertUsable(
            Dimension viewport, TradingDesktopPanel.LayoutDiagnostics diagnostics) {
        assertTrue(viewport + ": body must be realized", diagnostics.bodyBounds().width > 0);
        assertTrue(viewport + ": trading area must be realized",
                diagnostics.tradingBounds().width > 0 && diagnostics.tradingBounds().height > 0);
        assertTrue(viewport + ": detail area must be realized",
                diagnostics.detailBounds().width > 0 && diagnostics.detailBounds().height > 0);
        assertTrue(viewport + ": chart must be realized",
                diagnostics.chartBounds().width > 0 && diagnostics.chartBounds().height > 0);
        assertTrue(viewport + ": order entry must be realized",
                diagnostics.orderEntryBounds().width > 0
                        && diagnostics.orderEntryBounds().height > 0);
        assertTrue(viewport + ": detail tab strip must be reachable",
                diagnostics.detailTabBounds().width > 0
                        && diagnostics.detailTabBounds().height > 0);
    }

    private static FormalTradingWorkspaceView workspace(
            FormalTradingWorkspaceView base, int activityCount, int recentCount) {
        long tick = base.trading().tick();
        String symbol = base.trading().session().symbol();
        List<MarketSignal> signals = marketSignals(tick);
        List<ParticipantActivitySignal> activities = new ArrayList<>();
        ParticipantActivityType[] types = ParticipantActivityType.values();
        for (int index = 0; index < activityCount; index++) {
            activities.add(activity(tick, types[index % types.length]));
        }
        List<ParticipantActivitySignal> recent = new ArrayList<>();
        for (int index = 0; index < recentCount; index++) {
            recent.add(activity(tick, types[index % types.length]));
        }
        return new FormalTradingWorkspaceView(
                base.trading(),
                new PublicMarketIntelligenceView(tick, symbol, signals,
                        recentSignals(signals, recentCount), List.of(), List.of(),
                        Math.max(1, recentCount)),
                new ParticipantActivityView(tick, activities, recent,
                        List.of(), List.of(), Math.max(1, recentCount)));
    }

    private static List<MarketSignal> marketSignals(long tick) {
        List<MarketSignal> result = new ArrayList<>();
        for (MarketSignalType type : MarketSignalType.values()) {
            MarketSignalBias bias = type == MarketSignalType.LIQUIDITY_THINNESS
                    ? MarketSignalBias.SELL_PRESSURE : MarketSignalBias.UP;
            result.add(new MarketSignal(type, tick, tick, tick, tick + 30,
                    SignalFreshness.CURRENT, bias, MarketSignalCondition.NORMAL,
                    SignalStrength.MODERATE, SignalEvidenceQuality.HIGH,
                    switch (type) {
                        case PRICE_TREND -> StockMainAction.model.intelligence.SignalExplanationKey.PRICE_RECENT_TREND;
                        case VOLATILITY_CONDITION -> StockMainAction.model.intelligence.SignalExplanationKey.VOLATILITY_RELATIVE_BASELINE;
                        case VOLUME_SURGE -> StockMainAction.model.intelligence.SignalExplanationKey.VOLUME_RELATIVE_BASELINE;
                        case TRADE_FLOW_PRESSURE -> StockMainAction.model.intelligence.SignalExplanationKey.TRADE_FLOW_AGGREGATE;
                        case ORDER_BOOK_IMBALANCE -> StockMainAction.model.intelligence.SignalExplanationKey.ORDER_BOOK_VISIBLE_DEPTH;
                        case SPREAD_CONDITION -> StockMainAction.model.intelligence.SignalExplanationKey.SPREAD_IN_TICKS;
                        case LIQUIDITY_THINNESS -> StockMainAction.model.intelligence.SignalExplanationKey.LIQUIDITY_RELATIVE_BASELINE;
                        case LARGE_TRADE_ACTIVITY -> StockMainAction.model.intelligence.SignalExplanationKey.LARGE_TRADE_RELATIVE_BASELINE;
                    }, new SignalEvidence(tick, tick, 1)));
        }
        return result;
    }

    private static List<MarketSignal> recentSignals(List<MarketSignal> signals, int count) {
        if (count <= 0) return List.of();
        List<MarketSignal> result = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            result.add(signals.get(index % signals.size()));
        }
        return result;
    }

    private static ParticipantActivitySignal activity(long tick, ParticipantActivityType type) {
        ParticipantActivityBias bias = type == ParticipantActivityType.CONCENTRATED_SELLING_ACTIVITY
                ? ParticipantActivityBias.SELL_SIDE : ParticipantActivityBias.BUY_SIDE;
        ParticipantActivityExplanationKey explanation = switch (type) {
            case LARGE_CAPITAL_ACTIVITY -> ParticipantActivityExplanationKey.LARGE_CAPITAL_PUBLIC_PRESSURE;
            case MOMENTUM_CHASING_ACTIVITY -> ParticipantActivityExplanationKey.MOMENTUM_PRICE_VOLUME_FLOW;
            case ABSORPTION_ACTIVITY -> ParticipantActivityExplanationKey.ABSORPTION_PRESSURE_WITH_LIMITED_PRICE_MOVE;
            case CONCENTRATED_SELLING_ACTIVITY -> ParticipantActivityExplanationKey.CONCENTRATED_SELLING_PUBLIC_PRESSURE;
            case LIQUIDITY_PROVISION_ACTIVITY -> ParticipantActivityExplanationKey.LIQUIDITY_PROVISION_TIGHT_BALANCED_BOOK;
            case LIQUIDITY_WITHDRAWAL_ACTIVITY -> ParticipantActivityExplanationKey.LIQUIDITY_WITHDRAWAL_THIN_WIDE_BOOK;
        };
        return new ParticipantActivitySignal(type, bias, SignalStrength.STRONG,
                SignalEvidenceQuality.HIGH,
                StockMainAction.model.intelligence.activity.ParticipantAttributionLevel.UNKNOWN,
                tick, tick, tick + 30, SignalFreshness.CURRENT,
                List.of(new ParticipantActivityEvidenceRef(
                        MarketSignalType.PRICE_TREND, tick, MarketSignalBias.UP,
                        MarketSignalCondition.NORMAL, SignalStrength.STRONG,
                        SignalEvidenceQuality.HIGH)), explanation);
    }

    private static JPanel productionHost(TradingDesktopPanel panel, Dimension size) {
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("正式交易", panel);
        tabs.setSelectedComponent(panel);
        MainWindowShell shell = new MainWindowShell(tabs);
        shell.add(new MainDashboardStrip(), BorderLayout.NORTH);
        JPanel host = new JPanel(new BorderLayout());
        host.add(shell, BorderLayout.CENTER);
        host.setSize(size);
        return host;
    }

    private static Dimension resized(Dimension original) {
        return original.width == 1920
                ? new Dimension(1600, 900) : new Dimension(1920, 1080);
    }

    private static void selectIntelligence(TradingDesktopPanel panel) {
        selectTab(panel, 3);
    }

    private static void selectTab(TradingDesktopPanel panel, int index) {
        JComponent tabs = findComponent(panel, "trading-detail-tabs");
        ((JTabbedPane) tabs).setSelectedIndex(index);
    }

    private static JComponent findComponent(Component component, String name) {
        if (component instanceof JComponent candidate && name.equals(candidate.getName())) {
            return candidate;
        }
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                JComponent found = findComponent(child, name);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static int countComponents(Component component) {
        int result = 1;
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) result += countComponents(child);
        }
        return result;
    }

    private static void layoutAll(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container childContainer) layoutAll(childContainer);
        }
    }
}
