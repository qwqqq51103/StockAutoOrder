package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.core.OrderSide;
import StockMainAction.model.game.news.DeliveredNews;
import StockMainAction.model.game.news.NewsArchetype;
import StockMainAction.model.game.news.NewsClaimPolarity;
import StockMainAction.model.game.news.NewsItem;
import StockMainAction.model.game.news.NewsRecipientId;
import StockMainAction.model.game.news.NewsSourceClass;
import StockMainAction.model.game.news.SandboxNewsAcceptance;
import StockMainAction.model.game.news.SandboxNewsEventCommand;
import StockMainAction.model.strategy.OrderIntent;
import java.util.List;
import java.util.Optional;
import org.junit.Test;

public class ProductionNewsRuntimeTest {
    @Test
    public void reportUsesBalancedRecipientScheduleAndClaimOnlyRumorIsValid() {
        ProductionNewsRuntime runtime = new ProductionNewsRuntime();
        SandboxNewsEventCommand command = rumor("rumor-1", "news-1", Optional.empty());
        SandboxNewsAcceptance accepted = runtime.accept(command, 1L);

        assertEquals(1L, accepted.publishTick());
        assertTrue(accepted.worldEventId().isEmpty());
        runtime.advanceTo(1L);
        assertEquals(List.of("news-1"), ids(runtime.deliveredTo(ProductionNewsRuntime.kevinRecipient())));
        assertTrue(runtime.deliveredTo(ProductionNewsRuntime.playerRecipient()).isEmpty());
        runtime.advanceTo(12L);
        assertTrue(runtime.deliveredTo(ProductionNewsRuntime.playerRecipient()).isEmpty());
        runtime.advanceTo(13L);
        List<DeliveredNews> player = runtime.deliveredTo(ProductionNewsRuntime.playerRecipient());
        assertEquals(List.of("news-1"), ids(player));
        assertEquals(13L, player.get(0).deliveredAtTick());
    }

    @Test
    public void confirmedNewsIsImmediateAndCommandReplayIsIdempotent() {
        ProductionNewsRuntime runtime = new ProductionNewsRuntime();
        SandboxNewsEventCommand command = new SandboxNewsEventCommand(
                "command-1", NewsArchetype.CONFIRMED_POSITIVE_FUNDAMENTAL,
                Optional.of(new SandboxNewsEventCommand.WorldEventDraft(
                        "event-1", "earnings", "earnings exceeded expectations")),
                "news-1", NewsSourceClass.OFFICIAL_COMPANY_ANNOUNCEMENT,
                "quarterly earnings exceeded expectations", NewsClaimPolarity.BULLISH,
                NewsItem.StatementType.CONFIRMATION);

        SandboxNewsAcceptance first = runtime.accept(command, 1L);
        assertSame(first, runtime.accept(command, 1L));
        runtime.advanceTo(1L);
        assertEquals(1, runtime.deliveredTo(ProductionNewsRuntime.kevinRecipient()).size());
        assertEquals(1, runtime.deliveredTo(ProductionNewsRuntime.playerRecipient()).size());
        assertEquals(1, runtime.worldEventsForSandbox().size());
        assertEquals("event-1", runtime.worldEventsForSandbox().get(0).eventId());
        expectFailure(() -> runtime.accept(new SandboxNewsEventCommand(
                "command-1", NewsArchetype.CONFIRMED_POSITIVE_FUNDAMENTAL,
                Optional.of(new SandboxNewsEventCommand.WorldEventDraft(
                        "event-1", "earnings", "earnings exceeded expectations")),
                "news-1", NewsSourceClass.OFFICIAL_COMPANY_ANNOUNCEMENT,
                "changed payload", NewsClaimPolarity.BULLISH,
                NewsItem.StatementType.CONFIRMATION), 2L));
    }

