package StockMainAction.model.agent.policy;

import StockMainAction.model.agent.BlackSharkBeliefVocabulary;
import StockMainAction.model.belief.BeliefKey;
import StockMainAction.model.belief.BeliefSubject;
import StockMainAction.model.belief.Evidence;
import StockMainAction.model.belief.EvidenceCategory;
import StockMainAction.model.belief.EvidenceDirection;
import StockMainAction.model.belief.EvidenceSource;
import StockMainAction.model.game.news.DeliveredNews;
import StockMainAction.model.game.news.NewsArchetype;
import StockMainAction.model.game.news.NewsClaimPolarity;
import StockMainAction.model.game.news.NewsSourceClass;
import StockMainAction.model.game.news.NewsItem;
import java.util.Objects;
import java.util.Optional;

/** Converts only adopted typed News tuples into Black Shark-local evidence. */
public final class BlackSharkNewsEvidencePolicy {
    private static final BeliefSubject MARKET = BeliefSubject.market();

    private BlackSharkNewsEvidencePolicy() { }

    public static Optional<Evidence> toEvidence(DeliveredNews news) {
        Objects.requireNonNull(news, "news");
        EvidenceDirection direction = directionFor(news);
        double reliability = NewsSourcePrior.forClass(news.sourceClass());
        if (direction == null || reliability <= 0.0) return Optional.empty();

        var proposition = news.archetype() == NewsArchetype.LIQUIDITY_SQUEEZE
                ? BlackSharkBeliefVocabulary.LIQUIDITY_ACCEPTANCE
                : BlackSharkBeliefVocabulary.NEWS_DIRECTIONAL_OUTLOOK;
        return Optional.of(new Evidence(
                new BeliefKey(MARKET, proposition),
                news.deliveredAtTick(),
                EvidenceCategory.PUBLIC_NEWS,
                EvidenceSource.PUBLIC_NEWS,
                direction,
                1.0,
                reliability,
                1.0,
                news.newsId()));
    }

    private static EvidenceDirection directionFor(DeliveredNews news) {
        NewsArchetype archetype = news.archetype();
        NewsItem.StatementType statementType = news.statementType();
        NewsClaimPolarity polarity = news.claimPolarity();
        if (archetype == NewsArchetype.CONFIRMED_POSITIVE_FUNDAMENTAL
                && statementType == NewsItem.StatementType.CONFIRMATION
                && polarity == NewsClaimPolarity.BULLISH) {
            return EvidenceDirection.SUPPORT;
        }
        if (archetype == NewsArchetype.CONFIRMED_NEGATIVE_FUNDAMENTAL
                && statementType == NewsItem.StatementType.CONFIRMATION
                && polarity == NewsClaimPolarity.BEARISH) {
            return EvidenceDirection.CONTRADICT;
        }
        if (archetype == NewsArchetype.MARKET_RUMOR
                && statementType == NewsItem.StatementType.REPORT) {
            return switch (polarity) {
                case BULLISH -> EvidenceDirection.SUPPORT;
                case BEARISH -> EvidenceDirection.CONTRADICT;
                case NEUTRAL -> null;
            };
        }
        if (archetype == NewsArchetype.LIQUIDITY_SQUEEZE
                && polarity == NewsClaimPolarity.NEUTRAL) {
            return EvidenceDirection.CONTRADICT;
        }
        return null;
    }
}
