package StockMainAction.persistence.session;

import StockMainAction.model.CareerNamedAgentRuntimeOwnerSnapshot;
import StockMainAction.model.agent.NamedAgentRuntime;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class GameSessionRuntimeCareerNamedAgentRuntimeOwnerTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void trustedRootCapturesAllFourFixedNamedRuntimeSlots() {
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(9_319L, CLOCK)) {
            CareerNamedAgentRuntimeOwnerSnapshot snapshot =
                    runtime.captureCareerNamedAgentRuntimeOwnerSnapshot(
                            runtime.currentGeneration());

            assertEquals(CareerNamedAgentRuntimeOwnerSnapshot.REVISION, snapshot.revision());
            assertEquals(CareerNamedAgentRuntimeOwnerSnapshot.OwnerKind
                    .CAREER_NAMED_AGENT_RUNTIME, snapshot.ownerKind());
            assertEquals(runtime.currentGeneration().value(),
                    snapshot.captureIdentity().generation());
            assertEquals(CareerNamedAgentRuntimeOwnerSnapshot.StateCoverage.INCOMPLETE,
                    snapshot.stateCoverage());
            assertEquals(4, snapshot.actorSlots().size());

            assertSlot(snapshot, 0,
                    CareerNamedAgentRuntimeOwnerSnapshot.BLACK_SHARK_ACTOR_ID,
                    "INSTITUTIONAL:FOREIGN:1");
            assertSlot(snapshot, 1,
                    CareerNamedAgentRuntimeOwnerSnapshot.YONGSHENG_ACTOR_ID,
                    "INSTITUTIONAL:INVESTMENT_TRUST:1");
            assertSlot(snapshot, 2,
                    CareerNamedAgentRuntimeOwnerSnapshot.KEVIN_ACTOR_ID,
                    "RETAIL_INVESTOR:4");
            assertSlot(snapshot, 3,
                    CareerNamedAgentRuntimeOwnerSnapshot.LAO_WANG_ACTOR_ID,
                    "RETAIL_INVESTOR:3");

            try {
                snapshot.actorSlots().clear();
                fail("named-agent slots must be immutable");
            } catch (UnsupportedOperationException expected) {
                // The owner snapshot exposes an immutable roster.
            }
            try {
                snapshot.actorSlots().get(0).continuationState().goalHistory().add(null);
                fail("named-agent goal history must be immutable");
            } catch (UnsupportedOperationException expected) {
                // ContinuationState copies its history into an immutable list.
            }

            CareerNamedAgentRuntimeOwnerSnapshot repeated =
                    runtime.captureCareerNamedAgentRuntimeOwnerSnapshot(
                            runtime.currentGeneration());
            assertEquals(snapshot.captureIdentity(), repeated.captureIdentity());
            assertEquals(snapshot.actorSlots(), repeated.actorSlots());

            try {
                runtime.assertCurrentCareerPersistenceUnsupported();
                fail("E3B.20 must not enable Career persistence");
            } catch (IllegalStateException expected) {
                // Owner-only capture does not open Career persistence.
            }
        }
    }

    @Test
    public void rejectsStaleGenerationBeforeNamedRuntimeCapture() {
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(9_320L, CLOCK)) {
            try {
                runtime.captureCareerNamedAgentRuntimeOwnerSnapshot(
                        runtime.currentGeneration().next());
                fail("stale generation must not capture named-agent runtime state");
            } catch (IllegalStateException expected) {
                // The root session slot/generation is authoritative.
            }
        }
    }

    private static void assertSlot(CareerNamedAgentRuntimeOwnerSnapshot snapshot,
            int index, String expectedActorId, String expectedParticipantId) {
        CareerNamedAgentRuntimeOwnerSnapshot.ActorSlot slot =
                snapshot.actorSlots().get(index);
        NamedAgentRuntime.ContinuationState state = slot.continuationState();
        assertEquals(expectedActorId, slot.actorId());
        assertEquals(expectedParticipantId, slot.participantInstanceId());
        assertEquals(expectedActorId, state.actorId());
        assertEquals(snapshot.captureIdentity().symbol(), state.symbol());
        assertEquals(NamedAgentRuntime.ContinuationState.CURRENT_VERSION, state.version());
        assertNull(state.currentGoal());
        assertNull(state.progress());
        assertEquals(List.of(), state.goalHistory());
        assertEquals(1, state.nextGoalSequence());
        assertEquals(-1, state.lastTerminalTick());
        assertEquals(0L, state.decisionCycleCount());
        assertFalse(state.goalAwarePath());
    }
}