    @Test
    public void adoptedArchetypesAndStatementTypesUseDeterministicRecipientTiming() {
        ProductionNewsRuntime runtime = new ProductionNewsRuntime();
        List<SandboxNewsEventCommand> commands = List.of(
                new SandboxNewsEventCommand("positive", NewsArchetype.CONFIRMED_POSITIVE_FUNDAMENTAL,
                        Optional.of(event("event-positive")), "news-positive",
                        NewsSourceClass.OFFICIAL_COMPANY_ANNOUNCEMENT, "positive result",
                        NewsClaimPolarity.BULLISH, NewsItem.StatementType.CONFIRMATION),
                new SandboxNewsEventCommand("negative", NewsArchetype.CONFIRMED_NEGATIVE_FUNDAMENTAL,
                        Optional.of(event("event-negative")), "news-negative",
                        NewsSourceClass.OFFICIAL_COMPANY_ANNOUNCEMENT, "negative result",
                        NewsClaimPolarity.BEARISH, NewsItem.StatementType.CONFIRMATION),
                rumor("rumor-report", "news-rumor", Optional.empty()),
                liquidity("liquidity-confirmation", "news-liquidity-confirmation",
                        "event-liquidity-confirmation", NewsItem.StatementType.CONFIRMATION),
                liquidity("liquidity-clarification", "news-liquidity-clarification",
                        "event-liquidity-clarification", NewsItem.StatementType.CLARIFICATION),
                liquidity("liquidity-report", "news-liquidity-report",
                        "event-liquidity-report", NewsItem.StatementType.REPORT));
        for (SandboxNewsEventCommand command : commands) runtime.accept(command, 1L);

        List<NewsRecipientId> allRecipients = List.of(
                ProductionNewsRuntime.kevinRecipient(),
                new NewsRecipientId("actor.black_shark_capital"),
                new NewsRecipientId("actor.lin_guo_xiong"),
                ProductionNewsRuntime.playerRecipient(),
                new NewsRecipientId("actor.lao_wang"),
                new NewsRecipientId("actor.yongsheng_investment"),
                new NewsRecipientId("actor.alpha_trading"));
        List<String> immediateIds = List.of("news-positive", "news-negative",
                "news-liquidity-confirmation", "news-liquidity-clarification");
        List<String> reportIds = List.of("news-rumor", "news-liquidity-report");

        runtime.advanceTo(1L);
        for (NewsRecipientId recipient : allRecipients) {
            List<DeliveredNews> recipientNews = runtime.deliveredTo(recipient);
            List<String> delivered = ids(recipientNews);
            assertDeliveredAt(recipientNews, immediateIds, 1L);
            if (recipient.equals(ProductionNewsRuntime.kevinRecipient())) {
                assertEquals(6, delivered.size());
                assertDeliveredAt(recipientNews, reportIds, 1L);
            } else {
                assertEquals(immediateIds.size(), delivered.size());
                assertTrue(delivered.containsAll(immediateIds));
                assertNotDelivered(recipientNews, reportIds);
            }
        }

        runtime.advanceTo(4L);
        assertNotDelivered(runtime.deliveredTo(allRecipients.get(1)), reportIds);
        runtime.advanceTo(5L);
        List<DeliveredNews> blackShark = runtime.deliveredTo(allRecipients.get(1));
        assertEquals(6, blackShark.size());
        assertDeliveredAt(blackShark, reportIds, 5L);
        runtime.advanceTo(8L);
        assertNotDelivered(runtime.deliveredTo(allRecipients.get(2)), reportIds);
        runtime.advanceTo(9L);
        List<DeliveredNews> lin = runtime.deliveredTo(allRecipients.get(2));
        assertEquals(6, lin.size());
        assertDeliveredAt(lin, reportIds, 9L);
        runtime.advanceTo(12L);
        assertNotDelivered(runtime.deliveredTo(ProductionNewsRuntime.playerRecipient()), reportIds);
        runtime.advanceTo(13L);
        List<DeliveredNews> player = runtime.deliveredTo(ProductionNewsRuntime.playerRecipient());
        assertDeliveredAt(player, reportIds, 13L);
        runtime.advanceTo(16L);
        for (int recipientIndex = 4; recipientIndex < allRecipients.size(); recipientIndex++) {
            assertNotDelivered(runtime.deliveredTo(allRecipients.get(recipientIndex)), reportIds);
        }
        runtime.advanceTo(17L);
        for (int recipientIndex = 4; recipientIndex < allRecipients.size(); recipientIndex++) {
            List<DeliveredNews> delivered = runtime.deliveredTo(allRecipients.get(recipientIndex));
            assertEquals(6, delivered.size());
            assertDeliveredAt(delivered, reportIds, 17L);
        }
        List<DeliveredNews> kevin = runtime.deliveredTo(ProductionNewsRuntime.kevinRecipient());
        assertTrue(kevin.stream().anyMatch(news -> news.archetype()
                == NewsArchetype.CONFIRMED_NEGATIVE_FUNDAMENTAL
                && news.claimPolarity() == NewsClaimPolarity.BEARISH));
        assertTrue(kevin.stream().anyMatch(news -> news.statementType()
                == NewsItem.StatementType.CLARIFICATION));
    }

