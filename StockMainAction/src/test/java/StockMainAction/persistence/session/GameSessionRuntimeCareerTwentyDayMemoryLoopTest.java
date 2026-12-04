package StockMainAction.persistence.session;

import static org.junit.Assert.*;

import StockMainAction.application.formal.CareerPlayerLimitOrderHistoryView;
import StockMainAction.application.formal.FormalTradingCommandGateway;
import StockMainAction.application.formal.FormalTradingQueryFacade;
import StockMainAction.application.research.PlayerEvidenceRole;
import StockMainAction.application.research.PlayerHypothesisStatus;
import StockMainAction.model.CareerCommittedPlayerTradeHistoryOwnerSnapshot;
import StockMainAction.model.game.CareerCloseStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

public class GameSessionRuntimeCareerTwentyDayMemoryLoopTest {
    private static final long SEED = 9_361L;
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-17T00:00:00Z"), ZoneOffset.UTC);
    private static final int DAYS = 20;
    private static final int TICKS_PER_DAY = 1_200;

    @Test(timeout = 300_000L)
    public void researchAndTradingHistoryRemainPlayableAcrossTwentyCareerDays() {
        try (GameSessionRuntime root = GameSessionRuntime.createCareer(SEED, CLOCK)) {
            root.stopAutoPriceFluctuation();
            SessionGeneration generation = root.currentGeneration();
            FormalTradingQueryFacade queries = new FormalTradingQueryFacade(root);
            FormalTradingCommandGateway commands =
                    FormalTradingCommandGateway.inMemoryCareer(root);
            assertTrue(commands.openCareerMarket(generation, 1).successful());

            var hypothesisResult = commands.createHypothesis(generation,
                    "匿名市場痕跡", "可能有持續承接", "20 日後回看當時的公開依據");
            assertTrue(hypothesisResult.successful());
            var hypothesisId = hypothesisResult.value();
            StockMainAction.application.research.PlayerResearchEvidenceOption publicEvidence = null;
            double bestAsk = 0.0;
            int ticksRun = 0;
            while (ticksRun < 240) {
                root.runSimulationTick();
                ticksRun++;
                if (ticksRun % 8 == 0 || ticksRun == 240) {
                    var workspace = queries.readWorkspace();
                    bestAsk = workspace.trading().market().bestAsk();
                    if (publicEvidence == null
                            && !workspace.playerResearch().availableEvidence().isEmpty()) {
                        publicEvidence = workspace.playerResearch().availableEvidence().get(0);
                        var attach = commands.attachEvidence(generation, hypothesisId,
                                publicEvidence.generation(), publicEvidence.sequence(),
                                PlayerEvidenceRole.SUPPORTS, "Day 1 正式公開來源");
                        assertTrue("current public evidence must attach: " + attach.message(),
                                attach.successful());
                    }
                    if (publicEvidence != null && bestAsk > 0.0) break;
                }
            }
            assertNotNull("Day 1 must produce a real public research source", publicEvidence);
            assertTrue("a real opposing quote is required", bestAsk > 0.0);
            var playerOrder = commands.limitBuy(generation, 1, bestAsk);
            assertTrue("the player's limit must enter the real OrderBook: "
                    + playerOrder.message(), playerOrder.successful());
            root.runSimulationTick();
            ticksRun++;
            var tradeHistory = queries.playerTradeHistory(generation);
            assertFalse("the Day 1 limit must fill through real matching",
                    tradeHistory.trades().isEmpty());
            var playerFill = tradeHistory.trades().get(tradeHistory.trades().size() - 1);
            assertTrue(commands.attachPlayerTradeEvidence(generation, hypothesisId,
                    generation.value(), playerFill.transactionId(), PlayerEvidenceRole.CONTEXT,
                    "Day 1 本人實際成交").successful());
            assertTrue(commands.updateHypothesis(generation, hypothesisId,
                    "匿名市場痕跡", "可能有持續承接", "已記錄公開來源與本人成交",
                    60, PlayerHypothesisStatus.SUPPORTED, "").successful());

            var hypothesisAtDayOne = queries.readWorkspace().playerResearch()
                    .hypotheses().get(0);
            assertEquals(TICKS_PER_DAY, completeAndCloseDay(
                    root, commands, queries, generation, 1, ticksRun));

            for (int day = 2; day <= DAYS; day++) {
                var advance = commands.advanceCareerDay(generation, day - 1);
                assertTrue("day advance must succeed: " + advance.message(), advance.successful());
                assertEquals(day, advance.value().day());
                assertTrue("the next market must open", commands.openCareerMarket(
                        generation, day).successful());
                assertEquals(TICKS_PER_DAY, completeAndCloseDay(
                        root, commands, queries, generation, day, 0));
            }

            var closeHistory = queries.readCareerDailyCloseSummaries(generation);
            assertEquals(generation, closeHistory.generation());
            assertEquals(DAYS, closeHistory.summaries().size());
            for (int day = 1; day <= DAYS; day++) {
                assertEquals(day, closeHistory.summaries().get(day - 1).day());
            }

            var finalWorkspace = queries.readWorkspace();
            assertEquals(1, finalWorkspace.playerResearch().hypotheses().size());
            var hypothesisAtDayTwenty = finalWorkspace.playerResearch().hypotheses().get(0);
            assertEquals(hypothesisId, hypothesisAtDayTwenty.id());
            assertEquals(hypothesisAtDayOne.target(), hypothesisAtDayTwenty.target());
            assertEquals(hypothesisAtDayOne.thesis(), hypothesisAtDayTwenty.thesis());
            assertEquals(hypothesisAtDayOne.notes(), hypothesisAtDayTwenty.notes());
            assertEquals(hypothesisAtDayOne.confidence(), hypothesisAtDayTwenty.confidence());
            assertEquals(hypothesisAtDayOne.status(), hypothesisAtDayTwenty.status());
            assertEquals(1, hypothesisAtDayTwenty.evidence().size());
            assertEquals(hypothesisAtDayOne.evidence().get(0).source(),
                    hypothesisAtDayTwenty.evidence().get(0).source());
            assertEquals(hypothesisAtDayOne.evidence().get(0).role(),
                    hypothesisAtDayTwenty.evidence().get(0).role());
            assertEquals(hypothesisAtDayOne.evidence().get(0).note(),
                    hypothesisAtDayTwenty.evidence().get(0).note());
            assertEquals(1, hypothesisAtDayTwenty.playerTradeEvidence().size());
            assertEquals(hypothesisAtDayOne.playerTradeEvidence().get(0).source(),
                    hypothesisAtDayTwenty.playerTradeEvidence().get(0).source());
            assertEquals(hypothesisAtDayOne.playerTradeEvidence().get(0).role(),
                    hypothesisAtDayTwenty.playerTradeEvidence().get(0).role());
            assertEquals(hypothesisAtDayOne.playerTradeEvidence().get(0).note(),
                    hypothesisAtDayTwenty.playerTradeEvidence().get(0).note());

            var dayOneOrderHistory = queries.readCareerPlayerLimitOrderHistory(generation, 1);
            assertTrue(dayOneOrderHistory.events().stream().anyMatch(event ->
                    playerOrder.value().orderId().equals(event.orderId())
                            && event.kind()
                                    == CareerPlayerLimitOrderHistoryView.EventKind.ACCEPTED));
            assertTrue(dayOneOrderHistory.events().stream().anyMatch(event ->
                    playerOrder.value().orderId().equals(event.orderId())
                            && event.kind() == CareerPlayerLimitOrderHistoryView.EventKind.FILL));
            var committedTradeHistory =
                    root.captureCareerCommittedPlayerTradeHistoryOwnerSnapshot(generation);
            assertEquals(CareerCommittedPlayerTradeHistoryOwnerSnapshot.OwnerCoverage.COMPLETE,
                    committedTradeHistory.ownerCoverage());
            var retainedFill = committedTradeHistory.entries().stream()
                    .filter(entry -> playerFill.transactionId().equals(entry.transactionId()))
                    .findFirst().orElse(null);
            assertNotNull("the exact Career trade owner must retain Day 1's fill", retainedFill);
            assertEquals(playerFill.price(), retainedFill.price(), 1e-9);
            assertEquals(playerFill.volume(), retainedFill.quantity());
        }
    }

    private static int completeAndCloseDay(GameSessionRuntime root,
            FormalTradingCommandGateway commands, FormalTradingQueryFacade queries,
            SessionGeneration generation, int day, int ticksAlreadyRun) {
        for (int tick = ticksAlreadyRun; tick < TICKS_PER_DAY; tick++) {
            root.runSimulationTick();
        }
        var state = queries.readCareerTradingDay(generation);
        assertEquals(TICKS_PER_DAY, state.tradingTicksCompleted());
        var close = commands.closeCareerTradingDay(generation, day);
        assertTrue("day close must succeed: " + close.message(), close.successful());
        assertEquals(CareerCloseStatus.COMPLETED, close.value().status());
        return state.tradingTicksCompleted();
    }
}
