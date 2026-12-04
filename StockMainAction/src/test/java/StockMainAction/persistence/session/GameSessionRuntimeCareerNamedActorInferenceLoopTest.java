package StockMainAction.persistence.session;

import static org.junit.Assert.*;

import StockMainAction.application.formal.FormalTradingCommandGateway;
import StockMainAction.application.formal.FormalTradingQueryFacade;
import StockMainAction.application.intelligence.CareerNamedActorInferenceCandidateView;
import StockMainAction.model.CareerKevinCadenceSupportOwnerSnapshot;
import StockMainAction.model.CareerKevinStrategyModeOwnerSnapshot;
import StockMainAction.model.agent.CareerKevinNamedActorMisreadOwnerSnapshot;
import StockMainAction.model.agent.KevinGoalStrategyMode;
import StockMainAction.model.intelligence.CareerNamedActorInferencePolicy;
import StockMainAction.model.intelligence.activity.ParticipantAttributionLevel;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;

public class GameSessionRuntimeCareerNamedActorInferenceLoopTest {
    private static final long SEED = 9_361L;
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-11-17T00:00:00Z"), ZoneOffset.UTC);
    private static final int TICKS_PER_DAY = 1_200;

    @Test(timeout = 60_000L)
    public void kevinUsesPriorConfirmedAnonymousEvidenceOnHisCareerDecisionPath()
            throws Exception {
        try (GameSessionRuntime root = GameSessionRuntime.createCareer(SEED, CLOCK)) {
            root.stopAutoPriceFluctuation();
            SessionGeneration generation = root.currentGeneration();
            FormalTradingCommandGateway commands =
                    FormalTradingCommandGateway.inMemoryCareer(root);
            FormalTradingQueryFacade queries = new FormalTradingQueryFacade(root);
            assertTrue(commands.openCareerMarket(generation, 1).successful());

            CareerKevinNamedActorMisreadOwnerSnapshot activeMisread = null;
            CareerKevinCadenceSupportOwnerSnapshot support = null;
            boolean sawAnonymousPublicActivity = false;
            for (int tick = 0; tick < TICKS_PER_DAY; tick++) {
                root.runSimulationTick();
                var publicActivities = queries.readParticipantActivity().currentActivities();
                if (!publicActivities.isEmpty()) {
                    sawAnonymousPublicActivity = true;
                    assertTrue("Career participant activity must stay anonymous",
                            publicActivities.stream().allMatch(signal ->
                                    signal.attributionLevel()
                                            == ParticipantAttributionLevel.UNKNOWN));
                }
                CareerKevinNamedActorMisreadOwnerSnapshot snapshot =
                        root.captureCareerKevinNamedActorMisreadOwnerSnapshot(generation);
                if (snapshot.runtimeState().initialized() == null
                        || !snapshot.runtimeState().initialized().breakoutChaseMisread()) {
                    continue;
                }
                activeMisread = snapshot;
                support = root.captureCareerKevinCadenceSupportOwnerSnapshot(generation);
                break;
            }

            assertNotNull("the adopted Career evidence path must activate Kevin in this seed",
                    activeMisread);
            var identity = activeMisread.identity();
            var initialized = activeMisread.runtimeState().initialized();
            var evaluation = initialized.accumulator().latest();
            assertEquals(identity.simulationTick(), initialized.eligibleDecisionTick());
            assertTrue(evaluation.available());
            assertTrue(evaluation.meetsThreshold());
            assertEquals(5, CareerNamedActorInferencePolicy.KEVIN_SCORE_THRESHOLD);
            assertEquals(2, CareerNamedActorInferencePolicy.KEVIN_MIN_DISTINCT_TICKS);
            assertEquals(CareerNamedActorInferencePolicy.KEVIN_SCORE_THRESHOLD,
                    initialized.accumulator().threshold());
            assertEquals(CareerNamedActorInferencePolicy.KEVIN_MIN_DISTINCT_TICKS,
                    initialized.accumulator().minimumDistinctTicks());
            assertTrue(evaluation.score() >= CareerNamedActorInferencePolicy.KEVIN_SCORE_THRESHOLD);
            assertTrue(evaluation.supportingDistinctTicks()
                    >= CareerNamedActorInferencePolicy.KEVIN_MIN_DISTINCT_TICKS);
            assertTrue(evaluation.risingPriceConfirmed());
            assertTrue(evaluation.sourceTick() < initialized.eligibleDecisionTick());
            assertTrue("Kevin must have consumed actual anonymous evidence",
                    !evaluation.evidence().isEmpty());

            assertNotNull(support);
            assertEquals(identity.simulationTick(),
                    support.captureIdentity().simulationTick());
            assertEquals("Kevin's Goal-aware tactical adapter must execute on the same tick",
                    identity.simulationTick(), support.tacticalState().lastDecisionTick());
            assertNotNull(support.tacticalState().lastDecision());
            CareerKevinStrategyModeOwnerSnapshot mode =
                    root.captureCareerKevinStrategyModeOwnerSnapshot(generation);
            assertFalse(mode.modelMigrationEnabled());
            assertEquals(KevinGoalStrategyMode.LEGACY, mode.coordinatorStrategyMode());

            CareerNamedActorInferenceCandidateView candidate =
                    queries.readCareerNamedActorInferenceCandidate(generation);
            assertEquals(generation.value(), candidate.generation());
            assertNotEquals(CareerNamedActorInferenceCandidateView.CandidateStatus.UNAVAILABLE,
                    candidate.status());
            assertTrue("the player must observe at least one anonymous public activity",
                    sawAnonymousPublicActivity);
        }
    }

}
