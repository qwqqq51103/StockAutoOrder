package StockMainAction.view.ui;

import java.awt.Color;
import java.awt.Font;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.UIManager;

/**
 * Small, dependency-free presentation token set shared by the player-facing
 * Swing surfaces.  These tokens describe presentation only; they are not
 * market or accounting values.
 */
public final class UiTokens {
    public static final int SPACE_1 = 4;
    public static final int SPACE_2 = 8;
    public static final int SPACE_3 = 12;
    public static final int SPACE_4 = 16;
    public static final int SPACE_5 = 24;

    public static final int TABLE_ROW_HEIGHT = 24;
    public static final int TABLE_HEADER_HEIGHT = 26;
    public static final int COMPACT_TABLE_ROW_HEIGHT = 22;
    public static final int FIELD_HEIGHT = 28;
    public static final int ACCOUNT_SUMMARY_HEIGHT = 58;
    public static final int DETAIL_EMPTY_PADDING = 8;
    public static final int FORMAL_MIN_WIDTH = 1_120;
    public static final int FORMAL_MIN_HEIGHT = 720;

    /** Taiwan market convention: rise/buy is red and fall/sell is green. */
    public static final Color MARKET_UP = new Color(198, 40, 40);
    public static final Color MARKET_DOWN = new Color(46, 125, 50);
    public static final Color MARKET_NEUTRAL = new Color(96, 96, 96);
    public static final Color INFO = new Color(30, 105, 170);
    public static final Color SUCCESS = new Color(46, 125, 50);
    public static final Color WARNING = new Color(180, 110, 0);
    public static final Color ERROR = new Color(183, 28, 28);

    public static final Color LIGHT_SURFACE = new Color(246, 248, 250);
    public static final Color LIGHT_PANEL = new Color(252, 253, 254);
    public static final Color LIGHT_ELEVATED = new Color(241, 244, 247);
    public static final Color LIGHT_INPUT = Color.WHITE;
    public static final Color LIGHT_SELECTION = new Color(210, 225, 245);
    public static final Color LIGHT_BORDER = new Color(210, 210, 210);
    public static final Color DIVIDER = new Color(200, 200, 200);
    public static final Color LIGHT_TEXT = new Color(35, 35, 35);
    public static final Color LIGHT_MUTED_TEXT = new Color(95, 95, 95);

    public static final Color DARK_SURFACE = new Color(42, 42, 42);
    public static final Color DARK_PANEL = new Color(50, 50, 50);
    public static final Color DARK_ELEVATED = new Color(62, 62, 62);
    public static final Color DARK_INPUT = new Color(38, 38, 38);
    public static final Color DARK_SELECTION = new Color(75, 95, 125);
    public static final Color DARK_BORDER = new Color(90, 90, 90);
    public static final Color DARK_TEXT = new Color(225, 225, 225);
    public static final Color DARK_MUTED_TEXT = new Color(175, 175, 175);

    public static final Font BODY_FONT = new Font("Microsoft JhengHei", Font.PLAIN, 13);
    public static final Font BODY_BOLD_FONT = BODY_FONT.deriveFont(Font.BOLD);
    public static final Font SECTION_FONT = BODY_FONT.deriveFont(Font.BOLD, 14f);
    public static final Font MARKET_VALUE_FONT = BODY_FONT.deriveFont(Font.BOLD, 18f);
    public static final Font NUMERIC_FONT = new Font(Font.MONOSPACED, Font.PLAIN, 13);

    private UiTokens() {
    }

    public static Palette palette(boolean dark) {
        return dark ? Palette.DARK : Palette.LIGHT;
    }

    public static Palette currentPalette() {
        Object background = UIManager.get("Panel.background");
        boolean dark = background instanceof Color color
                && color.getRed() + color.getGreen() + color.getBlue() < 360;
        return palette(dark);
    }

