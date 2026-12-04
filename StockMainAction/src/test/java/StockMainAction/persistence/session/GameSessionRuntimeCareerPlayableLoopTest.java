package StockMainAction.persistence.session;

import static org.junit.Assert.*;

import StockMainAction.application.career.CareerPlaySession;
import StockMainAction.application.formal.FormalTradingCommandGateway;
import StockMainAction.application.formal.FormalTradingQueryFacade;
import StockMainAction.application.formal.CareerPlayerLimitOrderHistoryView;
import StockMainAction.application.research.PlayerEvidenceRole;
import StockMainAction.application.research.PlayerHypothesisStatus;
import StockMainAction.model.game.CareerCloseStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.TimeUnit;
import org.junit.Test;

public class GameSessionRuntimeCareerPlayableLoopTest {
    private static final long SEED = 9_361L;
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-17T00:00:00Z"), ZoneOffset.UTC);
    private static final int TICKS_PER_DAY = 1_200;

    @Test(timeout = 10_000L)
    public void careerNoiseTraderSkipsUnpricedPassiveLimitOnSingleSidedBook() {
        try (GameSessionRuntime root = GameSessionRuntime.createCareer(SEED, CLOCK)) {
            root.stopAutoPriceFluctuation();
            SessionGeneration generation = root.currentGeneration();
            FormalTradingCommandGateway commands =
                    FormalTradingCommandGateway.inMemoryCareer(root);
            FormalTradingQueryFacade queries = new FormalTradingQueryFacade(root);
            assertTrue(commands.openCareerMarket(generation, 1).successful());

            for (int tick = 0; tick < 16; tick++) root.runSimulationTick();

            assertEquals(16, queries.readCareerTradingDay(generation).tradingTicksCompleted());
        }
    }

