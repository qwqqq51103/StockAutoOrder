package StockMainAction.view;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import StockMainAction.controller.StockMarketController;
import StockMainAction.model.StockMarketModel;
import StockMainAction.view.trading.TradingDesktopLayoutTrace;
import StockMainAction.view.trading.TradingDesktopPanel;
import java.awt.GraphicsEnvironment;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.SwingUtilities;
import org.junit.Assume;
import org.junit.Test;

/**
 * Verifies the opt-in trace path at the actual MainView production seam.
 * Native window cases are skipped by the Maven headless test profile.
 */
public class MainViewLayoutTraceEnablementTest {

    @Test
    public void propertyAbsentDisablesTraceAndMenuGate() {
        withProperty(null, () -> {
            assertFalse(TradingDesktopLayoutTrace.propertyEnabled());
            assertFalse(MainView.layoutTraceMenuEnabled());
            assertFalse(new TradingDesktopLayoutTrace().enabled());
        });
    }

    @Test
    public void propertyFalseDisablesTraceAndMenuGate() {
        withProperty("false", () -> {
            assertFalse(TradingDesktopLayoutTrace.propertyEnabled());
            assertFalse(MainView.layoutTraceMenuEnabled());
            assertFalse(new TradingDesktopLayoutTrace().enabled());
        });
    }

    @Test
    public void propertyTrueEnablesTraceAndMenuGate() {
        withProperty("true", () -> {
            assertTrue(TradingDesktopLayoutTrace.propertyEnabled());
            assertTrue(MainView.layoutTraceMenuEnabled());
            assertTrue(new TradingDesktopLayoutTrace().enabled());
        });
    }

    @Test
    public void productionMainViewAddsTraceExportToExistingToolsMenu() throws Exception {
        Assume.assumeFalse("Native desktop UI is unavailable", GraphicsEnvironment.isHeadless());
        Path export = Files.createTempFile("stockgame-layout-trace", ".txt");
        withProperty("true", () -> runOnEdt(() -> {
            MainView mainView = new MainView();
            StockMarketController controller = new StockMarketController(
                    new StockMarketModel(42L, Clock.systemUTC()),
                    mainView, new ControlView());
            try {
                JMenuItem item = mainView.layoutTraceExportItemForTest();
                assertNotNull("production trace export action must be installed", item);
                assertEquals("匯出版面追蹤…", item.getText());
                JMenuItem clearItem = mainView.layoutTraceClearItemForTest();
                assertNotNull("production trace clear action must be installed", clearItem);
                assertEquals("清除版面追蹤", clearItem.getText());
                assertNotNull("production panel must own the active tracer",
                        mainView.productionTradingDesktopPanelForTest());
                assertTrue(mainView.productionTradingDesktopPanelForTest().layoutTraceEnabled());

                JMenu tools = findMenu(mainView.getJMenuBar(), "工具");
                assertNotNull("existing 工具 menu must remain the owner", tools);
                assertTrue(containsItem(tools, item));

                mainView.exportLayoutTraceToForTest(export);
                assertTrue(Files.readString(export).contains("enabled=true"));
            } finally {
                controller.close();
                mainView.dispose();
            }
        }));
        Files.deleteIfExists(export);
    }

    @Test
    public void productionMainViewDoesNotAddTraceMenuWhenPropertyIsFalse() throws Exception {
        Assume.assumeFalse("Native desktop UI is unavailable", GraphicsEnvironment.isHeadless());
        withProperty("false", () -> runOnEdt(() -> {
            MainView mainView = new MainView();
            try {
                assertNull(mainView.layoutTraceExportItemForTest());
                assertFalse(new TradingDesktopLayoutTrace().enabled());
            } finally {
                mainView.dispose();
            }
        }));
    }

    private static JMenu findMenu(JMenuBar menuBar, String title) {
        for (int index = 0; index < menuBar.getMenuCount(); index++) {
            JMenu menu = menuBar.getMenu(index);
            if (menu != null && title.equals(menu.getText())) return menu;
        }
        return null;
    }

    private static boolean containsItem(JMenu menu, JMenuItem expected) {
        for (int index = 0; index < menu.getItemCount(); index++) {
            if (menu.getItem(index) == expected) return true;
        }
        return false;
    }

    private static void withProperty(String value, ThrowingRunnable action) {
        String previous = System.getProperty(TradingDesktopLayoutTrace.ENABLE_PROPERTY);
        try {
            if (value == null) System.clearProperty(TradingDesktopLayoutTrace.ENABLE_PROPERTY);
            else System.setProperty(TradingDesktopLayoutTrace.ENABLE_PROPERTY, value);
            action.run();
        } catch (Exception exception) {
            throw new AssertionError(exception);
        } finally {
            if (previous == null) System.clearProperty(TradingDesktopLayoutTrace.ENABLE_PROPERTY);
            else System.setProperty(TradingDesktopLayoutTrace.ENABLE_PROPERTY, previous);
        }
    }

    private static void runOnEdt(ThrowingRunnable action) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) {
            action.run();
            return;
        }
        SwingUtilities.invokeAndWait(() -> {
            try {
                action.run();
            } catch (Exception exception) {
                throw new AssertionError(exception);
            }
        });
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
