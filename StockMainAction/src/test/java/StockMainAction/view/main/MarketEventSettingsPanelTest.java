package StockMainAction.view.main;
import StockMainAction.model.game.*;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;
import java.awt.*;

public class MarketEventSettingsPanelTest {
    @Test public void editorPreservesDefaultValues() throws Exception {
        var engine = new ScenarioEventEngine(1);
        SwingUtilities.invokeAndWait(() -> {
            var panel = new MarketEventSettingsPanel(() -> engine);
            try { assertEquals(engine.definitions().get(0), panel.readDefinition()); }
            catch (Exception ex) { throw new AssertionError(ex); }
        });
    }
    @Test public void triggerCancelAndResetButtonsDriveEngine() throws Exception {
        var engine = new ScenarioEventEngine(2); engine.configureAutomation(false, 120);
        SwingUtilities.invokeAndWait(() -> {
            var panel = new MarketEventSettingsPanel(() -> engine);
            button(panel, "套用並觸發").doClick();
            assertTrue(engine.status().contains("等待下一 tick 觸發"));
            assertNotNull(engine.advance(1));
            button(panel, "結束目前事件").doClick();
            assertNull(engine.advance(2));
            var d = engine.definitions().get(0);
            engine.update(new MarketEventDefinition(d.id(),d.title(),d.description(),false,0,10,100,d.firstPhase(),d.secondPhase()));
            button(panel, "重置此事件").doClick();
            assertEquals(MarketEventCatalog.defaults().get(0),engine.definitions().get(0));
        });
    }
    private static javax.swing.JButton button(Container root, String text) {
        for (Component c : root.getComponents()) {
            if (c instanceof javax.swing.JButton b && text.equals(b.getText())) return b;
            if (c instanceof Container child) {
                try { return button(child,text); } catch (AssertionError ignored) { }
            }
        }
        throw new AssertionError("missing button " + text);
    }
}
