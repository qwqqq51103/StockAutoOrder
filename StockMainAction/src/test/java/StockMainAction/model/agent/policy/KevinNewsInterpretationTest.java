package StockMainAction.model.agent.policy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.game.news.DeliveredNews;
import StockMainAction.model.game.news.NewsArchetype;
import StockMainAction.model.game.news.NewsClaimPolarity;
import StockMainAction.model.game.news.NewsItem;
import StockMainAction.model.game.news.NewsRecipientId;
import StockMainAction.model.game.news.NewsSourceClass;
import java.util.List;
import org.junit.Test;

public class KevinNewsInterpretationTest {
    private static final NewsRecipientId KEVIN = new NewsRecipientId("actor.kevin");

    @Test
    public void matchingAndOpposingClaimsAdjustOnlyExistingDirectionalConfidence() {
        BotDecision buy = new BotDecision(BotDecision.Action.BUY, OrderType.LIMIT,
                0.1, 0, 0.5, "source decision");
        BotDecision bullish = KevinNewsInterpretation.apply(buy,
                List.of(news("up", NewsClaimPolarity.BULLISH, 0L, 1L)), 0);
        BotDecision bearish = KevinNewsInterpretation.apply(buy,
                List.of(news("down", NewsClaimPolarity.BEARISH, 0L, 1L)), 0);

        assertEquals(0.99, bullish.confidence(), 0.0000001);
        assertEquals(0.01, bearish.confidence(), 0.0000001);
        assertEquals(BotDecision.Action.BUY, bullish.action());
        assertEquals(0.1, bullish.quantityRatio(), 0.0000001);
    }

    @Test
    public void freshnessExpiresAtFortyEightTicksAndHoldIsUnchanged() {
        BotDecision buy = new BotDecision(BotDecision.Action.BUY, OrderType.LIMIT,
                0.1, 0, 0.5, "source decision");
        DeliveredNews official = news("up", NewsClaimPolarity.BULLISH, 0L, 1L);
        BotDecision atTick47 = KevinNewsInterpretation.apply(buy, List.of(official), 47);
        BotDecision atTick48 = KevinNewsInterpretation.apply(buy, List.of(official), 48);
        BotDecision hold = BotDecision.hold("not directional");

        assertEquals(0.5 + (1.0 - 0.5) * (0.98 / 24.0),
                atTick47.confidence(), 0.0000001);
        assertEquals(0.5, atTick48.confidence(), 0.0000001);
        assertSame(hold, KevinNewsInterpretation.apply(hold, List.of(official), 0));
    }

    @Test
    public void allAdoptedSourcePriorsScaleTheSameDeliveredClaim() {
        BotDecision buy = new BotDecision(BotDecision.Action.BUY, OrderType.LIMIT,
                0.1, 0, 0.4, "source decision");
        List<SourcePrior> sources = List.of(
                new SourcePrior(NewsSourceClass.OFFICIAL_COMPANY_ANNOUNCEMENT, 0.98,
                        NewsArchetype.CONFIRMED_POSITIVE_FUNDAMENTAL,
                        NewsItem.StatementType.CONFIRMATION),
                new SourcePrior(NewsSourceClass.CREDIBLE_MEDIA_OR_RESEARCH, 0.80,
                        NewsArchetype.CONFIRMED_POSITIVE_FUNDAMENTAL,
                        NewsItem.StatementType.CLARIFICATION),
                new SourcePrior(NewsSourceClass.MARKET_RUMOR, 0.50,
                        NewsArchetype.MARKET_RUMOR, NewsItem.StatementType.REPORT),
                new SourcePrior(NewsSourceClass.PERSONAL_SPECULATION, 0.30,
                        NewsArchetype.MARKET_RUMOR, NewsItem.StatementType.REPORT));

        for (SourcePrior source : sources) {
            DeliveredNews evidence = new DeliveredNews(KEVIN,
                    "news-" + source.sourceClass().name(), source.sourceClass().displayLabel(),
                    "positive claim", source.statementType(), 0L, 1L,
                    source.archetype(), source.sourceClass(), NewsClaimPolarity.BULLISH);
            BotDecision interpreted = KevinNewsInterpretation.apply(buy, List.of(evidence), 0);
            assertEquals(source.sourceClass().name(),
                    0.4 + (1.0 - 0.4) * source.prior(), interpreted.confidence(), 0.0000001);
        }
    }

    private static DeliveredNews news(String id, NewsClaimPolarity polarity,
            long deliveredTick, long sequence) {
        return new DeliveredNews(KEVIN, id, "official", "claim",
                NewsItem.StatementType.CONFIRMATION, deliveredTick, sequence,
                NewsArchetype.CONFIRMED_POSITIVE_FUNDAMENTAL,
                NewsSourceClass.OFFICIAL_COMPANY_ANNOUNCEMENT, polarity);
    }

    private record SourcePrior(
            NewsSourceClass sourceClass,
            double prior,
            NewsArchetype archetype,
            NewsItem.StatementType statementType) { }
}
