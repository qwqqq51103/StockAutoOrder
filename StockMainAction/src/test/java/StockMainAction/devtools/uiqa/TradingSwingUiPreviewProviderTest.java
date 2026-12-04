package StockMainAction.devtools.uiqa;

import StockMainAction.application.formal.FormalCommandStatus;
import StockMainAction.application.formal.FormalTradingCommandGateway;
import StockMainAction.persistence.session.SessionLifecycleState;
import StockMainAction.view.trading.TradingDesktopPanel;
import StockMainAction.view.ui.UiTokens;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.nio.file.Path;
import java.util.List;
import java.util.ServiceLoader;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Contract tests for the project-specific, side-effect-free Swing preview. */
public class TradingSwingUiPreviewProviderTest {
    @Test
    public void serviceRegistrationExposesTradingPreview() {
        boolean registered = ServiceLoader.load(SwingUiPreviewProvider.class)
                .stream()
                .map(ServiceLoader.Provider::get)
                .anyMatch(provider -> "trading-desktop-preview".equals(provider.id()));
        assertTrue("Trading preview provider must be discoverable", registered);
    }

    @Test
    public void previewRendersPopulatedWorkspaceAcrossResolutionMatrixAndCloses() throws Exception {
        TradingSwingUiPreviewProvider provider = new TradingSwingUiPreviewProvider();
        TradingSwingUiPreviewProvider.PreviewShell[] shellRef =
                new TradingSwingUiPreviewProvider.PreviewShell[1];
        SwingUtilities.invokeAndWait(() ->
                shellRef[0] = (TradingSwingUiPreviewProvider.PreviewShell) provider.createPreview());
        TradingSwingUiPreviewProvider.PreviewShell shell = shellRef[0];
        TradingDesktopPanel panel = shell.tradingPanel();

        awaitSnapshot(panel);
        assertNotNull(panel.latestSnapshot());
        assertNotNull(panel.latestWorkspace());
        assertEquals(5, panel.latestSnapshot().buyLevels().size());
        assertEquals(5, panel.latestSnapshot().sellLevels().size());
        assertEquals(3, panel.latestSnapshot().workingOrders().size());
        assertEquals(3, panel.latestSnapshot().playerTrades().size());
        assertTrue(panel.latestSnapshot().candles().size() >= 30);
        assertEquals(3, panel.latestSnapshot().participants().size());
        assertFalse("preview must not start the market runtime", shell.runtime().isRunning());

        Dimension[] sizes = {
            new Dimension(UiTokens.FORMAL_MIN_WIDTH, UiTokens.FORMAL_MIN_HEIGHT),
            new Dimension(1440, 900),
            new Dimension(1280, 720),
            new Dimension(1366, 768),
            new Dimension(1920, 1080)
        };
        for (Dimension size : sizes) {
            SwingScreenshotRenderer.render(shell, size,
                    Path.of("target", "ui-qa-test-screenshots",
                            "trading-preview-" + size.width + "x" + size.height + ".png"));
            Component bookLevels = findNamed(shell.tradingPanel(), "trading-order-book-levels");
            Component sellLevels = findNamed(shell.tradingPanel(), "trading-order-book-sell");
            assertTrue(size + ": order book content must remain visible: panel="
                            + shell.tradingPanel().getBounds() + ", body="
                            + findNamed(shell.tradingPanel(), "trading-body-split").getBounds()
                            + ", book=" + findNamed(shell.tradingPanel(), "trading-order-book").getBounds()
                            + ", levels=" + bookLevels.getBounds(),
                    bookLevels.getHeight() > 0);
            assertTrue(size + ": sell levels must remain visible: " + sellLevels.getBounds(),
                    sellLevels.getHeight() > 0);
        }

        FormalTradingCommandGateway previewCommands = FormalTradingCommandGateway.preview(
                shell.runtime(), shell::recordPreviewAction);
        var generation = shell.runtime().currentGeneration();
        assertEquals(FormalCommandStatus.ACCEPTED,
                previewCommands.marketBuy(generation, 5).status());
        assertEquals(FormalCommandStatus.CANCELLED,
                previewCommands.cancel(generation, "PV-1001").status());
        assertEquals(2, shell.previewActions().size());
        assertFalse("preview commands must not start the market runtime", shell.runtime().isRunning());

        SwingUtilities.invokeAndWait(shell::close);
        assertEquals(SessionLifecycleState.CLOSED, shell.runtime().lifecycleState());
        shell.close();
    }

    private static void awaitSnapshot(TradingDesktopPanel panel) throws Exception {
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (panel.latestSnapshot() == null && System.nanoTime() < deadline) {
            SwingUtilities.invokeAndWait(() -> { });
            Thread.sleep(20L);
        }
        assertNotNull("preview workspace must be loaded", panel.latestSnapshot());
    }

    private static Component findNamed(Container root, String name) {
        if (name.equals(root.getName())) return root;
        for (Component child : root.getComponents()) {
            if (name.equals(child.getName())) return child;
            if (child instanceof Container container) {
                try {
                    return findNamed(container, name);
                } catch (IllegalArgumentException ignored) {
                    // Continue searching sibling branches.
                }
            }
        }
        throw new IllegalArgumentException("missing component: " + name);
    }
}
