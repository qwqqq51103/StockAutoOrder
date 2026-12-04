package StockMainAction.persistence.session;

import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.game.CareerSimulationSpeed;
import java.lang.reflect.Field;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.Test;
import static org.junit.Assert.*;

public class GameSessionRuntimeCareerPublicIntelligenceOwnerSnapshotTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void captureReturnsRevisionThreeWithTrustedEmptyArchiveCoverageStart() throws Exception {
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(91_205L, CLOCK)) {
            runtime.stopAutoPriceFluctuation();

            CareerPublicIntelligenceOwnerSnapshot snapshot =
                    runtime.captureCareerPublicIntelligenceOwnerSnapshot(
                            runtime.currentGeneration());

            assertEquals(3, snapshot.revision());
            Object journal = field(runtime, "publicIntelligenceJournal");
            assertEquals(field(journal, "coverageStartTick"), snapshot.coverageStartTick());
            assertTrue(snapshot.coverageStartTick() <= snapshot.simulationTick());
            assertTrue(snapshot.coverageStartTick()
                    <= snapshot.journal().lastProducedSimulationTick());
            assertNotNull(snapshot.careerId());
            assertTrue(snapshot.transitionArchive().entries().isEmpty());
            assertEquals(0L, snapshot.transitionArchive().metadata().archiveHighWater());
            assertEquals(CareerPublicIntelligenceOwnerSnapshot.ArchivePassOutcome.NONE,
                    snapshot.transitionArchive().metadata().lastPassOutcome());
            assertEquals(CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage.UNKNOWN,
                    snapshot.rootTransitionHistoryCoverage());
        }
    }

    @Test
    public void trustedCareerTickCompletesTheSourceArchiveDualWrite() {
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(91_207L, CLOCK)) {
            runtime.stopAutoPriceFluctuation();
            assertTrue(runtime.openCareerMarket(runtime.currentGeneration(), 1));
            CareerPublicIntelligenceOwnerSnapshot before =
                    runtime.captureCareerPublicIntelligenceOwnerSnapshot(
                            runtime.currentGeneration());
            for (int tick = 0; tick < 32; tick++) runtime.runSimulationTick();

            CareerPublicIntelligenceOwnerSnapshot snapshot =
                    runtime.captureCareerPublicIntelligenceOwnerSnapshot(
                            runtime.currentGeneration());
            assertEquals(before.simulationTick() + 32, snapshot.simulationTick());
            assertEquals(before.coverageStartTick(), snapshot.coverageStartTick());
            assertTrue(snapshot.coverageStartTick()
                    <= snapshot.journal().lastProducedSimulationTick());
            assertEquals(snapshot.journal().nextSequence(),
                    snapshot.journal().sourceConfirmedHighWater());
            assertTrue(snapshot.journal().sourceConfirmedHighWater() > 0L);
            assertEquals(snapshot.journal().sourceConfirmedHighWater(),
                    snapshot.transitionArchive().metadata().archiveHighWater());
            assertEquals(1L, snapshot.transitionArchive().entries().get(0)
                    .identity().sequence());
            assertEquals(CareerPublicIntelligenceOwnerSnapshot.ArchivePassOutcome.COMPLETED,
                    snapshot.transitionArchive().metadata().lastPassOutcome());
        }
    }

    @Test
    public void pausedCareerProbeDoesNotReserveOrAdvanceHistory() {
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(91_208L, CLOCK)) {
            runtime.stopAutoPriceFluctuation();
            assertTrue(runtime.openCareerMarket(runtime.currentGeneration(), 1));
            runtime.setCareerSimulationSpeed(CareerSimulationSpeed.PAUSED);
            CareerPublicIntelligenceOwnerSnapshot before =
                    runtime.captureCareerPublicIntelligenceOwnerSnapshot(
                            runtime.currentGeneration());

            runtime.runSimulationTick();

            CareerPublicIntelligenceOwnerSnapshot after =
                    runtime.captureCareerPublicIntelligenceOwnerSnapshot(
                            runtime.currentGeneration());
            assertEquals(before.simulationTick(), after.simulationTick());
            assertEquals(before.coverageStartTick(), after.coverageStartTick());
            assertEquals(before.journal().nextSequence(), after.journal().nextSequence());
            assertEquals(before.transitionArchive().metadata().lastPreparationStamp(),
                    after.transitionArchive().metadata().lastPreparationStamp());
            assertEquals(CareerPublicIntelligenceOwnerSnapshot.ArchivePassOutcome.NONE,
                    after.transitionArchive().metadata().lastPassOutcome());
        }
    }

    @Test
    public void unknownOriginCareerCannotCaptureTrustedCoverageStart() throws Exception {
        StockMarketModel model = StockMarketModel.createCareerSession(91_213L, CLOCK);
        try (GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            runtime.stopAutoPriceFluctuation();
            Object lineage = field(runtime, "careerLineage");
            assertEquals("UNKNOWN", String.valueOf(field(lineage, "originStatus")));
            assertEquals("INCOMPLETE", String.valueOf(field(lineage, "historyCoverage")));
            try {
                runtime.captureCareerPublicIntelligenceOwnerSnapshot(
                        runtime.currentGeneration());
                fail("unknown-origin Career must not capture trusted coverage provenance");
            } catch (IllegalStateException expected) {
                assertEquals("Career public-intelligence capture requires the active trusted root",
                        expected.getMessage());
            }
        }
    }

    private static Object field(Object target, String name) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }
}
