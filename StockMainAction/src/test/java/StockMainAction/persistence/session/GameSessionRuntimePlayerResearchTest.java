package StockMainAction.persistence.session;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.application.formal.FormalCommandStatus;
import StockMainAction.application.formal.FormalTradingCommandGateway;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.repository.FileGameSaveRepository;
import StockMainAction.persistence.service.GameSessionPersistenceService;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.testing.CareerModelTestAccess;
import StockMainAction.model.core.Order;
import StockMainAction.model.user.CareerAccountMutationGate;
import StockMainAction.persistence.restore.DetachedRestoredGameSession;
import StockMainAction.persistence.restore.GameSessionSnapshotRestoreService;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class GameSessionRuntimePlayerResearchTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void publishResetsResearchAtTheSameGenerationCommit() {
        try (StockMarketModel live = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(live)) {
            var generation = runtime.currentGeneration();
            assertEquals(new SessionGeneration(1L), generation);
            assertFalse(runtime.readPlayerResearchWorkspace(generation).hasResearch());
            assertTrue(runtime.readPlayerResearchWorkspace(generation)
                    .availablePlayerTradeEvidence().isEmpty());
            createHypothesisWithPlayerTradeEvidence(live, runtime, generation);
            var token = runtime.researchDiscardToken();
            DetachedRestoredGameSession candidate = restore(live.captureSnapshot());
            try {
                assertEquals(new SessionGeneration(2L),
                        runtime.publish(candidate, generation, token.revision()));
                assertEquals(new SessionGeneration(2L), runtime.currentGeneration());
                assertFalse(runtime.readPlayerResearchWorkspace(runtime.currentGeneration()).hasResearch());
                assertTrue(runtime.readPlayerResearchWorkspace(runtime.currentGeneration())
                        .availablePlayerTradeEvidence().isEmpty());
            } finally {
                candidate.close();
            }
        }
    }

    @Test
    public void staleConfirmationRejectsPublishAndKeepsCurrentResearch() {
        try (StockMarketModel live = new StockMarketModel(1001L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(live)) {
            var generation = runtime.currentGeneration();
            var id = runtime.createPlayerHypothesis(generation, "買方", "可能回補", "初步推測");
            var token = runtime.researchDiscardToken();
            runtime.updatePlayerHypothesis(generation, id, "買方", "可能回補", "新增一筆觀察",
                    60, StockMainAction.application.research.PlayerHypothesisStatus.OPEN, "");
            DetachedRestoredGameSession candidate = restore(live.captureSnapshot());
            try {
                try {
                    runtime.publish(candidate, generation, token.revision());
                    fail("changed research revision must reject the load commit");
                } catch (SessionPublishException exception) {
                    assertEquals(SessionPublishException.Code.STALE_RESEARCH_REVISION,
                            exception.code());
                }
                assertSame(live, runtime.currentModel());
                assertTrue(runtime.readPlayerResearchWorkspace(generation).hasResearch());
                assertEquals(generation, runtime.currentGeneration());
            } finally {
                candidate.close();
            }
        }
    }

    @Test
    public void preCommitLoadFailureKeepsResearchAndCurrentWorld() {
        try (StockMarketModel live = new StockMarketModel(1010L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(live)) {
            SessionGeneration generation = runtime.currentGeneration();
            var hypothesis = createHypothesisWithPlayerTradeEvidence(live, runtime, generation);
            var token = runtime.researchDiscardToken();
            DetachedRestoredGameSession candidate = restore(live.captureSnapshot());
            try {
                runtime.setTestFailurePoint(GameSessionRuntime.PublishFailurePoint.BEFORE_COMMIT);
                try {
                    runtime.publish(candidate, generation, token.revision());
                    fail("pre-commit failure must keep the old session");
                } catch (SessionPublishException exception) {
                    assertEquals(SessionPublishException.Code.PRE_COMMIT_FAILED,
                            exception.code());
                } finally {
                    runtime.setTestFailurePoint(GameSessionRuntime.PublishFailurePoint.NONE);
                }
                assertSame(live, runtime.currentModel());
                assertEquals(generation, runtime.currentGeneration());
                var retained = runtime.readPlayerResearchWorkspace(generation);
                assertTrue(retained.hasResearch());
                assertEquals(1, retained.hypotheses().stream()
                        .filter(view -> view.id().equals(hypothesis))
                        .findFirst().orElseThrow().playerTradeEvidence().size());
            } finally {
                candidate.close();
            }
        }
    }

    @Test
    public void postCommitCleanupFailureStillResetsResearch() {
        try (StockMarketModel live = new StockMarketModel(20261029L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(live)) {
            var generation = runtime.currentGeneration();
            runtime.createPlayerHypothesis(generation, "主動買方", "可能吸收賣壓", "");
            DetachedRestoredGameSession candidate = restore(live.captureSnapshot());
            AtomicInteger notifications = new AtomicInteger();
            AtomicReference<StockMarketModel> notifiedModel = new AtomicReference<>();
            AtomicReference<SessionGeneration> notifiedGeneration = new AtomicReference<>();
            runtime.addSessionListener((oldSession, newSession, nextGeneration) -> {
                notifications.incrementAndGet();
                notifiedModel.set(newSession);
                notifiedGeneration.set(nextGeneration);
            });
            try {
                runtime.setTestFailurePoint(
                        GameSessionRuntime.PublishFailurePoint.AFTER_REFERENCE_SWAP_BEFORE_OLD_CLEANUP);
                try {
                    runtime.publish(candidate, generation, runtime.researchDiscardToken().revision());
                    fail("post-commit cleanup failure must be surfaced");
                } catch (SessionPublishException exception) {
                    assertEquals(SessionPublishException.Code.POST_COMMIT_CLEANUP_FAILED,
                            exception.code());
                } finally {
                    runtime.setTestFailurePoint(GameSessionRuntime.PublishFailurePoint.NONE);
                }
                assertSame(candidate.model(), runtime.currentModel());
                assertEquals(new SessionGeneration(2L), runtime.currentGeneration());
                assertFalse(runtime.readPlayerResearchWorkspace(runtime.currentGeneration()).hasResearch());
                assertEquals(1, notifications.get());
                assertSame(candidate.model(), notifiedModel.get());
                assertEquals(new SessionGeneration(2L), notifiedGeneration.get());
            } finally {
                candidate.close();
            }
        }
    }

    @Test
    public void formalLoadReportsCommittedGenerationWhenOldCleanupFails() throws Exception {
        var saveDirectory = temporaryFolder.newFolder("committed-load").toPath();
        try (StockMarketModel live = new StockMarketModel(303L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(live)) {
            FormalTradingCommandGateway gateway = new FormalTradingCommandGateway(runtime,
                    new GameSessionPersistenceService(runtime, new GameSessionSaveCodec(),
                            new FileGameSaveRepository(saveDirectory), CLOCK));
            SessionGeneration generation = runtime.currentGeneration();
            assertEquals(FormalCommandStatus.SAVED, gateway.save(generation, "slot").status());
            runtime.createPlayerHypothesis(generation, "主動賣方", "可能減少賣出", "");
            var token = runtime.researchDiscardToken();
            runtime.setTestFailurePoint(
                    GameSessionRuntime.PublishFailurePoint.AFTER_REFERENCE_SWAP_BEFORE_OLD_CLEANUP);
            var result = gateway.load(generation, "slot", token);
            runtime.setTestFailurePoint(GameSessionRuntime.PublishFailurePoint.NONE);

            assertEquals(FormalCommandStatus.LOADED, result.status());
            assertTrue(result.message().contains("新場次已提交"));
            assertEquals(new SessionGeneration(2L), runtime.currentGeneration());
            assertFalse(runtime.readPlayerResearchWorkspace(runtime.currentGeneration()).hasResearch());
        }
    }

    @Test
    public void closeRequiresTheConfirmedResearchRevision() {
        try (StockMarketModel live = new StockMarketModel(9L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(live)) {
            var generation = runtime.currentGeneration();
            var token = runtime.researchDiscardToken();
            runtime.createPlayerHypothesis(generation, "市場參與者", "可能改變策略", "");
            assertFalse(runtime.closeIfResearchUnchanged(token));
            assertEquals(SessionLifecycleState.ACTIVE, runtime.lifecycleState());
            assertTrue(runtime.closeIfResearchUnchanged(runtime.researchDiscardToken()));
            assertEquals(SessionLifecycleState.CLOSED, runtime.lifecycleState());
        }
    }

    @Test
    public void retainedPublicTransitionCanBeSnapshottedAsPlayerEvidence() {
        try (StockMarketModel live = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(live)) {
            SessionGeneration generation = runtime.currentGeneration();
            var hypothesis = runtime.createPlayerHypothesis(
                    generation, "市場賣方", "賣壓可能減弱", "觀察量價變化");
            StockMainAction.application.research.PlayerResearchWorkspaceView workspace =
                    runtime.readPlayerResearchWorkspace(generation);
            for (int tick = 0; tick < 2_000 && workspace.availableEvidence().isEmpty(); tick++) {
                runtime.runSimulationTick();
                workspace = runtime.readPlayerResearchWorkspace(generation);
            }
            assertFalse("deterministic seed should produce public transitions",
                    workspace.availableEvidence().isEmpty());
            var source = workspace.availableEvidence().get(0);
            runtime.attachPlayerResearchEvidence(generation, hypothesis, source.generation(),
                    source.sequence(), StockMainAction.application.research.PlayerEvidenceRole.CONTEXT,
                    "Tick " + source.observedTick() + " 對照");
            var attached = runtime.readPlayerResearchWorkspace(generation)
                    .hypotheses().get(0).evidence().get(0);
            assertEquals(source.generation(), attached.source().sourceGeneration());
            assertEquals(source.sequence(), attached.source().sourceSequence());
            assertTrue(attached.sourceCurrentlyRetained());

            runtime.removePlayerResearchEvidence(generation, hypothesis,
                    source.generation(), source.sequence());
            assertTrue(runtime.readPlayerResearchWorkspace(generation)
                    .hypotheses().get(0).evidence().isEmpty());
        }
    }

    @Test
    public void missingOrExpiredPublicSourceCannotBeAttached() {
        try (StockMarketModel live = new StockMarketModel(21L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(live)) {
            SessionGeneration generation = runtime.currentGeneration();
            var hypothesis = runtime.createPlayerHypothesis(generation, "市場賣方", "可能退場", "");
            try {
                runtime.attachPlayerResearchEvidence(generation, hypothesis, 1L, 9999L,
                        StockMainAction.application.research.PlayerEvidenceRole.CONTEXT, "");
                fail("unknown journal identities must not be synthesized");
            } catch (IllegalArgumentException expected) {
                assertTrue(expected.getMessage().contains("已過期"));
            }
            assertTrue(runtime.readPlayerResearchWorkspace(generation).hasResearch());
            assertTrue(runtime.readPlayerResearchWorkspace(generation)
                    .hypotheses().get(0).evidence().isEmpty());
        }
    }

    @Test
    public void careerResearchMutationRejectsPendingCheckpoint() throws Exception {
        try (StockMarketModel career = StockMarketModel.createCareerSession(1204L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(career)) {
            SessionGeneration generation = runtime.currentGeneration();
            var hypothesis = runtime.createPlayerHypothesis(
                    generation, "主動買方", "可能吸收賣壓", "原始紀錄");
            var before = runtime.readPlayerResearchWorkspace(generation);
            CareerAccountMutationGate.CheckpointToken token;
            CareerAccountMutationGate gate = careerGate(career);
            try (CareerAccountMutationGate.CaptureLease lease = gate.acquireExclusiveCaptureLease()) {
                token = lease.beginCheckpointPending();
            }
            try {
                try {
                    runtime.updatePlayerHypothesis(generation, hypothesis, "主動賣方",
                            "推測反轉", "不應寫入", 50,
                            StockMainAction.application.research.PlayerHypothesisStatus.OPEN, "");
                    fail("research mutation must be rejected while checkpoint is pending");
                } catch (IllegalStateException expected) {
                    // Expected: the root command is admitted through the model checkpoint gate.
                }
                try {
                    runtime.setCareerSimulationSpeed(
                            StockMainAction.model.game.CareerSimulationSpeed.FAST);
                    fail("speed mutation must be rejected while checkpoint is pending");
                } catch (IllegalStateException expected) {
                    // Expected: scheduler pacing is also part of Career continuation state.
                }
                var after = runtime.readPlayerResearchWorkspace(generation);
                assertEquals(before.revision(), after.revision());
                assertEquals(before.hypotheses(), after.hypotheses());
                assertEquals(StockMainAction.model.game.CareerSimulationSpeed.NORMAL,
                        career.getCareerSimulationSpeed());
            } finally {
                gate.completeCheckpoint(token);
            }
        }
    }

    private static CareerAccountMutationGate careerGate(StockMarketModel model) throws Exception {
        Field field = StockMarketModel.class.getDeclaredField("careerAccountMutationGate");
        field.setAccessible(true);
        return (CareerAccountMutationGate) field.get(model);
    }

    private static DetachedRestoredGameSession restore(GameSessionSnapshot source) {
        return GameSessionSnapshotRestoreService.restore(source, CLOCK);
    }

    private static StockMainAction.application.research.PlayerHypothesisId
            createHypothesisWithPlayerTradeEvidence(StockMarketModel model,
                    GameSessionRuntime runtime, SessionGeneration generation) {
        double price = model.getStock().getPrice();
            Order sell = Order.createLimitSellOrder(
                    price, 2, CareerModelTestAccess.marketMaker(model, 0));
        assertTrue(CareerModelTestAccess.orderBook(model).submitSellOrderResult(sell, price).accepted());
        runtime.executeMarketBuyResult(2);
        var hypothesis = runtime.createPlayerHypothesis(
                generation, "本人執行", "交易後觀察反應", "手動回顧");
        var source = runtime.readPlayerResearchWorkspace(generation)
                .availablePlayerTradeEvidence().stream().findFirst().orElseThrow();
        runtime.attachPlayerTradeResearchEvidence(generation, hypothesis, source.generation(),
                source.transactionId(),
                StockMainAction.application.research.PlayerEvidenceRole.CONTEXT, "回顧成交");
        return hypothesis;
    }
}
