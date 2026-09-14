package StockMainAction.devtools.workflow.view;

import javax.swing.JLabel;
import java.awt.Font;

/** 以文字加符號呈現狀態，確保不依賴顏色傳遞語意。 */
public final class StatusBadge extends JLabel {
    public StatusBadge() { this("Unknown"); }

    public StatusBadge(String status) {
        setFont(getFont().deriveFont(Font.BOLD));
        setStatus(status);
    }

    public void setStatus(String status) {
        String text = ViewPanelSupport.safe(status);
        setText(ViewPanelSupport.symbolFor(text) + " " + text);
        setToolTipText(text);
    }
}
