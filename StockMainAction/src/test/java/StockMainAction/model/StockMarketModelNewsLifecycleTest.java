package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.agent.KevinActionabilityTrace;
import StockMainAction.model.agent.BlackSharkGoalAwareTrace;
import StockMainAction.model.agent.BlackSharkBeliefRuntimeMode;
import StockMainAction.model.BlackSharkNewsObservation;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.game.GameMode;
import StockMainAction.model.game.news.DeliveredNews;
import StockMainAction.model.game.news.NewsArchetype;
import StockMainAction.model.game.news.NewsClaimPolarity;
import StockMainAction.model.game.news.NewsDeliveryPlan;
import StockMainAction.model.game.news.NewsItem;
import StockMainAction.model.game.news.NewsRecipientId;
import StockMainAction.model.game.news.NewsSourceClass;
import StockMainAction.model.game.news.SandboxNewsEventCommand;
import StockMainAction.model.belief.Evidence;
import StockMainAction.model.belief.EvidenceCategory;
import StockMainAction.model.belief.BeliefSubject;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.belief.ActorObservation;
import StockMainAction.model.belief.DerivedMarketObservation;
import StockMainAction.model.belief.ObservationPhase;
import StockMainAction.model.belief.OwnAccountObservation;
import StockMainAction.model.belief.OwnOrderObservation;
import StockMainAction.model.belief.PublicEventObservation;
import StockMainAction.model.belief.PublicMarketObservation;
import StockMainAction.model.belief.PublicOrderBookObservation;
import StockMainAction.model.belief.PublicTradeFlowObservation;
import StockMainAction.model.random.RngSnapshot;
import StockMainAction.model.core.Order;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.repository.GameSaveRepository;
import StockMainAction.persistence.repository.SaveId;
import StockMainAction.persistence.repository.SaveWriteResult;
import StockMainAction.persistence.restore.DetachedRestoredGameSession;
import StockMainAction.persistence.restore.GameSessionSnapshotRestoreService;
import StockMainAction.persistence.service.GameSessionPersistenceService;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import StockMainAction.persistence.session.SessionLifecycleState;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class StockMarketModelNewsLifecycleTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-05T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void productionNewsPolicyIsSandboxOnlyAndPublishesAtNextTick() {
        try (StockMarketModel news = StockMarketModel.createNewsSandboxSession(
                41L, CLOCK, GameMode.SANDBOX)) {
            assertTrue(news.isNewsSandboxSession());
            assertTrue(news.isNewsStateLatched());
            assertTrue(news.getKevinGoalCoordinator().isEmpty());
            assertEquals(null, news.getMarketEvents());
            assertTrue(news.readPlayerNews().isEmpty());
            expectNewsGateFailure(news::assertRootPersistenceAllowed);

            SandboxNewsEventCommand command = new SandboxNewsEventCommand(
                    "command-1", NewsArchetype.CONFIRMED_POSITIVE_FUNDAMENTAL,
                    java.util.Optional.of(new SandboxNewsEventCommand.WorldEventDraft(
                            "event-1", "earnings", "earnings exceeded expectations")),
                    "news-1", NewsSourceClass.OFFICIAL_COMPANY_ANNOUNCEMENT,
                    "quarterly earnings exceeded expectations", NewsClaimPolarity.BULLISH,
                    NewsItem.StatementType.CONFIRMATION);
            assertEquals(1L, news.submitSandboxNewsEvent(command).publishTick());
            assertTrue(news.readPlayerNews().isEmpty());
            news.runSimulationTick();

            assertEquals(List.of("news-1"), ids(news.readPlayerNews()));
            assertEquals(1L, news.readPlayerNews().get(0).deliveredAtTick());
            assertEquals(1, news.readSandboxNewsTruth().size());
            try {
                StockMarketModel.createNewsSandboxSession(42L, CLOCK, GameMode.PRO);
                fail("News policy must reject non-Sandbox sessions");
            } catch (IllegalArgumentException expected) {
                // Expected.
            }
            try {
                news.setKevinGoalStrategyMode(StockMainAction.model.agent.KevinGoalStrategyMode.LEGACY);
                fail("News policy must keep Kevin on the Goal-aware path");
            } catch (IllegalStateException expected) {
                // Expected.
            }
        }
    }

    @Test
    public void blackSharkStartsGoalAwareAndConsumesEachDeliveredNewsOnce() {
        try (StockMarketModel model = StockMarketModel.createNewsSandboxSession(
                43L, CLOCK, GameMode.SANDBOX)) {
            SandboxNewsEventCommand confirmation = new SandboxNewsEventCommand(
                    "black-shark-confirmation-command", NewsArchetype.CONFIRMED_POSITIVE_FUNDAMENTAL,
                    java.util.Optional.of(new SandboxNewsEventCommand.WorldEventDraft(
                            "black-shark-confirmation-event", "earnings", "hidden positive truth")),
                    "black-shark-confirmation", NewsSourceClass.OFFICIAL_COMPANY_ANNOUNCEMENT,
                    "typed positive claim", NewsClaimPolarity.BULLISH,
                    NewsItem.StatementType.CONFIRMATION);
            SandboxNewsEventCommand report = new SandboxNewsEventCommand(
                    "black-shark-report-command", NewsArchetype.MARKET_RUMOR,
                    java.util.Optional.empty(), "black-shark-report",
                    NewsSourceClass.MARKET_RUMOR, "typed report claim",
                    NewsClaimPolarity.BEARISH, NewsItem.StatementType.REPORT);
            model.submitSandboxNewsEvent(confirmation);
            model.submitSandboxNewsEvent(report);

            model.runSimulationTick();
            assertEquals(BlackSharkBeliefRuntimeMode.GOAL_AWARE,
                    model.getBlackSharkBeliefRuntimeMode());
            assertEquals(List.of("black-shark-confirmation"), newsEvidenceIds(model));

            for (int tick = 2; tick <= 4; tick++) {
                model.runSimulationTick();
                assertTrue("REPORT must remain pending before publish+4",
                        newsEvidenceIds(model).isEmpty());
                assertTrue(newsEvidence(model).isEmpty());
            }

            model.runSimulationTick();
            assertEquals(List.of("black-shark-report"), newsEvidenceIds(model));
            List<Evidence> reportEvidence = newsEvidence(model);
            assertEquals(1, reportEvidence.size());
            assertEquals(5L, reportEvidence.get(0).observedTick());
            assertEquals("black-shark-report", reportEvidence.get(0).provenanceKey());

            model.runSimulationTick();
            assertTrue("cumulative delivery history must not replay processed News",
                    newsEvidence(model).isEmpty());
            assertEquals(6L, model.getBlackSharkBeliefDiagnostics().updateCount());
        }
    }

    @Test
    public void blackSharkNewsReactionDoesNotReadWorldEventTruth() {
        try (StockMarketModel first = StockMarketModel.createNewsSandboxSession(
                     44L, CLOCK, GameMode.SANDBOX);
             StockMarketModel second = StockMarketModel.createNewsSandboxSession(
                     44L, CLOCK, GameMode.SANDBOX)) {
            first.submitSandboxNewsEvent(newsWithTruth("the event was real"));
            second.submitSandboxNewsEvent(newsWithTruth("the event was fabricated"));
            first.runSimulationTick();
            second.runSimulationTick();

            assertEquals(first.getBlackSharkBeliefDiagnostics().lastEvidence(),
                    second.getBlackSharkBeliefDiagnostics().lastEvidence());
            assertEquals(first.getBlackSharkBeliefDiagnostics().currentView().fingerprint(),
                    second.getBlackSharkBeliefDiagnostics().currentView().fingerprint());
            assertEquals(first.getBlackSharkGoalAwareDiagnostics().trace(),
                    second.getBlackSharkGoalAwareDiagnostics().trace());
        }
    }

    @Test
    public void newsOnlyCorroboratesPrimaryBeforeTheExistingGoalRiskAndOrderBookPath() {
        BlackSharkOrderRun baseline = runBlackSharkOrderCase(false);
        BlackSharkOrderRun withNews = runBlackSharkOrderCase(true);
        BlackSharkOrderRun repeatedNews = runBlackSharkOrderCase(true);

        assertEquals("same seed and inputs must reproduce the complete tick trace",
                withNews.turns(), repeatedNews.turns());
        assertEquals("REPORT must not affect Black Shark before publish+4",
                baseline.turns().subList(0, 4), withNews.turns().subList(0, 4));
        assertTrue("REPORT is delivered to Black Shark at publish+4",
                withNews.turns().get(4).evidence().stream().anyMatch(evidence ->
                        "goal-loop-news".equals(evidence.provenanceKey())));
        assertTrue("delivered News must change proposal/intent",
                java.util.stream.IntStream.range(4, withNews.turns().size())
                        .anyMatch(index -> !baseline.turns().get(index).proposal()
                                .equals(withNews.turns().get(index).proposal())));
        assertTrue("delivered News must change the actual proposed intents",
                java.util.stream.IntStream.range(4, withNews.turns().size())
                        .anyMatch(index -> !baseline.turns().get(index).proposal().intents()
                                .equals(withNews.turns().get(index).proposal().intents())));
        assertTrue("same visible pre-delivery inputs must keep Risk and Goal stages on-path",
                withNews.turns().stream().allMatch(turn -> turn.goalTrace() != null
                        && turn.goalTrace().riskAssessment() != null));

        assertTrue("News should establish the Goal earlier than the same primary evidence alone: "
                + baseline + " / " + withNews,
                withNews.firstGoalTick() > 0 && (baseline.firstGoalTick() < 0
                        || withNews.firstGoalTick() < baseline.firstGoalTick()));
        assertTrue(withNews.goalCreated());
        assertTrue(withNews.newsCorroboratedPrimary());
        assertTrue("the existing Goal-aware runtime must evaluate risk",
                withNews.riskEvaluations() >= 6L);
        assertTrue("the existing execution path must produce an order intent: " + withNews,
                withNews.orderIntentCount() > 0L);
        assertTrue("the intent must enter the model's OrderBook",
                withNews.orderBookReached());
    }

    @Test
    public void delayedStaleBlackSharkNewsIsCommittedWithoutRevivingBelief() {
        var runtime = new StockMainAction.model.agent.BlackSharkBeliefRuntime(
                BlackSharkBeliefTestSupport.ACTOR_ID);
        runtime.requestMode(BlackSharkBeliefRuntimeMode.GOAL_AWARE);
        runtime.applyModeAtTick(1L);
        NewsRecipientId recipient = new NewsRecipientId("actor.black_shark_capital");
        DeliveredNews delayed = new DeliveredNews(recipient, "old-news", "source", "claim",
                NewsItem.StatementType.REPORT, 1L, 1L, NewsArchetype.MARKET_RUMOR,
                NewsSourceClass.CREDIBLE_MEDIA_OR_RESEARCH, NewsClaimPolarity.BULLISH);
        var newsKey = new StockMainAction.model.belief.BeliefKey(
                BeliefSubject.market(),
                StockMainAction.model.agent.BlackSharkBeliefVocabulary.NEWS_DIRECTIONAL_OUTLOOK);

        runtime.observePreDecision(primaryOnlyObservation(17),
                new BlackSharkNewsObservation(recipient, 17, List.of(delayed)));
        assertTrue(runtime.diagnosticsSnapshot().lastEvidence().stream().anyMatch(evidence ->
                "old-news".equals(evidence.provenanceKey())));
        assertTrue(runtime.currentView().find(newsKey).isEmpty());

        runtime.observePreDecision(primaryOnlyObservation(18),
                new BlackSharkNewsObservation(recipient, 18, List.of(delayed)));
        assertTrue("successful first update must commit the stale News ID",
                runtime.diagnosticsSnapshot().lastEvidence().stream().noneMatch(evidence ->
                        evidence.category() == EvidenceCategory.PUBLIC_NEWS));
        assertTrue(runtime.currentView().find(newsKey).isEmpty());
    }

    private static BlackSharkOrderRun runBlackSharkOrderCase(boolean includeNews) {
        try (StockMarketModel model = StockMarketModel.createNewsSandboxSession(
                45L, CLOCK, GameMode.SANDBOX)) {
            BlackSharkRuntime runtime = model.getBlackSharkRuntimeForVerification();
            runtime.applyBeliefModeAtTick(1L);
            ProductionNewsRuntime news = new ProductionNewsRuntime();
            if (includeNews) {
                news.accept(new SandboxNewsEventCommand(
                        "goal-loop-command", NewsArchetype.MARKET_RUMOR,
                        java.util.Optional.empty(),
                        "goal-loop-news", NewsSourceClass.CREDIBLE_MEDIA_OR_RESEARCH,
                        "unchanged typed positive claim", NewsClaimPolarity.BULLISH,
                        NewsItem.StatementType.REPORT), 1L);
            }

            StockMainAction.model.agent.NamedAgentRuntime.DecisionCycle lastCycle = null;
            boolean newsCorroboratedPrimary = false;
            boolean orderBookReached = false;
            long orderIntentCount = 0L;
            int firstGoalTick = -1;
            int firstOrderIntentTick = -1;
            List<BlackSharkDecisionTurn> turns = new ArrayList<>();
            for (int tick = 1; tick <= 32; tick++) {
                news.advanceTo(tick);
                runtime.beliefRuntime().observePreDecision(
                        tick < 7 ? noSignalObservation(tick) : primaryOnlyObservation(tick),
                        news.blackSharkObservation(tick));
                lastCycle = runtime.tick(BlackSharkBeliefTestSupport.institutionalInput(tick, 0));
                var trace = runtime.goalAwareDiagnosticsSnapshot(tick).trace();
                if (trace.stream().anyMatch(value -> value.assessment().createEvidenceEligible()
                        && value.assessment().corroboratingContributors().contains(
                                StockMainAction.model.agent.BlackSharkBeliefVocabulary
                                        .NEWS_DIRECTIONAL_OUTLOOK.qualifiedId()))) {
                    newsCorroboratedPrimary = true;
                }
                if (firstGoalTick < 0
                        && runtime.goalAwareDiagnosticsSnapshot(tick).actualCreateMutations() > 0L) {
                    firstGoalTick = tick;
                }
                if (firstOrderIntentTick < 0 && !lastCycle.proposal().intents().isEmpty()) {
                    firstOrderIntentTick = tick;
                }
                orderIntentCount += lastCycle.proposal().intents().size();
                orderBookReached |= java.util.stream.Stream.concat(
                        model.getOrderBook().getBuyOrders().stream(),
                        model.getOrderBook().getSellOrders().stream())
                        .anyMatch(order -> order.getTrader() == runtime.actor());
                orderBookReached |= model.getTransactionHistory().stream().anyMatch(transaction ->
                        transaction.getBuyer() == runtime.actor()
                                || transaction.getSeller() == runtime.actor());
                boolean orderAtTick = java.util.stream.Stream.concat(
                        model.getOrderBook().getBuyOrders().stream(),
                        model.getOrderBook().getSellOrders().stream())
                        .anyMatch(order -> order.getTrader() == runtime.actor())
                        || model.getTransactionHistory().stream().anyMatch(transaction ->
                                transaction.getBuyer() == runtime.actor()
                                        || transaction.getSeller() == runtime.actor());
                int currentTick = tick;
                var goalTrace = trace.stream().filter(value -> value.tick() == currentTick)
                        .findFirst().orElse(null);
                turns.add(new BlackSharkDecisionTurn(tick,
                        runtime.beliefRuntime().currentView().fingerprint(),
                        runtime.beliefRuntime().diagnosticsSnapshot().lastEvidence(),
                        goalTrace, lastCycle.proposal(), orderAtTick));
            }

            var diagnostics = runtime.goalAwareDiagnosticsSnapshot(32);
            String traceSummary = diagnostics.trace().isEmpty() ? "no trace"
                    : diagnostics.trace().get(diagnostics.trace().size() - 1).executionProposal()
                            + " | tactical=" + diagnostics.trace()
                                    .get(diagnostics.trace().size() - 1).tacticalAssessment()
                            + " | risk=" + diagnostics.trace()
                                    .get(diagnostics.trace().size() - 1).riskAssessment();
            return new BlackSharkOrderRun(
                    diagnostics.actualCreateMutations() > 0L,
                    newsCorroboratedPrimary,
                    diagnostics.riskEvaluationCount(),
                    orderIntentCount,
                    firstGoalTick,
                    firstOrderIntentTick,
                    orderBookReached,
                    traceSummary,
                    List.copyOf(turns));
        }
    }

    private static ActorObservation primaryOnlyObservation(int tick) {
        return new ActorObservation(BlackSharkBeliefTestSupport.ACTOR_ID, tick,
                ObservationPhase.PRE_DECISION,
                new PublicMarketObservation(tick, 100.1, 100.0, 50.0, 0.02,
                        0.03, 0.0, 50.0, 100.0, 1_000.0, 40, 0.05, "FLAT"),
                new PublicOrderBookObservation(tick, 99.6, 100.4, 20, 20, List.of()),
                new PublicTradeFlowObservation(tick, 40, 0.08),
                new OwnAccountObservation(tick, 1_000_000_000L, 0L, 0, 0),
                new OwnOrderObservation(tick, List.of()), List.of(),
                new PublicEventObservation(tick, "", "NONE", false, ""),
                new DerivedMarketObservation(tick, 0.008, 0.0));
    }

    private static ActorObservation noSignalObservation(int tick) {
        return new ActorObservation(BlackSharkBeliefTestSupport.ACTOR_ID, tick,
                ObservationPhase.PRE_DECISION,
                new PublicMarketObservation(tick, 100.0, 100.0, 50.0,
                        0.02, 0.0, 0.0, 50.0, 100.0, 1_000.0, 0, 0.0, "FLAT"),
                new PublicOrderBookObservation(tick, 0.0, 0.0, 0, 0, List.of()),
                new PublicTradeFlowObservation(tick, 0, 0.0),
                new OwnAccountObservation(tick, 1_000_000_000L, 0L, 0, 0),
                new OwnOrderObservation(tick, List.of()), List.of(),
                new PublicEventObservation(tick, "", "NONE", false, ""),
                new DerivedMarketObservation(tick, 0.0, 0.0));
    }

    @Test
    public void deliveredRumorFlowsThroughKevinsGoalRiskAndOrderBookPath() {
        long seed = 987_654L;
        int publishTick = -1;
        KevinActionabilityTrace baseline = null;
        try (StockMarketModel control = StockMarketModel.createNewsSandboxSession(
                seed, CLOCK, GameMode.SANDBOX)) {
            for (int i = 0; i < 192; i++) {
                control.runSimulationTick();
                KevinActionabilityTrace current = actionabilityAt(
                        control, control.getTimeStep());
                if (current != null && current.sourceAction() != BotDecision.Action.HOLD
                        && current.executionAccepted() && current.intentQuantity() >= 2) {
                    baseline = current;
                    publishTick = current.tick();
                    break;
                }
            }
        }
        assertTrue("fixed seed must reach an accepted Kevin execution", baseline != null);

        try (StockMarketModel model = StockMarketModel.createNewsSandboxSession(
                seed, CLOCK, GameMode.SANDBOX)) {
            for (int tick = 1; tick < publishTick; tick++) model.runSimulationTick();
            NewsClaimPolarity polarity = baseline.sourceAction() == BotDecision.Action.BUY
                    ? NewsClaimPolarity.BULLISH : NewsClaimPolarity.BEARISH;
            SandboxNewsEventCommand rumor = new SandboxNewsEventCommand(
                    "kevin-trace-command", NewsArchetype.MARKET_RUMOR, java.util.Optional.empty(),
                    "kevin-trace-news", NewsSourceClass.MARKET_RUMOR,
                    "a counterparty is accumulating inventory", polarity,
                    NewsItem.StatementType.REPORT);
            assertEquals(publishTick, model.submitSandboxNewsEvent(rumor).publishTick());
            SandboxNewsEventCommand liquidity = new SandboxNewsEventCommand(
                    "kevin-liquidity-command", NewsArchetype.LIQUIDITY_SQUEEZE,
                    java.util.Optional.of(new SandboxNewsEventCommand.WorldEventDraft(
                            "kevin-liquidity-event", "liquidity_squeeze",
                            "available liquidity contracted")),
                    "kevin-liquidity-news", NewsSourceClass.CREDIBLE_MEDIA_OR_RESEARCH,
                    "available liquidity is tightening", NewsClaimPolarity.NEUTRAL,
                    NewsItem.StatementType.REPORT);
            assertEquals(publishTick, model.submitSandboxNewsEvent(liquidity).publishTick());

            model.runSimulationTick();

            KevinActionabilityTrace observed = actionabilityAt(model, publishTick);
            assertTrue("Kevin must evaluate the delivered News on its publish tick", observed != null);
            assertEquals(baseline.sourceAction(), observed.sourceAction());
            assertTrue("matching typed claim must change Kevin's source confidence",
                    observed.sourceConfidence() > baseline.sourceConfidence());
            assertTrue("Goal/Risk path must attempt the accepted proposal",
                    observed.executionAttempted());
            assertTrue("intent must be accepted by the existing execution/OrderBook path",
                    observed.executionAccepted());
            assertFalse(observed.submittedOrderId().isBlank());
            assertEquals("accepted new intent must use the delivered 75% liquidity ceiling",
                    (int) Math.floor(observed.intentQuantity() * 0.75d),
                    orderQuantityInBookOrHistory(model, observed.submittedOrderId()));

            boolean stillOpen = java.util.stream.Stream.concat(
                    model.getOrderBook().getBuyOrders().stream(),
                    model.getOrderBook().getSellOrders().stream())
                    .anyMatch(order -> observed.submittedOrderId().equals(order.getId()));
            boolean filled = model.getTransactionHistory().stream().anyMatch(transaction ->
                    transaction.getBuyOrder() != null
                            && observed.submittedOrderId().equals(transaction.getBuyOrder().getId())
                    || transaction.getSellOrder() != null
                            && observed.submittedOrderId().equals(transaction.getSellOrder().getId()));
            assertTrue("accepted Kevin order must be visible in OrderBook or its committed fill",
                    stillOpen || filled);
        }
    }

    @Test
    public void deliveredLiquidityNewsLeavesAnExistingOrderInTheBook() {
        try (StockMarketModel model = StockMarketModel.createNewsSandboxSession(
                57L, CLOCK, GameMode.SANDBOX)) {
            var owner = model.getNamedActor("actor.kevin").orElseThrow().getDelegate();
            double limitPrice = model.getOrderBook().adjustPriceToUnit(
                    model.getStock().getPrice() * 0.80d);
            Order existing = new Order(OrderSide.BUY, limitPrice, 1, owner,
                    true, OrderType.LIMIT, CLOCK);
            assertTrue(model.getOrderBook().submitBuyOrderResult(
                    existing, model.getStock().getPrice()).accepted());
            assertTrue(model.getOrderBook().getBuyOrders().stream()
                    .anyMatch(order -> existing.getId().equals(order.getId())));

            SandboxNewsEventCommand liquidity = new SandboxNewsEventCommand(
                    "existing-order-liquidity-command", NewsArchetype.LIQUIDITY_SQUEEZE,
                    java.util.Optional.of(new SandboxNewsEventCommand.WorldEventDraft(
                            "existing-order-liquidity-event", "liquidity_squeeze",
                            "available liquidity contracted")),
                    "existing-order-liquidity-news", NewsSourceClass.CREDIBLE_MEDIA_OR_RESEARCH,
                    "available liquidity is tightening", NewsClaimPolarity.NEUTRAL,
                    NewsItem.StatementType.CONFIRMATION);
            model.submitSandboxNewsEvent(liquidity);
            model.runSimulationTick();

            boolean stillOpen = model.getOrderBook().getBuyOrders().stream()
                    .anyMatch(order -> existing.getId().equals(order.getId()));
            assertTrue("existing order must remain open or fill naturally; status="
                            + existing.getStatus(),
                    stillOpen || existing.getStatus() == OrderStatus.FILLED);
            assertEquals(existing.getOriginalVolume(),
                    orderQuantityInBookOrHistory(model, existing.getId()));
        }
    }

    @Test
    public void isolatedFixtureAdvancesOnModelTickWithoutChangingLegacyRandomStreams() {
        NewsRecipientId player = new NewsRecipientId("player");
        try (StockMarketModel isolated = StockMarketModel.createIsolatedNewsTestSceneForTesting(
                    42L, CLOCK, List.of(
                            plan(player, "tick-zero", 0, 7),
                            plan(player, "tick-one", 1, 8)));
                StockMarketModel legacy = new StockMarketModel(42L, CLOCK)) {
            assertFalse(isolated.isAnonymousPlayerActivityLatched());
            assertEquals(List.of("tick-zero"), ids(isolated.isolatedDeliveredNewsForTesting(player)));
            assertEquals(legacy.getMarketEvents().captureState(),
                    isolated.getMarketEvents().captureState());

            isolated.runSimulationTick();
            legacy.runSimulationTick();

            assertEquals(List.of("tick-zero", "tick-one"),
                    ids(isolated.isolatedDeliveredNewsForTesting(player)));
            RngSnapshot isolatedRng = isolated.captureAllRngStates();
            RngSnapshot legacyRng = legacy.captureAllRngStates();
            assertEquals(legacyRng, isolatedRng);
            assertEquals(legacy.getMarketEvents().captureState(),
                    isolated.getMarketEvents().captureState());
        }
    }

    @Test
    public void newsLatchBlocksSnapshotAndRootPersistenceBeforeRepositoryIo() {
        StockMarketModel live = StockMarketModel.createIsolatedNewsTestSceneForTesting(
                77L, CLOCK, List.of(plan(new NewsRecipientId("player"), "isolated", 2, 1)));

        assertFalse(live.isAnonymousPlayerActivityLatched());
        assertFalse(live.isSnapshotCaptureSupported());
        expectNewsGateFailure(live::captureSnapshot);
        expectNewsGateFailure(live::captureSnapshotForValidationOnly);
        expectNewsGateFailure(live::captureDetachedSnapshotForValidationOnly);

        CountingRepository repository = new CountingRepository();
        try (GameSessionRuntime runtime = new GameSessionRuntime(live)) {
            GameSessionPersistenceService persistence = new GameSessionPersistenceService(
                    runtime, new GameSessionSaveCodec(), repository, CLOCK);
            expectNewsGateFailure(() -> persistence.save(SaveId.of("blocked")));
            expectNewsGateFailure(() -> persistence.read(SaveId.of("blocked")));
            expectNewsGateFailure(() -> persistence.loadAndPublish(SaveId.of("blocked")));
            expectNewsGateFailure(runtime::assertCurrentSessionPersistenceAllowed);
            assertEquals(0, repository.writeCount);
            assertEquals(0, repository.readCount);
            assertEquals(new SessionGeneration(1L), runtime.currentGeneration());
        }
    }

    @Test
    public void directPublishCannotReplaceNewsLatchedRoot() {
        GameSessionSnapshot snapshot;
        try (StockMarketModel source = new StockMarketModel(99L, CLOCK)) {
            snapshot = source.captureSnapshot();
        }
        try (StockMarketModel live = StockMarketModel.createIsolatedNewsTestSceneForTesting(
                    99L, CLOCK, List.of(
                            plan(new NewsRecipientId("player"), "publish-block", 2, 1)))) {
            try (DetachedRestoredGameSession candidate =
                    GameSessionSnapshotRestoreService.restore(snapshot, CLOCK)) {
                try (GameSessionRuntime runtime = new GameSessionRuntime(live)) {
                    expectNewsGateFailure(() -> runtime.publish(candidate));
                    assertEquals(new SessionGeneration(1L), runtime.currentGeneration());
                    assertSame(live, runtime.currentModel());
                    assertEquals(SessionLifecycleState.ACTIVE, runtime.lifecycleState());
                }
            }
        }
    }

    @Test
    public void ordinaryAndRestoredModelsHaveNoNewsPersistenceLatch() {
        try (StockMarketModel production = StockMarketModel.createProductionSession(
                121L, CLOCK, GameMode.PRO)) {
            if (!production.isAnonymousPlayerActivityLatched()) {
                fail("production G-06 state must retain its existing default");
            }
        }

        try (StockMarketModel source = new StockMarketModel(122L, CLOCK)) {
            GameSessionSnapshot snapshot = source.captureSnapshot();
            try (DetachedRestoredGameSession restored =
                    GameSessionSnapshotRestoreService.restore(snapshot, CLOCK)) {
                restored.model().assertRootPersistenceAllowed();
            }
        }

        StockMarketModel rooted = new StockMarketModel(123L, CLOCK);
        try (GameSessionRuntime runtime = new GameSessionRuntime(rooted)) {
            runtime.assertCurrentSessionPersistenceAllowed();
        }
    }

    private static NewsDeliveryPlan plan(
            NewsRecipientId recipient, String newsId, long tick, long sequence) {
        return new NewsDeliveryPlan(recipient,
                new NewsItem(newsId, "test-source", "test claim " + newsId,
                        NewsItem.StatementType.REPORT, 0),
                tick, sequence);
    }

    private static void expectNewsGateFailure(Runnable operation) {
        try {
            operation.run();
            fail("news persistence latch must reject the operation");
        } catch (RuntimeException expected) {
            Throwable cause = expected;
            while (cause != null) {
                String message = cause.getMessage();
                if (message != null && message.contains("world-event/news runtime")) return;
                cause = cause.getCause();
            }
            fail("failure did not come from the news persistence latch: " + expected);
        }
    }

    private static List<String> ids(List<DeliveredNews> messages) {
        return messages.stream().map(DeliveredNews::newsId).toList();
    }

    private static SandboxNewsEventCommand newsWithTruth(String truthDescription) {
        return new SandboxNewsEventCommand("hidden-truth-command",
                NewsArchetype.CONFIRMED_POSITIVE_FUNDAMENTAL,
                java.util.Optional.of(new SandboxNewsEventCommand.WorldEventDraft(
                        "hidden-truth-event", "earnings", truthDescription)),
                "hidden-truth-news", NewsSourceClass.OFFICIAL_COMPANY_ANNOUNCEMENT,
                "unchanged typed claim", NewsClaimPolarity.BULLISH,
                NewsItem.StatementType.CONFIRMATION);
    }

    private static List<Evidence> newsEvidence(StockMarketModel model) {
        return model.getBlackSharkBeliefDiagnostics().lastEvidence().stream()
                .filter(evidence -> evidence.category() == EvidenceCategory.PUBLIC_NEWS)
                .toList();
    }

    private static List<String> newsEvidenceIds(StockMarketModel model) {
        return newsEvidence(model).stream().map(Evidence::provenanceKey).toList();
    }

    private record BlackSharkOrderRun(
            boolean goalCreated,
            boolean newsCorroboratedPrimary,
            long riskEvaluations,
            long orderIntentCount,
            int firstGoalTick,
            int firstOrderIntentTick,
            boolean orderBookReached,
            String lastTrace,
            List<BlackSharkDecisionTurn> turns) { }

    private record BlackSharkDecisionTurn(
            int tick,
            String beliefFingerprint,
            List<Evidence> evidence,
            BlackSharkGoalAwareTrace goalTrace,
            ExecutionProposal proposal,
            boolean orderBookReached) {
        private BlackSharkDecisionTurn {
            evidence = List.copyOf(evidence);
        }
    }

    private static KevinActionabilityTrace actionabilityAt(StockMarketModel model, int tick) {
        return model.getKevinGoalDiagnostics().actionabilityTrace().stream()
                .filter(trace -> trace.tick() == tick && trace.sourceEvaluated())
                .findFirst().orElse(null);
    }

    private static int orderQuantityInBookOrHistory(StockMarketModel model, String orderId) {
        for (Order order : model.getOrderBook().getBuyOrders()) {
            if (orderId.equals(order.getId())) return order.getOriginalVolume();
        }
        for (Order order : model.getOrderBook().getSellOrders()) {
            if (orderId.equals(order.getId())) return order.getOriginalVolume();
        }
        for (var transaction : model.getTransactionHistory()) {
            if (transaction.getBuyOrder() != null
                    && orderId.equals(transaction.getBuyOrder().getId())) {
                return transaction.getBuyOrder().getOriginalVolume();
            }
            if (transaction.getSellOrder() != null
                    && orderId.equals(transaction.getSellOrder().getId())) {
                return transaction.getSellOrder().getOriginalVolume();
            }
        }
        return 0;
    }

    private static final class CountingRepository implements GameSaveRepository {
        private int writeCount;
        private int readCount;

        @Override
        public SaveWriteResult save(SaveId saveId, byte[] contents) {
            writeCount++;
            return null;
        }

        @Override
        public byte[] load(SaveId saveId) {
            readCount++;
            return new byte[0];
        }
    }
}
