package StockMainAction.persistence.session;

import StockMainAction.application.formal.FormalCommandStatus;
import StockMainAction.application.formal.FormalTradingCommandGateway;
import StockMainAction.application.formal.FormalTradingQueryFacade;
import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot;
import StockMainAction.application.research.PlayerEvidenceRole;
import StockMainAction.model.StockMarketModel;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.repository.FileGameSaveRepository;
import StockMainAction.persistence.service.GameSessionPersistenceService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class GameSessionRuntimeCareerPublicResearchArchiveTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-01T00:00:00Z"), ZoneOffset.UTC);

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void careerPageReadsConfirmedTransitionsAndGatewayAttachesResolvedSource()
            throws Exception {
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(91_301L, CLOCK)) {
            runtime.stopAutoPriceFluctuation();
            SessionGeneration generation = runtime.currentGeneration();
            FormalTradingQueryFacade queries = new FormalTradingQueryFacade(runtime);

            var empty = queries.readCareerPublicResearchPage(generation);
            assertTrue(empty.records().isEmpty());
            assertEquals(0L, empty.confirmedHighWater());
            assertEquals(CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage.UNKNOWN,
                    empty.historyCoverage());
            assertFalse(empty.nextCursor().isPresent());

            assertTrue(runtime.openCareerMarket(generation, 1));
            for (int tick = 0; tick < 32; tick++) runtime.runSimulationTick();

            var page = queries.readCareerPublicResearchPage(generation);
            assertFalse(page.records().isEmpty());
            var source = page.records().get(0);
            assertTrue(source.identity().sequence() <= page.anchorHighWater());
            assertEquals(generation.value(), source.record().generation());
            var hypothesis = runtime.createPlayerHypothesis(
                    generation, "市場痕跡", "可能有持續買盤", "先記下公開轉折");
            GameSessionPersistenceService persistence = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(),
                    new FileGameSaveRepository(temporaryFolder.newFolder().toPath()), CLOCK);
            FormalTradingCommandGateway commands =
                    new FormalTradingCommandGateway(runtime, persistence);

            assertEquals(FormalCommandStatus.ACCEPTED,
                    commands.attachCareerArchivedEvidence(generation, hypothesis,
                            source.identity(), PlayerEvidenceRole.SUPPORTS, "第 1 次公開轉折")
                            .status());
            var attached = runtime.readPlayerResearchWorkspace(generation)
                    .hypotheses().get(0).evidence();
            assertEquals(1, attached.size());
            assertEquals(source.record().sequence(), attached.get(0).source().sourceSequence());
            assertEquals("第 1 次公開轉折", attached.get(0).note());

        }
    }

    @Test
    public void unknownOriginCareerCannotUseCareerArchiveQueryOrAttach() throws Exception {
        StockMarketModel model = StockMarketModel.createCareerSession(91_302L, CLOCK);
        try (GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            runtime.stopAutoPriceFluctuation();
            try {
                runtime.readCareerPublicResearchPage(runtime.currentGeneration());
                fail("unknown-origin Career must not read trusted archive data");
            } catch (IllegalStateException expected) {
                assertTrue(expected.getMessage().contains("trusted root"));
            }
        }
    }

    @Test
    public void legacyAndPreviewRoutesRejectCareerArchiveQuery() {
        try (StockMarketModel model = new StockMarketModel(91_303L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            runtime.stopAutoPriceFluctuation();
            SessionGeneration generation = runtime.currentGeneration();
            FormalTradingQueryFacade liveQueries = new FormalTradingQueryFacade(runtime);
            try {
                liveQueries.readCareerPublicResearchPage(generation);
                fail("Legacy mode must not read the Career-only archive");
            } catch (IllegalStateException expected) {
                assertTrue(expected.getMessage().contains("trusted root"));
            }

            var previewWorkspace = runtime.readFormalTradingWorkspace(null);
            FormalTradingQueryFacade previewQueries =
                    FormalTradingQueryFacade.preview(() -> previewWorkspace);
            try {
                previewQueries.readCareerPublicResearchPage(generation);
                fail("preview mode must not read the Career-only archive");
            } catch (IllegalStateException expected) {
                assertTrue(expected.getMessage().contains("preview mode"));
            }
        }
    }
}
