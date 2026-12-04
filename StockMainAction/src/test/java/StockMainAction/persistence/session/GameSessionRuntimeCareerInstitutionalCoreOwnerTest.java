package StockMainAction.persistence.session;

import StockMainAction.model.CareerInstitutionalCoreOwnerSnapshot;
import StockMainAction.model.CareerParticipantAccountOwnerSnapshot;
import StockMainAction.model.game.CareerTradingPhase;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class GameSessionRuntimeCareerInstitutionalCoreOwnerTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void rejectsUnallocatedSequenceInCadenceSnapshot() {
        try {
            new CareerInstitutionalCoreOwnerSnapshot.FirstSeenOrderAge(0L, 0);
            fail("unallocated order sequence must not be accepted as cadence history");
        } catch (IllegalArgumentException expected) {
            // A working order sequence starts at one.
        }
    }

    @Test
    public void trustedRootCapturesSevenDetachedInstitutionalCoreSlots() {
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(9_318L, CLOCK)) {
            CareerInstitutionalCoreOwnerSnapshot snapshot =
                    runtime.captureCareerInstitutionalCoreOwnerSnapshot(
                            runtime.currentGeneration());

            assertEquals(CareerInstitutionalCoreOwnerSnapshot.REVISION, snapshot.revision());
            assertEquals(CareerInstitutionalCoreOwnerSnapshot.OwnerKind
                    .CAREER_INSTITUTIONAL_CORE, snapshot.ownerKind());
            assertEquals(runtime.currentGeneration().value(),
                    snapshot.captureIdentity().generation());
            assertEquals(CareerTradingPhase.PRE_MARKET, snapshot.captureIdentity().phase());
            assertEquals(0, snapshot.captureIdentity().tradingTicksCompleted());
            assertEquals(CareerInstitutionalCoreOwnerSnapshot.StateCoverage.INCOMPLETE,
                    snapshot.stateCoverage());
            assertEquals(7, snapshot.actorSlots().size());

            assertSlots(snapshot, CareerParticipantAccountOwnerSnapshot.ParticipantRole
                            .INSTITUTIONAL_FOREIGN,
                    0, 2, "FOREIGN");
            assertSlots(snapshot, CareerParticipantAccountOwnerSnapshot.ParticipantRole
                            .INSTITUTIONAL_INVESTMENT_TRUST,
                    2, 2, "INVESTMENT_TRUST");
            assertSlots(snapshot, CareerParticipantAccountOwnerSnapshot.ParticipantRole
                            .INSTITUTIONAL_DEALER,
                    4, 3, "DEALER");

            assertTrue(snapshot.actorSlots().get(0).state().careerLegacyCadenceTransferred());
            assertTrue(snapshot.actorSlots().get(2).state().careerLegacyCadenceTransferred());
            assertFalse(snapshot.actorSlots().get(1).state().careerLegacyCadenceTransferred());
            assertFalse(snapshot.actorSlots().get(3).state().careerLegacyCadenceTransferred());
            assertFalse(snapshot.actorSlots().get(4).state().careerLegacyCadenceTransferred());
            assertFalse(snapshot.actorSlots().get(5).state().careerLegacyCadenceTransferred());
            assertFalse(snapshot.actorSlots().get(6).state().careerLegacyCadenceTransferred());

            try {
                snapshot.actorSlots().clear();
                fail("institutional slots must be immutable");
            } catch (UnsupportedOperationException expected) {
                // Expected: the DTO exposes a detached immutable roster.
            }
            try {
                snapshot.actorSlots().get(0).state().firstSeenOrderAges().add(null);
                fail("cadence entries must be immutable");
            } catch (UnsupportedOperationException expected) {
                // Expected: cadence entries are copied into an immutable list.
            }

            CareerInstitutionalCoreOwnerSnapshot repeated =
                    runtime.captureCareerInstitutionalCoreOwnerSnapshot(
                            runtime.currentGeneration());
            assertEquals(snapshot.captureIdentity(), repeated.captureIdentity());
            assertEquals(snapshot.actorSlots(), repeated.actorSlots());
            assertEquals(List.of(), snapshot.actorSlots().get(0).state().firstSeenOrderAges());

            try {
                runtime.assertCurrentCareerPersistenceUnsupported();
                fail("E3B.18 must not enable Career persistence");
            } catch (IllegalStateException expected) {
                // Owner-only capture does not open Career persistence.
            }
        }
    }

    private static void assertSlots(CareerInstitutionalCoreOwnerSnapshot snapshot,
            CareerParticipantAccountOwnerSnapshot.ParticipantRole role,
            int start, int count, String typeCode) {
        for (int offset = 0; offset < count; offset++) {
            int ordinal = offset + 1;
            CareerInstitutionalCoreOwnerSnapshot.ActorSlot slot =
                    snapshot.actorSlots().get(start + offset);
            String participantId = participantPrefix(role) + ":" + ordinal;
            assertEquals(participantId, slot.participantInstanceId());
            assertEquals(role, slot.role());
            assertEquals(ordinal, slot.ordinal());
            assertEquals("ACCOUNT:" + participantId, slot.accountInstanceId());
            assertEquals(typeCode, slot.institutionTypeCode());
            assertEquals(0, slot.state().cooldownTicks());
            assertEquals("觀察市場", slot.state().status());
            assertTrue(slot.state().firstSeenOrderAges().isEmpty());
        }
    }

    private static String participantPrefix(
            CareerParticipantAccountOwnerSnapshot.ParticipantRole role) {
        return switch (role) {
            case INSTITUTIONAL_FOREIGN -> "INSTITUTIONAL:FOREIGN";
            case INSTITUTIONAL_INVESTMENT_TRUST -> "INSTITUTIONAL:INVESTMENT_TRUST";
            case INSTITUTIONAL_DEALER -> "INSTITUTIONAL:DEALER";
            default -> throw new IllegalArgumentException("not an institutional role");
        };
    }
}