    @Test
    public void rejectedArchetypeStatementCombinationsReserveNoIdentity() {
        ProductionNewsRuntime runtime = new ProductionNewsRuntime();
        List<SandboxNewsEventCommand> invalid = List.of(
                new SandboxNewsEventCommand("tuple-positive", NewsArchetype.CONFIRMED_POSITIVE_FUNDAMENTAL,
                        Optional.of(event("tuple-event-positive")), "tuple-news-positive",
                        NewsSourceClass.OFFICIAL_COMPANY_ANNOUNCEMENT, "positive result",
                        NewsClaimPolarity.BULLISH, NewsItem.StatementType.CLARIFICATION),
                new SandboxNewsEventCommand("tuple-negative", NewsArchetype.CONFIRMED_NEGATIVE_FUNDAMENTAL,
                        Optional.of(event("tuple-event-negative")), "tuple-news-negative",
                        NewsSourceClass.OFFICIAL_COMPANY_ANNOUNCEMENT, "negative result",
                        NewsClaimPolarity.BEARISH, NewsItem.StatementType.REPORT),
                new SandboxNewsEventCommand("tuple-rumor", NewsArchetype.MARKET_RUMOR,
                        Optional.empty(), "tuple-news-rumor", NewsSourceClass.MARKET_RUMOR,
                        "rumored accumulation", NewsClaimPolarity.BULLISH,
                        NewsItem.StatementType.CLARIFICATION),
                new SandboxNewsEventCommand("tuple-liquidity", NewsArchetype.LIQUIDITY_SQUEEZE,
                        Optional.of(event("tuple-event-liquidity")), "tuple-news-liquidity",
                        NewsSourceClass.CREDIBLE_MEDIA_OR_RESEARCH, "liquidity is tightening",
                        NewsClaimPolarity.BULLISH, NewsItem.StatementType.REPORT));
        for (SandboxNewsEventCommand command : invalid) {
            expectFailure(() -> runtime.accept(command, 1L));
        }

        List<SandboxNewsEventCommand> valid = List.of(
                new SandboxNewsEventCommand("tuple-positive", NewsArchetype.CONFIRMED_POSITIVE_FUNDAMENTAL,
                        Optional.of(event("tuple-event-positive")), "tuple-news-positive",
                        NewsSourceClass.OFFICIAL_COMPANY_ANNOUNCEMENT, "positive result",
                        NewsClaimPolarity.BULLISH, NewsItem.StatementType.CONFIRMATION),
                new SandboxNewsEventCommand("tuple-negative", NewsArchetype.CONFIRMED_NEGATIVE_FUNDAMENTAL,
                        Optional.of(event("tuple-event-negative")), "tuple-news-negative",
                        NewsSourceClass.OFFICIAL_COMPANY_ANNOUNCEMENT, "negative result",
                        NewsClaimPolarity.BEARISH, NewsItem.StatementType.CONFIRMATION),
                rumor("tuple-rumor", "tuple-news-rumor", Optional.empty()),
                liquidity("tuple-liquidity", "tuple-news-liquidity", "tuple-event-liquidity",
                        NewsItem.StatementType.CLARIFICATION));
        long expectedSequence = 1L;
        for (SandboxNewsEventCommand command : valid) {
            assertEquals(expectedSequence++, runtime.accept(command, 1L).sequence());
        }
        assertEquals(3, runtime.worldEventsForSandbox().size());
    }

