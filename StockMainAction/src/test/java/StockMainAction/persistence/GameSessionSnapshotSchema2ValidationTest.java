package StockMainAction.persistence;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import StockMainAction.model.Schema2SnapshotValidationBridge;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.agent.LaoWangBeliefRuntime;
import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.agent.GoalTerminationReason;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.LaoWangRuntime;
import StockMainAction.model.agent.NamedAgentRuntime;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.persistence.capture.SnapshotCaptureException;
import StockMainAction.persistence.codec.GameSessionSaveCodec;
import StockMainAction.persistence.codec.SaveCodecException;
import StockMainAction.persistence.codec.Schema2CodecValidationBridge;
import StockMainAction.persistence.repository.SaveId;
import StockMainAction.persistence.restore.GameSessionSnapshotRestoreService;
import StockMainAction.persistence.restore.Schema2RestoreValidationBridge;
import StockMainAction.persistence.restore.SnapshotRestoreException;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.junit.Test;

/** Focused schema-2 capture, codec, and detached restore validation. */
public class GameSessionSnapshotSchema2ValidationTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-14T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void stickyV2LatchSelectsSchemaTwoEvenAfterRollbackToOff() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            GameSessionSnapshot requested = Schema2SnapshotValidationBridge.capture(model);
            assertEquals(GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2, requested.schemaVersion());
            assertNotNull(requested.laoWangDepthV2Continuation());

            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.BELIEF_OFF);
            GameSessionSnapshot rolledBack = Schema2SnapshotValidationBridge.capture(model);
            assertEquals(GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2, rolledBack.schemaVersion());
            assertTrue(rolledBack.laoWangDepthV2Continuation().state().actorDepthV2EverRequested());
            try {
                model.captureSnapshot();
                fail("public model capture must remain closed for V2-ever sessions");
            } catch (SnapshotCaptureException expected) {
                assertEquals(SnapshotCaptureException.Code.UNSUPPORTED_CONTINUATION, expected.code());
            }
        }
    }

    @Test
    public void actorBeliefLatchAllowsModelLatchToRemainFalse() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            model.getLaoWangRuntime().requestBeliefMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            GameSessionSnapshot snapshot = Schema2SnapshotValidationBridge.capture(model);
            var state = snapshot.laoWangDepthV2Continuation().state();
            assertTrue(state.actorDepthV2EverRequested());
            assertTrue(state.beliefState().depthV2EverRequested());
            org.junit.Assert.assertFalse(state.modelDepthV2EverEnabled());
        }
    }

    @Test
    public void kevinRuntimeRestoreWithoutOwnerLifecycleLockFailsFastAndPreservesState() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            NamedAgentRuntime runtime = model.getKevinGoalCoordinator().orElseThrow().runtime();
            NamedAgentRuntime.ContinuationState before = runtime.captureContinuationState();
            try {
                runtime.restoreExactContinuationState(before);
                fail("model-owned Kevin runtime restore must require the owner lifecycle lock");
            } catch (IllegalStateException expected) {
                assertEquals(before, runtime.captureContinuationState());
            }
        }
    }

    @Test
    public void schemaTwoUsesPublicCodecWhileLiveCaptureRemainsGated() {
        GameSessionSaveCodec codec = new GameSessionSaveCodec();
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            GameSessionSnapshot schema2 = Schema2SnapshotValidationBridge.capture(model);
            var encoded = codec.encode(schema2, SaveId.of("v2-proof"), CLOCK.instant());
            var decoded = codec.decode(encoded.bytes());
            assertEquals(1, decoded.envelopeVersion());
            assertEquals(GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2,
                    decoded.snapshotSchemaVersion());
            assertEquals(schema2.semanticFingerprint(), decoded.snapshot().semanticFingerprint());
            assertNotNull(decoded.snapshot().laoWangDepthV2Continuation());

            try {
                model.captureSnapshot();
                fail("opening the schema-2 codec must not open the live model capture gate");
            } catch (SnapshotCaptureException expected) {
                assertEquals(SnapshotCaptureException.Code.UNSUPPORTED_CONTINUATION, expected.code());
            }

            try (StockMarketModel v1Model = new StockMarketModel(42L, CLOCK)) {
                GameSessionSnapshot v1 = v1Model.captureSnapshot();
                var v1Encoded = codec.encode(v1, SaveId.of("v1-proof"), CLOCK.instant());
                assertTrue(!new String(v1Encoded.bytes(), java.nio.charset.StandardCharsets.UTF_8)
                        .contains("laoWangDepthV2Continuation"));
            }
        }
    }

    @Test
    public void schemaTwoCodecRejectsMissingExtensionAndUnknownExtensionVersion() throws Exception {
        GameSessionSaveCodec codec = new GameSessionSaveCodec();
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            GameSessionSnapshot schema2 = Schema2SnapshotValidationBridge.capture(model);
            byte[] bytes = Schema2CodecValidationBridge.encode(
                    codec, schema2, SaveId.of("v2-invalid"), CLOCK.instant()).bytes();
            expectCodecFailure(codec, Schema2CodecValidationBridge.omitExtension(codec, bytes),
                    SaveCodecException.Code.MISSING_REQUIRED_FIELD);
            expectCodecFailure(codec,
                    Schema2CodecValidationBridge.setExtensionVersion(codec, bytes, 99),
                    SaveCodecException.Code.INVALID_SNAPSHOT);
        }
    }

    @Test
    public void schemaTwoRejectsMalformedRawFieldsBeforeDtoNormalization() throws Exception {
        GameSessionSaveCodec codec = new GameSessionSaveCodec();
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            byte[] bytes = Schema2CodecValidationBridge.encode(codec,
                    Schema2SnapshotValidationBridge.capture(model), SaveId.of("v2-raw"),
                    CLOCK.instant()).bytes();
            for (String corruption : new String[] {"missingNullable", "decimalObservedTick",
                    "missingSubjectLabel", "nonstrSubjectKey", "tacticalClamp"}) {
                expectCodecFailure(codec, Schema2CodecValidationBridge.corruptNestedField(
                        codec, bytes, corruption), SaveCodecException.Code.INVALID_FIELD);
            }
            for (String corruption : new String[] {"beliefPolicy", "coordinatorStreak", "projectionRisk"}) {
                expectCodecFailure(codec, Schema2CodecValidationBridge.corruptNestedField(
                        codec, bytes, corruption), SaveCodecException.Code.INVALID_SNAPSHOT);
            }
        }
    }

    @Test
    public void schemaTwoRejectsRawTextThatConstructorsWouldNormalize() throws Exception {
        GameSessionSaveCodec codec = new GameSessionSaveCodec();
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            byte[] bytes = Schema2CodecValidationBridge.encode(codec,
                    Schema2SnapshotValidationBridge.capture(model), SaveId.of("v2-canonical"),
                    CLOCK.instant()).bytes();
            Schema2CodecValidationBridge.decode(codec, bytes);
            for (String corruption : new String[] {"paddedSubjectLabel",
                    "paddedCompatibilityActorId", "paddedCompatibilitySymbol",
                    "nullLifecycleCurrentGoalId", "nullRiskStateTrackedGoalId",
                    "nullActorRuntimePhase", "nullOwnExecutionReason"}) {
                expectCodecFailure(codec, Schema2CodecValidationBridge.corruptNestedField(
                        codec, bytes, corruption), SaveCodecException.Code.INVALID_FIELD);
            }
        }
    }

    @Test
    public void unlockedChildV2RestoreDuringPublicCaptureFailsFastAndPreservesSchemaOneCut()
            throws Exception {
        LaoWangBeliefRuntime.RuntimeState v2OffState;
        try (StockMarketModel source = new StockMarketModel(42L, CLOCK)) {
            source.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            source.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.BELIEF_OFF);
            v2OffState = source.getLaoWangRuntime().beliefRuntime().captureState();
            assertEquals(BeliefRuntimeMode.BELIEF_OFF, v2OffState.activeMode());
            assertEquals(BeliefRuntimeMode.BELIEF_OFF, v2OffState.requestedMode());
            assertTrue(v2OffState.depthV2EverRequested());
        }

        try (BlockingSnapshotCaptureModel target = new BlockingSnapshotCaptureModel(43L, CLOCK)) {
            GameSessionSnapshot earlierV1Cut = target.captureSnapshot();
            LaoWangBeliefRuntime.RuntimeState beforeMutation =
                    target.getLaoWangRuntime().beliefRuntime().captureState();
            target.blockNextSnapshotClockRead();
            AtomicReference<GameSessionSnapshot> returned = new AtomicReference<>();
            AtomicReference<Throwable> captureFailure = new AtomicReference<>();
            AtomicReference<Throwable> mutationFailure = new AtomicReference<>();
            Thread capture = new Thread(() -> {
                try {
                    returned.set(target.captureSnapshot());
                } catch (Throwable failure) {
                    captureFailure.set(failure);
                }
            }, "schema2-child-restore-capture");
            Thread mutation = new Thread(() -> {
                try {
                    await(target.snapshotClockReadEntered());
                    target.getLaoWangRuntime().beliefRuntime().restoreContinuationState(v2OffState);
                } catch (Throwable failure) {
                    mutationFailure.set(failure);
                } finally {
                    target.releaseSnapshotClockRead();
                }
            }, "schema2-child-restore-mutation");
            capture.start();
            mutation.start();
            capture.join(5_000L);
            mutation.join(5_000L);

            assertTrue("capture thread did not finish", !capture.isAlive());
            assertTrue("mutation thread did not finish", !mutation.isAlive());
            assertTrue("unauthorized child restore must fail fast",
                    mutationFailure.get() instanceof IllegalStateException);
            assertEquals(beforeMutation,
                    target.getLaoWangRuntime().beliefRuntime().captureState());
            assertEquals(null, captureFailure.get());
            assertNotNull(returned.get());
            assertEquals(GameSessionSnapshot.SCHEMA_VERSION, returned.get().schemaVersion());
            assertEquals(earlierV1Cut.session(), returned.get().session());
        }
    }

    @Test
    public void legacySupplierCaptureIsDeprecatedFinalAndNeverExecutesCallerCode()
            throws Exception {
        var legacyMethod = StockMarketModel.class.getMethod(
                "captureAtQuiescentBoundary", Supplier.class);
        assertTrue(java.lang.reflect.Modifier.isPublic(legacyMethod.getModifiers()));
        assertTrue(java.lang.reflect.Modifier.isFinal(legacyMethod.getModifiers()));
        assertTrue(legacyMethod.isAnnotationPresent(Deprecated.class));
        var fixedCaptureMethod = StockMarketModel.class.getMethod("captureSnapshot");
        assertTrue(java.lang.reflect.Modifier.isFinal(fixedCaptureMethod.getModifiers()));
        var lifecycleMethod = StockMarketModel.class.getMethod(
                "withSessionLifecycle", Supplier.class);
        assertTrue(java.lang.reflect.Modifier.isFinal(lifecycleMethod.getModifiers()));

        AtomicInteger supplierCalls = new AtomicInteger();
        Supplier<GameSessionSnapshot> supplier = () -> {
            supplierCalls.incrementAndGet();
            throw new AssertionError("legacy Supplier must never be invoked");
        };
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            assertLegacySupplierCaptureRejected(model, supplier);
            assertEquals(0, supplierCalls.get());
            assertEquals(GameSessionSnapshot.SCHEMA_VERSION,
                    model.captureSnapshot().schemaVersion());
        }
        try (StockMarketModel model = new StockMarketModel(43L, CLOCK)) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            assertLegacySupplierCaptureRejected(model, supplier);
            assertEquals(0, supplierCalls.get());
        }
    }

    @Test
    public void fixedCaptureDoesNotSelectSchemaThroughOverridableLatchGetter() {
        try (StockMarketModel model = new PublicLatchOverrideModel(44L, CLOCK)) {
            assertTrue(model.hasLaoWangDepthV2EverBeenEnabled());
            assertEquals(GameSessionSnapshot.SCHEMA_VERSION,
                    model.captureSnapshot().schemaVersion());
        }
    }

    @Test
    public void schemaTwoRestoreUsesExactActorStateAndPublicRestoreRejectsIt() {
        try (StockMarketModel source = new StockMarketModel(42L, CLOCK)) {
            source.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            source.runSimulationTick();
            GameSessionSnapshot snapshot = Schema2SnapshotValidationBridge.capture(source);
            assertEquals(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2,
                    snapshot.laoWangDepthV2Continuation().state().beliefState().activeMode());
            try {
                GameSessionSnapshotRestoreService.restore(snapshot, CLOCK);
                fail("public restore must remain closed for schema 2");
            } catch (SnapshotRestoreException expected) {
                assertEquals(SnapshotRestoreException.Code.UNSUPPORTED_SCHEMA, expected.code());
            }

            try (var detached = Schema2RestoreValidationBridge.restore(snapshot, CLOCK)) {
                Schema2RestoreValidationBridge.assertExactActorState(detached, snapshot);
                Schema2RestoreValidationBridge.assertDifferentModel(detached, source);
            }
        }
    }

    @Test
    public void dormantCompatibilityHistoryOwnerAndSequenceAreRejectedBeforeModelCreation() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            GameSessionSnapshot source = Schema2SnapshotValidationBridge.capture(model);
            var state = source.laoWangDepthV2Continuation().state();
            var compatibility = state.compatibilityState();
            String symbol = source.world().symbol();
            AgentGoal wrongOwnerGoal = AgentGoal.created("actor.other.goal.1", "actor.other",
                    symbol, GoalType.BUILD_POSITION, 0, 1, 0, "fixture");
            AgentGoal ownedLaterGoal = AgentGoal.created(
                    LaoWangRuntime.ACTOR_ID + ".goal.7", LaoWangRuntime.ACTOR_ID,
                    symbol, GoalType.BUILD_POSITION, 0, 1, 0, "fixture");
            var account = source.accounts().stream()
                    .filter(value -> LaoWangRuntime.ACTOR_ID.equals(value.ownerId()))
                    .findFirst().orElseThrow();
            long settledShares = account.availableShares() + account.frozenShares();
            AgentGoal progressGoal = AgentGoal.created(
                    LaoWangRuntime.ACTOR_ID + ".goal.1", LaoWangRuntime.ACTOR_ID,
                    symbol, GoalType.BUILD_POSITION, Math.toIntExact(settledShares + 1_000L),
                    1, 0, "fixture").activate(0);
            GoalProgress accountMismatch = new GoalProgress(
                    settledShares + 1, 0, 1, 1, false);

            for (NamedAgentRuntime.ContinuationState malformed : new NamedAgentRuntime.ContinuationState[] {
                    new NamedAgentRuntime.ContinuationState(compatibility.version(), compatibility.actorId(),
                            compatibility.symbol(), compatibility.currentGoal(), compatibility.progress(),
                            java.util.List.of(wrongOwnerGoal), 2, compatibility.lastTerminalTick(),
                            compatibility.decisionCycleCount(), compatibility.goalAwarePath()),
                    new NamedAgentRuntime.ContinuationState(compatibility.version(), compatibility.actorId(),
                            compatibility.symbol(), compatibility.currentGoal(), compatibility.progress(),
                            java.util.List.of(ownedLaterGoal), 1, compatibility.lastTerminalTick(),
                            compatibility.decisionCycleCount(), compatibility.goalAwarePath()),
                    new NamedAgentRuntime.ContinuationState(compatibility.version(), compatibility.actorId(),
                            compatibility.symbol(), progressGoal, accountMismatch,
                            java.util.List.of(progressGoal), 2, compatibility.lastTerminalTick(),
                            compatibility.decisionCycleCount(), compatibility.goalAwarePath())}) {
                var invalid = withCompatibilityState(source, state, malformed);
                try {
                    Schema2RestoreValidationBridge.validateDtoBeforeModel(invalid);
                    fail("dormant compatibility exact state must fail before model creation");
                } catch (SnapshotRestoreException expected) {
                    assertEquals(SnapshotRestoreException.Code.INVALID_SNAPSHOT, expected.code());
                }
            }
        }
    }

    @Test
    public void terminalAndClearedGoalProgressRetainsItsPreFillSampleAcrossRestore() {
        try (StockMarketModel source = new StockMarketModel(44L, CLOCK)) {
            source.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2);
            source.getLaoWangRuntime().applyBeliefModeAtTick(0);
            GameSessionSnapshot base = Schema2SnapshotValidationBridge.capture(source);
            var original = base.laoWangDepthV2Continuation().state();
            var account = base.accounts().stream()
                    .filter(value -> LaoWangRuntime.ACTOR_ID.equals(value.ownerId()))
                    .findFirst().orElseThrow();
            int shares = Math.toIntExact(account.availableShares() + account.frozenShares());
            int tick = Math.toIntExact(original.simulationTick());
            AgentGoal terminal = AgentGoal.created(
                    LaoWangRuntime.ACTOR_ID + ".goal.1", LaoWangRuntime.ACTOR_ID,
                    base.world().symbol(), GoalType.BUILD_POSITION, shares, 1, tick,
                    "settlement-history-fixture")
                    .activate(tick).abort(tick, GoalTerminationReason.REPLACED);
            GoalProgress priorProgress = new GoalProgress(shares, 0, 1, 1, false);

            var compatibility = original.compatibilityState();
            var retainedCompatibility = new NamedAgentRuntime.ContinuationState(
                    compatibility.version(), compatibility.actorId(), compatibility.symbol(),
                    null, priorProgress, List.of(terminal), 2, compatibility.lastTerminalTick(),
                    compatibility.decisionCycleCount(), compatibility.goalAwarePath());
            var aware = original.goalAwareState();
            var retainedAware = new StockMainAction.model.agent.LaoWangGoalAwareRuntime.ContinuationState(
                    aware.version(), aware.actorId(), aware.symbol(), aware.active(), terminal,
                    terminal, priorProgress, List.of(terminal), aware.pendingCreate(), 2,
                    aware.lastGoalEvaluationTick(), aware.lastRecordedDecisionTick(), aware.lastRiskTick(),
                    aware.lastRiskAssessment(), aware.lastEvaluation(), aware.restoredEvidenceState(),
                    aware.coordinatorState(), aware.riskState(), aware.diagnosticEvaluationCount());
            var replacement = new LaoWangRuntime.ContinuationState(
                    original.version(), original.simulationTick(), original.modelDepthV2EverEnabled(),
                    original.actorDepthV2EverRequested(), original.runtimeMode(),
                    original.compatibilityGoalHandoffActive(), original.beliefState(),
                    retainedCompatibility, retainedAware, original.lifecycleState(),
                    original.supportState(), original.goalShadowActive(), original.loadedV1OriginGuarded());

            GameSessionSnapshot prepared = withExactActorState(base, replacement);
            Schema2RestoreValidationBridge.validateDtoBeforeModel(prepared);
            try (var detached = Schema2RestoreValidationBridge.restore(prepared, CLOCK)) {
                GameSessionSnapshot afterTerminalFill =
                        Schema2RestoreValidationBridge.fillLaoWangBuyAgainstMarketMaker(detached);
                var terminalFillActor = afterTerminalFill.laoWangDepthV2Continuation().state();
                var terminalFillAccount = afterTerminalFill.accounts().stream()
                        .filter(value -> LaoWangRuntime.ACTOR_ID.equals(value.ownerId()))
                        .findFirst().orElseThrow();
                assertEquals((long) shares + 1,
                        terminalFillAccount.availableShares() + terminalFillAccount.frozenShares());
                assertEquals(BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2,
                        terminalFillActor.beliefState().activeMode());
                assertEquals(priorProgress, terminalFillActor.goalAwareState().lastProgress());
                assertEquals(terminal, terminalFillActor.goalAwareState().currentGoal());

                Schema2RestoreValidationBridge.requestModeForTest(
                        detached, BeliefRuntimeMode.BELIEF_OFF);
                Schema2RestoreValidationBridge.applyBeliefModeAtTickForTest(detached, tick);
                GameSessionSnapshot afterRollbackFill =
                        Schema2RestoreValidationBridge.fillLaoWangBuyAgainstMarketMaker(detached);
                var savedActor = afterRollbackFill.laoWangDepthV2Continuation().state();
                var savedAccount = afterRollbackFill.accounts().stream()
                        .filter(value -> LaoWangRuntime.ACTOR_ID.equals(value.ownerId()))
                        .findFirst().orElseThrow();
                assertEquals((long) shares + 2,
                        savedAccount.availableShares() + savedAccount.frozenShares());
                assertEquals(BeliefRuntimeMode.BELIEF_OFF, savedActor.beliefState().activeMode());
                assertEquals(priorProgress, savedActor.compatibilityState().progress());
                assertEquals(null, savedActor.compatibilityState().currentGoal());

                try (var roundTrip = Schema2RestoreValidationBridge.restore(afterRollbackFill, CLOCK)) {
                    Schema2RestoreValidationBridge.assertExactActorState(roundTrip, afterRollbackFill);
                }
            }
        }
    }

    private static GameSessionSnapshot withCompatibilityState(GameSessionSnapshot source,
            LaoWangRuntime.ContinuationState state,
            NamedAgentRuntime.ContinuationState compatibility) {
        var replacement = new LaoWangRuntime.ContinuationState(state.version(), state.simulationTick(),
                state.modelDepthV2EverEnabled(), state.actorDepthV2EverRequested(), state.runtimeMode(),
                state.compatibilityGoalHandoffActive(), state.beliefState(), compatibility,
                state.goalAwareState(), state.lifecycleState(), state.supportState(),
                state.goalShadowActive(), state.loadedV1OriginGuarded());
        var extension = new GameSessionSnapshot.LaoWangDepthV2Continuation(
                source.laoWangDepthV2Continuation().version(),
                source.laoWangDepthV2Continuation().actorId(),
                source.laoWangDepthV2Continuation().symbol(), replacement);
        return new GameSessionSnapshot(source.schemaVersion(), source.metadata(), source.session(),
                source.world(), source.marketAnalyzer(), source.candle(), source.orderBook(),
                source.accounts(), source.transactionJournal(), source.rng(), source.events(),
                source.identities(), source.actorRuntimes(), source.goalBeliefRisk(),
                source.pendingObservations(), extension);
    }

    private static GameSessionSnapshot withExactActorState(GameSessionSnapshot source,
            LaoWangRuntime.ContinuationState state) {
        var extension = new GameSessionSnapshot.LaoWangDepthV2Continuation(
                source.laoWangDepthV2Continuation().version(),
                source.laoWangDepthV2Continuation().actorId(),
                source.laoWangDepthV2Continuation().symbol(), state);
        var account = source.accounts().stream()
                .filter(value -> LaoWangRuntime.ACTOR_ID.equals(value.ownerId()))
                .findFirst().orElseThrow();
        var goalProjection = StockMainAction.persistence.capture.GameSessionSnapshotService
                .projectLaoWangDepthV2(state, account);
        var goalProjections = new java.util.ArrayList<>(source.goalBeliefRisk());
        int goalIndex = java.util.stream.IntStream.range(0, goalProjections.size())
                .filter(index -> LaoWangRuntime.ACTOR_ID.equals(
                        goalProjections.get(index).actorId()))
                .findFirst().orElseThrow();
        goalProjections.set(goalIndex, goalProjection);

        var existingRuntime = source.actorRuntimes().stream()
                .filter(value -> LaoWangRuntime.ACTOR_ID.equals(value.actorId()))
                .findFirst().orElseThrow();
        var aware = state.goalAwareState();
        var currentGoal = aware.currentGoal();
        var counters = new java.util.TreeMap<String, Long>();
        counters.put("nextGoalSequence", (long) aware.nextGoalSequence());
        counters.put("goalHistorySize", (long) aware.goalHistory().size());
        if (currentGoal != null) {
            counters.put("currentGoalCreatedTick", (long) currentGoal.createdTick());
        }
        var runtimeProjection = new GameSessionSnapshot.ActorRuntimeSnapshot(
                existingRuntime.actorId(), existingRuntime.family(), existingRuntime.accountId(),
                state.runtimeMode().name() + "|" + state.beliefState().activeMode().name(),
                aware.diagnosticEvaluationCount(), currentGoal == null ? null : currentGoal.goalId(),
                existingRuntime.lastTradeTick(), existingRuntime.lastOrderTick(),
                existingRuntime.cooldownRemainingTicks(), existingRuntime.phase(),
                existingRuntime.phaseTicks(), existingRuntime.manualLock(),
                existingRuntime.averageCostPrice(), existingRuntime.realizedPnl(),
                existingRuntime.peakReference(), existingRuntime.consecutiveLosses(), counters,
                existingRuntime.continuation());
        var actorRuntimes = new java.util.ArrayList<>(source.actorRuntimes());
        int runtimeIndex = actorRuntimes.indexOf(existingRuntime);
        actorRuntimes.set(runtimeIndex, runtimeProjection);

        return new GameSessionSnapshot(source.schemaVersion(), source.metadata(), source.session(),
                source.world(), source.marketAnalyzer(), source.candle(), source.orderBook(),
                source.accounts(), source.transactionJournal(), source.rng(), source.events(),
                source.identities(), actorRuntimes, goalProjections,
                source.pendingObservations(), extension);
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError("timed out waiting for controlled continuation race");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError("interrupted while waiting for controlled continuation race", exception);
        }
    }

    private static final class BlockingSnapshotCaptureModel extends StockMarketModel {
        private volatile boolean blockNextClockRead;
        private volatile CountDownLatch clockReadEntered = new CountDownLatch(0);
        private volatile CountDownLatch allowClockRead = new CountDownLatch(0);

        private BlockingSnapshotCaptureModel(long seed, Clock clock) {
            super(seed, clock);
        }

        private void blockNextSnapshotClockRead() {
            clockReadEntered = new CountDownLatch(1);
            allowClockRead = new CountDownLatch(1);
            blockNextClockRead = true;
        }

        private CountDownLatch snapshotClockReadEntered() {
            return clockReadEntered;
        }

        private void releaseSnapshotClockRead() {
            allowClockRead.countDown();
        }

        @Override
        public long getClockMillisForSnapshot() {
            if (blockNextClockRead) {
                blockNextClockRead = false;
                clockReadEntered.countDown();
                await(allowClockRead);
            }
            return super.getClockMillisForSnapshot();
        }
    }

    private static final class PublicLatchOverrideModel extends StockMarketModel {
        private PublicLatchOverrideModel(long seed, Clock clock) {
            super(seed, clock);
        }

        @Override
        public boolean hasLaoWangDepthV2EverBeenEnabled() {
            return true;
        }
    }

    private static void assertLegacySupplierCaptureRejected(
            StockMarketModel model, Supplier<GameSessionSnapshot> supplier) {
        try {
            model.captureAtQuiescentBoundary(supplier);
            fail("legacy callback capture must fail closed immediately");
        } catch (SnapshotCaptureException expected) {
            assertEquals(SnapshotCaptureException.Code.UNSUPPORTED_CONTINUATION,
                    expected.code());
        }
    }

    private static void expectCodecFailure(GameSessionSaveCodec codec, byte[] bytes,
            SaveCodecException.Code code) {
        try {
            Schema2CodecValidationBridge.decode(codec, bytes);
            fail("malformed schema-2 payload must fail closed");
        } catch (SaveCodecException expected) {
            assertEquals(code, expected.code());
        }
    }
}