    @Test(timeout = 180_000L)
    public void seed9361SlotNineHistoryRoundTripsAfterTwoCareerDays() {
        try (GameSessionRuntime root = GameSessionRuntime.createCareer(SEED, CLOCK)) {
            root.stopAutoPriceFluctuation();
            SessionGeneration generation = root.currentGeneration();
            FormalTradingCommandGateway commands =
                    FormalTradingCommandGateway.inMemoryCareer(root);
            FormalTradingQueryFacade queries = new FormalTradingQueryFacade(root);
            assertTrue(commands.openCareerMarket(generation, 1).successful());

            assertEquals(TICKS_PER_DAY,
                    completeAndCloseDay(root, commands, queries, generation, 1));
            assertEquals(2, commands.advanceCareerDay(generation, 1).value().day());
            assertTrue(commands.openCareerMarket(generation, 2).successful());
            assertEquals(TICKS_PER_DAY,
                    completeAndCloseDay(root, commands, queries, generation, 2));
            var source = root.captureCareerOrderBookQuoteDepthHistorySnapshot(generation);
            assertEquals(StockMainAction.model.game.CareerTradingPhase.AFTER_MARKET,
                    source.phase());
            assertTrue(source.queryHistory().queryHighWater() > 0L);
            var budget = StockMainAction.model.core.CareerOrderBookQuoteDepthHistoryBudgetReport
                    .capture(source);
            assertEquals(budget.nestedQueryDecodedBytes() + budget.quoteDepthAndOuterBytes()
                            + budget.nestedEncodedQueryCopyBytes(),
                    budget.totalBytes());
            assertTrue(budget.totalBytes() <= 268_435_456L);
            System.err.println("E3C.9 slot-9 logical decoded budget: " + budget);
            var queryCapacity = StockMainAction.model.core
                    .CareerOrderBookQueryHistoryCapacityProbe.measure(source.queryHistory());
            System.err.println("E3C.9 slot-9 nested query capacity candidates: "
                    + queryCapacity);

            byte[] encoded = StockMainAction.model.core
                    .CareerOrderBookQuoteDepthHistoryBinaryCodec.encode(source);
            var decoded = StockMainAction.model.core
                    .CareerOrderBookQuoteDepthHistoryBinaryCodec.decode(encoded);

            assertTrue(source.queryHistory().hasSameCompactValues(decoded.queryHistory()));
            assertTrue(StockMainAction.model.core
                    .CareerOrderBookQuoteDepthHistoryBinaryCodec
                    .hasSameEncoding(source, decoded));
            var fullFrame = root.runCareerContinuationDiagnosticWithCapacityReport(
                    Math.toIntExact(queryCapacity.currentPayloadBytes()));
            long retainedOrderInputCount = 0L;
            for (var query : source.queryHistory().queries()) {
                retainedOrderInputCount = Math.addExact(retainedOrderInputCount,
                        query.returnedOrders().size());
            }
            long representedQuoteDepthRows = source.records().size();
            for (var summary : source.summaries()) {
                representedQuoteDepthRows = Math.addExact(representedQuoteDepthRows,
                        summary.count());
            }
            if (encoded.length < queryCapacity.currentPayloadBytes()) {
                throw new AssertionError("Nested query exceeds the slot-9 owner payload");
            }
            long nonQueryFrameBytes = Math.subtractExact((long) fullFrame.fullFrameBytes(),
                    queryCapacity.currentPayloadBytes());
            long quoteDepthOwnerBytes = Math.subtractExact((long) encoded.length,
                    queryCapacity.currentPayloadBytes());
            System.err.println("E3C.9 same-cut full-frame baseline: fullBytes="
                    + fullFrame.fullFrameBytes() + ", nonQueryBytes=" + nonQueryFrameBytes
                    + ", ownerPayloads=" + fullFrame.ownerPayloads());
            assertEquals(6, fullFrame.blockScreens().size());
            long screenedRawComponentBytes = 0L;
            long screenedFramedComponentBytes = 0L;
            for (var screen : fullFrame.blockScreens()) {
                screenedRawComponentBytes = Math.addExact(screenedRawComponentBytes,
                        screen.rawBytes());
                screenedFramedComponentBytes = Math.addExact(screenedFramedComponentBytes,
                        screen.framedCandidateBytes());
                System.err.println("E3C.9 QCH1 block screen: component=" + screen.component()
                        + ", rawBytes=" + screen.rawBytes()
                        + ", blocks=" + screen.blockCount()
                        + ", selectedPayloadBytes=" + screen.selectedPayloadBytes()
                        + ", directoryBytes=" + screen.directoryBytes()
                        + ", framedCandidateBytes=" + screen.framedCandidateBytes()
                        + ", outputScratchBytes=" + screen.outputScratchBytes());
            }
            long componentCandidateFrameBytes = Math.addExact(
                    Math.subtractExact((long) fullFrame.fullFrameBytes(),
                            screenedRawComponentBytes), screenedFramedComponentBytes);
            System.err.println("E3C.9 five large non-query areas plus nested-query component screen: rawComponents="
                    + screenedRawComponentBytes + ", framedCandidates="
                    + screenedFramedComponentBytes + ", estimatedFullFrameBytes="
                    + componentCandidateFrameBytes
                    + " (candidate sizing only; not a production envelope)");
            System.err.println("E3C.9 same-cut owner counts: passes="
                    + source.queryHistory().passes().size() + ", consumers="
                    + source.queryHistory().consumers().size() + ", queries="
                    + source.queryHistory().queries().size() + ", distinctVectors="
                    + queryCapacity.vectorCandidate().vectorCount() + ", distinctVectorIndexValues="
                    + queryCapacity.vectorCandidate().rawIndexBytes() / Integer.BYTES
                    + ", retainedOrderInputRows=" + retainedOrderInputCount
                    + ", quoteDepthRows=" + representedQuoteDepthRows
                    + ", quoteDepthOwnerBytes=" + quoteDepthOwnerBytes);
            long sampledHeapBytes = Runtime.getRuntime().totalMemory()
                    - Runtime.getRuntime().freeMemory();
            System.err.println("E3C.9 diagnostic JVM heap sample after restore: "
                    + sampledHeapBytes + " bytes (current usage only; not peak or 256 MiB budget)");
        }
    }