    @Test
    public void kevinObservationRejectsForeignRecipientMessages() {
        DeliveredNews playerNews = new DeliveredNews(ProductionNewsRuntime.playerRecipient(),
                "news-player", "source", "claim", NewsItem.StatementType.REPORT,
                1L, 1L, NewsArchetype.MARKET_RUMOR, NewsSourceClass.MARKET_RUMOR,
                NewsClaimPolarity.BULLISH);
        expectFailure(() -> new KevinNewsObservation(
                ProductionNewsRuntime.kevinRecipient(), 1, List.of(playerNews)));
    }

    @Test
    public void blackSharkObservationIsImmutableRecipientBoundAndDeliveryBound() {
        DeliveredNews delivered = new DeliveredNews(ProductionNewsRuntime.BLACK_SHARK,
                "news-black-shark", "source", "claim", NewsItem.StatementType.REPORT,
                1L, 1L, NewsArchetype.MARKET_RUMOR, NewsSourceClass.MARKET_RUMOR,
                NewsClaimPolarity.BULLISH);
        List<DeliveredNews> source = new java.util.ArrayList<>(List.of(delivered));
        BlackSharkNewsObservation observation = new BlackSharkNewsObservation(
                ProductionNewsRuntime.BLACK_SHARK, 1, source);
        source.clear();
        assertEquals(List.of(delivered), observation.deliveredNews());
        try {
            observation.deliveredNews().clear();
            fail("Black Shark News projection must be immutable");
        } catch (UnsupportedOperationException expected) {
            // Expected.
        }

        DeliveredNews playerNews = new DeliveredNews(ProductionNewsRuntime.playerRecipient(),
                "news-player", "source", "claim", NewsItem.StatementType.REPORT,
                1L, 1L, NewsArchetype.MARKET_RUMOR, NewsSourceClass.MARKET_RUMOR,
                NewsClaimPolarity.BULLISH);
        expectFailure(() -> new BlackSharkNewsObservation(
                ProductionNewsRuntime.BLACK_SHARK, 1, List.of(playerNews)));

        DeliveredNews futureNews = new DeliveredNews(ProductionNewsRuntime.BLACK_SHARK,
                "news-future", "source", "claim", NewsItem.StatementType.REPORT,
                2L, 2L, NewsArchetype.MARKET_RUMOR, NewsSourceClass.MARKET_RUMOR,
                NewsClaimPolarity.BULLISH);
        expectFailure(() -> new BlackSharkNewsObservation(
                ProductionNewsRuntime.BLACK_SHARK, 1, List.of(futureNews)));
    }

    @Test
    public void invalidCommandDoesNotReserveIdsOrConsumeSequence() {
        ProductionNewsRuntime runtime = new ProductionNewsRuntime();
        SandboxNewsEventCommand invalid = new SandboxNewsEventCommand(
                "command-1", NewsArchetype.CONFIRMED_POSITIVE_FUNDAMENTAL,
                Optional.empty(), "news-1", NewsSourceClass.OFFICIAL_COMPANY_ANNOUNCEMENT,
                "positive claim", NewsClaimPolarity.BULLISH,
                NewsItem.StatementType.CONFIRMATION);
        expectFailure(() -> runtime.accept(invalid, 1L));

        SandboxNewsAcceptance accepted = runtime.accept(new SandboxNewsEventCommand(
                "command-1", NewsArchetype.CONFIRMED_POSITIVE_FUNDAMENTAL,
                Optional.of(new SandboxNewsEventCommand.WorldEventDraft(
                        "event-1", "earnings", "true event")),
                "news-1", NewsSourceClass.OFFICIAL_COMPANY_ANNOUNCEMENT,
                "positive claim", NewsClaimPolarity.BULLISH,
                NewsItem.StatementType.CONFIRMATION), 1L);
        assertEquals(1L, accepted.sequence());

        SandboxNewsEventCommand unclassifiedSource = new SandboxNewsEventCommand(
                "command-2", NewsArchetype.MARKET_RUMOR, Optional.empty(),
                "news-2", NewsSourceClass.UNCLASSIFIED, "unclassified rumor",
                NewsClaimPolarity.NEUTRAL, NewsItem.StatementType.REPORT);
        expectFailure(() -> runtime.accept(unclassifiedSource, 1L));
    }

