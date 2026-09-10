package StockMainAction.model.game;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.StockMarketModel;
import java.time.Clock;
import java.util.List;
import org.junit.Test;

public class GameFeatureTest {
    @Test
    public void loadSettingsFromArgs() {
        GameSettings settings = GameSettings.load(new String[] {
                "--seed=12345",
                "--mode=pro",
                "--speed=fast",
                "--ai-api=true",
                "--elite-bots=2"
        });

        assertEquals(12345L, settings.getSeed());
        assertEquals(GameMode.PRO, settings.getMode());
        assertEquals(SimulationSpeed.FAST, settings.getSpeed());
        assertTrue(settings.isAiApiEnabled());
        assertEquals(2, settings.getEliteBotCount());
    }

    @Test
    public void scenarioEventsStartAfterOpeningWindow() {
        ScenarioEventEngine engine = new ScenarioEventEngine(7L);

        assertNull(engine.nextEvent(44));
        assertNotNull(engine.nextEvent(45));
        assertNull(engine.nextEvent(46));
        assertNotNull(engine.nextEvent(45 + Math.max(120, engine.frame().definition().durationTicks())));
    }

    @Test
    public void riskOrderTriggersOnceAndClosesBracket() {
        RiskOrderManager manager = new RiskOrderManager();
        RiskOrder order = manager.addBracketOrder(100.0, 500, 300, 5.0, 10.0, 2.0, true);

        assertTrue(order.isActive());
        assertTrue(manager.evaluate(103.0, 500).isEmpty());
        List<RiskOrder.Trigger> triggers = manager.evaluate(90.0, 500);

        assertEquals(1, triggers.size());
        assertEquals("停損", triggers.get(0).reason());
        assertEquals(300, triggers.get(0).quantity());
        assertTrue(manager.evaluate(80.0, 500).isEmpty());
    }

    @Test
    public void modelSpeedPeriodCanBeChangedWithoutStartingSimulation() {
        try (StockMarketModel model = new StockMarketModel(42L, Clock.systemUTC())) {
            model.setSimulationPeriodMillis(SimulationSpeed.FAST.getPeriodMillis());
            assertEquals(SimulationSpeed.FAST.getPeriodMillis(), model.getSimulationPeriodMillis());
        }
    }
}
