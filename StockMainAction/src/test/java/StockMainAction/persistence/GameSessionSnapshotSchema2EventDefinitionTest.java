package StockMainAction.persistence;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.Schema2SnapshotValidationBridge;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.model.game.ScenarioEventEngine;
import StockMainAction.persistence.capture.SnapshotCaptureException;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

/** D2.3 fail-closed coverage for active event definition drift in schema 2. */
public class GameSessionSnapshotSchema2EventDefinitionTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void matchingActiveDefinitionCanBeCapturedButDriftFailsWithoutMutation() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            ScenarioEventEngine engine = model.getMarketEvents();
            MarketEventDefinition original = engine.definitions().stream()
                    .filter(MarketEventDefinition::enabled)
                    .findFirst().orElseThrow();
            engine.request(original.id());
            model.runSimulationTick();
            ScenarioEventEngine.Frame active = engine.frame();
            assertNotNull(active);

            GameSessionSnapshot captured = Schema2SnapshotValidationBridge.capture(model);
            assertEquals(GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2, captured.schemaVersion());
            assertEquals(original.id(), captured.events().active().eventId());

            MarketEventDefinition changed = new MarketEventDefinition(
                    original.id(), original.title() + " changed", original.description(),
                    original.enabled(), original.weight(), original.durationTicks(),
                    original.phaseSwitchPercent(), original.firstPhase(), original.secondPhase());
            engine.update(changed);
            var definitionsBefore = engine.definitions();

            try {
                Schema2SnapshotValidationBridge.capture(model);
                fail("an active event with a changed definition must fail schema-2 capture");
            } catch (SnapshotCaptureException expected) {
                assertEquals(SnapshotCaptureException.Code.INVALID_LIVE_STATE, expected.code());
            }

            assertSame(active, engine.frame());
            assertEquals(definitionsBefore, engine.definitions());
        }
    }
}