    @Test
    public void acceptedHistoryIsCappedAndLiquidityCeilingDoesNotStack() {
        ProductionNewsRuntime runtime = new ProductionNewsRuntime();
        for (int index = 0; index < ProductionNewsRuntime.MAX_COMMANDS; index++) {
            runtime.accept(rumor("command-" + index, "news-" + index, Optional.empty()), 1L);
        }
        expectFailure(() -> runtime.accept(rumor("overflow", "overflow-news", Optional.empty()), 1L));
        runtime.advanceTo(1L);
        assertEquals(ProductionNewsRuntime.MAX_PLANS_PER_RECIPIENT,
                runtime.deliveredTo(ProductionNewsRuntime.kevinRecipient()).size());

        ProductionNewsRuntime liquidityRuntime = new ProductionNewsRuntime();
        liquidityRuntime.accept(liquidity("liquidity-1", "liquidity-1",
                "event-liquidity-1", NewsItem.StatementType.CONFIRMATION), 1L);
        liquidityRuntime.accept(liquidity("liquidity-2", "liquidity-2",
                "event-liquidity-2", NewsItem.StatementType.REPORT), 1L);
        liquidityRuntime.advanceTo(1L);
        List<DeliveredNews> warnings = liquidityRuntime.deliveredTo(
                ProductionNewsRuntime.kevinRecipient());
        assertEquals(2, warnings.size());
        assertEquals(1L, warnings.get(0).deliveredAtTick());
        OrderIntent threeShares = OrderIntent.market(OrderSide.BUY, 3, "test");
        OrderIntent oneShare = OrderIntent.market(OrderSide.BUY, 1, "test");

        assertEquals(2, StockMarketModel.applyKevinNewsLiquidityLimit(
                threeShares, warnings, 24L).quantity());
        assertNull(StockMarketModel.applyKevinNewsLiquidityLimit(oneShare, warnings, 6L));
        assertSame(threeShares, StockMarketModel.applyKevinNewsLiquidityLimit(
                threeShares, warnings, 25L));
    }

    private static SandboxNewsEventCommand.WorldEventDraft event(String id) {
        return new SandboxNewsEventCommand.WorldEventDraft(id, "fundamental", "event truth");
    }

    private static SandboxNewsEventCommand liquidity(
            String commandId, String newsId, String eventId, NewsItem.StatementType statementType) {
        return new SandboxNewsEventCommand(commandId, NewsArchetype.LIQUIDITY_SQUEEZE,
                Optional.of(event(eventId)), newsId,
                NewsSourceClass.CREDIBLE_MEDIA_OR_RESEARCH, "liquidity is tightening",
                NewsClaimPolarity.NEUTRAL, statementType);
    }

    private static SandboxNewsEventCommand rumor(
            String commandId, String newsId, Optional<SandboxNewsEventCommand.WorldEventDraft> event) {
        return new SandboxNewsEventCommand(commandId, NewsArchetype.MARKET_RUMOR, event,
                newsId, NewsSourceClass.MARKET_RUMOR, "rumored accumulation",
                NewsClaimPolarity.BULLISH, NewsItem.StatementType.REPORT);
    }

    private static List<String> ids(List<DeliveredNews> messages) {
        return messages.stream().map(DeliveredNews::newsId).toList();
    }

    private static void assertDeliveredAt(
            List<DeliveredNews> messages, List<String> newsIds, long expectedTick) {
        for (String newsId : newsIds) {
            List<DeliveredNews> matching = messages.stream()
                    .filter(news -> newsId.equals(news.newsId()))
                    .toList();
            assertEquals("expected exactly one delivery for " + newsId, 1, matching.size());
            assertEquals("unexpected delivery tick for " + newsId,
                    expectedTick, matching.get(0).deliveredAtTick());
        }
    }

    private static void assertNotDelivered(List<DeliveredNews> messages, List<String> newsIds) {
        assertTrue("report must remain pending before its scheduled tick",
                messages.stream().noneMatch(news -> newsIds.contains(news.newsId())));
    }

    private static void expectFailure(Runnable operation) {
        try {
            operation.run();
            fail("invalid or over-capacity command must be rejected");
        } catch (IllegalArgumentException | IllegalStateException expected) {
            // Expected.
        }
    }
}
