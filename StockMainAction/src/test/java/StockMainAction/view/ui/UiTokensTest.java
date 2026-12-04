package StockMainAction.view.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.util.Map;
import org.junit.Test;

public class UiTokensTest {
    @Test
    public void palettesKeepTradingSemanticsAndDifferentSurfaces() {
        assertEquals(UiTokens.MARKET_UP, UiTokens.MARKET_UP);
        assertEquals(UiTokens.MARKET_DOWN, UiTokens.MARKET_DOWN);
        assertNotEquals(UiTokens.palette(false).surface(), UiTokens.palette(true).surface());
        assertNotEquals(UiTokens.palette(false).panel(), UiTokens.palette(false).elevated());
        assertNotEquals(UiTokens.palette(false).input(), UiTokens.palette(true).input());
        assertNotEquals(UiTokens.palette(false).elevated(), UiTokens.palette(true).elevated());
        assertTrue(UiTokens.FORMAL_MIN_WIDTH > 1_000);
    }

    @Test
    public void darkDefaultsAreAStableCompatibilityMap() {
        Map<String, Color> defaults = UiTokens.darkDefaults();
        assertEquals(UiTokens.DARK_PANEL, defaults.get("Panel.background"));
        assertEquals(UiTokens.DARK_TEXT, defaults.get("Label.foreground"));
        try {
            defaults.put("Panel.background", Color.BLACK);
        } catch (UnsupportedOperationException expected) {
            return;
        }
        throw new AssertionError("token defaults must be immutable");
    }
}
