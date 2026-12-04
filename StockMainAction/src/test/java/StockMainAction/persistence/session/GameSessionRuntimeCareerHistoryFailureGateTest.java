package StockMainAction.persistence.session;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.core.Trader;
import StockMainAction.model.game.CareerSimulationSpeed;
import StockMainAction.model.user.CareerHistoryFailureView;
import StockMainAction.model.user.UserAccount;
import StockMainAction.application.intelligence.PlayerPublicTransitionCursor;
import StockMainAction.application.intelligence.PlayerPublicTransitionRecord;
import StockMainAction.application.intelligence.PublicIntelligenceJournalMetrics;
import StockMainAction.model.intelligence.MarketSignal;
import StockMainAction.model.intelligence.MarketSignalType;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Collection;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import org.junit.Test;
import static org.junit.Assert.*;

public class GameSessionRuntimeCareerHistoryFailureGateTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void normalPostTickFailureTripsCellDrainsAccountsAndStopsRecovery() throws Exception {
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(91_201L, CLOCK)) {
            runtime.stopAutoPriceFluctuation();
            Object rootLock = field(runtime, "lifecycleLock");
            ReentrantLock lock = (ReentrantLock) rootLock;
            CareerHistoryFailureView view = (CareerHistoryFailureView)
                    field(runtime, "careerHistoryFailureCell");
            assertNotNull(view);
            assertFalse(view.isRejected());
            GameSessionRuntime.CareerCaptureExpectation coreProbeExpectation =
                    runtime.careerCoreProbeExpectation(runtime.currentGeneration());
            Object modelLock = modelLifecycleLock(runtime);

            Object permit;
            lock.lock();
            try {
                synchronized (modelLock) {
                    long stamp = (long) invoke(runtime, "prepareCareerHistoryPass");
                    prepareReservedPass(runtime, stamp);
                    permit = invoke(runtime, "issueCareerHistoryFailurePermit", stamp);
                    invoke(runtime, "markCareerHistoryPassTickStarted", stamp);
                    invoke(runtime, "failCareerHistoryPassClosed", permit,
                            new Throwable("injected trusted post-tick failure"));
                }
            } finally {
                lock.unlock();
            }

            assertTrue(view.isRejected());
            assertFalse(runtime.isRunning());
            expectFailure(runtime::startAutoPriceFluctuation);
            expectFailure(runtime::runSimulationTick);
            expectFailure(() -> runtime.setCareerSimulationSpeed(CareerSimulationSpeed.FAST));
            expectFailure(() -> runtime.executeLimitBuyResult(1, 10.0));
            expectFailure(() -> runtime.openCareerMarket(runtime.currentGeneration(), 1));
            expectFailure(() -> runtime.createPlayerHypothesis(
                    runtime.currentGeneration(), "2330", "假設", "筆記"));
            expectFailure(() -> runtime.captureCareerNamedAgentRuntimeOwnerSnapshot(
                    runtime.currentGeneration()));
            expectFailure(() -> runtime.careerCoreProbeExpectation(
                    runtime.currentGeneration()));
            expectFailure(() -> runtime.captureCareerCoreProbe(coreProbeExpectation));
            expectUnavailable(() -> runtime.readPlayerResearchWorkspace(
                    runtime.currentGeneration()));
            expectUnavailable(runtime::readPublicMarketIntelligence);
            expectUnavailable(runtime::readParticipantActivity);
            expectUnavailable(() -> runtime.readPublicTransitions(
                    PlayerPublicTransitionCursor.atStart(runtime.currentGeneration().value())));
            expectUnavailable(runtime::publicIntelligenceHeadCursor);
            expectUnavailable(runtime::publicIntelligenceMetrics);
            expectUnavailable(() -> runtime.readFormalTradingWorkspace(null));
            expectUnavailable(() -> runtime.captureCareerPublicIntelligenceOwnerSnapshot(
                    runtime.currentGeneration()));
            expectUnavailable(runtime::captureSnapshot);
            assertNotNull(runtime.readFormalTradingSnapshot());
            assertNotNull(runtime.readPlayerNews());

            lock.lock();
            try {
                expectFailure(() -> invoke(runtime, "handleCareerHistoryFailure", permit));
            } finally {
                lock.unlock();
            }

            UserAccount player = playerAccount(currentModel(runtime));
            expectFailure(() -> player.freezeFunds(1));

            // Shutdown remains available, and history failure does not rewrite the gate state.
            runtime.close();
        }
    }

    @Test
    public void confirmedPreTickRefusalDoesNotLatchButUnknownCleanupUsesEmergencyPath()
            throws Exception {
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(91_202L, CLOCK)) {
            runtime.stopAutoPriceFluctuation();
            ReentrantLock lock = (ReentrantLock) field(runtime, "lifecycleLock");
            CareerHistoryFailureView view = (CareerHistoryFailureView)
                    field(runtime, "careerHistoryFailureCell");
            Object preallocatedIdentity = field(runtime, "careerHistoryPreparation");
            Object modelLock = modelLifecycleLock(runtime);

            lock.lock();
            try {
                synchronized (modelLock) {
                    long prevented = (long) invoke(runtime, "prepareCareerHistoryPass");
                    expectFailure(() -> invoke(runtime,
                            "issueCareerHistoryFailurePermit", prevented));
                    invoke(runtime, "markCareerHistoryPreflightNoMutationConfirmed",
                            prevented, 0, 0L, 0L);
                    invoke(runtime, "recordCareerHistoryPreTickOutcome", prevented);
                    assertFalse(view.isRejected());

                    long cancelled = (long) invoke(runtime, "prepareCareerHistoryPass");
                    expectFailure(() -> invoke(runtime,
                            "markCareerHistoryPassPreflightPassed", prevented));
                    assertFalse(view.isRejected());
                    invoke(runtime, "markCareerHistoryReservationPrepared",
                            cancelled, 0, 0L, 0L, 14L);
                    invoke(runtime, "markCareerHistoryReservationCleaned",
                            cancelled, 0, 0L, 0L);
                    invoke(runtime, "recordCareerHistoryPreTickOutcome", cancelled);
                    assertFalse(view.isRejected());

                    long completed = (long) invoke(runtime, "prepareCareerHistoryPass");
                    prepareReservedPass(runtime, completed);
                    Object unusedPermit = invoke(runtime,
                            "issueCareerHistoryFailurePermit", completed);
                    assertFalse(((GameSessionRuntime.CareerHistoryFailurePermit) unusedPermit)
                            .isUsableFor((StockMarketModel) currentModel(runtime),
                                    historyModelPermit(runtime), view));
                    invoke(runtime, "markCareerHistoryPassTickStarted", completed);
                    assertTrue(((GameSessionRuntime.CareerHistoryFailurePermit) unusedPermit)
                            .isUsableFor((StockMarketModel) currentModel(runtime),
                                    historyModelPermit(runtime), view));
                    invoke(runtime, "revokeCareerHistoryFailurePermit", preallocatedIdentity);
                    invoke(runtime, "completeCareerHistoryPass", completed);
                    assertSame(preallocatedIdentity, field(runtime, "careerHistoryPreparation"));
                    expectFailure(() -> invoke(runtime, "handleCareerHistoryFailure", unusedPermit));
                    assertFalse(view.isRejected());

                    long uncertain = (long) invoke(runtime, "prepareCareerHistoryPass");
                    invoke(runtime, "markCareerHistoryReservationPrepared",
                            uncertain, 0, 0L, 0L, 14L);
                    invoke(runtime, "markCareerHistoryReservationCleaned",
                            uncertain, 0, 0L, 1L);
                    invoke(runtime, "recordCareerHistoryPreTickOutcome", uncertain);
                }
            } finally {
                lock.unlock();
            }

            assertTrue(view.isRejected());
            assertFalse(runtime.isRunning());
            expectFailure(runtime::startAutoPriceFluctuation);
            runtime.close();
        }
    }

    @Test
    public void sourceCommitFailureKeepsConfirmedPrefixAndTripsStickyGate() throws Exception {
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(91_207L, CLOCK)) {
            runtime.stopAutoPriceFluctuation();
            assertTrue(runtime.openCareerMarket(runtime.currentGeneration(), 1));
            Object journal = field(runtime, "publicIntelligenceJournal");
            for (int tick = 0; tick < 32; tick++) runtime.runSimulationTick();
            PublicIntelligenceJournalMetrics initial =
                    (PublicIntelligenceJournalMetrics) invoke(journal, "metrics");
            assertTrue("failure injection must start after a nonempty confirmed prefix",
                    initial.latestSequence() > 0L);
            Object initialSourceState = field(journal, "careerCommittedSourceState");
            assertNotNull(initialSourceState);
            @SuppressWarnings("unchecked")
            java.util.List<PlayerPublicTransitionRecord> confirmedRows =
                    (java.util.List<PlayerPublicTransitionRecord>) invoke(
                            journal, "retainedTransitions");
            FailingTransitionDeque failingSource =
                    new FailingTransitionDeque(confirmedRows);
            Field transitions = initialSourceState.getClass().getDeclaredField("transitions");
            transitions.setAccessible(true);
            transitions.set(initialSourceState, failingSource);
            assertSame(failingSource, field(initialSourceState, "transitions"));
            forceExpiredL1Transition(journal);

            CareerHistoryFailureView view = (CareerHistoryFailureView)
                    field(runtime, "careerHistoryFailureCell");
            PublicIntelligenceJournalMetrics beforeFailure =
                    (PublicIntelligenceJournalMetrics) invoke(journal, "metrics");
            Throwable injectedFailure = null;
            ReentrantLock rootLock = (ReentrantLock) field(runtime, "lifecycleLock");
            rootLock.lock();
            try {
                runtime.startAutoPriceFluctuation();
                assertTrue(runtime.isRunning());
                try {
                    runtime.runSimulationTick();
                    fail("injected candidate copy failure should escape the live producer");
                } catch (IllegalStateException expected) {
                    assertEquals("injected source candidate copy failure", expected.getMessage());
                    injectedFailure = expected;
                }
            } finally {
                rootLock.unlock();
            }
            failingSource.failOnCopy = false;

            assertNotNull("live root tick should reach the injected transition", injectedFailure);
            assertEquals("injected source candidate copy failure", injectedFailure.getMessage());
            assertNotNull(beforeFailure);
            assertTrue("must retain previously confirmed rows",
                    beforeFailure.latestSequence() > 0L);
            assertTrue(view.isRejected());
            assertFalse(runtime.isRunning());

            PublicIntelligenceJournalMetrics afterFailure =
                    (PublicIntelligenceJournalMetrics) invoke(journal, "metrics");
            assertEquals(beforeFailure.lastProducedSimulationTick(),
                    afterFailure.lastProducedSimulationTick());
            assertEquals(beforeFailure.journalProductionPassCount(),
                    afterFailure.journalProductionPassCount());
            assertEquals(beforeFailure.retainedRecordCount(), afterFailure.retainedRecordCount());
            assertEquals(beforeFailure.droppedCount(), afterFailure.droppedCount());
            assertEquals(beforeFailure.latestSequence(), afterFailure.latestSequence());
            assertEquals(beforeFailure.l1TransitionCounts(), afterFailure.l1TransitionCounts());
            assertEquals(beforeFailure.l2TransitionCounts(), afterFailure.l2TransitionCounts());
            assertEquals(confirmedRows, invoke(journal, "retainedTransitions"));
            assertEquals(beforeFailure.retainedRecordCount(), failingSource.size());
            assertSame(initialSourceState, field(journal, "careerCommittedSourceState"));
            assertEquals(beforeFailure.latestSequence(), field(initialSourceState, "sourceConfirmedHighWater"));
            assertEquals(beforeFailure.latestSequence(), field(initialSourceState, "nextSequence"));
            assertEquals(beforeFailure.latestSequence() + 1L,
                    field(journal, "pendingCareerCandidateSequence"));

            Object archive = field(journal, "transitionArchive");
            Object metadata = invoke(archive, "metadata");
            assertEquals(beforeFailure.latestSequence(),
                    invoke(metadata, "archiveHighWater"));
            assertEquals("IN_DOUBT", String.valueOf(invoke(metadata, "lastPassOutcome")));
            Object failedPass = field(runtime, "careerHistoryPreparation");
            assertEquals("IN_DOUBT", String.valueOf(field(failedPass, "state")));
            Object failurePermit = field(failedPass, "failurePermit");
            assertNotNull(failurePermit);
            assertFalse((boolean) field(failurePermit, "active"));
            assertTrue((boolean) field(failedPass, "failureAuthorityRevoked"));
            expectUnavailable(runtime::readPublicMarketIntelligence);
            expectUnavailable(() -> runtime.captureCareerPublicIntelligenceOwnerSnapshot(
                    runtime.currentGeneration()));
        }
    }

    @Test
    public void archiveAppendFailureDoesNotPublishStagedCareerSourceCandidate() throws Exception {
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(91_212L, CLOCK)) {
            runtime.stopAutoPriceFluctuation();
            assertTrue(runtime.openCareerMarket(runtime.currentGeneration(), 1));
            Object journal = field(runtime, "publicIntelligenceJournal");
            for (int tick = 0; tick < 32; tick++) runtime.runSimulationTick();
            PublicIntelligenceJournalMetrics before =
                    (PublicIntelligenceJournalMetrics) invoke(journal, "metrics");
            assertTrue(before.latestSequence() > 0L);
            Object sourceState = field(journal, "careerCommittedSourceState");
            java.util.List<?> confirmedRows = (java.util.List<?>) invoke(
                    journal, "retainedTransitions");
            Object archive = field(journal, "transitionArchive");
            @SuppressWarnings("unchecked")
            java.util.List<PlayerPublicTransitionRecord> archivePrefix =
                    (java.util.List<PlayerPublicTransitionRecord>) invoke(
                            invoke(archive, "snapshot"), "entries");
            java.lang.reflect.Field entries = archive.getClass().getDeclaredField("entries");
            entries.setAccessible(true);
            entries.set(archive, new FailingArchiveEntries(archivePrefix));
            forceExpiredL1Transition(journal);

            Throwable failure = null;
            ReentrantLock rootLock = (ReentrantLock) field(runtime, "lifecycleLock");
            rootLock.lock();
            try {
                runtime.startAutoPriceFluctuation();
                assertTrue(runtime.isRunning());
                try {
                    runtime.runSimulationTick();
                    fail("injected archive append failure should escape the live producer");
                } catch (IllegalStateException expected) {
                    assertEquals("injected archive append failure", expected.getMessage());
                    failure = expected;
                }
            } finally {
                rootLock.unlock();
            }

            PublicIntelligenceJournalMetrics after =
                    (PublicIntelligenceJournalMetrics) invoke(journal, "metrics");
            assertEquals(before.latestSequence(), after.latestSequence());
            assertEquals(before.retainedRecordCount(), after.retainedRecordCount());
            assertEquals(before.droppedCount(), after.droppedCount());
            assertEquals(before.l1TransitionCounts(), after.l1TransitionCounts());
            assertEquals(before.l2TransitionCounts(), after.l2TransitionCounts());
            assertEquals(confirmedRows, invoke(journal, "retainedTransitions"));
            assertSame(sourceState, field(journal, "careerCommittedSourceState"));
            assertEquals(before.latestSequence(), field(sourceState, "sourceConfirmedHighWater"));
            assertEquals(before.latestSequence(), invoke(
                    invoke(archive, "metadata"), "archiveHighWater"));
            assertEquals(archivePrefix, invoke(invoke(archive, "snapshot"), "entries"));
            assertEquals("IN_DOUBT", String.valueOf(invoke(
                    invoke(archive, "metadata"), "lastPassOutcome")));
            assertTrue(((CareerHistoryFailureView) field(runtime,
                    "careerHistoryFailureCell")).isRejected());
            assertNotNull(failure);
            assertFalse(runtime.isRunning());
            expectUnavailable(runtime::readPublicMarketIntelligence);
        }
    }

    private static void forceExpiredL1Transition(Object journal) throws Exception {
        @SuppressWarnings("unchecked")
        java.util.EnumMap<MarketSignalType, MarketSignal> lastL1 =
                (java.util.EnumMap<MarketSignalType, MarketSignal>) field(journal, "lastL1Current");
        assertFalse("seeded run must retain a source signal", lastL1.isEmpty());
        java.util.EnumSet<MarketSignalType> currentTypes =
                java.util.EnumSet.noneOf(MarketSignalType.class);
        PublicMarketIntelligenceView currentView =
                (PublicMarketIntelligenceView) field(journal, "currentMarketView");
        for (MarketSignal signal : currentView.currentSignals()) currentTypes.add(signal.type());
        MarketSignalType absentType = null;
        for (MarketSignalType type : MarketSignalType.values()) {
            if (!currentTypes.contains(type)) {
                absentType = type;
                break;
            }
        }
        assertNotNull("at least one vocabulary type must be absent from the next source view",
                absentType);
        MarketSignal template = null;
        for (MarketSignal signal : currentView.currentSignals()) {
            if (signal.type() != absentType) {
                template = signal;
                break;
            }
        }
        if (template == null) {
            for (MarketSignal signal : lastL1.values()) {
                if (signal.type() != absentType) {
                    template = signal;
                    break;
                }
            }
        }
        assertNotNull("a retained source signal must have a distinct public type", template);
        lastL1.clear();
        lastL1.put(absentType, template);
    }

    @Test
    public void pausedNoOpProbeConsumesItsOneUsePermit() throws Exception {
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(91_211L, CLOCK)) {
            runtime.stopAutoPriceFluctuation();
            assertTrue(runtime.openCareerMarket(runtime.currentGeneration(), 1));
            runtime.setCareerSimulationSpeed(CareerSimulationSpeed.PAUSED);
            StockMarketModel model = (StockMarketModel) currentModel(runtime);
            ReentrantLock rootLock = (ReentrantLock) field(runtime, "lifecycleLock");
            rootLock.lock();
            try {
                synchronized (modelLifecycleLock(runtime)) {
                    Object rootPermit = field(runtime, "careerRootPermit");
                    Object probePermit = invoke(runtime, "issueCareerTickProbePermit", model);
                    assertFalse((boolean) invoke(model, "probeCareerRootTickEligible",
                            rootPermit, probePermit));
                    expectFailure(() -> invoke(model, "probeCareerRootTickEligible",
                            rootPermit, probePermit));
                }
            } finally {
                rootLock.unlock();
            }
        }
    }

    @Test
    public void pausedProbePreservesClosedGatePriorityOfModelTick() throws Exception {
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(91_212L, CLOCK)) {
            runtime.stopAutoPriceFluctuation();
            assertTrue(runtime.openCareerMarket(runtime.currentGeneration(), 1));
            runtime.setCareerSimulationSpeed(CareerSimulationSpeed.PAUSED);
            StockMarketModel model = (StockMarketModel) currentModel(runtime);
            Field closed = StockMarketModel.class.getDeclaredField("closed");
            closed.setAccessible(true);
            closed.setBoolean(model, true);

            ReentrantLock rootLock = (ReentrantLock) field(runtime, "lifecycleLock");
            try {
                rootLock.lock();
                try {
                    synchronized (modelLifecycleLock(runtime)) {
                        Object rootPermit = field(runtime, "careerRootPermit");
                        String tickRejection;
                        try {
                            invoke(model, "runSimulationTickFromRoot", rootPermit);
                            fail("closed model must reject before paused no-op");
                            return;
                        } catch (IllegalStateException expected) {
                            tickRejection = expected.getMessage();
                        }

                        Object probePermit = invoke(runtime,
                                "issueCareerTickProbePermit", model);
                        try {
                            invoke(model, "probeCareerRootTickEligible",
                                    rootPermit, probePermit);
                            fail("probe must preserve the model tick's closed-gate priority");
                        } catch (IllegalStateException expected) {
                            assertEquals(tickRejection, expected.getMessage());
                            assertEquals("StockMarketModel is closed", expected.getMessage());
                        }
                    }
                } finally {
                    rootLock.unlock();
                }
            } finally {
                closed.setBoolean(model, false);
            }
        }
    }

    @Test
    public void unusedJournalBridgePermitCannotCrossReusedPassIdentity() throws Exception {
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(91_213L, CLOCK)) {
            runtime.stopAutoPriceFluctuation();
            ReentrantLock rootLock = (ReentrantLock) field(runtime, "lifecycleLock");
            CareerHistoryFailureView view = (CareerHistoryFailureView)
                    field(runtime, "careerHistoryFailureCell");
            StockMarketModel model = (StockMarketModel) currentModel(runtime);
            Object journal = field(runtime, "publicIntelligenceJournal");

            rootLock.lock();
            try {
                synchronized (modelLifecycleLock(runtime)) {
                    long firstStamp = (long) invoke(runtime, "prepareCareerHistoryPass");
                    Object stalePermit = invoke(runtime,
                            "issueCareerHistoryPreparationPermit", firstStamp);
                    invoke(runtime, "markCareerHistoryPreflightNoMutationConfirmed",
                            firstStamp, 0, 0L, 0L);
                    invoke(runtime, "recordCareerHistoryPreTickOutcome", firstStamp);
                    assertFalse(view.isRejected());

                    long nextStamp = (long) invoke(runtime, "prepareCareerHistoryPass");
                    assertTrue(nextStamp > firstStamp);
                    synchronized (journal) {
                        try {
                            invoke(stalePermit, "consumeForJournal", model, journal);
                            fail("unused bridge authority from an earlier pass must be stale");
                        } catch (IllegalStateException expected) {
                            assertEquals("invalid or reused Career history bridge authority",
                                    expected.getMessage());
                        }
                    }
                    assertFalse("stale authority must not freeze this root", view.isRejected());

                    invoke(runtime, "markCareerHistoryPreflightNoMutationConfirmed",
                            nextStamp, 0, 0L, 0L);
                    invoke(runtime, "recordCareerHistoryPreTickOutcome", nextStamp);
                    assertFalse(view.isRejected());
                }
            } finally {
                rootLock.unlock();
            }
        }
    }

    @Test
    public void rootFinalizeFailureAfterArchiveCompletionUsesFreezeDispatcher()
            throws Exception {
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(91_208L, CLOCK)) {
            runtime.stopAutoPriceFluctuation();
            assertTrue(runtime.openCareerMarket(runtime.currentGeneration(), 1));
            ReentrantLock rootLock = (ReentrantLock) field(runtime, "lifecycleLock");
            CareerHistoryFailureView view = (CareerHistoryFailureView)
                    field(runtime, "careerHistoryFailureCell");
            StockMarketModel model = (StockMarketModel) currentModel(runtime);
            Object journal = field(runtime, "publicIntelligenceJournal");

            rootLock.lock();
            try {
                synchronized (modelLifecycleLock(runtime)) {
                    long stamp = (long) invoke(runtime, "prepareCareerHistoryPass");
                    Object preparationPermit = invoke(runtime,
                            "issueCareerHistoryPreparationPermit", stamp);
                    long baseSequence = (long) invoke(journal,
                            "prepareCareerHistoryFromRoot", model, preparationPermit);
                    int baseSize = Math.toIntExact(baseSequence);
                    invoke(runtime, "markCareerHistoryReservationPrepared", stamp, baseSize,
                            baseSequence, baseSequence, Math.addExact(baseSequence, 14L));
                    invoke(runtime, "markCareerHistoryPassPreflightPassed", stamp);
                    Object failurePermit = invoke(runtime,
                            "issueCareerHistoryFailurePermit", stamp);
                    invoke(runtime, "markCareerHistoryPassTickStarted", stamp);

                    int previousTick = model.getTimeStep();
                    invoke(model, "runSimulationTickFromRoot",
                            field(runtime, "careerRootPermit"));
                    assertTrue(model.getTimeStep() > previousTick);
                    Object writerPermit = invoke(runtime,
                            "issueCareerHistoryWriterPermit", stamp);
                    invoke(journal, "produceCareerHistoryFromRoot", model, writerPermit);
                    invoke(runtime, "revokeCareerHistoryFailurePermit",
                            field(runtime, "careerHistoryPreparation"));
                    Object completionPermit = invoke(runtime,
                            "issueCareerHistoryCompletionPermit", stamp, false);
                    invoke(journal, "completeCareerHistoryFromRoot", model, completionPermit);

                    // Simulate a root identity loss after the archive has completed.
                    Field activePass = GameSessionRuntime.class
                            .getDeclaredField("activeCareerHistoryPass");
                    activePass.setAccessible(true);
                    activePass.set(runtime, null);
                    expectFailure(() -> invoke(runtime, "completeCareerHistoryPass", stamp));
                    Throwable rootFinalizeFailure =
                            new Throwable("injected root finalization failure");
                    invoke(runtime, "failCareerHistoryPassClosed", failurePermit,
                            rootFinalizeFailure);
                    invoke(runtime, "revokeLocalCareerHistoryFailurePermit", failurePermit);
                    assertEquals("the rejected normal authority is recorded only after freeze", 1,
                            rootFinalizeFailure.getSuppressed().length);
                    Method suppressedSafely = GameSessionRuntime.class.getDeclaredMethod(
                            "addCareerHistoryFailureSuppressedSafely",
                            Throwable.class, Throwable.class);
                    suppressedSafely.setAccessible(true);
                    suppressedSafely.invoke(null, rootFinalizeFailure, rootFinalizeFailure);
                    assertEquals(1, rootFinalizeFailure.getSuppressed().length);
                    assertFalse((boolean) field(failurePermit, "active"));
                }
            } finally {
                rootLock.unlock();
            }

            assertTrue(view.isRejected());
            assertFalse(runtime.isRunning());
            assertEquals("IN_DOUBT", String.valueOf(field(
                    field(runtime, "careerHistoryPreparation"), "state")));
            expectUnavailable(runtime::readPublicMarketIntelligence);
            expectUnavailable(() -> runtime.captureCareerPublicIntelligenceOwnerSnapshot(
                    runtime.currentGeneration()));
            expectUnavailable(runtime::captureSnapshot);
        }
    }

    @Test
    public void missingPreflightEvidenceUsesEmergencyFallbackInsteadOfPrevented()
            throws Exception {
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(91_206L, CLOCK)) {
            runtime.stopAutoPriceFluctuation();
            ReentrantLock lock = (ReentrantLock) field(runtime, "lifecycleLock");
            CareerHistoryFailureView view = (CareerHistoryFailureView)
                    field(runtime, "careerHistoryFailureCell");

            lock.lock();
            try {
                synchronized (modelLifecycleLock(runtime)) {
                    long stamp = (long) invoke(runtime, "prepareCareerHistoryPass");
                    invoke(runtime, "recordCareerHistoryPreTickOutcome", stamp);
                }
            } finally {
                lock.unlock();
            }

            assertTrue(view.isRejected());
            expectFailure(runtime::startAutoPriceFluctuation);
        }
    }

    @Test
    public void checkedPreflightOverflowPreventsTickWithoutLatchingHistory() throws Exception {
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(91_209L, CLOCK)) {
            runtime.stopAutoPriceFluctuation();
            assertTrue(runtime.openCareerMarket(runtime.currentGeneration(), 1));
            StockMarketModel model = (StockMarketModel) currentModel(runtime);
            Field timeStep = StockMarketModel.class.getDeclaredField("timeStep");
            timeStep.setAccessible(true);
            int originalTick = timeStep.getInt(model);
            CareerHistoryFailureView view = (CareerHistoryFailureView)
                    field(runtime, "careerHistoryFailureCell");
            timeStep.setInt(model, Integer.MAX_VALUE);

            runtime.runSimulationTick();

            assertEquals(Integer.MAX_VALUE, model.getTimeStep());
            assertFalse(view.isRejected());
            assertFalse(runtime.isRunning());
            timeStep.setInt(model, originalTick);
            assertNotNull(runtime.readPublicMarketIntelligence());
        }
    }

    @Test
    public void preparationStampOverflowStopsSchedulerWithoutAdvancingTickOrLatching()
            throws Exception {
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(91_210L, CLOCK)) {
            runtime.stopAutoPriceFluctuation();
            assertTrue(runtime.openCareerMarket(runtime.currentGeneration(), 1));
            StockMarketModel model = (StockMarketModel) currentModel(runtime);
            Field timeStep = StockMarketModel.class.getDeclaredField("timeStep");
            timeStep.setAccessible(true);
            int originalTick = timeStep.getInt(model);
            Field preparationSequence = GameSessionRuntime.class
                    .getDeclaredField("nextCareerHistoryPassSequence");
            preparationSequence.setAccessible(true);
            long originalSequence = preparationSequence.getLong(runtime);
            preparationSequence.setLong(runtime, Long.MAX_VALUE);
            CareerHistoryFailureView view = (CareerHistoryFailureView)
                    field(runtime, "careerHistoryFailureCell");

            runtime.runSimulationTick();

            assertEquals(originalTick, timeStep.getInt(model));
            assertEquals(Long.MAX_VALUE, preparationSequence.getLong(runtime));
            assertFalse(view.isRejected());
            assertFalse(runtime.isRunning());
            preparationSequence.setLong(runtime, originalSequence);
            assertNotNull(runtime.readPublicMarketIntelligence());
        }
    }

    @Test
    public void internalIdentityMismatchRejectsOwnCellAndDrainsOriginalBinding()
            throws Exception {
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(91_214L, CLOCK)) {
            runtime.stopAutoPriceFluctuation();
            ReentrantLock rootLock = (ReentrantLock) field(runtime, "lifecycleLock");
            CareerHistoryFailureView view = (CareerHistoryFailureView)
                    field(runtime, "careerHistoryFailureCell");
            Object originalBinding = field(runtime, "careerHistoryFailureBinding");
            StockMarketModel originalModel = (StockMarketModel) currentModel(runtime);

            Object permit;
            long stamp;
            rootLock.lock();
            try {
                synchronized (modelLifecycleLock(runtime)) {
                    stamp = (long) invoke(runtime, "prepareCareerHistoryPass");
                    prepareReservedPass(runtime, stamp);
                    permit = invoke(runtime, "issueCareerHistoryFailurePermit", stamp);
                    invoke(runtime, "markCareerHistoryPassTickStarted", stamp);

                    Object pass = field(runtime, "careerHistoryPreparation");
                    Field journal = pass.getClass().getDeclaredField("journal");
                    journal.setAccessible(true);
                    journal.set(pass, null);
                    Field passStamp = pass.getClass().getDeclaredField("preparationStamp");
                    passStamp.setAccessible(true);
                    passStamp.setLong(pass, stamp + 1L);
                    Field sequence = pass.getClass().getDeclaredField("sequence");
                    sequence.setAccessible(true);
                    sequence.setLong(pass, stamp + 1L);

                    invoke(runtime, "failCareerHistoryPassClosed", permit,
                            new Throwable("injected internal identity mismatch"));
                    invoke(runtime, "revokeLocalCareerHistoryFailurePermit", permit);
                }
            } finally {
                rootLock.unlock();
            }

            assertTrue("the trusted internal route must reject its own cell first",
                    view.isRejected());
            assertFalse(runtime.isRunning());
            assertSame(originalModel, invoke(originalBinding, "model"));
            assertEquals(stamp, field(runtime, "nextCareerHistoryPassSequence"));
            assertFalse((boolean) field(permit, "active"));
            assertTrue((boolean) field(runtime, "careerHistoryFailureInDoubt"));
            assertTrue((boolean) field(runtime, "careerHistoryFailureAccountDrainCompleted"));
            assertTrue((boolean) field(
                    runtime, "careerHistoryFailureSchedulerLogicalStopCompleted"));
            expectUnavailable(runtime::readPublicMarketIntelligence);
        }
    }

    @Test
    public void wrongRootFailurePermitDoesNotTripAnotherRootsCell() throws Exception {
        try (GameSessionRuntime first = GameSessionRuntime.createCareer(91_203L, CLOCK);
                GameSessionRuntime second = GameSessionRuntime.createCareer(91_204L, CLOCK)) {
            first.stopAutoPriceFluctuation();
            second.stopAutoPriceFluctuation();
            CareerHistoryFailureView firstView = (CareerHistoryFailureView)
                    field(first, "careerHistoryFailureCell");
            CareerHistoryFailureView secondView = (CareerHistoryFailureView)
                    field(second, "careerHistoryFailureCell");

            Object permit;
            ReentrantLock firstLock = (ReentrantLock) field(first, "lifecycleLock");
            firstLock.lock();
            try {
                first.startAutoPriceFluctuation();
                Object firstScheduled = field(first, "simulationFuture");
                assertNotNull(firstScheduled);
                synchronized (modelLifecycleLock(first)) {
                    long stamp = (long) invoke(first, "prepareCareerHistoryPass");
                    prepareReservedPass(first, stamp);
                    permit = invoke(first, "issueCareerHistoryFailurePermit", stamp);
                    invoke(first, "markCareerHistoryPassTickStarted", stamp);
                    playerAccount((StockMarketModel) currentModel(first)).freezeFunds(1);
                }
                ReentrantLock secondLock = (ReentrantLock) field(second, "lifecycleLock");
                secondLock.lock();
                try {
                    second.startAutoPriceFluctuation();
                    Object secondScheduled = field(second, "simulationFuture");
                    assertNotNull(secondScheduled);
                    synchronized (modelLifecycleLock(second)) {
                        expectFailure(() -> invoke(second, "handleCareerHistoryFailure", permit));
                        assertFalse(firstView.isRejected());
                        assertFalse(secondView.isRejected());
                        assertTrue(first.isRunning());
                        assertTrue(second.isRunning());
                        assertSame(firstScheduled, field(first, "simulationFuture"));
                        assertSame(secondScheduled, field(second, "simulationFuture"));
                        playerAccount((StockMarketModel) currentModel(second)).freezeFunds(1);
                    }
                } finally {
                    secondLock.unlock();
                }
                synchronized (modelLifecycleLock(first)) {
                    playerAccount((StockMarketModel) currentModel(first)).freezeFunds(1);
                }
            } finally {
                firstLock.unlock();
                first.stopAutoPriceFluctuation();
                second.stopAutoPriceFluctuation();
            }

            assertFalse(firstView.isRejected());
            assertFalse(secondView.isRejected());
            assertFalse(first.isRunning());
            assertFalse(second.isRunning());
        }
    }

    @Test
    public void replayedCurrentPassPermitOnlyRejectsAndDoesNotLatch() throws Exception {
        try (GameSessionRuntime runtime = GameSessionRuntime.createCareer(91_205L, CLOCK)) {
            runtime.stopAutoPriceFluctuation();
            ReentrantLock rootLock = (ReentrantLock) field(runtime, "lifecycleLock");
            CareerHistoryFailureView view = (CareerHistoryFailureView)
                    field(runtime, "careerHistoryFailureCell");
            Object model = currentModel(runtime);
            Object modelLock = modelLifecycleLock(runtime);
            Object permit;
            rootLock.lock();
            try {
                runtime.startAutoPriceFluctuation();
                Object scheduled = field(runtime, "simulationFuture");
                assertNotNull(scheduled);
                synchronized (modelLock) {
                    long stamp = (long) invoke(runtime, "prepareCareerHistoryPass");
                    prepareReservedPass(runtime, stamp);
                    permit = invoke(runtime, "issueCareerHistoryFailurePermit", stamp);
                    invoke(runtime, "markCareerHistoryPassTickStarted", stamp);
                    invoke(permit, "revoke");

                    expectFailure(() -> invoke(runtime, "handleCareerHistoryFailure", permit));

                    assertFalse(view.isRejected());
                    assertTrue(runtime.isRunning());
                    assertSame(scheduled, field(runtime, "simulationFuture"));
                    playerAccount((StockMarketModel) model).freezeFunds(1);
                }
            } finally {
                rootLock.unlock();
                runtime.stopAutoPriceFluctuation();
            }
        }
    }

    @Test
    public void earlyRevokeDoesNotRevokeForeignRootPermit() throws Exception {
        try (GameSessionRuntime first = GameSessionRuntime.createCareer(91_206L, CLOCK);
                GameSessionRuntime second = GameSessionRuntime.createCareer(91_207L, CLOCK)) {
            first.stopAutoPriceFluctuation();
            second.stopAutoPriceFluctuation();
            Object firstPermit;
            Object secondPermit;
            Object firstPass;

            ReentrantLock firstLock = (ReentrantLock) field(first, "lifecycleLock");
            firstLock.lock();
            try {
                synchronized (modelLifecycleLock(first)) {
                    long stamp = (long) invoke(first, "prepareCareerHistoryPass");
                    prepareReservedPass(first, stamp);
                    firstPermit = invoke(first, "issueCareerHistoryFailurePermit", stamp);
                    invoke(first, "markCareerHistoryPassTickStarted", stamp);
                    firstPass = field(first, "careerHistoryPreparation");
                }
            } finally {
                firstLock.unlock();
            }

            ReentrantLock secondLock = (ReentrantLock) field(second, "lifecycleLock");
            secondLock.lock();
            try {
                synchronized (modelLifecycleLock(second)) {
                    long stamp = (long) invoke(second, "prepareCareerHistoryPass");
                    prepareReservedPass(second, stamp);
                    secondPermit = invoke(second, "issueCareerHistoryFailurePermit", stamp);
                    invoke(second, "markCareerHistoryPassTickStarted", stamp);
                }
            } finally {
                secondLock.unlock();
            }

            firstLock.lock();
            try {
                Field permitField = firstPass.getClass().getDeclaredField("failurePermit");
                permitField.setAccessible(true);
                permitField.set(firstPass, secondPermit);
                invoke(first, "revokeCareerHistoryFailurePermit", firstPass);

                assertTrue("early revoke must leave a foreign permit active",
                        (boolean) field(secondPermit, "active"));
                assertFalse((boolean) field(firstPass, "failureAuthorityRevoked"));
                permitField.set(firstPass, firstPermit);
                invoke(first, "revokeLocalCareerHistoryFailurePermit", firstPermit);
                assertFalse((boolean) field(firstPermit, "active"));
            } finally {
                firstLock.unlock();
            }
        }
    }

    private static Object currentModel(GameSessionRuntime runtime) throws Exception {
        @SuppressWarnings("unchecked")
        AtomicReference<Object> current = (AtomicReference<Object>) field(runtime, "current");
        Object slot = current.get();
        Method modelAccessor = slot.getClass().getDeclaredMethod("model");
        modelAccessor.setAccessible(true);
        return modelAccessor.invoke(slot);
    }

    private static UserAccount playerAccount(Object model) throws Exception {
        Field investorField = StockMarketModel.class.getDeclaredField("userInvestor");
        investorField.setAccessible(true);
        Trader investor = (Trader) investorField.get(model);
        return investor.getAccount();
    }

    private static Object modelLifecycleLock(GameSessionRuntime runtime) throws Exception {
        return field(currentModel(runtime), "simulationLifecycleLock");
    }

    private static void prepareReservedPass(GameSessionRuntime runtime, long stamp) {
        invoke(runtime, "markCareerHistoryReservationPrepared", stamp, 0, 0L, 0L, 14L);
        invoke(runtime, "markCareerHistoryPassPreflightPassed", stamp);
    }

    private static StockMarketModel.CareerRootPermit historyModelPermit(
            GameSessionRuntime runtime) throws Exception {
        Object binding = field(runtime, "careerHistoryFailureBinding");
        Method accessor = binding.getClass().getDeclaredMethod("modelPermit");
        accessor.setAccessible(true);
        return (StockMarketModel.CareerRootPermit) accessor.invoke(binding);
    }

    private static Object field(Object target, String name) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }

    private static final class FailingTransitionDeque
            extends ArrayDeque<PlayerPublicTransitionRecord> {
        private boolean failOnCopy;

        private FailingTransitionDeque(Collection<PlayerPublicTransitionRecord> initial) {
            for (PlayerPublicTransitionRecord record : initial) super.addLast(record);
            failOnCopy = true;
        }

        @Override
        public Object[] toArray() {
            if (failOnCopy) {
                throw new IllegalStateException("injected source candidate copy failure");
            }
            return super.toArray();
        }

        @Override
        public java.util.Iterator<PlayerPublicTransitionRecord> iterator() {
            if (failOnCopy) {
                throw new IllegalStateException("injected source candidate copy failure");
            }
            return super.iterator();
        }
    }

    private static final class FailingArchiveEntries
            extends java.util.ArrayList<PlayerPublicTransitionRecord> {
        private FailingArchiveEntries(Collection<PlayerPublicTransitionRecord> initial) {
            super(initial);
        }

        @Override
        public boolean add(PlayerPublicTransitionRecord record) {
            throw new IllegalStateException("injected archive append failure");
        }
    }

    private static Object invoke(Object target, String name, Object... arguments) {
        try {
            Class<?>[] parameterTypes = new Class<?>[arguments.length];
            for (int i = 0; i < arguments.length; i++) {
                parameterTypes[i] = arguments[i] instanceof Boolean ? boolean.class
                        : arguments[i] instanceof Long ? long.class
                        : arguments[i] instanceof Integer ? int.class
                        : arguments[i].getClass();
            }
            Method method = target.getClass().getDeclaredMethod(name, parameterTypes);
            method.setAccessible(true);
            return method.invoke(target, arguments);
        } catch (InvocationTargetException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof RuntimeException runtimeFailure) throw runtimeFailure;
            if (cause instanceof Error errorFailure) throw errorFailure;
            throw new IllegalStateException(cause);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static void expectFailure(Runnable operation) {
        try {
            operation.run();
            fail("history failure gate must reject this operation");
        } catch (IllegalStateException expected) {
            // Expected fail-closed result.
        }
    }

    private static void expectUnavailable(Runnable operation) {
        try {
            operation.run();
            fail("public intelligence history must be unavailable after its failure latch");
        } catch (IllegalStateException expected) {
            assertEquals("Career public intelligence history is unavailable",
                    expected.getMessage());
        }
    }
}
