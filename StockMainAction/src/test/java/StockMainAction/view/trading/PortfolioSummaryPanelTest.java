package StockMainAction.view.trading;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import StockMainAction.application.formal.FormalTradingViewSnapshot;
import StockMainAction.application.formal.FormalTradingViewSnapshot.PlayerAccount;
import StockMainAction.application.formal.FormalTradingViewSnapshot.SessionView;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.util.List;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.junit.Test;

public class PortfolioSummaryPanelTest {
    @Test
    public void accountSummaryUsesFourStructuredProjectionValues() throws Exception {
        PortfolioSummaryPanel[] panel = new PortfolioSummaryPanel[1];
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new PortfolioSummaryPanel();
            panel[0].apply(snapshot());
        });

        JPanel summary = findPanel(panel[0], "trading-account-summary");
        assertNotNull(summary);
        assertEquals(8, summary.getComponentCount());
        String text = visibleText(summary);
        assertTrue(text.contains("可用現金"));
        assertTrue(text.contains("凍結現金"));
        assertTrue(text.contains("可用股數"));
        assertTrue(text.contains("凍結股數"));
        assertTrue(text.contains("NT$10,000,000"));
        assertTrue(text.contains("1,000 股"));
        assertTrue(!text.contains("總資產"));
    }

    @Test
    public void emptyHoldingsUsesCompactPlayerFacingState() throws Exception {
        PortfolioSummaryPanel[] panel = new PortfolioSummaryPanel[1];
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new PortfolioSummaryPanel();
            panel[0].apply(snapshot(new PlayerAccount(
                    10_000_000, 0, 10_000_000, 0, 0, 0, 10_000_000, 0)));
        });
        assertTrue(visibleText(panel[0]).contains("目前沒有持股"));
    }

    @Test
    public void minimumModeKeepsAccountSummaryInsidePanelWithoutTitleOverlap() throws Exception {
        PortfolioSummaryPanel[] panel = new PortfolioSummaryPanel[1];
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new PortfolioSummaryPanel();
            panel[0].apply(snapshot());
            panel[0].setResponsiveMode(TradingDesktopLayoutPolicy.Mode.MINIMUM);
            panel[0].setSize(new Dimension(1104, 67));
            panel[0].doLayout();
        });

        JPanel summary = findPanel(panel[0], "trading-account-summary");
        JLabel title = (JLabel) findComponent(panel[0], "trading-portfolio-title");
        assertNotNull(summary);
        assertNotNull(title);
        assertFalse("minimum mode must not overlap the fixed account summary", title.isVisible());
        assertTrue("account summary must stay within the contracted panel",
                summary.getY() >= 0
                        && summary.getY() + summary.getHeight() <= panel[0].getHeight());
    }

    private static JPanel findPanel(Component component, String name) {
        if (component instanceof JPanel panel && name.equals(panel.getName())) return panel;
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                JPanel found = findPanel(child, name);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static Component findComponent(Component component, String name) {
        if (component instanceof javax.swing.JComponent swingComponent
                && name.equals(swingComponent.getName())) {
            return swingComponent;
        }
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                Component found = findComponent(child, name);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static String visibleText(Component component) {
        StringBuilder text = new StringBuilder();
        if (component instanceof JLabel label) text.append(label.getText()).append('\n');
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) text.append(visibleText(child));
        }
        return text.toString();
    }

    private static FormalTradingViewSnapshot snapshot() {
        return snapshot(new PlayerAccount(
                10_000_000, 0, 10_000_000, 1_000, 25, 1_025, 10_000_000, 7.02));
    }

    private static FormalTradingViewSnapshot snapshot(PlayerAccount account) {
        return new FormalTradingViewSnapshot(
                new SessionView(1, 1, 0, "台積電"),
                new FormalTradingViewSnapshot.MarketSummary(
                        7.02, 7.02, 0, 0, 1_000, 10, 7.01, 100, 7.02, 80,
                        7.02, 7.02, 0.2, 50, 0),
                account, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    }
}
