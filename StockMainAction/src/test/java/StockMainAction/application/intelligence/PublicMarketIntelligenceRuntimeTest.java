package StockMainAction.application.intelligence;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import StockMainAction.application.formal.FormalTradingQueryFacade;
import StockMainAction.application.formal.FormalTradingCommandGateway;
import StockMainAction.application.formal.FormalCommandResult;
import StockMainAction.application.formal.FormalCommandStatus;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.repository.FileGameSaveRepository;
import StockMainAction.persistence.service.GameSessionPersistenceService;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.nio.file.Path;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Query-boundary integration and bounded long-run retention evidence. */
public class PublicMarketIntelligenceRuntimeTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void formalQueryCapturesOncePerTickAndReturnsDetachedProjection() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FormalTradingQueryFacade facade = new FormalTradingQueryFacade(runtime);
            PublicMarketIntelligenceView first = facade.readMarketIntelligence();
            PublicMarketIntelligenceView sameTick = facade.readMarketIntelligence();
            assertSame(first, sameTick);
            assertEquals(0L, first.sourceTick());
            assertEquals("台積電", first.symbol());
            assertTrue(first.currentSignals().size() <= 8);
            assertTrue(first.recentTransitions().size() <= 256);

            runtime.runSimulationTick();
            PublicMarketIntelligenceView next = facade.readMarketIntelligence();
            assertNotSame(first, next);
            assertEquals(1L, next.sourceTick());
            assertTrue(next.historySize() <= 256);
            assertTrue(next.toString().indexOf("StockMarketModel") < 0);
            assertTrue(next.toString().indexOf("UserAccount") < 0);
            assertTrue(next.toString().indexOf("Belief") < 0);
            assertTrue(next.toString().indexOf("Goal") < 0);
        }
    }

    @Test
    public void repeatedTicksKeepProjectionHistoryBounded() {
        try (StockMarketModel model = new StockMarketModel(1001L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FormalTradingQueryFacade facade = new FormalTradingQueryFacade(runtime);
            for (int tick = 0; tick < 150; tick++) {
                runtime.runSimulationTick();
                PublicMarketIntelligenceView view = facade.readMarketIntelligence();
                assertEquals(tick + 1L, view.sourceTick());
                assertTrue(view.historySize() <= 256);
                assertTrue(view.currentSignals().size() <= 8);
                assertTrue(view.recentTransitions().size() <= 256);
            }
        }
    }

    @Test
    public void sameSeedProducesExactPublicIntelligenceReplay() {
        try (StockMarketModel firstModel = new StockMarketModel(20260911L, CLOCK);
                GameSessionRuntime firstRuntime = new GameSessionRuntime(firstModel);
                StockMarketModel secondModel = new StockMarketModel(20260911L, CLOCK);
                GameSessionRuntime secondRuntime = new GameSessionRuntime(secondModel)) {
            FormalTradingQueryFacade first = new FormalTradingQueryFacade(firstRuntime);
            FormalTradingQueryFacade second = new FormalTradingQueryFacade(secondRuntime);
            for (int tick = 0; tick < 120; tick++) {
                firstRuntime.runSimulationTick();
                secondRuntime.runSimulationTick();
                assertEquals(first.readMarketIntelligence(), second.readMarketIntelligence());
            }
        }
    }

    @Test
    public void readDoesNotMutateMarketAccountOrTransactionState() {
        try (StockMarketModel model = new StockMarketModel(987654L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FormalTradingQueryFacade facade = new FormalTradingQueryFacade(runtime);
            double price = model.getStock().getPrice();
            var account = model.getUserInvestor().getAccount().snapshot();
            int transactions = model.getTransactionHistory().size();
            facade.readMarketIntelligence();
            assertEquals(price, model.getStock().getPrice(), 0.000001);
            assertEquals(account, model.getUserInvestor().getAccount().snapshot());
            assertEquals(transactions, model.getTransactionHistory().size());
        }
    }

    @Test
    public void loadGenerationResetsDerivedIntelligenceCache() throws Exception {
        Path directory = temporaryFolder.newFolder("intelligence-saves").toPath();
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            GameSessionPersistenceService persistence = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(),
                    new FileGameSaveRepository(directory), CLOCK);
            FormalTradingCommandGateway gateway = new FormalTradingCommandGateway(runtime, persistence);
            FormalTradingQueryFacade facade = new FormalTradingQueryFacade(runtime);
            SessionGeneration generation = runtime.currentGeneration();
            FormalCommandResult<?> saved = gateway.save(generation, "intelligence", "intelligence");
            assertEquals(FormalCommandStatus.SAVED, saved.status());

            runtime.runSimulationTick();
            assertEquals(1L, facade.readMarketIntelligence().sourceTick());
            FormalCommandResult<?> loaded = gateway.load(generation, "intelligence");
            assertEquals(FormalCommandStatus.LOADED, loaded.status());
            assertEquals(2L, runtime.currentGeneration().value());
            PublicMarketIntelligenceView rebound = facade.readMarketIntelligence();
            assertEquals(0L, rebound.sourceTick());
            assertEquals("台積電", rebound.symbol());
            assertTrue(rebound.historySize() <= 256);
        }
    }

    @Test
    public void cursorReadsAreIdempotentAndOldGenerationCannotLeakAfterLoad() throws Exception {
        Path directory = temporaryFolder.newFolder("journal-cursor-saves").toPath();
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FormalTradingQueryFacade facade = new FormalTradingQueryFacade(runtime);
            for (int tick = 0; tick < 40; tick++) runtime.runSimulationTick();

            PlayerPublicTransitionCursor cursor =
                    PlayerPublicTransitionCursor.atStart(runtime.currentGeneration().value());
            var metricsBeforeRead = runtime.publicIntelligenceMetrics();
            var first = runtime.readPublicTransitions(cursor);
            var second = runtime.readPublicTransitions(cursor);
            assertEquals(first, second);
            assertEquals(metricsBeforeRead, runtime.publicIntelligenceMetrics());
            assertTrue(first.records().stream()
                    .allMatch(record -> record.generation() == runtime.currentGeneration().value()));

            GameSessionPersistenceService persistence = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(),
                    new FileGameSaveRepository(directory), CLOCK);
            FormalTradingCommandGateway gateway = new FormalTradingCommandGateway(runtime, persistence);
            SessionGeneration generation = runtime.currentGeneration();
            assertEquals(FormalCommandStatus.SAVED,
                    gateway.save(generation, "journal-cursor", "journal-cursor").status());
            assertEquals(FormalCommandStatus.LOADED,
                    gateway.load(generation, "journal-cursor").status());

            var stale = runtime.readPublicTransitions(cursor);
            assertEquals(2L, stale.generation());
            assertFalse(stale.historyCompleteSinceCursor());
            assertTrue(stale.records().isEmpty());
            assertTrue(runtime.readPublicMarketIntelligence().currentSignals().isEmpty());
            assertTrue(runtime.readParticipantActivity().currentActivities().isEmpty());

            for (int tick = 0; tick < 40; tick++) runtime.runSimulationTick();
            var newGenerationHistory = runtime.readPublicTransitions(
                    PlayerPublicTransitionCursor.atStart(runtime.currentGeneration().value()));
            assertFalse(newGenerationHistory.records().isEmpty());

            var workspace = facade.readWorkspace(cursor);
            assertEquals(2L, workspace.generation());
            assertEquals(newGenerationHistory.records(),
                    workspace.publicTransitionHistory().records());
        }
    }
}
