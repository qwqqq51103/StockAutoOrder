package StockMainAction.persistence.session;

import StockMainAction.model.CareerKevinCadenceSupportOwnerSnapshot;
import StockMainAction.model.KevinNewsObservation;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.agent.KevinCadencePolicy;
import StockMainAction.model.agent.KevinCadenceProfile;
import StockMainAction.model.agent.KevinGoalCoordinator;
import StockMainAction.model.agent.KevinRuntimeSupport;
import StockMainAction.model.agent.policy.KevinTacticalPolicyAdapter;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.game.news.NewsRecipientId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.ExecutionStyle;
import StockMainAction.model.strategy.ExecutionUrgency;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.TacticalAction;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import org.junit.Test;
import static org.junit.Assert.*;

public class GameSessionRuntimeCareerKevinCadenceSupportOwnerSnapshotTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void trustedRootCapturesDetachedSelectedKevinStateWithoutSideEffects() throws Exception {
        try (GameSessionRuntime root = GameSessionRuntime.createCareer(9_327L, CLOCK)) {
            root.stopAutoPriceFluctuation();
            CareerKevinCadenceSupportOwnerSnapshot initial = capture(root);
            assertEquals(CareerKevinCadenceSupportOwnerSnapshot.Origin.TRUSTED_FACTORY,
                    initial.captureIdentity().origin());
            assertEquals(root.currentGeneration().value(),
                    initial.captureIdentity().generation());
            assertEquals(CareerKevinCadenceSupportOwnerSnapshot.OwnerKind
                    .CAREER_KEVIN_CADENCE_SUPPORT, initial.ownerKind());
            assertEquals("actor.kevin", initial.actorId());
            assertEquals("RETAIL_INVESTOR:4", initial.participantInstanceId());
            assertEquals(CareerKevinCadenceSupportOwnerSnapshot.StateCoverage.INCOMPLETE,
                    initial.stateCoverage());
            assertFalse(initial.modelCadenceProfile().enabled());
            assertNull(initial.supportState().lastCadenceProposal());
            assertNull(initial.tacticalState().lastDecision());

            StockMarketModel model = rootModel(root);
            KevinGoalCoordinator coordinator = (KevinGoalCoordinator)
                    get(model, "kevinGoalCoordinator");
            KevinRuntimeSupport support = (KevinRuntimeSupport) get(coordinator, "runtimeSupport");
            KevinCadencePolicy cadence = (KevinCadencePolicy) get(support, "cadencePolicy");
            KevinTacticalPolicyAdapter tactical = (KevinTacticalPolicyAdapter)
                    get(coordinator, "tacticalPolicy");

            KevinCadenceProfile modelProfile = new KevinCadenceProfile(true, 5, 4, 6);
            KevinCadenceProfile policyProfile = new KevinCadenceProfile(true, 8, 3, 7);
            set(model, "kevinCadenceProfile", modelProfile);
            set(cadence, "profile", policyProfile);
            set(cadence, "currentGoalId", "goal.capture.fixture");
            set(cadence, "recheckNotBeforeTick", 18);
            set(cadence, "tradeCooldownUntilTick", 23);
            set(cadence, "rejectionBackoffUntilTick", 29);
            set(cadence, "lastFingerprintClass", "BUY:NEUTRAL:FIXTURE");
            set(cadence, "lastFingerprintHash", "fixture-hash");
            set(cadence, "lastCadenceReason", "FIXTURE_REASON");
            set(cadence, "lastSourceEvaluationTick", 15);
            set(cadence, "sourceEvaluations", 31L);
            set(cadence, "sourceSkippedByCadence", 11L);
            set(cadence, "sourceSkippedByTradeCooldown", 7L);
            set(cadence, "lastEvaluation", new KevinCadencePolicy.Evaluation(
                    KevinCadencePolicy.Gate.TRADE_COOLDOWN, false, false, 15,
                    "goal.capture.fixture", 18, 23, 29,
                    "BUY:NEUTRAL:FIXTURE", "fixture-hash", "TRADE_COOLDOWN"));

            OrderIntent intent = new OrderIntent(OrderSide.BUY, OrderType.LIMIT,
                    4, 10.25, "fixture intent");
            OrderIntent secondIntent = new OrderIntent(OrderSide.SELL, OrderType.LIMIT,
                    2, 10.75, "fixture second intent");
            ExecutionProposal proposal = new ExecutionProposal(List.of(intent, secondIntent),
                    ExecutionProposal.Disposition.ALLOWED, "fixture proposal",
                    TacticalAction.BUY, ExecutionUrgency.NORMAL, ExecutionStyle.PASSIVE,
                    "FIXTURE_PROPOSAL");
            KevinCadencePolicy.Evaluation gate = new KevinCadencePolicy.Evaluation(
                    KevinCadencePolicy.Gate.ALLOW_SOURCE_EVALUATION, true, false, 15,
                    "goal.capture.fixture", 18, 23, 29,
                    "BUY:NEUTRAL:FIXTURE", "fixture-hash", "FIXTURE_GATE");
            set(support, "aggressiveOpportunity", true);
            set(support, "lastCadenceProposal", proposal);
            set(support, "lastCadenceGate", gate);
            set(support, "lastCadenceProposalTick", 15);
            BotDecision decision = new BotDecision(BotDecision.Action.BUY, OrderType.LIMIT,
                    0.12, 2, 0.83, "fixture decision",
                    BotDecision.RiskDisposition.NORMAL);
            set(tactical, "lastDecision", decision);
            set(tactical, "lastDecisionTick", 15);

            CareerKevinCadenceSupportOwnerSnapshot snapshot = capture(root);
            assertEquals(new CareerKevinCadenceSupportOwnerSnapshot.ProfileState(true, 5, 4, 6),
                    snapshot.modelCadenceProfile());
            assertEquals(new CareerKevinCadenceSupportOwnerSnapshot.ProfileState(true, 8, 3, 7),
                    snapshot.cadencePolicyState().profile());
            assertEquals("goal.capture.fixture",
                    snapshot.cadencePolicyState().currentGoalId());
            assertEquals(31L, snapshot.cadencePolicyState().sourceEvaluations());
            assertEquals(7L, snapshot.cadencePolicyState().sourceSkippedByTradeCooldown());
            assertEquals(18, snapshot.cadencePolicyState().lastEvaluation()
                    .recheckNotBeforeTick());
            assertTrue(snapshot.supportState().aggressiveOpportunity());
            assertEquals(15, snapshot.supportState().lastCadenceProposalTick());
            assertEquals("fixture intent", snapshot.supportState().lastCadenceProposal()
                    .intents().get(0).reason());
            assertEquals("fixture second intent", snapshot.supportState().lastCadenceProposal()
                    .intents().get(1).reason());
            assertEquals(OrderSide.SELL, snapshot.supportState().lastCadenceProposal()
                    .intents().get(1).side());
            assertEquals(0.83, snapshot.tacticalState().lastDecision().confidence(), 0.0);
            assertEquals(15, snapshot.tacticalState().lastDecisionTick());

            assertEquals("goal.capture.fixture", get(cadence, "currentGoalId"));
            assertEquals(15, get(cadence, "lastSourceEvaluationTick"));
            assertEquals(15, get(support, "lastCadenceProposalTick"));
            assertEquals(decision, get(tactical, "lastDecision"));

            try {
                snapshot.supportState().lastCadenceProposal().intents().clear();
                fail("proposal intents must be immutable");
            } catch (UnsupportedOperationException expected) {
                // The snapshot owns a detached immutable intent list.
            }
            set(support, "lastCadenceProposal", null);
            assertEquals("fixture intent", snapshot.supportState().lastCadenceProposal()
                    .intents().get(0).reason());
            assertEquals("fixture second intent", snapshot.supportState().lastCadenceProposal()
                    .intents().get(1).reason());

        }
    }

    @Test
    public void rejectsNewsAndPartialCopyFailureWithoutPublishingSnapshot() throws Exception {
        try (GameSessionRuntime root = GameSessionRuntime.createCareer(9_328L, CLOCK)) {
            root.stopAutoPriceFluctuation();
            StockMarketModel model = rootModel(root);
            KevinGoalCoordinator coordinator = (KevinGoalCoordinator)
                    get(model, "kevinGoalCoordinator");
            KevinRuntimeSupport support = (KevinRuntimeSupport) get(coordinator, "runtimeSupport");
            KevinCadencePolicy cadence = (KevinCadencePolicy) get(support, "cadencePolicy");
            KevinTacticalPolicyAdapter tactical = (KevinTacticalPolicyAdapter)
                    get(coordinator, "tacticalPolicy");

            Constructor<KevinNewsObservation> newsConstructor =
                    KevinNewsObservation.class.getDeclaredConstructor(
                            NewsRecipientId.class, int.class, List.class);
            newsConstructor.setAccessible(true);
            set(tactical, "newsObservation", newsConstructor.newInstance(
                    new NewsRecipientId("actor.kevin"), 0, List.of()));
            expectIllegalState(() -> capture(root),
                    "non-null Career News observation must fail closed");
            set(tactical, "newsObservation", null);

            Object originalFingerprint = get(cadence, "lastFingerprintClass");
            set(cadence, "lastFingerprintClass", null);
            expectRuntimeFailure(() -> capture(root),
                    "a partial detached copy failure must not publish a snapshot");
            set(cadence, "lastFingerprintClass", originalFingerprint);
            assertNotNull(capture(root));
        }
    }

    @Test
    public void rejectsClosePendingIdentityButAllowsAfterMarketStamp() throws Exception {
        try (GameSessionRuntime root = GameSessionRuntime.createCareer(9_331L, CLOCK)) {
            root.stopAutoPriceFluctuation();
            CareerKevinCadenceSupportOwnerSnapshot.CaptureIdentity current =
                    capture(root).captureIdentity();
            expectRuntimeFailure(() -> {
                new CareerKevinCadenceSupportOwnerSnapshot.CaptureIdentity(
                        current.careerId(), current.generation(), current.origin(),
                        current.day(), CareerTradingPhase.CLOSE_PENDING, 1_200,
                        current.phaseEpoch(), current.simulationTick(), current.symbol());
            }, "Kevin owner capture must defer CLOSE_PENDING to E3C");

            CareerKevinCadenceSupportOwnerSnapshot.CaptureIdentity afterMarket =
                    new CareerKevinCadenceSupportOwnerSnapshot.CaptureIdentity(
                            current.careerId(), current.generation(), current.origin(),
                            current.day(), CareerTradingPhase.AFTER_MARKET, 1_200,
                            current.phaseEpoch(), current.simulationTick(), current.symbol());
            assertEquals(CareerTradingPhase.AFTER_MARKET, afterMarket.phase());
        }
    }

    @Test
    public void rejectsCrossRootAndReplayOfRootPermit() throws Exception {
        try (GameSessionRuntime first = GameSessionRuntime.createCareer(9_329L, CLOCK);
             GameSessionRuntime second = GameSessionRuntime.createCareer(9_330L, CLOCK)) {
            first.stopAutoPriceFluctuation();
            second.stopAutoPriceFluctuation();
            StockMarketModel firstModel = rootModel(first);
            StockMarketModel secondModel = rootModel(second);
            ReentrantLock rootLock = (ReentrantLock) get(first, "lifecycleLock");
            GameSessionRuntime.CareerKevinCadenceSupportOwnerCapturePermit permit = null;
            rootLock.lock();
            try {
                permit = issuePermit(first, firstModel);
                GameSessionRuntime.CareerKevinCadenceSupportOwnerCapturePermit crossRootPermit =
                        permit;
                expectIllegalState(() -> secondModel
                        .captureCareerKevinCadenceSupportOwnerSnapshotFromRoot(crossRootPermit),
                        "a root permit must not cross to another model");
            } finally {
                rootLock.unlock();
                if (permit != null) permit.revoke();
            }

            rootLock.lock();
            try {
                permit = issuePermit(first, firstModel);
                GameSessionRuntime.CareerKevinCadenceSupportOwnerCapturePermit replayPermit =
                        permit;
                firstModel.captureCareerKevinCadenceSupportOwnerSnapshotFromRoot(replayPermit);
                expectIllegalState(() -> firstModel
                        .captureCareerKevinCadenceSupportOwnerSnapshotFromRoot(replayPermit),
                        "a consumed root permit must not be replayed");
            } finally {
                if (permit != null) permit.revoke();
                rootLock.unlock();
            }
        }
    }

    private static CareerKevinCadenceSupportOwnerSnapshot capture(GameSessionRuntime root) {
        return root.captureCareerKevinCadenceSupportOwnerSnapshot(root.currentGeneration());
    }

    private static StockMarketModel rootModel(GameSessionRuntime root) throws Exception {
        AtomicReference<?> current = (AtomicReference<?>) get(root, "current");
        Object slot = current.get();
        Method modelAccessor = slot.getClass().getDeclaredMethod("model");
        modelAccessor.setAccessible(true);
        return (StockMarketModel) modelAccessor.invoke(slot);
    }

    private static GameSessionRuntime.CareerKevinCadenceSupportOwnerCapturePermit
            issuePermit(GameSessionRuntime root, StockMarketModel model) throws Exception {
        Method issue = GameSessionRuntime.class.getDeclaredMethod(
                "issueCareerKevinCadenceSupportOwnerCapturePermit",
                StockMarketModel.class, SessionGeneration.class);
        issue.setAccessible(true);
        return (GameSessionRuntime.CareerKevinCadenceSupportOwnerCapturePermit)
                issue.invoke(root, model, root.currentGeneration());
    }

    private static Object get(Object target, String name) throws Exception {
        return field(target, name).get(target);
    }

    private static void set(Object target, String name, Object value) throws Exception {
        field(target, name).set(target, value);
    }

    private static Field field(Object target, String name) throws Exception {
        Class<?> type = target.getClass();
        while (type != null) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException missing) {
                type = type.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static void expectIllegalState(ThrowingRunnable action, String message)
            throws Exception {
        try {
            action.run();
            fail(message);
        } catch (IllegalStateException expected) {
            // Fail-closed boundary rejected the capture.
        }
    }

    private static void expectRuntimeFailure(ThrowingRunnable action, String message)
            throws Exception {
        try {
            action.run();
            fail(message);
        } catch (RuntimeException expected) {
            // No partial snapshot escaped the failed copy.
        }
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
