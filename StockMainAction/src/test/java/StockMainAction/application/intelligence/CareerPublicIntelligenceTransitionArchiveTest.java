package StockMainAction.application.intelligence;

import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot.ArchivePassOutcome;
import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot.ArchivedTransition;
import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot.TransitionArchiveMetadata;
import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot.TransitionArchiveState;
import StockMainAction.model.game.CareerId;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import StockMainAction.model.intelligence.MarketSignalType;
import StockMainAction.model.intelligence.SignalStrength;
import StockMainAction.model.intelligence.activity.ParticipantActivityType;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.lang.reflect.Modifier;
import org.junit.Test;
import static org.junit.Assert.*;

public class CareerPublicIntelligenceTransitionArchiveTest {
    @Test
    public void researchCursorCannotBeConstructedByExternalCallers() {
        assertEquals(0, CareerPublicIntelligenceResearchCursor.class.getConstructors().length);
        for (var constructor : CareerPublicIntelligenceResearchCursor.class
                .getDeclaredConstructors()) {
            assertFalse(Modifier.isPublic(constructor.getModifiers()));
        }
    }

    @Test
    public void trustedRootRejectsInternallyConstructedCursorFromAnotherGeneration() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-01T00:00:00Z"), ZoneOffset.UTC);
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(91_304L, clock)) {
            runtime.stopAutoPriceFluctuation();
            SessionGeneration generation = runtime.currentGeneration();
            CareerPublicIntelligenceResearchPage current =
                    runtime.readCareerPublicResearchPage(generation);
            CareerPublicIntelligenceResearchCursor stale =
                    new CareerPublicIntelligenceResearchCursor(current.careerId(),
                            "CAREER_ROOT_PUBLIC_INTELLIGENCE", "PRIMARY",
                            generation.value() + 1L, current.anchorHighWater(),
                            Math.addExact(current.anchorHighWater(), 1L));
            try {
                runtime.readCareerPublicResearchPage(generation, stale);
                fail("a cursor from another generation must be rejected");
            } catch (IllegalArgumentException expected) {
                // Expected fail-closed behavior.
            }
        }
    }

    @Test
    public void reservesFourteenSlotsWithoutAdvancingArchiveAndCancelsCleanly() {
        CareerPublicIntelligenceTransitionArchive archive =
                new CareerPublicIntelligenceTransitionArchive(7L);

        CareerPublicIntelligenceTransitionArchive.Reservation reservation =
                archive.reserveEligibleTick(0L, 12, 1L);

        assertEquals(14, reservation.reservedReferenceSlots());
        assertEquals(1L, reservation.firstReservedSequence());
        assertEquals(14L, reservation.lastReservedSequence());
        CareerPublicIntelligenceTransitionArchive.State reserved = archive.snapshot();
        assertEquals(0L, reserved.archiveHighWater());
        assertTrue(reserved.entries().isEmpty());
        assertEquals(1L, reserved.activePassStamp());
        assertEquals(1L, reserved.lastPreparationStamp());
        assertEquals(CareerPublicIntelligenceTransitionArchive.PassOutcome.RESERVED,
                reserved.lastPassOutcome());

        assertEquals(CareerPublicIntelligenceTransitionArchive.CancellationOutcome.PREVENTED,
                archive.cancelUnconsumedReservation(reservation, 0L));
        CareerPublicIntelligenceTransitionArchive.State prevented = archive.snapshot();
        assertEquals(0L, prevented.archiveHighWater());
        assertTrue(prevented.entries().isEmpty());
        assertEquals(0L, prevented.activePassStamp());
        assertEquals(CareerPublicIntelligenceTransitionArchive.PassOutcome.PREVENTED,
                prevented.lastPassOutcome());
    }

    @Test
    public void checkedPreflightRejectsCapacitySequenceAndTimeStepOverflow() {
        expectArithmetic(() -> CareerPublicIntelligenceTransitionArchive
                .checkedRequiredCapacity(Integer.MAX_VALUE));
        expectArithmetic(() -> CareerPublicIntelligenceTransitionArchive
                .checkedLastReservedSequence(Long.MAX_VALUE - 13L));
        expectArithmetic(() -> CareerPublicIntelligenceTransitionArchive
                .checkedNextTimeStep(Integer.MAX_VALUE));
        assertEquals(8, MarketSignalType.values().length);
        assertEquals(6, ParticipantActivityType.values().length);
        assertEquals(14, CareerPublicIntelligenceTransitionArchive.MAX_REFERENCE_SLOTS_PER_PASS);
    }

    @Test
    public void candidateAppendAdvancesOnlyArchiveLocalHighWaterAndZeroEntryPassCompletes()
            throws Exception {
        CareerPublicIntelligenceTransitionArchive archive =
                new CareerPublicIntelligenceTransitionArchive(7L);
        CareerPublicIntelligenceTransitionArchive.Reservation first =
                archive.reserveEligibleTick(0L, 12, 1L);
        archive.markFailureAuthorityIssued(first);
        assertTrue(archive.snapshot().failureAuthorityOutstanding());
        archive.prepareCandidate(first, 1L);
        assertEquals(1L, archive.snapshot().pendingCandidateSequence());
        archive.appendArchiveCandidate(first, record(7L, 1L));
        assertEquals(1L, archive.snapshot().archiveHighWater());
        assertFalse(archive.snapshot().candidatePending());
        archive.markFailureAuthorityRevoked(first);
        archive.completePass(first, 13);

        CareerPublicIntelligenceTransitionArchive.Reservation second =
                archive.reserveEligibleTick(1L, 13, 2L);
        archive.completePass(second, 14);
        CareerPublicIntelligenceTransitionArchive.State completed = archive.snapshot();
        assertEquals(1L, completed.archiveHighWater());
        assertEquals(14L, completed.lastCompletedPassTick());
        assertEquals(2L, completed.lastPreparationStamp());
        assertEquals(CareerPublicIntelligenceTransitionArchive.PassOutcome.COMPLETED,
                completed.lastPassOutcome());
    }

    @Test
    public void researchPagesAreNewestFirstAndStayPinnedToTheirOriginalHighWater() {
        CareerPublicIntelligenceTransitionArchive archive =
                new CareerPublicIntelligenceTransitionArchive(7L);
        for (long sequence = 1L; sequence <= 23L; sequence++) {
            append(archive, sequence);
        }

        CareerPublicIntelligenceTransitionArchive.ReadPage first =
                archive.readPage(23L, 24L, 20);
        assertEquals(20, first.records().size());
        assertEquals(23L, first.records().get(0).sequence());
        assertEquals(4L, first.records().get(19).sequence());

        append(archive, 24L);
        CareerPublicIntelligenceTransitionArchive.ReadPage second =
                archive.readPage(23L, 4L, 20);
        assertEquals(3, second.records().size());
        assertEquals(3L, second.records().get(0).sequence());
        assertEquals(1L, second.records().get(2).sequence());
        assertEquals(24L, second.metadata().archiveHighWater());
    }

    @Test
    public void ambiguousCandidateKeepsPendingIdentityAndPreventsReplay() {
        CareerPublicIntelligenceTransitionArchive archive =
                new CareerPublicIntelligenceTransitionArchive(7L);
        CareerPublicIntelligenceTransitionArchive.Reservation reservation =
                archive.reserveEligibleTick(0L, 0, 1L);
        archive.prepareCandidate(reservation, 1L);
        archive.markInDoubt(reservation);

        CareerPublicIntelligenceTransitionArchive.State uncertain = archive.snapshot();
        assertEquals(CareerPublicIntelligenceTransitionArchive.PassOutcome.IN_DOUBT,
                uncertain.lastPassOutcome());
        assertEquals(1L, uncertain.pendingCandidateSequence());
        assertEquals(1L, uncertain.pendingCandidatePassStamp());
        assertEquals(0L, uncertain.archiveHighWater());
        assertTrue(uncertain.entries().isEmpty());
        expectIllegalState(() -> archive.reserveEligibleTick(0L, 0, 2L));
    }

    @Test
    public void cancellationWithOutstandingFailureAuthorityBecomesInDoubt() {
        CareerPublicIntelligenceTransitionArchive archive =
                new CareerPublicIntelligenceTransitionArchive(7L);
        CareerPublicIntelligenceTransitionArchive.Reservation reservation =
                archive.reserveEligibleTick(0L, 0, 1L);
        archive.markFailureAuthorityIssued(reservation);

        assertEquals(CareerPublicIntelligenceTransitionArchive.CancellationOutcome.IN_DOUBT,
                archive.cancelUnconsumedReservation(reservation, 0L));
        assertEquals(CareerPublicIntelligenceTransitionArchive.PassOutcome.IN_DOUBT,
                archive.snapshot().lastPassOutcome());
        assertTrue(archive.snapshot().failureAuthorityOutstanding());
    }

    @Test
    public void detachedSnapshotUsesCareerProducerSequenceKeyAndImmutableEntries() {
        CareerId careerId = CareerId.newCareer();
        PlayerPublicTransitionRecord record = record(99L, 1L);
        ArchivedTransition archived = CareerPublicIntelligenceOwnerSnapshot.archiveEntry(
                careerId, record);
        assertEquals(careerId, archived.identity().careerId());
        assertEquals("CAREER_ROOT_PUBLIC_INTELLIGENCE", archived.identity().producerKind());
        assertEquals("PRIMARY", archived.identity().producerInstance());
        assertEquals(1L, archived.identity().sequence());
        assertEquals(99L, archived.record().generation());

        List<ArchivedTransition> mutable = new ArrayList<>(List.of(archived));
        TransitionArchiveState detached = new TransitionArchiveState(mutable,
                new TransitionArchiveMetadata(1L, -1L, ArchivePassOutcome.NONE,
                        0L, 0L, false, false, 0L, 0L));
        mutable.clear();
        assertEquals(1, detached.entries().size());
        try {
            detached.entries().clear();
            fail("detached archive entries must be immutable");
        } catch (UnsupportedOperationException expected) {
            // Expected immutable snapshot behavior.
        }
    }

    private static PlayerPublicTransitionRecord record(long generation, long sequence) {
        return new PlayerPublicTransitionRecord(generation, sequence,
                PlayerPublicTransitionLayer.L1_MARKET_SIGNAL, "TREND",
                PlayerPublicTransitionKind.ACTIVATED, 1L, 1L, null,
                PlayerPublicDirection.UP, SignalStrength.MODERATE,
                PlayerPublicAttribution.UNKNOWN, List.of());
    }

    private static void append(CareerPublicIntelligenceTransitionArchive archive,
            long sequence) {
        int currentTick = Math.toIntExact(100L + sequence);
        CareerPublicIntelligenceTransitionArchive.Reservation reservation =
                archive.reserveEligibleTick(sequence - 1L, currentTick, sequence);
        archive.prepareCandidate(reservation, sequence);
        archive.appendArchiveCandidate(reservation, record(7L, sequence));
        archive.completePass(reservation, currentTick + 1);
    }

    private static void expectArithmetic(Runnable action) {
        try {
            action.run();
            fail("expected checked arithmetic failure");
        } catch (ArithmeticException expected) {
            // Expected checked overflow.
        }
    }

    private static void expectIllegalState(Runnable action) {
        try {
            action.run();
            fail("expected fail-closed archive state");
        } catch (IllegalStateException expected) {
            // Expected in-doubt archive refusal.
        }
    }
}
