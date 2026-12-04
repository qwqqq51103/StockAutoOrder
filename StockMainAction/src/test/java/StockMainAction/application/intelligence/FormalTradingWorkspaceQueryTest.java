package StockMainAction.application.intelligence;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.application.formal.FormalTradingQueryFacade;
import StockMainAction.application.formal.FormalTradingWorkspaceView;
import StockMainAction.model.StockMarketModel;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

public class FormalTradingWorkspaceQueryTest {
    // The workspace aggregate is intentionally tested at the formal query boundary.
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void careerWorkspaceUsesCurrentGenerationAndRebasesStaleCursor() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(801L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            assertTrue(model.openCareerMarket());
            runtime.runSimulationTick();
            long generation = runtime.currentGeneration().value();
            FormalTradingQueryFacade facade = new FormalTradingQueryFacade(runtime);
            FormalTradingWorkspaceView workspace = facade.readWorkspace(
                    new PlayerPublicTransitionCursor(generation + 1L, Long.MAX_VALUE));
            FormalTradingWorkspaceView fromStart = facade.readWorkspace(
                    PlayerPublicTransitionCursor.atStart(generation));

            assertEquals(generation, workspace.generation());
            assertEquals(generation, workspace.trading().generation());
            assertEquals(generation, workspace.publicTransitionHistory().generation());
            assertEquals(generation, workspace.publicTransitionHistory().nextCursor().generation());
            assertEquals(generation, workspace.playerResearch().generation());
            assertEquals(model.getTimeStep(), workspace.sourceTick());
            assertEquals(workspace.sourceTick(), workspace.trading().tick());
            assertEquals((long) workspace.sourceTick(), workspace.marketIntelligence().sourceTick());
            assertEquals((long) workspace.sourceTick(), workspace.participantActivity().sourceTick());
            assertEquals((long) workspace.sourceTick(), workspace.publicTransitionHistory().sourceTick());
            assertEquals((long) workspace.sourceTick(), workspace.playerResearch().sourceTick());
            assertEquals(workspace.trading().session().symbol(), workspace.marketIntelligence().symbol());
            assertEquals(fromStart.publicTransitionHistory(), workspace.publicTransitionHistory());
            assertTrue(workspace.publicTransitionHistory().records().stream()
                    .allMatch(record -> record.generation() == generation));
            assertTrue(workspace.toString().indexOf("StockMarketModel") < 0);
            assertTrue(workspace.toString().indexOf("UserAccount") < 0);
            assertTrue(workspace.toString().indexOf("Belief") < 0);
            assertTrue(workspace.toString().indexOf("Goal") < 0);
        }
    }

    @Test
    public void workspaceCapturesTradingAndIntelligenceAtOneTick() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FormalTradingQueryFacade facade = new FormalTradingQueryFacade(runtime);
            FormalTradingWorkspaceView workspace;
            try {
                workspace = (FormalTradingWorkspaceView) FormalTradingQueryFacade.class
                        .getMethod("readWorkspace").invoke(facade);
            } catch (ReflectiveOperationException exception) {
                throw new AssertionError("formal workspace query seam is unavailable", exception);
            }

            assertEquals(workspace.trading().tick(), workspace.sourceTick());
            assertEquals(workspace.trading().session().symbol(), workspace.marketIntelligence().symbol());
            assertEquals(workspace.sourceTick(), workspace.participantActivity().sourceTick());
            assertEquals(workspace.generation(), workspace.playerResearch().generation());
            assertEquals(workspace.sourceTick(), workspace.playerResearch().sourceTick());
            assertTrue(workspace.playerResearch().hypotheses().isEmpty());
            assertEquals(workspace.marketIntelligence(), facade.readMarketIntelligence());
            assertTrue(workspace.toString().indexOf("StockMarketModel") < 0);
            assertTrue(workspace.toString().indexOf("UserAccount") < 0);
            assertTrue(workspace.toString().indexOf("Belief") < 0);
            assertTrue(workspace.toString().indexOf("Goal") < 0);
        }
    }
}
