package StockMainAction.application.intelligence;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import StockMainAction.application.formal.FormalCommandResult;
import StockMainAction.application.formal.FormalCommandStatus;
import StockMainAction.application.formal.FormalTradingCommandGateway;
import StockMainAction.application.formal.FormalTradingQueryFacade;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.intelligence.MarketSignalBias;
import StockMainAction.model.intelligence.MarketSignalCondition;
import StockMainAction.model.intelligence.MarketSignalType;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.model.intelligence.SignalStrength;
import StockMainAction.model.intelligence.activity.BoundedParticipantActivityState;
import StockMainAction.model.intelligence.activity.ParticipantActivityEngine;
import StockMainAction.model.intelligence.activity.ParticipantActivityTestSupport;
import StockMainAction.model.intelligence.activity.ParticipantActivityView;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.repository.FileGameSaveRepository;
import StockMainAction.persistence.service.GameSessionPersistenceService;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class ParticipantActivityRuntimeTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void sameTickQueryUsesOneL1AndL2Projection() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FormalTradingQueryFacade facade = new FormalTradingQueryFacade(runtime);
            ParticipantActivityView first = facade.readParticipantActivity();
            ParticipantActivityView sameTick = facade.readParticipantActivity();
            assertSame(first, sameTick);
            assertEquals(0L, first.sourceTick());
            assertEquals(facade.readMarketIntelligence().sourceTick(), first.sourceTick());

            runtime.runSimulationTick();
            ParticipantActivityView next = facade.readParticipantActivity();
            assertNotSame(first, next);
            assertEquals(1L, next.sourceTick());
            assertTrue(next.currentActivities().size() <= 6);
            assertTrue(next.historySize() <= 256);
        }
    }

    @Test
    public void sameL1SequenceProducesExactActivityReplay() {
        List<PublicMarketIntelligenceView> sequence = List.of(
                ParticipantActivityTestSupport.view(0,
                        ParticipantActivityTestSupport.signal(
                                MarketSignalType.LARGE_TRADE_ACTIVITY, 0,
                                MarketSignalBias.NEUTRAL, MarketSignalCondition.ELEVATED,
                                SignalStrength.MODERATE),
                        ParticipantActivityTestSupport.signal(
                                MarketSignalType.VOLUME_SURGE, 0,
                                MarketSignalBias.NEUTRAL, MarketSignalCondition.ELEVATED,
                                SignalStrength.MODERATE),
                        ParticipantActivityTestSupport.signal(
                                MarketSignalType.TRADE_FLOW_PRESSURE, 0,
                                MarketSignalBias.BUY_PRESSURE, MarketSignalCondition.ELEVATED,
                                SignalStrength.MODERATE)),
                ParticipantActivityTestSupport.view(1,
                        ParticipantActivityTestSupport.signal(
                                MarketSignalType.LARGE_TRADE_ACTIVITY, 1,
                                MarketSignalBias.NEUTRAL, MarketSignalCondition.ELEVATED,
                                SignalStrength.MODERATE),
                        ParticipantActivityTestSupport.signal(
                                MarketSignalType.VOLUME_SURGE, 1,
                                MarketSignalBias.NEUTRAL, MarketSignalCondition.ELEVATED,
                                SignalStrength.MODERATE),
                        ParticipantActivityTestSupport.signal(
                                MarketSignalType.TRADE_FLOW_PRESSURE, 1,
                                MarketSignalBias.BUY_PRESSURE, MarketSignalCondition.ELEVATED,
                                SignalStrength.MODERATE)),
                ParticipantActivityTestSupport.view(2),
                ParticipantActivityTestSupport.view(3),
                ParticipantActivityTestSupport.view(4));
        ParticipantActivityEngine firstEngine = new ParticipantActivityEngine();
        ParticipantActivityEngine secondEngine = new ParticipantActivityEngine();
        BoundedParticipantActivityState firstState = new BoundedParticipantActivityState();
        BoundedParticipantActivityState secondState = new BoundedParticipantActivityState();
        for (PublicMarketIntelligenceView input : sequence) {
            var firstEvaluation = firstEngine.evaluate(input);
            var secondEvaluation = secondEngine.evaluate(input);
            firstState.apply(firstEvaluation);
            secondState.apply(secondEvaluation);
            assertEquals(firstState.view(input.sourceTick(),
                    firstEvaluation.insufficientEvidence(), firstEvaluation.deferredTypes()),
                    secondState.view(input.sourceTick(),
                            secondEvaluation.insufficientEvidence(), secondEvaluation.deferredTypes()));
        }
    }

    @Test
    public void repeatedPublicTicksKeepActivityStateBounded() {
        try (StockMarketModel model = new StockMarketModel(1001L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            for (int tick = 1; tick <= 150; tick++) {
                runtime.runSimulationTick();
                ParticipantActivityView activity = runtime.readParticipantActivity();
                assertEquals(tick, activity.sourceTick());
                assertTrue(activity.currentActivities().size() <= 6);
                assertTrue(activity.historySize() <= 256);
                assertTrue(runtime.publicIntelligenceMetrics().retainedRecordCount() <= 512);
            }
            assertTrue(runtime.publicIntelligenceMetrics().l2CandidateCount() >= 0L);
        }
    }

    @Test
    public void loadGenerationClearsActivityCandidatesAndHistory() throws Exception {
        Path directory = temporaryFolder.newFolder("activity-saves").toPath();
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            GameSessionPersistenceService persistence = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(),
                    new FileGameSaveRepository(directory), CLOCK);
            FormalTradingCommandGateway gateway = new FormalTradingCommandGateway(runtime, persistence);
            FormalTradingQueryFacade facade = new FormalTradingQueryFacade(runtime);
            SessionGeneration generation = runtime.currentGeneration();
            FormalCommandResult<?> saved = gateway.save(generation, "activity", "activity");
            assertEquals(FormalCommandStatus.SAVED, saved.status());

            runtime.runSimulationTick();
            facade.readParticipantActivity();
            FormalCommandResult<?> loaded = gateway.load(generation, "activity");
            assertEquals(FormalCommandStatus.LOADED, loaded.status());
            assertEquals(2L, runtime.currentGeneration().value());

            ParticipantActivityView rebound = facade.readParticipantActivity();
            assertEquals(0L, rebound.sourceTick());
            assertTrue(rebound.currentActivities().isEmpty());
            assertEquals(0, rebound.historySize());
        }
    }

    @Test
    public void activityReadDoesNotMutateAuthoritativeMarketOrAccount() {
        try (StockMarketModel model = new StockMarketModel(987654L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FormalTradingQueryFacade facade = new FormalTradingQueryFacade(runtime);
            double price = model.getStock().getPrice();
            var account = model.getUserInvestor().getAccount().snapshot();
            int transactions = model.getTransactionHistory().size();
            facade.readParticipantActivity();
            assertEquals(price, model.getStock().getPrice(), 0.000001);
            assertEquals(account, model.getUserInvestor().getAccount().snapshot());
            assertEquals(transactions, model.getTransactionHistory().size());
        }
    }
}