    @Test(timeout = 120_000L)
    public void formalCareerResearchTradingAndCloseContinueAcrossTwoDays() {
        try (GameSessionRuntime root = GameSessionRuntime.createCareer(SEED, CLOCK)) {
            root.stopAutoPriceFluctuation();
            SessionGeneration generation = root.currentGeneration();
            FormalTradingQueryFacade queries = new FormalTradingQueryFacade(root);
            FormalTradingCommandGateway commands =
                    FormalTradingCommandGateway.inMemoryCareer(root);

            var initialWorkspace = queries.readWorkspace();
            assertEquals(generation.value(), initialWorkspace.generation());
            assertTrue(initialWorkspace.participantActivity().sourceTick()
                    == initialWorkspace.trading().tick());
            assertTrue(commands.openCareerMarket(generation, 1).successful());

            StockMainAction.application.research.PlayerResearchEvidenceOption publicEvidence = null;
            StockMainAction.application.formal.FormalTradingWorkspaceView observedWorkspace = null;
            for (int tick = 0; tick < 240
                    && (publicEvidence == null || observedBestAsk(observedWorkspace) <= 0.0); tick++) {
                root.runSimulationTick();
                if (tick % 8 == 7 || tick == 239) {
                    observedWorkspace = queries.readWorkspace();
                    if (publicEvidence == null
                            && !observedWorkspace.playerResearch().availableEvidence().isEmpty()) {
                        publicEvidence = observedWorkspace.playerResearch()
                                .availableEvidence().get(0);
                    }
                }
            }

            assertNotNull("seed must produce a real public research source", publicEvidence);
            assertNotNull(observedWorkspace);
            assertTrue("a real opposing quote is required for a fill",
                    observedBestAsk(observedWorkspace) > 0.0);

            var hypothesisResult = commands.createHypothesis(generation,
                    "匿名買方痕跡", "可能有持續承接", "先記錄公開證據，再觀察價格與委託變化");
            assertTrue(hypothesisResult.successful());
            var hypothesis = hypothesisResult.value();
            assertNotNull(hypothesis);
            assertTrue(commands.attachEvidence(generation, hypothesis,
                    publicEvidence.generation(), publicEvidence.sequence(),
                    PlayerEvidenceRole.SUPPORTS, "來自正式公開研究來源").successful());

            double ask = observedBestAsk(observedWorkspace);
            var limitBuy = commands.limitBuy(generation, 1, ask);
            assertTrue("the player's limit order must enter the real OrderBook: "
                    + limitBuy.message(), limitBuy.successful());
            // Limit orders rest in the book until the next market tick processes matches.
            root.runSimulationTick();
            var afterBuy = queries.playerTradeHistory(generation);
            assertFalse("the limit order must be matched by the real book", afterBuy.trades().isEmpty());
            var fill = afterBuy.trades().get(afterBuy.trades().size() - 1);
            assertTrue(commands.attachPlayerTradeEvidence(generation, hypothesis,
                    generation.value(), fill.transactionId(), PlayerEvidenceRole.CONTEXT,
                    "本人實際成交，供之後回顧").successful());
            assertTrue(commands.updateHypothesis(generation, hypothesis,
                    "匿名買方痕跡", "可能有持續承接", "公開證據與本人交易都已記錄",
                    60, PlayerHypothesisStatus.SUPPORTED, "").successful());
            var hypothesisAtClose = queries.readWorkspace().playerResearch().hypotheses().get(0);

            assertEquals(TICKS_PER_DAY, completeAndCloseDay(root, commands, queries, generation, 1));
            var dayOneSummary = queries.readCareerDailyCloseSummaries(generation);
            assertEquals(1, dayOneSummary.summaries().size());
            assertEquals(CareerCloseStatus.COMPLETED,
                    commands.closeCareerTradingDay(generation, 1).value().status());
            var orderHistory = queries.readCareerPlayerLimitOrderHistory(generation, 1);
            assertTrue(orderHistory.events().stream().anyMatch(event ->
                    event.orderId() != null
                            && event.orderId().equals(limitBuy.value().orderId())
                            && event.kind() == CareerPlayerLimitOrderHistoryView.EventKind.ACCEPTED));
            assertTrue(orderHistory.events().stream().anyMatch(event ->
                    event.orderId() != null
                            && event.orderId().equals(limitBuy.value().orderId())
                            && event.kind() == CareerPlayerLimitOrderHistoryView.EventKind.FILL));

            var accountAfterDayOne = queries.snapshot().account();
            assertEquals(2, commands.advanceCareerDay(generation, 1).value().day());
            assertEquals(generation, root.currentGeneration());
            var dayTwoPreMarket = queries.readCareerTradingDay(generation);
            assertEquals(2, dayTwoPreMarket.day());
            var carriedWorkspace = queries.readWorkspace();
            assertEquals(1, carriedWorkspace.playerResearch().hypotheses().size());
            var carriedHypothesis = carriedWorkspace.playerResearch().hypotheses().get(0);
            assertEquals(hypothesis, carriedHypothesis.id());
            assertEquals(1, carriedHypothesis.evidence().size());
            assertEquals(1, carriedHypothesis.playerTradeEvidence().size());
            assertEquals(hypothesisAtClose.target(), carriedHypothesis.target());
            assertEquals(hypothesisAtClose.thesis(), carriedHypothesis.thesis());
            assertEquals(hypothesisAtClose.notes(), carriedHypothesis.notes());
            assertEquals(hypothesisAtClose.confidence(), carriedHypothesis.confidence());
            assertEquals(hypothesisAtClose.status(), carriedHypothesis.status());
            assertEquals(hypothesisAtClose.evidence().get(0).source(),
                    carriedHypothesis.evidence().get(0).source());
            assertEquals(hypothesisAtClose.evidence().get(0).role(),
                    carriedHypothesis.evidence().get(0).role());
            assertEquals(hypothesisAtClose.evidence().get(0).note(),
                    carriedHypothesis.evidence().get(0).note());
            assertEquals(hypothesisAtClose.playerTradeEvidence().get(0).source(),
                    carriedHypothesis.playerTradeEvidence().get(0).source());
            assertEquals(hypothesisAtClose.playerTradeEvidence().get(0).role(),
                    carriedHypothesis.playerTradeEvidence().get(0).role());
            assertEquals(hypothesisAtClose.playerTradeEvidence().get(0).note(),
                    carriedHypothesis.playerTradeEvidence().get(0).note());
            assertEquals(accountAfterDayOne, carriedWorkspace.trading().account());

            assertTrue(commands.openCareerMarket(generation, 2).successful());
            for (int tick = 0; tick < 32; tick++) root.runSimulationTick();
            var dayTwoWorkspace = queries.readWorkspace();
            double observedPrice = dayTwoWorkspace.trading().market().price();
            assertTrue("day two must expose a real market price before another order",
                    observedPrice > 0.0);
            var dayTwoSell = commands.limitSell(generation, 1, observedPrice);
            assertTrue("the player must be able to trade again on day two: "
                    + dayTwoSell.message(), dayTwoSell.successful());

            assertEquals(TICKS_PER_DAY, completeAndCloseDay(root, commands, queries, generation, 2));
            var dayTwoSummary = queries.readCareerDailyCloseSummaries(generation);
            assertEquals(2, dayTwoSummary.summaries().size());
            assertEquals(1, dayTwoSummary.summaries().get(0).day());
            assertEquals(2, dayTwoSummary.summaries().get(1).day());
            assertEquals(2, queries.readCareerTradingDay(generation).day());
            assertEquals(1, queries.readWorkspace().playerResearch().hypotheses().size());
        }
    }

