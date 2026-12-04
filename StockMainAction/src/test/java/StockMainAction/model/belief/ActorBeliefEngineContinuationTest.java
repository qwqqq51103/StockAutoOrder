package StockMainAction.model.belief;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.List;
import org.junit.Test;

public class ActorBeliefEngineContinuationTest {
    @Test
    public void exactRestoreRetainsUnknownSignedScoreEvidenceCategoryAndDecay() {
        ActorBeliefEngine source = new ActorBeliefEngine("actor.lao_wang");
        BeliefKey key = new BeliefKey(BeliefSubject.market(),
                new BeliefProposition("market", "depth_pressure", "ORDER_BOOK", 2));
        source.updateAtMostOnce(1, List.of(
                new Evidence(key, 1, EvidenceCategory.PRICE_ACTION,
                        EvidenceSource.PUBLIC_MARKET, EvidenceDirection.SUPPORT,
                        .1, .1, .1, "price"),
                new Evidence(key, 1, EvidenceCategory.TRADE_FLOW,
                        EvidenceSource.PUBLIC_ORDER_BOOK, EvidenceDirection.SUPPORT,
                        .1, .1, .1, "depth")));

        BeliefSnapshot view = source.currentView().find(key).orElseThrow();
        assertEquals(BeliefStance.UNKNOWN, view.stance());
        assertTrue(view.confidence() > 0.0);
        ActorBeliefEngine.ContinuationState captured = source.captureContinuationState();
        ActorBeliefEngine.BeliefContinuation belief = captured.beliefs().get(0);
        assertTrue(belief.score() != 0.0);
        assertEquals(EvidenceCategory.TRADE_FLOW, belief.lastEvidenceCategory());

        ActorBeliefEngine restored = new ActorBeliefEngine("actor.lao_wang");
        restored.restoreContinuationState(captured);
        assertEquals(captured, restored.captureContinuationState());
        source.updateAtMostOnce(2, List.of());
        restored.updateAtMostOnce(2, List.of());
        assertEquals(source.currentView().entries(), restored.currentView().entries());
        assertEquals(source.captureContinuationState(), restored.captureContinuationState());
    }

    @Test
    public void invalidDuplicateKeysAreRejectedWithoutChangingLiveState() {
        ActorBeliefEngine engine = new ActorBeliefEngine("actor.lao_wang");
        BeliefKey key = new BeliefKey(BeliefSubject.market(),
                new BeliefProposition("market", "depth_pressure", "ORDER_BOOK", 2));
        engine.updateAtMostOnce(1, List.of(new Evidence(key, 1,
                EvidenceCategory.ORDER_BOOK, EvidenceSource.PUBLIC_ORDER_BOOK,
                EvidenceDirection.SUPPORT, .4, .8, 1.0, "bid-depth")));
        ActorBeliefEngine.ContinuationState before = engine.captureContinuationState();
        ActorBeliefEngine.BeliefContinuation value = before.beliefs().get(0);
        ActorBeliefEngine.ContinuationState duplicate = new ActorBeliefEngine.ContinuationState(
                before.version(), before.actorId(), before.updatePolicy(), before.decayPolicy(),
                before.capacityPolicy(), before.lastUpdateTick(), before.updateCount(),
                before.duplicateUpdateCount(), List.of(value, value));

        try {
            engine.restoreContinuationState(duplicate);
            fail("duplicate belief key should be rejected");
        } catch (IllegalArgumentException expected) {
            assertEquals(before, engine.captureContinuationState());
        }
    }

    @Test
    public void contradictedTickCannotFollowLastEvidenceTick() {
        ActorBeliefEngine engine = new ActorBeliefEngine("actor.lao_wang");
        BeliefKey key = new BeliefKey(BeliefSubject.market(),
                new BeliefProposition("market", "depth_pressure", "ORDER_BOOK", 2));
        engine.updateAtMostOnce(1, List.of(new Evidence(key, 1,
                EvidenceCategory.ORDER_BOOK, EvidenceSource.PUBLIC_ORDER_BOOK,
                EvidenceDirection.SUPPORT, .4, .8, 1.0, "bid-depth")));
        engine.updateAtMostOnce(2, List.of());
        ActorBeliefEngine.ContinuationState before = engine.captureContinuationState();
        ActorBeliefEngine.BeliefContinuation belief = before.beliefs().get(0);
        var futureContradiction = new ActorBeliefEngine.BeliefContinuation(
                belief.key(), belief.score(), belief.firstObservedTick(),
                belief.lastEvidenceTick(), 2, belief.lastEvidenceCategory(), belief.contributors());
        var invalid = new ActorBeliefEngine.ContinuationState(before.version(), before.actorId(),
                before.updatePolicy(), before.decayPolicy(), before.capacityPolicy(),
                before.lastUpdateTick(), before.updateCount(), before.duplicateUpdateCount(),
                List.of(futureContradiction));

        try {
            engine.restoreContinuationState(invalid);
            fail("contradiction tick after last evidence should be rejected");
        } catch (IllegalArgumentException expected) {
            assertEquals(before, engine.captureContinuationState());
        }
    }
}