    /** UIManager defaults used by the existing UiThemeManager compatibility API. */
    public static Map<String, Color> darkDefaults() {
        Map<String, Color> values = new LinkedHashMap<>();
        values.put("Panel.background", DARK_PANEL);
        values.put("Panel.foreground", DARK_TEXT);
        values.put("Label.foreground", DARK_TEXT);
        values.put("Button.background", DARK_ELEVATED);
        values.put("Button.foreground", DARK_TEXT);
        values.put("TextField.background", DARK_INPUT);
        values.put("TextField.foreground", DARK_TEXT);
        values.put("TextField.caretForeground", DARK_TEXT);
        values.put("TextArea.background", DARK_INPUT);
        values.put("TextArea.foreground", DARK_TEXT);
        values.put("ComboBox.background", DARK_INPUT);
        values.put("ComboBox.foreground", DARK_TEXT);
        values.put("ComboBox.selectionBackground", DARK_SELECTION);
        values.put("ComboBox.selectionForeground", DARK_TEXT);
        values.put("TabbedPane.background", DARK_PANEL);
        values.put("TabbedPane.foreground", DARK_TEXT);
        values.put("TabbedPane.selected", DARK_ELEVATED);
        values.put("ScrollPane.background", DARK_PANEL);
        values.put("Viewport.background", DARK_PANEL);
        values.put("Table.background", DARK_INPUT);
        values.put("Table.foreground", DARK_TEXT);
        values.put("TableHeader.background", DARK_ELEVATED);
        values.put("TableHeader.foreground", DARK_TEXT);
        values.put("Table.selectionBackground", DARK_SELECTION);
        values.put("Table.selectionForeground", Color.WHITE);
        values.put("Table.gridColor", DARK_BORDER);
        return Map.copyOf(values);
    }

    /** Explicit light defaults used by standalone player-facing windows. */
    public static Map<String, Color> lightDefaults() {
        Map<String, Color> values = new LinkedHashMap<>();
        values.put("Panel.background", LIGHT_PANEL);
        values.put("Panel.foreground", LIGHT_TEXT);
        values.put("Label.foreground", LIGHT_TEXT);
        values.put("Button.background", LIGHT_ELEVATED);
        values.put("Button.foreground", LIGHT_TEXT);
        values.put("TextField.background", LIGHT_INPUT);
        values.put("TextField.foreground", LIGHT_TEXT);
        values.put("TextField.caretForeground", LIGHT_TEXT);
        values.put("TextArea.background", LIGHT_INPUT);
        values.put("TextArea.foreground", LIGHT_TEXT);
        values.put("ComboBox.background", LIGHT_INPUT);
        values.put("ComboBox.foreground", LIGHT_TEXT);
        values.put("ComboBox.selectionBackground", LIGHT_SELECTION);
        values.put("ComboBox.selectionForeground", LIGHT_TEXT);
        values.put("TabbedPane.background", LIGHT_PANEL);
        values.put("TabbedPane.foreground", LIGHT_TEXT);
        values.put("TabbedPane.selected", new Color(235, 235, 235));
        values.put("ScrollPane.background", LIGHT_SURFACE);
        values.put("Viewport.background", LIGHT_PANEL);
        values.put("Table.background", LIGHT_INPUT);
        values.put("Table.foreground", LIGHT_TEXT);
        values.put("TableHeader.background", LIGHT_ELEVATED);
        values.put("TableHeader.foreground", LIGHT_TEXT);
        values.put("Table.selectionBackground", LIGHT_SELECTION);
        values.put("Table.selectionForeground", LIGHT_TEXT);
        values.put("Table.gridColor", LIGHT_BORDER);
        return Map.copyOf(values);
    }

    public record Palette(
            Color surface,
            Color panel,
            Color elevated,
            Color input,
            Color border,
            Color text,
            Color mutedText,
            Color selection) {
        private static final Palette LIGHT = new Palette(
                LIGHT_SURFACE, LIGHT_PANEL, LIGHT_ELEVATED, LIGHT_INPUT, LIGHT_BORDER,
                LIGHT_TEXT, LIGHT_MUTED_TEXT, LIGHT_SELECTION);
        private static final Palette DARK = new Palette(
                DARK_SURFACE, DARK_PANEL, DARK_ELEVATED, DARK_INPUT, DARK_BORDER,
                DARK_TEXT, DARK_MUTED_TEXT, DARK_SELECTION);

        public Palette {
            if (surface == null || panel == null || elevated == null || input == null
                    || border == null || text == null || mutedText == null || selection == null) {
                throw new NullPointerException("palette colors");
            }
        }
    }
}
