package StockMainAction.view.trading;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.util.Locale;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import org.junit.Test;

public class TradingDetailPanelTest {
    @Test
    public void emptyDetailsUseCompactPlayerFacingStates() throws Exception {
        TradingDetailPanel[] panel = new TradingDetailPanel[1];
        SwingUtilities.invokeAndWait(() -> panel[0] = new TradingDetailPanel(
                new PortfolioSummaryPanel(), orderId -> { }));

        String text = visibleText(panel[0]).toLowerCase(Locale.ROOT);
        assertTrue(text.contains("目前沒有未成交委託"));
        assertTrue(text.contains("尚無成交紀錄"));
        assertTrue(text.contains("目前沒有市場資訊"));
        assertTrue(text.contains("目前沒有可顯示的市場參與者"));
        assertTrue(text.contains("目前沒有公開事件"));
        assertTrue(text.contains("存檔不包含，載入或關閉會清除"));
        assertTrue(text.contains("玩家自己的判斷"));
        assertTrue(text.contains("新增假設"));
        assertNotNull(panel[0].playerResearchPanel());
        JButton cancel = findButton(panel[0], "取消選取委託");
        assertFalse(cancel.isVisible());
    }

    private static String visibleText(Component component) {
        StringBuilder text = new StringBuilder();
        if (component instanceof JLabel label) text.append(label.getText()).append('\n');
        if (component instanceof JTextArea area) text.append(area.getText()).append('\n');
        if (component instanceof JButton button) text.append(button.getText()).append('\n');
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) text.append(visibleText(child));
        }
        return text.toString();
    }

    private static JButton findButton(Component component, String expected) {
        if (component instanceof JButton button && expected.equals(button.getText())) return button;
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                JButton found = findButton(child, expected);
                if (found != null) return found;
            }
        }
        return null;
    }
}
