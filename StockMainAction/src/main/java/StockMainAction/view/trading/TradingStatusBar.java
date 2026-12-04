package StockMainAction.view.trading;

import StockMainAction.view.ui.UiTokens;
import StockMainAction.view.ui.UiPresentationSupport;
import java.awt.BorderLayout;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;

/** Player-readable status feedback; internal exception details stay hidden. */
public final class TradingStatusBar extends JPanel {
    private final JLabel label = new JLabel("準備就緒");

    public TradingStatusBar() {
        setName("trading-status-bar");
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        add(label, BorderLayout.CENTER);
        applyPalette();
    }

    public void showInfo(String text) {
        show(text, UiTokens.INFO);
    }

    public void showSuccess(String text) {
        show(text, UiTokens.SUCCESS);
    }

    public void showWarning(String text) {
        show(text, UiTokens.WARNING);
    }

    public void showError(String text) {
        show(text, UiTokens.ERROR);
    }

    public String text() {
        return label.getText();
    }

    public void applyPalette() {
        UiTokens.Palette palette = UiTokens.currentPalette();
        UiPresentationSupport.applyTree(this, palette);
        setBackground(palette.surface());
        label.setForeground(palette.mutedText());
    }

    private void show(String text, java.awt.Color color) {
        label.setText(text == null || text.isBlank() ? "就緒" : text);
        label.setForeground(color);
    }
}
