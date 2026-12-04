package StockMainAction.model.agent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.agent.policy.BlackSharkNewsEvidencePolicy;
import StockMainAction.model.belief.ActorBeliefEngine;
import StockMainAction.model.belief.BeliefKey;
import StockMainAction.model.belief.BeliefSubject;
import StockMainAction.model.belief.BeliefView;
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
import java.util.List;
import org.junit.Test;

public class BlackSharkBeliefNewsGoalTest {
    private static final String ACTOR_ID = "actor.black_shark_capital";
    private static final BeliefSubject MARKET = BeliefSubject.market();

    @Test
    public void newsCanCorroborateButCannotCreateOrInvalidateAGoalAlone() {
        Evidence bullishNews = news("bullish-news", NewsClaimPolarity.BULLISH,
                NewsArchetype.CONFIRMED_POSITIVE_FUNDAMENTAL,
                NewsItem.StatementType.CONFIRMATION);
        BlackSharkBeliefGoalInterpreter interpreter = new BlackSharkBeliefGoalInterpreter();

        BeliefView newsOnly = view(bullishNews);
        BlackSharkGoalEvidenceAssessment alone = interpreter.assess(newsOnly, 1);
        assertFalse(alone.buildQualifying());
        assertFalse(alone.createEvidenceEligible());
        assertFalse(interpreter.assess(newsOnly, GoalType.BUILD_POSITION, 1)
                .invalidateEvidenceEligible());

        Evidence primary = evidence(BlackSharkBeliefVocabulary.ACCUMULATION_ACCEPTANCE,
                EvidenceDirection.SUPPORT, "non-news.accumulation");
        BlackSharkGoalEvidenceAssessment withoutNews = interpreter.assess(view(primary), 1);
        assertFalse(withoutNews.createEvidenceEligible());

        BlackSharkGoalEvidenceAssessment corroborated = interpreter.assess(
                view(primary, bullishNews), 1);
        assertTrue(corroborated.buildQualifying());
        assertTrue(corroborated.createEvidenceEligible());
        assertEquals(GoalType.BUILD_POSITION, corroborated.candidateGoalType());
        assertTrue(corroborated.corroboratingContributors().contains(
                BlackSharkBeliefVocabulary.NEWS_DIRECTIONAL_OUTLOOK.qualifiedId()));

        Evidence bearishNews = news("bearish-news", NewsClaimPolarity.BEARISH,
                NewsArchetype.CONFIRMED_NEGATIVE_FUNDAMENTAL,
                NewsItem.StatementType.CONFIRMATION);
        BlackSharkGoalEvidenceAssessment opposed = interpreter.assess(
                view(evidence(BlackSharkBeliefVocabulary.ACCUMULATION_ACCEPTANCE,
                        EvidenceDirection.SUPPORT, "non-news.accumulation"), bearishNews),
                GoalType.BUILD_POSITION, 1);
        assertFalse(opposed.invalidateEvidenceEligible());
        assertFalse(opposed.createEvidenceEligible());
    }

    private static BeliefView view(Evidence... evidence) {
        ActorBeliefEngine engine = new ActorBeliefEngine(ACTOR_ID,
                BlackSharkBeliefUpdatePolicy.defaults(), BlackSharkBeliefUpdatePolicy.decay(),
                BlackSharkBeliefUpdatePolicy.capacity());
        engine.updateAtMostOnce(1, List.of(evidence));
        return engine.currentView();
    }

    private static Evidence evidence(
            StockMainAction.model.belief.BeliefProposition proposition,
            EvidenceDirection direction, String provenance) {
        return new Evidence(new BeliefKey(MARKET, proposition), 1,
                EvidenceCategory.TRADE_FLOW, EvidenceSource.PUBLIC_MARKET,
                direction, 1.0, 0.98, 1.0, provenance);
    }

    private static Evidence news(String id, NewsClaimPolarity polarity,
            NewsArchetype archetype, NewsItem.StatementType statementType) {
        return BlackSharkNewsEvidencePolicy.toEvidence(new DeliveredNews(
                new NewsRecipientId(ACTOR_ID), id, "typed source", "claim ignored",
                statementType, 1L, 1L, archetype,
                NewsSourceClass.OFFICIAL_COMPANY_ANNOUNCEMENT, polarity)).orElseThrow();
    }
}
