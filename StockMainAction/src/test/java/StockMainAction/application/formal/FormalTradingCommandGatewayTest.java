package StockMainAction.application.formal;

import StockMainAction.model.intelligence.PlayerTradeHistoryFacts;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderSubmissionResult;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.repository.FileGameSaveRepository;
import StockMainAction.persistence.repository.SaveId;
import StockMainAction.persistence.service.GameSessionPersistenceService;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Phase 3A generation guard and four player command route evidence. */
public class FormalTradingCommandGatewayTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-20T00:00:00Z"), ZoneOffset.UTC);

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void staleGenerationDoesNotMutateAccountOrOrderBook() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FormalTradingCommandGateway gateway = gateway(runtime, temporaryFolderRoot());
            var accountBefore = model.getUserInvestor().getAccount().snapshot();
            int ordersBefore = model.getOrderBook().getBuyOrders().size()
                    + model.getOrderBook().getSellOrders().size();
            FormalCommandResult<?> result = gateway.limitBuy(
                    new SessionGeneration(999L), 1, model.getStock().getPrice() * 0.5);
            assertEquals(FormalCommandStatus.STALE_SESSION, result.status());
            assertEquals(accountBefore, model.getUserInvestor().getAccount().snapshot());
            assertEquals(ordersBefore, model.getOrderBook().getBuyOrders().size()
                    + model.getOrderBook().getSellOrders().size());
        }
    }

    @Test
    public void marketAndLimitRoutesUseExistingAccountingAndMatcher() {
        try (StockMarketModel model = new StockMarketModel(1001L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FormalTradingCommandGateway gateway = gateway(runtime, temporaryFolderRoot());
            SessionGeneration generation = runtime.currentGeneration();
            double marketPrice = model.getStock().getPrice();

            var seller = model.getMarketMakers().get(0);
            Order sell = Order.createLimitSellOrder(marketPrice, 2, seller);
            assertTrue(model.getOrderBook().submitSellOrderResult(sell, marketPrice).accepted());
            FormalCommandResult<?> marketBuy = gateway.marketBuy(generation, 2);
            assertEquals(FormalCommandStatus.FILLED, marketBuy.status());

            var buyer = model.getMarketMakers().get(1);
            Order buy = Order.createLimitBuyOrder(marketPrice, 2, buyer);
            assertTrue(model.getOrderBook().submitBuyOrderResult(buy, marketPrice).accepted());
            FormalCommandResult<?> marketSell = gateway.marketSell(generation, 1);
            assertEquals(FormalCommandStatus.FILLED, marketSell.status());

            FormalCommandResult<OrderSubmissionResult> limitBuy = gateway.limitBuy(
                    generation, 1, marketPrice * 0.5);
            assertEquals(FormalCommandStatus.ACCEPTED, limitBuy.status());
            assertNotNull(limitBuy.value().orderId());

            FormalCommandResult<OrderSubmissionResult> limitSell = gateway.limitSell(
                    generation, 1, marketPrice * 1.5);
            assertEquals(FormalCommandStatus.ACCEPTED, limitSell.status());
            assertNotNull(limitSell.value().orderId());

            FormalCommandResult<Boolean> cancelled = gateway.cancel(
                    generation, limitBuy.value().orderId());
            assertEquals(FormalCommandStatus.CANCELLED, cancelled.status());
            assertTrue(cancelled.value());
            FormalCommandResult<Boolean> alreadyTerminal = gateway.cancel(
                    generation, limitBuy.value().orderId());
            assertEquals(FormalCommandStatus.REJECTED, alreadyTerminal.status());
            assertEquals("找不到可取消的委託", alreadyTerminal.message());
            assertTrue(model.getUserInvestor().getAccount().getAvailableFunds() >= 0);
            assertTrue(model.getUserInvestor().getAccount().getStockInventory() >= 0);
        }
    }

    @Test
    public void saveAndLoadPublishThroughGatewayAndAdvanceGeneration() throws Exception {
        Path directory = temporaryFolder.newFolder("formal-saves").toPath();
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FormalTradingCommandGateway gateway = gateway(runtime, directory);
            SessionGeneration generation = runtime.currentGeneration();
            FormalCommandResult<?> saved = gateway.save(generation, "formal", "正式存檔");
            assertEquals(FormalCommandStatus.SAVED, saved.status());
            GameSessionSaveCodec.SaveMetadata metadata = new GameSessionSaveCodec().inspect(
                    new FileGameSaveRepository(directory).load(SaveId.of("formal")));
            assertEquals("正式存檔", metadata.displayName());
            gateway.createHypothesis(generation, "市場賣方", "可能縮手", "存檔前研究");
            assertEquals(FormalCommandStatus.SAVED, gateway.save(generation, "formal").status());
            assertTrue(runtime.readPlayerResearchWorkspace(generation).hasResearch());
            FormalCommandResult<?> loaded = gateway.load(generation, "formal",
                    runtime.researchDiscardToken());
            assertEquals(FormalCommandStatus.LOADED, loaded.status());
            assertEquals(2L, runtime.currentGeneration().value());
            assertFalse(runtime.currentModel().isSessionRetired());
        }
    }

    @Test
    public void researchCommandsDoNotMutateMarketAccountOrOrders() {
        try (StockMarketModel model = new StockMarketModel(99L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FormalTradingCommandGateway gateway = gateway(runtime, temporaryFolderRoot());
            SessionGeneration generation = runtime.currentGeneration();
            var accountBefore = model.getUserInvestor().getAccount().snapshot();
            double priceBefore = model.getStock().getPrice();
            int ordersBefore = model.getOrderBook().getBuyOrders().size()
                    + model.getOrderBook().getSellOrders().size();

            var created = gateway.createHypothesis(generation,
                    "大型賣方", "可能減少主動賣出", "Tick 觀察");
            assertEquals(FormalCommandStatus.ACCEPTED, created.status());
            var updated = gateway.updateHypothesis(generation, created.value(),
                    "大型賣方", "可能減少主動賣出", "補充觀察", 63,
                    StockMainAction.application.research.PlayerHypothesisStatus.SUPPORTED, "");
            assertEquals(FormalCommandStatus.ACCEPTED, updated.status());
            var workspace = runtime.readPlayerResearchWorkspace(generation);
            assertEquals(1, workspace.hypotheses().size());
            assertEquals(63, workspace.hypotheses().get(0).confidence());

            assertEquals(accountBefore, model.getUserInvestor().getAccount().snapshot());
            assertEquals(priceBefore, model.getStock().getPrice(), 0.0);
            assertEquals(ordersBefore, model.getOrderBook().getBuyOrders().size()
                    + model.getOrderBook().getSellOrders().size());
        }
    }

    @Test
    public void rejectedPartialHypothesisUpdateDoesNotChangeWorkspaceOrDiscardToken() {
        try (StockMarketModel model = new StockMarketModel(101L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FormalTradingCommandGateway gateway = gateway(runtime, temporaryFolderRoot());
            SessionGeneration generation = runtime.currentGeneration();
            var id = gateway.createHypothesis(generation, "市場賣方", "賣壓可能減少", "原始筆記").value();
            var workspaceBefore = runtime.readPlayerResearchWorkspace(generation);
            var discardTokenBefore = runtime.researchDiscardToken();

            var rejected = gateway.updateHypothesis(generation, id, "新對象", "", "新筆記", 80,
                    StockMainAction.application.research.PlayerHypothesisStatus.SUPPORTED,
                    "新原因");

            assertEquals(FormalCommandStatus.REJECTED, rejected.status());
            assertEquals(workspaceBefore, runtime.readPlayerResearchWorkspace(generation));
            assertEquals(discardTokenBefore, runtime.researchDiscardToken());
        }
    }

    @Test
    public void confirmedLoadRejectsResearchChangedAfterThePrompt() throws Exception {
        Path directory = temporaryFolder.newFolder("research-load-race").toPath();
        try (StockMarketModel model = new StockMarketModel(100L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FormalTradingCommandGateway gateway = gateway(runtime, directory);
            SessionGeneration generation = runtime.currentGeneration();
            assertEquals(FormalCommandStatus.SAVED, gateway.save(generation, "research-slot").status());
            var id = gateway.createHypothesis(generation, "買方", "可能回補", "").value();
            var approvedToken = runtime.researchDiscardToken();
            gateway.updateHypothesis(generation, id, "買方", "可能回補", "確認後新增觀察",
                    70, StockMainAction.application.research.PlayerHypothesisStatus.OPEN, "");

            FormalCommandResult<?> rejected = gateway.load(generation, "research-slot", approvedToken);
            assertEquals(FormalCommandStatus.REJECTED, rejected.status());
            assertEquals(generation, runtime.currentGeneration());
            assertTrue(runtime.readPlayerResearchWorkspace(generation).hasResearch());

            FormalCommandResult<?> loaded = gateway.load(generation, "research-slot",
                    runtime.researchDiscardToken());
            assertEquals(FormalCommandStatus.LOADED, loaded.status());
            assertEquals(new SessionGeneration(2L), runtime.currentGeneration());
            assertFalse(runtime.readPlayerResearchWorkspace(runtime.currentGeneration()).hasResearch());
        }
    }

    @Test
    public void playerCanAttachAndRemoveACommittedFillWithoutChangingTradingState() {
        try (StockMarketModel model = new StockMarketModel(1001L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FormalTradingCommandGateway gateway = gateway(runtime, temporaryFolderRoot());
            FormalTradingQueryFacade query = new FormalTradingQueryFacade(runtime);
            SessionGeneration generation = runtime.currentGeneration();
            double price = model.getStock().getPrice();
            Order sell = Order.createLimitSellOrder(price, 2, model.getMarketMakers().get(0));
            assertTrue(model.getOrderBook().submitSellOrderResult(sell, price).accepted());
            assertEquals(FormalCommandStatus.FILLED, gateway.marketBuy(generation, 2).status());

            var hypothesis = gateway.createHypothesis(generation,
                    "本人執行", "交易後觀察反應", "手動回顧").value();
            var workspace = query.readWorkspace().playerResearch();
            assertEquals(1, workspace.availablePlayerTradeEvidence().size());
            var source = workspace.availablePlayerTradeEvidence().get(0);
            assertEquals(OrderSide.BUY, source.playerSide());
            assertEquals(2, source.volume());
            var accountBefore = model.getUserInvestor().getAccount().snapshot();
            var npcAccountsBefore = model.getMarketMakers().stream()
                    .map(marketMaker -> marketMaker.getAccount().snapshot()).toList();
            double priceBefore = model.getStock().getPrice();
            int tickBefore = model.getTimeStep();
            var buyOrderIdsBefore = model.getOrderBook().getBuyOrders().stream()
                    .map(Order::getId).toList();
            var sellOrderIdsBefore = model.getOrderBook().getSellOrders().stream()
                    .map(Order::getId).toList();
            int transactionsBefore = model.getTransactionHistory().size();

            long revisionBeforeStaleSource = workspace.revision();
            assertEquals(FormalCommandStatus.REJECTED, gateway.attachPlayerTradeEvidence(generation,
                    hypothesis, source.generation() + 1L, source.transactionId(),
                    StockMainAction.application.research.PlayerEvidenceRole.CONTEXT, "舊 generation")
                    .status());
            assertEquals(revisionBeforeStaleSource,
                    runtime.readPlayerResearchWorkspace(generation).revision());

            var attached = gateway.attachPlayerTradeEvidence(generation, hypothesis,
                    source.generation(), source.transactionId(),
                    StockMainAction.application.research.PlayerEvidenceRole.CONTRADICTS,
                    "價格未延續");
            assertEquals(FormalCommandStatus.ACCEPTED, attached.status());
            var reviewed = runtime.readPlayerResearchWorkspace(generation)
                    .hypotheses().get(0).playerTradeEvidence().get(0);
            assertEquals(source.transactionId(), reviewed.source().transactionId());
            assertEquals("價格未延續", reviewed.note());
            assertTrue(reviewed.sourceCurrentlyRetained());
            var revisionAfterAttach = runtime.readPlayerResearchWorkspace(generation).revision();
            assertEquals(FormalCommandStatus.REJECTED, gateway.attachPlayerTradeEvidence(generation,
                    hypothesis, source.generation(), source.transactionId(),
                    StockMainAction.application.research.PlayerEvidenceRole.SUPPORTS, "重複")
                    .status());
            assertEquals(revisionAfterAttach,
                    runtime.readPlayerResearchWorkspace(generation).revision());

            assertEquals(FormalCommandStatus.ACCEPTED, gateway.removePlayerTradeEvidence(generation,
                    hypothesis, source.generation(), source.transactionId()).status());
            assertTrue(runtime.readPlayerResearchWorkspace(generation).hypotheses().get(0)
                    .playerTradeEvidence().isEmpty());
            assertEquals(accountBefore, model.getUserInvestor().getAccount().snapshot());
            assertEquals(npcAccountsBefore, model.getMarketMakers().stream()
                    .map(marketMaker -> marketMaker.getAccount().snapshot()).toList());
            assertEquals(priceBefore, model.getStock().getPrice(), 0.0);
            assertEquals(tickBefore, model.getTimeStep());
            assertEquals(buyOrderIdsBefore, model.getOrderBook().getBuyOrders().stream()
                    .map(Order::getId).toList());
            assertEquals(sellOrderIdsBefore, model.getOrderBook().getSellOrders().stream()
                    .map(Order::getId).toList());
            assertEquals(transactionsBefore, model.getTransactionHistory().size());
        }
    }

    @Test
    public void attachedPlayerTradeSnapshotSurvivesLeavingTheRealHundredTradeWindow() {
        try (StockMarketModel model = new StockMarketModel(1001L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FormalTradingCommandGateway gateway = gateway(runtime, temporaryFolderRoot());
            FormalTradingQueryFacade query = new FormalTradingQueryFacade(runtime);
            SessionGeneration generation = runtime.currentGeneration();
            double initialPrice = model.getStock().getPrice();
            Order firstSell = Order.createLimitSellOrder(initialPrice, 1,
                    model.getMarketMakers().get(0));
            assertTrue(model.getOrderBook().submitSellOrderResult(firstSell, initialPrice).accepted());
            assertEquals(FormalCommandStatus.FILLED, gateway.marketBuy(generation, 1).status());
            var hypothesis = gateway.createHypothesis(generation, "本人執行", "回顧成交", "").value();
            var source = query.readWorkspace().playerResearch()
                    .availablePlayerTradeEvidence().get(0);
            assertEquals(FormalCommandStatus.ACCEPTED, gateway.attachPlayerTradeEvidence(generation,
                    hypothesis, source.generation(), source.transactionId(),
                    StockMainAction.application.research.PlayerEvidenceRole.CONTEXT, "保留快照")
                    .status());

            var marketMakers = model.getMarketMakers();
            for (int index = 0; index < PlayerTradeHistoryFacts.LIMIT; index++) {
                double price = model.getStock().getPrice();
                Order sell = Order.createLimitSellOrder(price, 1,
                        marketMakers.get(index % marketMakers.size()));
                assertTrue("seller order should be accepted at iteration " + index,
                        model.getOrderBook().submitSellOrderResult(sell, price).accepted());
                assertEquals("fill should complete at iteration " + index,
                        FormalCommandStatus.FILLED, gateway.marketBuy(generation, 1).status());
            }

            var afterWindow = query.readWorkspace().playerResearch();
            assertEquals(PlayerTradeHistoryFacts.LIMIT,
                    afterWindow.availablePlayerTradeEvidence().size());
            assertTrue(afterWindow.availablePlayerTradeEvidence().stream()
                    .noneMatch(option -> option.transactionId().equals(source.transactionId())));
            var attached = afterWindow.hypotheses().get(0).playerTradeEvidence().get(0);
            assertEquals(source.transactionId(), attached.source().transactionId());
            assertFalse(attached.sourceCurrentlyRetained());
            long revision = afterWindow.revision();
            assertEquals(FormalCommandStatus.REJECTED, gateway.attachPlayerTradeEvidence(generation,
                    hypothesis, source.generation(), source.transactionId(),
                    StockMainAction.application.research.PlayerEvidenceRole.SUPPORTS, "已淘汰")
                    .status());
            assertEquals(revision, runtime.readPlayerResearchWorkspace(generation).revision());
        }
    }

    @Test
    public void duplicateTransactionIdsCannotBeAttachedAsPlayerTradeEvidence() {
        try (StockMarketModel model = new StockMarketModel(1001L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FormalTradingCommandGateway gateway = gateway(runtime, temporaryFolderRoot());
            SessionGeneration generation = runtime.currentGeneration();
            double price = model.getStock().getPrice();
            Order sell = Order.createLimitSellOrder(price, 2, model.getMarketMakers().get(0));
            assertTrue(model.getOrderBook().submitSellOrderResult(sell, price).accepted());
            assertEquals(FormalCommandStatus.FILLED, gateway.marketBuy(generation, 2).status());
            var hypothesis = gateway.createHypothesis(generation, "本人執行", "回顧成交", "").value();
            var transaction = model.getTransactionHistory().get(0);

            runtime.withCurrentSession(current -> {
                current.addTransaction(transaction);
                return null;
            });

            var workspace = runtime.readPlayerResearchWorkspace(generation);
            assertTrue(workspace.availablePlayerTradeEvidence().isEmpty());
            long revision = workspace.revision();
            assertEquals(FormalCommandStatus.REJECTED, gateway.attachPlayerTradeEvidence(generation,
                    hypothesis, generation.value(), transaction.getId(),
                    StockMainAction.application.research.PlayerEvidenceRole.CONTEXT, "重複 ID")
                    .status());
            assertEquals(revision, runtime.readPlayerResearchWorkspace(generation).revision());
            assertTrue(runtime.readPlayerResearchWorkspace(generation).hypotheses().get(0)
                    .playerTradeEvidence().isEmpty());
        }
    }

    @Test
    public void npcToNpcCommittedTradeIsNotInThePlayerResearchSourceWindow() {
        try (StockMarketModel model = new StockMarketModel(1001L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            var marketMakers = model.getMarketMakers();
            double price = model.getStock().getPrice();
            Order sell = Order.createLimitSellOrder(price, 1, marketMakers.get(0));
            assertTrue(model.getOrderBook().submitSellOrderResult(sell, price).accepted());
            var trade = runtime.withCurrentSession(current ->
                    current.getOrderBook().marketBuy(marketMakers.get(1), 1));
            assertEquals(1, trade.filledVolume());
            var transaction = model.getTransactionHistory().get(0);
            assertTrue(transaction.getBuyer() != model.getUserInvestor());
            assertTrue(transaction.getSeller() != model.getUserInvestor());

            var workspace = new FormalTradingQueryFacade(runtime).readWorkspace().playerResearch();
            assertTrue(workspace.availablePlayerTradeEvidence().isEmpty());
        }
    }

    @Test
    public void playerSelfTradeIsNotSelectableAsPrivateTradeEvidence() {
        try (StockMarketModel model = new StockMarketModel(1001L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            FormalTradingCommandGateway gateway = gateway(runtime, temporaryFolderRoot());
            SessionGeneration generation = runtime.currentGeneration();
            double price = model.getStock().getPrice();
            Order firstSell = Order.createLimitSellOrder(price, 1, model.getMarketMakers().get(0));
            assertTrue(model.getOrderBook().submitSellOrderResult(firstSell, price).accepted());
            assertEquals(FormalCommandStatus.FILLED, gateway.marketBuy(generation, 1).status());
            var hypothesis = gateway.createHypothesis(generation, "本人執行", "回顧成交", "").value();
            Order selfSell = Order.createLimitSellOrder(model.getStock().getPrice(), 1,
                    model.getUserInvestor());
            assertTrue(model.getOrderBook().submitSellOrderResult(
                    selfSell, model.getStock().getPrice()).accepted());
            assertEquals(FormalCommandStatus.FILLED, gateway.marketBuy(generation, 1).status());

            var selfTrade = model.getTransactionHistory().stream()
                    .filter(transaction -> transaction.getBuyer() == model.getUserInvestor()
                            && transaction.getSeller() == model.getUserInvestor())
                    .findFirst().orElseThrow();
            var workspace = new FormalTradingQueryFacade(runtime).readWorkspace().playerResearch();
            assertTrue(workspace.availablePlayerTradeEvidence().stream()
                    .noneMatch(option -> option.transactionId().equals(selfTrade.getId())));
            assertEquals(FormalCommandStatus.REJECTED, gateway.attachPlayerTradeEvidence(generation,
                    hypothesis, generation.value(), selfTrade.getId(),
                    StockMainAction.application.research.PlayerEvidenceRole.CONTEXT, "自成交")
                    .status());
        }
    }

    private FormalTradingCommandGateway gateway(GameSessionRuntime runtime, Path directory) {
        GameSessionPersistenceService persistence = new GameSessionPersistenceService(
                runtime, new GameSessionSaveCodec(),
                new FileGameSaveRepository(directory), CLOCK);
        return new FormalTradingCommandGateway(runtime, persistence);
    }

    private Path temporaryFolderRoot() {
        try {
            return temporaryFolder.newFolder("gateway").toPath();
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }
}
