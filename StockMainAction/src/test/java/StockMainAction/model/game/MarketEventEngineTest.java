package StockMainAction.model.game;

import org.junit.Test;
import static org.junit.Assert.*;
import static StockMainAction.model.game.MarketEventDefinition.*;
import java.util.*;

public class MarketEventEngineTest {
    @Test public void catalogAndReversalLifecycle() {
        var e = new ScenarioEventEngine(7); e.configureAutomation(false, 120);
        assertEquals(24, e.definitions().size());
        assertEquals(24, e.definitions().stream().map(MarketEventDefinition::id).distinct().count());
        for (var d : e.definitions()) for (Role r : Role.values()) {
            assertNotNull(d.firstPhase().get(r)); assertNotNull(d.secondPhase().get(r));
        }
        e.request("pump_distribution"); var first = e.advance(1);
        assertTrue(first.effect(Role.MAIN_FORCE, "主力").impact().direction() > 0);
        var second = e.advance(100);
        assertEquals(2, second.phase());
        assertTrue(second.effect(Role.MAIN_FORCE, "主力").impact().direction() < 0);
        assertTrue(second.effect(Role.RETAIL, "散戶").impact().direction() > 0);
        assertNull(e.advance(161));
    }
    @Test public void settingsAreSnapshotsAndCancelIsTickBounded() {
        var e = new ScenarioEventEngine(3); e.configureAutomation(false, 120);
        var d = e.definitions().get(0); e.request(d.id()); var f = e.advance(1);
        e.update(new MarketEventDefinition(d.id(), d.title(), d.description(), false, 0, 10, 100, d.firstPhase(), d.secondPhase()));
        assertEquals(d, e.advance(2).definition());
        e.cancel(); assertNotNull(e.frame()); assertNull(e.advance(3));
        e.request(d.id()); assertEquals(10, e.advance(4).definition().durationTicks());
    }
    @Test public void coverageIsStableAndDistributed() {
        var d = MarketEventCatalog.defaults().get(0);
        Map<Role, Impact> impacts = new EnumMap<>(Role.class);
        for (Role r : Role.values()) impacts.put(r, new Impact(.5, 0, 1, 1, 0, 1));
        var custom = new MarketEventDefinition(d.id(), d.title(), d.description(), true, 1, 100, 50, impacts, impacts);
        var f = new ScenarioEventEngine.Frame(custom, 1, 1, 1);
        int count = 0;
        for (int i=0;i<1000;i++) {
            var a = f.effect(Role.RETAIL, "RetailInvestor"+i);
            assertEquals(a, f.effect(Role.RETAIL, "RetailInvestor"+i)); if(a.active()) count++;
        }
        assertTrue(count > 400 && count < 600);
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsNonFiniteImpact() {
        new Impact(1, Double.NaN, 1, 1, 0, 1);
    }
}
