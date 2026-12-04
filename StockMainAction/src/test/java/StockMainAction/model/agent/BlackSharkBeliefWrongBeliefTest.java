package StockMainAction.model.agent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.BlackSharkBeliefTestSupport;
import StockMainAction.model.belief.BeliefKey;
import StockMainAction.model.belief.BeliefLifecycle;
import StockMainAction.model.belief.BeliefStance;
import StockMainAction.model.belief.EvidenceDirection;
import java.util.Optional;
import org.junit.Test;

/** Phase2D.2 fixtures for wrong beliefs, contradiction and lifecycle decay. */
public class BlackSharkBeliefWrongBeliefTest {
    @Test
    public void wrongPositiveBeliefCanBeRevisedByPersistentPublicContradiction() {
        BlackSharkBeliefRuntime runtime = observeRuntime();
        for (int tick = 1; tick <= 3; tick++) {
            runtime.observePreDecision(BlackSharkBeliefTestSupport.observation(tick,
                    BlackSharkBeliefTestSupport.MarketShape.POSITIVE, 20));
        }
        BeliefKey key = key(BlackSharkBeliefVocabulary.INSTITUTIONAL_TREND_PERSISTENCE);
        var initiallyWrong = runtime.currentView().find(key).orElseThrow();
        assertEquals(BeliefStance.SUPPORT, initiallyWrong.stance());

        for (int tick = 4; tick <= 9; tick++) {
            runtime.observePreDecision(BlackSharkBeliefTestSupport.observation(tick,
                    BlackSharkBeliefTestSupport.MarketShape.NEGATIVE, 20));
        }
        var revised = runtime.currentView().find(key).orElseThrow();
        assertTrue("contradiction must be attributed to the latest observed tick",
                revised.lastContradictedTick() >= 4);
        assertEquals("persistent contradiction may revise the stance", BeliefStance.OPPOSE,
                revised.stance());
        assertEquals(BeliefLifecycle.ACTIVE, revised.lifecycle());
        assertTrue(runtime.diagnosticsSnapshot().propositionMetrics()
                .get(key.proposition().qualifiedId()).contradictionEvents() > 0);
        System.out.println("PHASE2D2_WRONG_BELIEF|initial=" + initiallyWrong.stance()
                + "|revised=" + revised.stance() + "|lastContradictedTick="
                + revised.lastContradictedTick());
    }

    @Test
    public void unknownInputDoesNotCreateATradingBeliefAndEvidenceAgesOut() {
        BlackSharkBeliefRuntime runtime = observeRuntime();
        runtime.observePreDecision(BlackSharkBeliefTestSupport.observation(1,
                BlackSharkBeliefTestSupport.MarketShape.NEUTRAL, 20));
        BeliefKey trend = key(BlackSharkBeliefVocabulary.INSTITUTIONAL_TREND_PERSISTENCE);
        assertTrue("UNKNOWN-only input must not create a trend proposition",
                runtime.currentView().find(trend).isEmpty());

        runtime.observePreDecision(BlackSharkBeliefTestSupport.observation(2,
                BlackSharkBeliefTestSupport.MarketShape.POSITIVE, 20));
        Optional<StockMainAction.model.belief.BeliefSnapshot> afterSupport =
                runtime.currentView().find(trend);
        assertTrue(afterSupport.isPresent());
        for (int tick = 3; tick <= 18; tick++) {
            runtime.observePreDecision(BlackSharkBeliefTestSupport.observation(tick,
                    BlackSharkBeliefTestSupport.MarketShape.NEUTRAL, 20));
        }
        assertEquals(BeliefLifecycle.STALE, runtime.currentView().find(trend).orElseThrow().lifecycle());
        for (int tick = 18; tick <= 66; tick++) {
            runtime.observePreDecision(BlackSharkBeliefTestSupport.observation(tick,
                    BlackSharkBeliefTestSupport.MarketShape.NEUTRAL, 20));
        }
        assertEquals(BeliefLifecycle.RETIRED, runtime.currentView().find(trend).orElseThrow().lifecycle());
    }

    @Test
    public void saturatedBuyingPressureAloneDoesNotCreateDistributionAction() {
        BlackSharkBeliefRuntime runtime = observeRuntime();
        for (int tick = 1; tick <= 20; tick++) {
            runtime.observePreDecision(BlackSharkBeliefTestSupport.observation(tick,
                    BlackSharkBeliefTestSupport.MarketShape.POSITIVE, 0));
        }
        BeliefKey distribution = key(BlackSharkBeliefVocabulary.DISTRIBUTION_RISK);
        var snapshot = runtime.currentView().find(distribution);
        assertTrue("flat/no-position actor must not invent distribution risk",
                snapshot.isEmpty());
        assertTrue(runtime.diagnosticsSnapshot().lastEvidence().stream()
                .noneMatch(value -> value.direction() == EvidenceDirection.SUPPORT
                        && value.target().equals(distribution)));
    }

    private static BlackSharkBeliefRuntime observeRuntime() {
        BlackSharkBeliefRuntime runtime = new BlackSharkBeliefRuntime(
                BlackSharkBeliefTestSupport.ACTOR_ID);
        runtime.requestMode(BlackSharkBeliefRuntimeMode.OBSERVE_ONLY);
        runtime.applyModeAtTick(1);
        return runtime;
    }

    private static BeliefKey key(StockMainAction.model.belief.BeliefProposition proposition) {
        return new BeliefKey(StockMainAction.model.belief.BeliefSubject.market(), proposition);
    }
}
