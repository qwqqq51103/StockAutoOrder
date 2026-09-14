package StockMainAction.model.belief;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class BeliefDomainTest {
    private static final BeliefSubject MARKET = BeliefSubject.of(
            BeliefSubjectKind.MARKET, "market", "公開市場");
    private static final BeliefProposition BREAKOUT = new BeliefProposition(
            "market", "breakout_genuine", "MARKET_REGIME", 1);

    @Test
    public void identityAndVersionAreStable() {
        assertEquals(MARKET, BeliefSubject.of(BeliefSubjectKind.MARKET, "market", "Market"));
        assertEquals(new BeliefProposition("market", "breakout_genuine", "OTHER", 1),
                new BeliefProposition("market", "breakout_genuine", "OTHER", 1));
        assertFalse(BREAKOUT.equals(new BeliefProposition(
                "market", "breakout_genuine", "MARKET_REGIME", 2)));
        assertEquals("market.breakout_genuine.v1", BREAKOUT.qualifiedId());
    }

    @Test
    public void wrongBeliefIsRepresentedAsBoundedEvidenceNotTruth() {
        ActorBeliefEngine engine = new ActorBeliefEngine("actor.lao_wang");
        BeliefKey key = new BeliefKey(MARKET, BREAKOUT);
        engine.updateAtMostOnce(1, List.of(evidence(key, EvidenceDirection.SUPPORT, "test")));
        BeliefSnapshot snapshot = engine.currentView().find(key).orElseThrow();
        assertEquals(BeliefStance.SUPPORT, snapshot.stance());
        assertTrue(snapshot.confidence() > 0.0 && snapshot.confidence() <= 1.0);
        assertEquals(BeliefLifecycle.ACTIVE, snapshot.lifecycle());
    }

    @Test
    public void sameEvidenceCanProduceDifferentBeliefUnderDifferentPolicy() {
        BeliefKey key = new BeliefKey(MARKET, BREAKOUT);
        EnumMap<EvidenceCategory, Double> weakWeights = new EnumMap<>(EvidenceCategory.class);
        weakWeights.put(EvidenceCategory.PRICE_ACTION, 0.1);
        ActorBeliefEngine normal = new ActorBeliefEngine("actor.normal");
        ActorBeliefEngine cautious = new ActorBeliefEngine("actor.cautious",
                new BeliefUpdatePolicy(0.26, 0.42, 1.0, 0.28, 0.42, 0.10, weakWeights),
                BeliefDecayPolicy.defaults(), BeliefCapacityPolicy.defaults());
        Evidence observation = evidence(key, EvidenceDirection.SUPPORT, "same-observation");
        normal.updateAtMostOnce(1, List.of(observation));
        cautious.updateAtMostOnce(1, List.of(observation));
        assertTrue(normal.currentView().find(key).orElseThrow().confidence()
                > cautious.currentView().find(key).orElseThrow().confidence());
    }

    @Test
    public void contradictionIsBoundedAndDoesNotOrdinarilyOscillateThroughUnknownFloor() {
        BeliefKey key = new BeliefKey(MARKET, BREAKOUT);
        ActorBeliefEngine engine = new ActorBeliefEngine("actor.lao_wang");
        engine.updateAtMostOnce(1, List.of(evidence(key, EvidenceDirection.SUPPORT, "support")));
        assertEquals(BeliefStance.SUPPORT, engine.currentView().find(key).orElseThrow().stance());
        engine.updateAtMostOnce(2, List.of(evidence(key, EvidenceDirection.CONTRADICT, "contradiction")));
        BeliefSnapshot after = engine.currentView().find(key).orElseThrow();
        assertEquals(BeliefStance.UNKNOWN, after.stance());
        assertTrue(after.confidence() <= 1.0);
        assertEquals(2, after.lastContradictedTick());
    }

    @Test
    public void decayTransitionsToStaleAndRetired() {
        BeliefKey key = new BeliefKey(MARKET, BREAKOUT);
        ActorBeliefEngine engine = new ActorBeliefEngine("actor.lao_wang",
                BeliefUpdatePolicy.defaults(), new BeliefDecayPolicy(null, 2, 4),
                BeliefCapacityPolicy.defaults());
        engine.updateAtMostOnce(1, List.of(evidence(key, EvidenceDirection.SUPPORT, "decay")));
        engine.updateAtMostOnce(3, List.of());
        assertEquals(BeliefLifecycle.STALE, engine.currentView().find(key).orElseThrow().lifecycle());
        engine.updateAtMostOnce(5, List.of());
        assertEquals(BeliefLifecycle.RETIRED, engine.currentView().find(key).orElseThrow().lifecycle());
    }

    @Test
    public void capacityAndProvenanceAreBounded() {
        BeliefCapacityPolicy capacity = new BeliefCapacityPolicy(3, 3, 4);
        ActorBeliefEngine engine = new ActorBeliefEngine("actor.lao_wang",
                BeliefUpdatePolicy.defaults(), BeliefDecayPolicy.defaults(), capacity);
        for (int i = 0; i < 8; i++) {
            BeliefProposition proposition = new BeliefProposition("test", "p" + i, "TEST", 1);
            engine.updateAtMostOnce(i + 1, List.of(evidence(
                    new BeliefKey(MARKET, proposition), EvidenceDirection.SUPPORT, "p" + i)));
        }
        assertTrue(engine.currentView().snapshots().size() <= 3);
        engine.currentView().snapshots().values().forEach(value ->
                assertTrue(value.contributors().size() <= 3));
    }

    @Test
    public void viewIsImmutableAndDuplicateTickIsNotAppliedTwice() {
        BeliefKey key = new BeliefKey(MARKET, BREAKOUT);
        ActorBeliefEngine engine = new ActorBeliefEngine("actor.lao_wang");
        engine.updateAtMostOnce(1, List.of(evidence(key, EvidenceDirection.SUPPORT, "once")));
        engine.updateAtMostOnce(1, List.of(evidence(key, EvidenceDirection.SUPPORT, "twice")));
        assertEquals(1L, engine.updateCount());
        assertEquals(1L, engine.duplicateUpdateCount());
        try {
            engine.currentView().snapshots().clear();
            throw new AssertionError("BeliefView must be immutable");
        } catch (UnsupportedOperationException expected) {
            // expected
        }
    }

    private static Evidence evidence(BeliefKey key, EvidenceDirection direction, String provenance) {
        return new Evidence(key, 1, EvidenceCategory.PRICE_ACTION,
                EvidenceSource.PUBLIC_MARKET, direction, 1.0, 1.0, 1.0, provenance);
    }
}
