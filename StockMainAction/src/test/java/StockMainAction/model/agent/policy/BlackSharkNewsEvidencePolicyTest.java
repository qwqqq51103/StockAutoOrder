package StockMainAction.model.agent.policy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.agent.BlackSharkBeliefVocabulary;
import StockMainAction.model.belief.BeliefSubject;
import StockMainAction.model.belief.Evidence;
import StockMainAction.model.belief.EvidenceCategory;
import StockMainAction.model.belief.EvidenceDirection;
import StockMainAction.model.belief.EvidenceSource;
import StockMainAction.model.game.news.DeliveredNews;
import StockMainAction.model.game.news.NewsArchetype;
import StockMainAction.model.game.news.NewsClaimPolarity;
import StockMainAction.model.game.news.NewsItem;
import StockMainAction.model.game.news.NewsRecipientId;
import StockMainAction.model.game.news.NewsSourceClass;
import java.util.Optional;
import org.junit.Test;

public class BlackSharkNewsEvidencePolicyTest {
    private static final NewsRecipientId BLACK_SHARK =
            new NewsRecipientId("actor.black_shark_capital");

    @Test
    public void adoptedTypedNewsMapsToBoundedPublicEvidenceAndSourcePrior() {
        Evidence positive = evidence(news("positive", NewsArchetype.CONFIRMED_POSITIVE_FUNDAMENTAL,
                NewsItem.StatementType.CONFIRMATION, NewsClaimPolarity.BULLISH,
                NewsSourceClass.OFFICIAL_COMPANY_ANNOUNCEMENT));
        assertEvidence(positive, BlackSharkBeliefVocabulary.NEWS_DIRECTIONAL_OUTLOOK,
                EvidenceDirection.SUPPORT, 0.98, "positive");

        Evidence negative = evidence(news("negative", NewsArchetype.CONFIRMED_NEGATIVE_FUNDAMENTAL,
                NewsItem.StatementType.CONFIRMATION, NewsClaimPolarity.BEARISH,
                NewsSourceClass.CREDIBLE_MEDIA_OR_RESEARCH));
        assertEvidence(negative, BlackSharkBeliefVocabulary.NEWS_DIRECTIONAL_OUTLOOK,
                EvidenceDirection.CONTRADICT, 0.80, "negative");

        Evidence rumor = evidence(news("rumor", NewsArchetype.MARKET_RUMOR,
                NewsItem.StatementType.REPORT, NewsClaimPolarity.BEARISH,
                NewsSourceClass.MARKET_RUMOR));
        assertEvidence(rumor, BlackSharkBeliefVocabulary.NEWS_DIRECTIONAL_OUTLOOK,
                EvidenceDirection.CONTRADICT, 0.50, "rumor");

        Evidence bullishRumor = evidence(news("bullish-rumor", NewsArchetype.MARKET_RUMOR,
                NewsItem.StatementType.REPORT, NewsClaimPolarity.BULLISH,
                NewsSourceClass.MARKET_RUMOR));
        assertEvidence(bullishRumor, BlackSharkBeliefVocabulary.NEWS_DIRECTIONAL_OUTLOOK,
                EvidenceDirection.SUPPORT, 0.50, "bullish-rumor");

        Evidence speculation = evidence(news("speculation", NewsArchetype.MARKET_RUMOR,
                NewsItem.StatementType.REPORT, NewsClaimPolarity.BULLISH,
                NewsSourceClass.PERSONAL_SPECULATION));
        assertEvidence(speculation, BlackSharkBeliefVocabulary.NEWS_DIRECTIONAL_OUTLOOK,
                EvidenceDirection.SUPPORT, 0.30, "speculation");

        Evidence liquidity = evidence(news("liquidity", NewsArchetype.LIQUIDITY_SQUEEZE,
                NewsItem.StatementType.CLARIFICATION, NewsClaimPolarity.NEUTRAL,
                NewsSourceClass.CREDIBLE_MEDIA_OR_RESEARCH));
        assertEvidence(liquidity, BlackSharkBeliefVocabulary.LIQUIDITY_ACCEPTANCE,
                EvidenceDirection.CONTRADICT, 0.80, "liquidity");
    }

    @Test
    public void unsupportedOrNeutralTuplesFailClosed() {
        assertFalse(BlackSharkNewsEvidencePolicy.toEvidence(news("neutral-rumor",
                NewsArchetype.MARKET_RUMOR, NewsItem.StatementType.REPORT,
                NewsClaimPolarity.NEUTRAL, NewsSourceClass.MARKET_RUMOR)).isPresent());
        assertFalse(BlackSharkNewsEvidencePolicy.toEvidence(news("wrong-statement",
                NewsArchetype.CONFIRMED_POSITIVE_FUNDAMENTAL,
                NewsItem.StatementType.CLARIFICATION, NewsClaimPolarity.BULLISH,
                NewsSourceClass.OFFICIAL_COMPANY_ANNOUNCEMENT)).isPresent());
        assertFalse(BlackSharkNewsEvidencePolicy.toEvidence(news("wrong-polarity",
                NewsArchetype.LIQUIDITY_SQUEEZE, NewsItem.StatementType.REPORT,
                NewsClaimPolarity.BULLISH, NewsSourceClass.CREDIBLE_MEDIA_OR_RESEARCH)).isPresent());
        assertFalse(BlackSharkNewsEvidencePolicy.toEvidence(news("unclassified",
                NewsArchetype.MARKET_RUMOR, NewsItem.StatementType.REPORT,
                NewsClaimPolarity.BULLISH, NewsSourceClass.UNCLASSIFIED)).isPresent());
        assertFalse(BlackSharkNewsEvidencePolicy.toEvidence(news("unspecified",
                NewsArchetype.UNSPECIFIED, NewsItem.StatementType.REPORT,
                NewsClaimPolarity.BULLISH, NewsSourceClass.MARKET_RUMOR)).isPresent());
    }

    private static Evidence evidence(DeliveredNews news) {
        Optional<Evidence> result = BlackSharkNewsEvidencePolicy.toEvidence(news);
        assertTrue(result.isPresent());
        return result.orElseThrow();
    }

    private static void assertEvidence(Evidence evidence,
            StockMainAction.model.belief.BeliefProposition proposition,
            EvidenceDirection direction, double reliability, String newsId) {
        assertEquals(BeliefSubject.market(), evidence.target().subject());
        assertEquals(proposition, evidence.target().proposition());
        assertEquals(7L, evidence.observedTick());
        assertEquals(EvidenceCategory.PUBLIC_NEWS, evidence.category());
        assertEquals(EvidenceSource.PUBLIC_NEWS, evidence.source());
        assertEquals(direction, evidence.direction());
        assertEquals(1.0, evidence.strength(), 0.0);
        assertEquals(reliability, evidence.reliability(), 0.0);
        assertEquals(1.0, evidence.freshness(), 0.0);
        assertEquals(newsId, evidence.provenanceKey());
    }

    private static DeliveredNews news(String id, NewsArchetype archetype,
            NewsItem.StatementType statementType, NewsClaimPolarity polarity,
            NewsSourceClass sourceClass) {
        return new DeliveredNews(BLACK_SHARK, id, "typed source", "claim not parsed",
                statementType, 7L, 1L, archetype, sourceClass, polarity);
    }
}