    @Test(timeout = 8_000L)
    public void inMemoryHostOwnsAndStopsItsCareerScheduler() throws Exception {
        CareerPlaySession session = CareerPlaySession.start(SEED, CLOCK);
        try {
            SessionGeneration generation = session.generation();
            assertTrue(session.commands().openCareerMarket(generation, 1).successful());

            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            int ticks = 0;
            while (System.nanoTime() < deadline && ticks == 0) {
                ticks = session.queries().readCareerTradingDay(generation)
                        .tradingTicksCompleted();
                if (ticks == 0) Thread.sleep(25L);
            }
            assertTrue("CareerPlaySession scheduler must advance the trusted root", ticks > 0);
        } finally {
            session.close();
        }
    }

    private static int completeAndCloseDay(GameSessionRuntime root,
            FormalTradingCommandGateway commands, FormalTradingQueryFacade queries,
            SessionGeneration generation, int day) {
        while (queries.readCareerTradingDay(generation).tradingTicksCompleted() < TICKS_PER_DAY) {
            root.runSimulationTick();
        }
        var state = queries.readCareerTradingDay(generation);
        assertEquals(TICKS_PER_DAY, state.tradingTicksCompleted());
        var result = commands.closeCareerTradingDay(generation, day);
        assertTrue("daily close must complete: " + result.message(), result.successful());
        assertEquals(CareerCloseStatus.COMPLETED, result.value().status());
        return state.tradingTicksCompleted();
    }

    private static double observedBestAsk(
            StockMainAction.application.formal.FormalTradingWorkspaceView workspace) {
        return workspace == null ? 0.0 : workspace.trading().market().bestAsk();
    }
}
