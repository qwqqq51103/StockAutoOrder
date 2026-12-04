package StockMainAction.model.belief;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.agent.BlackSharkBeliefUpdatePolicy;
import StockMainAction.model.agent.BlackSharkBeliefVocabulary;
import java.util.List;
import org.junit.Test;

public class ActorBeliefEngineNewsTimingTest {
    private static final String ACTOR_ID = "actor.black_shark_capital";
    private static final BeliefKey NEWS_KEY = new BeliefKey(
            BeliefSubject.market(), BlackSharkBeliefVocabulary.NEWS_DIRECTIONAL_OUTLOOK);
    private static final BeliefKey LIQUIDITY_KEY = new BeliefKey(
            BeliefSubject.market(), BlackSharkBeliefVocabulary.LIQUIDITY_ACCEPTANCE);

    @Test
    public void newsRetentionUsesElapsedTicksAndLifecycleUsesAbsoluteAge() {
        ActorBeliefEngine stepped = blackSharkEngine();
        stepped.updateAtMostOnceWithNewsTiming(1, List.of(news(1, NEWS_KEY)));
        for (int tick = 2; tick <= 8; tick++) {
            stepped.updateAtMostOnceWithNewsTiming(tick, List.of());
        }

        double expectedAfterSevenTicks = 0.24 * Math.pow(0.975, 7);
        assertEquals(expectedAfterSevenTicks, confidence(stepped, NEWS_KEY), 1.0e-12);
        assertEquals(1L, snapshot(stepped, NEWS_KEY).lastEvidenceTick());
        assertEquals(BeliefLifecycle.ACTIVE, snapshot(stepped, NEWS_KEY).lifecycle());

        double beforeDuplicate = confidence(stepped, NEWS_KEY);
        stepped.updateAtMostOnceWithNewsTiming(8, List.of(news(8, NEWS_KEY)));
        assertEquals(beforeDuplicate, confidence(stepped, NEWS_KEY), 0.0);

        ActorBeliefEngine jumped = blackSharkEngine();
        jumped.updateAtMostOnceWithNewsTiming(1, List.of(news(1, NEWS_KEY)));
        jumped.updateAtMostOnceWithNewsTiming(8, List.of());
        assertEquals(confidence(stepped, NEWS_KEY), confidence(jumped, NEWS_KEY), 1.0e-12);
        jumped.updateAtMostOnceWithNewsTiming(17, List.of());
        assertEquals(BeliefLifecycle.STALE, snapshot(jumped, NEWS_KEY).lifecycle());
        jumped.updateAtMostOnceWithNewsTiming(65, List.of());
        assertEquals(BeliefLifecycle.RETIRED, snapshot(jumped, NEWS_KEY).lifecycle());
        assertEquals(0.0, confidence(jumped, NEWS_KEY), 0.0);
    }

    @Test
    public void delayedFreshNewsDiscountsCappedDeltaAndKeepsDeliveryTick() {
        ActorBeliefEngine engine = blackSharkEngine();
        engine.updateAtMostOnceWithNewsTiming(6, List.of(news(1, NEWS_KEY)));

        BeliefSnapshot snapshot = snapshot(engine, NEWS_KEY);
        assertEquals(0.24 * Math.pow(0.975, 5), snapshot.confidence(), 1.0e-12);
        assertEquals(1L, snapshot.firstObservedTick());
        assertEquals(1L, snapshot.lastEvidenceTick());
        assertEquals(EvidenceCategory.PUBLIC_NEWS, snapshot.lastEvidenceCategory());
        assertEquals(1L, snapshot.contributors().get(0).observedTick());
    }

