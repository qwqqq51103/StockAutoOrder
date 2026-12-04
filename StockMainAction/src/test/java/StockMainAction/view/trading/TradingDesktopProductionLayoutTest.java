package StockMainAction.view.trading;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.application.formal.FormalTradingCommandGateway;
import StockMainAction.application.formal.FormalTradingQueryFacade;
import StockMainAction.model.StockMarketModel;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.repository.FileGameSaveRepository;
import StockMainAction.persistence.service.GameSessionPersistenceService;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.view.main.MainDashboardStrip;
import StockMainAction.view.main.MainWindowShell;
import StockMainAction.view.ui.UiTokens;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingUtilities;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * Production-host layout regression for the native TradingDesktop composition.
 * This verifies geometry contracts rather than pixel-perfect rendering.
 */
public class TradingDesktopProductionLayoutTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);
    private static final Dimension[] PRODUCTION_SIZES = {
        new Dimension(2560, 1440),
        new Dimension(1920, 1080),
        new Dimension(1600, 900),
        new Dimension(1440, 900),
        new Dimension(1366, 768),
    };

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void productionHostKeepsBothFiveLevelBooksVisibleAtSupportedSizes() throws Exception {
        Path directory = temporaryFolder.newFolder("production-layout-saves").toPath();
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            runtime.runSimulationTick();
            GameSessionPersistenceService persistence = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(),
                    new FileGameSaveRepository(directory), CLOCK);

            SwingUtilities.invokeAndWait(() -> {
                TradingDesktopPanel panel = new TradingDesktopPanel(
                        runtime, new FormalTradingQueryFacade(runtime),
                        new FormalTradingCommandGateway(runtime, persistence));
                try {
                    for (Dimension size : PRODUCTION_SIZES) {
                         JPanel host = productionHost(panel, size);
                         layoutAll(host);
                         panel.applyResponsiveLayoutForTest();
                         layoutAll(host);
                         JTabbedPane detailTabs = (JTabbedPane) findComponent(
                                 panel, "trading-detail-tabs");
                         detailTabs.setSelectedIndex(3);
                         panel.applyResponsiveLayoutForTest();
                         layoutAll(host);
                         assertProductionGeometry(panel, size);
                    }
                } finally {
                    panel.close();
                }
            });
        }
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

    private static void assertProductionGeometry(TradingDesktopPanel panel, Dimension size) {
        JTable sell = findTable(panel, "trading-order-book-sell");
        JTable buy = findTable(panel, "trading-order-book-buy");
        JScrollPane sellScroll = scrollAncestor(sell);
        JScrollPane buyScroll = scrollAncestor(buy);
        JComponent orderBook = findComponent(panel, "trading-order-book");
        JComponent orderEntry = findComponent(panel, "trading-order-entry");
        JComponent submit = findComponent(panel, "demo-submit-order");
        JComponent detailTabs = findComponent(panel, "trading-detail-tabs");
        JComponent chart = findComponent(panel, "market-chart");
        JComponent intelligence = findComponent(panel, "market-intelligence-panel");

        assertTrue(size + ": production panel must be laid out", panel.getWidth() > 0);
        assertTrue(size + ": chart must remain visible", chart.getWidth() > 0 && chart.getHeight() > 0);
        assertEquals(size + ": sell row count", 5, sell.getRowCount());
        assertEquals(size + ": buy row count", 5, buy.getRowCount());
        assertEquals(size + ": sell scrollbar policy",
                ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER,
                sellScroll.getVerticalScrollBarPolicy());
        assertEquals(size + ": buy scrollbar policy",
                ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER,
                buyScroll.getVerticalScrollBarPolicy());

        int sellRowsHeight = sell.getRowHeight() * sell.getRowCount();
        int buyRowsHeight = buy.getRowHeight() * buy.getRowCount();
        assertTrue(size + ": sell viewport must contain all five rows, actual="
                + sellScroll.getViewport().getExtentSize().height + ", required=" + sellRowsHeight
                + ", orderBook=" + bounds(orderBook) + ", side="
                + bounds(findComponent(panel, "trading-order-side")) + ", top="
                + bounds(findComponent(panel, "trading-main-split")) + ", body="
                + bounds(findComponent(panel, "trading-body-split")) + ", scroll="
                + bounds(sellScroll) + ", viewport="
                + sellScroll.getViewport().getExtentSize(),
                sellScroll.getViewport().getExtentSize().height >= sellRowsHeight);
        assertTrue(size + ": buy viewport must contain all five rows, actual="
                + buyScroll.getViewport().getExtentSize().height + ", required=" + buyRowsHeight,
                buyScroll.getViewport().getExtentSize().height >= buyRowsHeight);
        assertTrue(size + ": OrderBook must not collapse to its title/header only",
                orderBook.getHeight() >= sellRowsHeight + UiTokens.TABLE_HEADER_HEIGHT - 1);
        assertTrue(size + ": OrderEntry must remain visible", orderEntry.getHeight() > 0);
        assertTrue(size + ": OrderEntry submit action must remain visible",
                submit.isVisible() && submit.getHeight() > 0);
        assertTrue(size + ": lower detail tabs must remain reachable",
                detailTabs.getHeight() > 0);
        assertTrue(size + ": active intelligence panel must remain usable",
                intelligence.getWidth() > 0 && intelligence.getHeight() > 0);
        assertNonNegativeBounds(panel);
    }

    private static JTable findTable(Component component, String name) {
        JComponent found = findComponent(component, name);
        return (JTable) found;
    }

    private static JScrollPane scrollAncestor(Component component) {
        Component current = component;
        while (current != null) {
            if (current instanceof JScrollPane) return (JScrollPane) current;
            current = current.getParent();
        }
        throw new AssertionError("missing scroll pane for " + component);
    }

    private static JComponent findComponent(Component component, String name) {
        if (component instanceof JComponent && name.equals(((JComponent) component).getName())) {
            return (JComponent) component;
        }
        if (component instanceof Container) {
            for (Component child : ((Container) component).getComponents()) {
                JComponent found = findComponent(child, name);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void layoutAll(Container container) {
        // Exercise the same layout path used by a resized native host.
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container) layoutAll((Container) child);
        }
    }

    private static String bounds(Component component) {
        return component == null ? "missing" : component.getBounds().toString();
    }

    private static void assertNonNegativeBounds(Component component) {
        if (!component.isVisible()) return;
        assertTrue("negative component bounds: " + component,
                component.getX() >= 0 && component.getY() >= 0
                        && component.getWidth() >= 0 && component.getHeight() >= 0);
        if (component instanceof Container) {
            for (Component child : ((Container) component).getComponents()) {
                assertNonNegativeBounds(child);
            }
        }
    }
}
