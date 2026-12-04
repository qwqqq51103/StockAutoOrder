package StockMainAction.persistence.session;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.agent.CareerKevinRiskRecoveryOwnerSnapshot;
import StockMainAction.model.agent.KevinGoalCoordinator;
import StockMainAction.model.agent.RiskRecoveryPolicy;
import StockMainAction.model.agent.policy.KevinRiskPolicyAdapter;
import StockMainAction.model.strategy.GoalAwareRetailExecutionStrategy;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import org.junit.Test;
import static org.junit.Assert.*;

public class GameSessionRuntimeCareerKevinRiskRecoveryOwnerSnapshotTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void capturesOneSharedPolicyExactlyWithoutChangingRuntimeState() throws Exception {
        try (GameSessionRuntime root = GameSessionRuntime.createCareer(9_337L, CLOCK)) {
            root.stopAutoPriceFluctuation();
            CareerKevinRiskRecoveryOwnerSnapshot initial = capture(root);
            assertEquals(CareerKevinRiskRecoveryOwnerSnapshot.OwnerKind
                    .CAREER_KEVIN_RISK_RECOVERY, initial.ownerKind());
            assertEquals(CareerKevinRiskRecoveryOwnerSnapshot.Origin.TRUSTED_FACTORY,
                    initial.identity().origin());
            assertEquals(CareerKevinRiskRecoveryOwnerSnapshot.StateCoverage.INCOMPLETE,
                    initial.stateCoverage());
            assertEquals("actor.kevin", initial.actorId());
            assertEquals("RETAIL_INVESTOR:4", initial.participantInstanceId());
            assertEquals("", initial.policyState().trackedGoalId());
            assertEquals(0, initial.policyState().stableTicks());
            assertEquals(Integer.MIN_VALUE, initial.policyState().lastEvaluationTick());
            assertEquals(RiskRecoveryPolicy.DEFAULT_REQUIRED_STABLE_TICKS,
                    initial.policyState().requiredStableTicks());
            assertEquals(RiskRecoveryPolicy.DEFAULT_MAX_PAUSE_TICKS,
                    initial.policyState().maxPauseTicks());
            assertNull(initial.policyState().lastEvaluation());

            StockMarketModel model = rootModel(root);
            KevinGoalCoordinator coordinator = (KevinGoalCoordinator)
                    get(model, "kevinGoalCoordinator");
            RiskRecoveryPolicy policy = (RiskRecoveryPolicy)
                    get(coordinator, "riskRecoveryPolicy");
            GoalAwareRetailExecutionStrategy strategy =
                    (GoalAwareRetailExecutionStrategy) get(coordinator, "goalAwareExecutionStrategy");
            KevinRiskPolicyAdapter adapter = (KevinRiskPolicyAdapter)
                    get(get(coordinator, "runtime"), "riskPolicy");
            assertSame(policy, get(strategy, "riskRecoveryPolicy"));
            assertSame(policy, get(adapter, "delegate"));

            RiskRecoveryPolicy.Evaluation evaluation = new RiskRecoveryPolicy.Evaluation(
                    RiskRecoveryPolicy.State.RECOVERING,
                    RiskRecoveryPolicy.Cause.POSITION_EXPOSURE,
                    true, true, false, false, false, 6, 13, 0.0375,
                    "CAREER_RISK_FIXTURE");
            set(policy, "trackedGoalId", "goal.risk.capture");
            set(policy, "stableTicks", 6);
            set(policy, "lastEvaluationTick", 42);
            set(policy, "lastEvaluation", evaluation);

            CareerKevinRiskRecoveryOwnerSnapshot captured = capture(root);
            CareerKevinRiskRecoveryOwnerSnapshot.PolicyState expected =
                    new CareerKevinRiskRecoveryOwnerSnapshot.PolicyState(
                            "goal.risk.capture", 6, 42,
                            RiskRecoveryPolicy.DEFAULT_REQUIRED_STABLE_TICKS,
                            RiskRecoveryPolicy.DEFAULT_MAX_PAUSE_TICKS,
                            new CareerKevinRiskRecoveryOwnerSnapshot.EvaluationState(
                                    RiskRecoveryPolicy.State.RECOVERING,
                                    RiskRecoveryPolicy.Cause.POSITION_EXPOSURE,
                                    true, true, false, false, false,
                                    6, 13, 0.0375, "CAREER_RISK_FIXTURE"));
            assertEquals(expected, captured.policyState());
            assertEquals(captured.policyState(), capture(root).policyState());
            assertEquals(evaluation, get(policy, "lastEvaluation"));
            assertEquals("goal.risk.capture", get(policy, "trackedGoalId"));
            assertEquals(6, get(policy, "stableTicks"));
            assertEquals(42, get(policy, "lastEvaluationTick"));
        }
    }

    @Test
    public void preservesRawPartialPolicyStateWithoutStateSnapshotNormalization()
            throws Exception {
        try (GameSessionRuntime root = GameSessionRuntime.createCareer(9_340L, CLOCK)) {
            root.stopAutoPriceFluctuation();
            StockMarketModel model = rootModel(root);
            KevinGoalCoordinator coordinator = (KevinGoalCoordinator)
                    get(model, "kevinGoalCoordinator");
            RiskRecoveryPolicy policy = (RiskRecoveryPolicy)
                    get(coordinator, "riskRecoveryPolicy");
            RiskRecoveryPolicy.Evaluation priorEvaluation = new RiskRecoveryPolicy.Evaluation(
                    RiskRecoveryPolicy.State.RECOVERING,
                    RiskRecoveryPolicy.Cause.NONE,
                    false, false, true, false, false, 2, 4, 0.0,
                    "PRIOR_EVALUATION");

            set(policy, "trackedGoalId", "goal.risk.partial");
            set(policy, "stableTicks", -1);
            set(policy, "lastEvaluationTick", 47);
            set(policy, "lastEvaluation", priorEvaluation);

            CareerKevinRiskRecoveryOwnerSnapshot.PolicyState captured =
                    capture(root).policyState();
            assertEquals("goal.risk.partial", captured.trackedGoalId());
            assertEquals(-1, captured.stableTicks());
            assertEquals(47, captured.lastEvaluationTick());
            assertEquals(RiskRecoveryPolicy.DEFAULT_REQUIRED_STABLE_TICKS,
                    captured.requiredStableTicks());
            assertEquals(RiskRecoveryPolicy.DEFAULT_MAX_PAUSE_TICKS,
                    captured.maxPauseTicks());
            assertEquals(new CareerKevinRiskRecoveryOwnerSnapshot.EvaluationState(
                    RiskRecoveryPolicy.State.RECOVERING,
                    RiskRecoveryPolicy.Cause.NONE,
                    false, false, true, false, false, 2, 4, 0.0,
                    "PRIOR_EVALUATION"), captured.lastEvaluation());
            assertEquals(-1, get(policy, "stableTicks"));
        }
    }

    @Test
    public void rejectsCrossRootAndReplayOfRootPermit() throws Exception {
        try (GameSessionRuntime first = GameSessionRuntime.createCareer(9_338L, CLOCK);
             GameSessionRuntime second = GameSessionRuntime.createCareer(9_339L, CLOCK)) {
            first.stopAutoPriceFluctuation();
            second.stopAutoPriceFluctuation();
            StockMarketModel firstModel = rootModel(first);
            StockMarketModel secondModel = rootModel(second);
            ReentrantLock rootLock = (ReentrantLock) get(first, "lifecycleLock");
            GameSessionRuntime.CareerKevinRiskRecoveryOwnerCapturePermit permit = null;
            rootLock.lock();
            try {
                permit = issuePermit(first, firstModel);
                GameSessionRuntime.CareerKevinRiskRecoveryOwnerCapturePermit crossRootPermit =
                        permit;
                expectIllegalState(() -> secondModel
                        .captureCareerKevinRiskRecoveryOwnerSnapshotFromRoot(crossRootPermit),
                        "a Career Kevin risk permit must not cross roots");
            } finally {
                rootLock.unlock();
                if (permit != null) permit.revoke();
            }

            rootLock.lock();
            try {
                permit = issuePermit(first, firstModel);
                GameSessionRuntime.CareerKevinRiskRecoveryOwnerCapturePermit replayPermit =
                        permit;
                firstModel.captureCareerKevinRiskRecoveryOwnerSnapshotFromRoot(replayPermit);
                expectIllegalState(() -> firstModel
                        .captureCareerKevinRiskRecoveryOwnerSnapshotFromRoot(replayPermit),
                        "a consumed Career Kevin risk permit must not be replayed");
            } finally {
                if (permit != null) permit.revoke();
                rootLock.unlock();
            }
        }
    }

    private static CareerKevinRiskRecoveryOwnerSnapshot capture(GameSessionRuntime root) {
        return root.captureCareerKevinRiskRecoveryOwnerSnapshot(root.currentGeneration());
    }

    private static StockMarketModel rootModel(GameSessionRuntime root) throws Exception {
        AtomicReference<?> current = (AtomicReference<?>) get(root, "current");
        Object slot = current.get();
        Method modelAccessor = slot.getClass().getDeclaredMethod("model");
        modelAccessor.setAccessible(true);
        return (StockMarketModel) modelAccessor.invoke(slot);
    }

    private static GameSessionRuntime.CareerKevinRiskRecoveryOwnerCapturePermit
            issuePermit(GameSessionRuntime root, StockMarketModel model) throws Exception {
        Method issue = GameSessionRuntime.class.getDeclaredMethod(
                "issueCareerKevinRiskRecoveryOwnerCapturePermit",
                StockMarketModel.class, SessionGeneration.class);
        issue.setAccessible(true);
        return (GameSessionRuntime.CareerKevinRiskRecoveryOwnerCapturePermit)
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

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
