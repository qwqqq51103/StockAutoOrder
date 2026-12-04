package StockMainAction.model.intelligence;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.intelligence.activity.ParticipantActivityEngine;
import java.util.List;
import org.junit.Test;

/**
 * Characterizes the Phase 3B.3.4 hard stop: current public query history
 * cannot reconstruct a signal/activity that was never observed at its active
 * tick.  This test intentionally does not change the frozen domain seam.
 */
public class FastForwardObservabilityGapTest {
    @Test
    public void queryBoundedHistoryCannotRecoverAnUnobservedSignal() {
        BoundedMarketSignalState observedPath = new BoundedMarketSignalState();
        observedPath.apply(signalEvaluation(100L));
        observedPath.apply(emptyEvaluation(103L));
        assertFalse(observedPath.view(103L, "台積電", List.of(), List.of())
                .recentTransitions().isEmpty());

        BoundedMarketSignalState skippedPath = new BoundedMarketSignalState();
        skippedPath.apply(emptyEvaluation(103L));
        assertTrue(skippedPath.view(103L, "台積電", List.of(), List.of())
                .recentTransitions().isEmpty());
    }

    @Test
    public void latePublicViewCannotRecoverParticipantActivityFromMissingL1Signal() {
        PublicMarketIntelligenceView lateView = new PublicMarketIntelligenceView(
                103L, "台積電", List.of(), List.of(), List.of(), List.of(), 0);
        assertTrue(new ParticipantActivityEngine().evaluate(lateView).observations().isEmpty());
    }

    private static PublicMarketSignalEngine.Evaluation signalEvaluation(long tick) {
        return new PublicMarketSignalEngine.Evaluation(
                tick,
                List.of(new PublicMarketSignalEngine.SignalObservation(
                        MarketSignalType.VOLUME_SURGE,
                        tick,
                        tick + PublicMarketSignalEngine.DEFAULT_EXPIRY_TICKS,
                        MarketSignalBias.NEUTRAL,
                        MarketSignalCondition.ELEVATED,
                        SignalStrength.MODERATE,
                        SignalEvidenceQuality.HIGH,
                        SignalExplanationKey.VOLUME_RELATIVE_BASELINE,
                        new SignalEvidence(2.0, 1.0, 12))),
                List.of(), List.of());
    }

    private static PublicMarketSignalEngine.Evaluation emptyEvaluation(long tick) {
        return new PublicMarketSignalEngine.Evaluation(tick, List.of(), List.of(), List.of());
    }
}
