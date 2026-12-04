package StockMainAction.view.ui;

import javax.swing.UIManager;

/** Installs the one application Look-and-Feel policy at application startup. */
public final class UiThemeBootstrap {
    private UiThemeBootstrap() {
    }

    /**
     * Preserve the current product default (dark FlatLaf), with a system LAF
     * fallback for environments where FlatLaf cannot be installed.
     *
     * @return {@code true} when a requested/default LAF was installed
     */
    public static boolean installDefault() {
        try {
            UIManager.setLookAndFeel("com.formdev.flatlaf.FlatDarkLaf");
            return true;
        } catch (Exception ignored) {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
                return true;
            } catch (Exception ignoredAgain) {
                return false;
            }
        }
    }
}
