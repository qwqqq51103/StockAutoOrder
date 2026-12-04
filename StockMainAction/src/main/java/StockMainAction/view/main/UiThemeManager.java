package StockMainAction.view.main;

import StockMainAction.view.ui.UiTokens;
import java.awt.Color;
import java.awt.Component;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/** Applies and reliably restores the application theme defaults. */
public final class UiThemeManager {
    private static final Map<String, Color> DARK_COLORS = UiTokens.darkDefaults();
    private static final Map<String, Color> LIGHT_COLORS = UiTokens.lightDefaults();

    private final Map<String, Object> originals = new LinkedHashMap<>();

    public UiThemeManager() {
        DARK_COLORS.keySet().forEach(key -> originals.put(key, UIManager.get(key)));
    }

    public void apply(boolean dark, Component root) {
        if (dark) DARK_COLORS.forEach(UIManager::put);
        else originals.forEach(UIManager::put);
        if (root != null) SwingUtilities.updateComponentTreeUI(root);
    }

    /** Applies the explicit product light palette without changing legacy restore semantics. */
    public void applyLight(Component root) {
        LIGHT_COLORS.forEach(UIManager::put);
        if (root != null) SwingUtilities.updateComponentTreeUI(root);
    }

    Object originalValue(String key) {
        return originals.get(key);
    }
}