    @Test
    public void staleNewsCannotCreateOrRefreshMixedLiquidityBelief() {
        ActorBeliefEngine empty = blackSharkEngine();
        empty.updateAtMostOnceWithNewsTiming(17, List.of(news(1, NEWS_KEY)));
        assertTrue(empty.currentView().snapshots().isEmpty());

        ActorBeliefEngine withStaleNews = blackSharkEngine();
        ActorBeliefEngine withoutNews = blackSharkEngine();
        Evidence liquidity = new Evidence(LIQUIDITY_KEY, 1, EvidenceCategory.LIQUIDITY,
                EvidenceSource.PUBLIC_MARKET, EvidenceDirection.SUPPORT,
                1.0, 1.0, 1.0, "depth-1");
        withStaleNews.updateAtMostOnce(1, List.of(liquidity));
        withoutNews.updateAtMostOnce(1, List.of(liquidity));

        withStaleNews.updateAtMostOnceWithNewsTiming(17, List.of(news(1, LIQUIDITY_KEY)));
        withoutNews.updateAtMostOnceWithNewsTiming(17, List.of());
        assertEquals(confidence(withoutNews, LIQUIDITY_KEY),
                confidence(withStaleNews, LIQUIDITY_KEY), 0.0);
        assertEquals(1L, snapshot(withStaleNews, LIQUIDITY_KEY).lastEvidenceTick());
        assertEquals(EvidenceCategory.LIQUIDITY,
                snapshot(withStaleNews, LIQUIDITY_KEY).lastEvidenceCategory());
        assertEquals(BeliefLifecycle.STALE,
                snapshot(withStaleNews, LIQUIDITY_KEY).lifecycle());

        withStaleNews.updateAtMostOnceWithNewsTiming(65, List.of());
        assertEquals(BeliefLifecycle.RETIRED,
                snapshot(withStaleNews, LIQUIDITY_KEY).lifecycle());
        assertEquals(0.0, confidence(withStaleNews, LIQUIDITY_KEY), 0.0);
    }

    @Test
    public void mixedLiquidityAggregateUsesTheLastEvidenceCategoryForDecay() {
        ActorBeliefEngine engine = blackSharkEngine();
        Evidence liquidity = new Evidence(LIQUIDITY_KEY, 1, EvidenceCategory.LIQUIDITY,
                EvidenceSource.PUBLIC_MARKET, EvidenceDirection.SUPPORT,
                1.0, 1.0, 1.0, "depth-1");
        engine.updateAtMostOnceWithNewsTiming(1, List.of(liquidity));
        engine.updateAtMostOnceWithNewsTiming(2, List.of(
                new Evidence(LIQUIDITY_KEY, 2, EvidenceCategory.LIQUIDITY,
                        EvidenceSource.PUBLIC_MARKET, EvidenceDirection.SUPPORT,
                        1.0, 1.0, 1.0, "depth-2"),
                news(2, LIQUIDITY_KEY)));

        double mixedScore = confidence(engine, LIQUIDITY_KEY);
        assertEquals(EvidenceCategory.PUBLIC_NEWS,
                snapshot(engine, LIQUIDITY_KEY).lastEvidenceCategory());
        for (int tick = 3; tick <= 8; tick++) {
            engine.updateAtMostOnceWithNewsTiming(tick, List.of());
        }
        assertEquals(mixedScore * Math.pow(0.975, 6),
                confidence(engine, LIQUIDITY_KEY), 1.0e-12);
    }

    @Test
    public void newsAwareEntryPointPreservesLegacyNonNewsDecay() {
        ActorBeliefEngine legacy = blackSharkEngine();
        ActorBeliefEngine newsAware = blackSharkEngine();
        Evidence marketEvidence = new Evidence(LIQUIDITY_KEY, 1, EvidenceCategory.LIQUIDITY,
                EvidenceSource.PUBLIC_MARKET, EvidenceDirection.SUPPORT,
                0.8, 0.7, 1.0, "market-observation");
        legacy.updateAtMostOnce(1, List.of(marketEvidence));
        newsAware.updateAtMostOnceWithNewsTiming(1, List.of(marketEvidence));
        for (int tick = 2; tick <= 8; tick++) {
            legacy.updateAtMostOnce(tick, List.of());
            newsAware.updateAtMostOnceWithNewsTiming(tick, List.of());
        }
        assertEquals(confidence(legacy, LIQUIDITY_KEY),
                confidence(newsAware, LIQUIDITY_KEY), 0.0);
    }

    private static ActorBeliefEngine blackSharkEngine() {
        return new ActorBeliefEngine(ACTOR_ID,
                BlackSharkBeliefUpdatePolicy.defaults(),
                BlackSharkBeliefUpdatePolicy.decay(),
                BlackSharkBeliefUpdatePolicy.capacity());
    }

    private static Evidence news(long deliveryTick, BeliefKey key) {
        return new Evidence(key, deliveryTick, EvidenceCategory.PUBLIC_NEWS,
                EvidenceSource.PUBLIC_NEWS, EvidenceDirection.SUPPORT,
                1.0, 0.98, 1.0, "news-" + deliveryTick);
    }

    private static BeliefSnapshot snapshot(ActorBeliefEngine engine, BeliefKey key) {
        return engine.currentView().find(key).orElseThrow();
    }

    private static double confidence(ActorBeliefEngine engine, BeliefKey key) {
        return snapshot(engine, key).confidence();
    }
}
