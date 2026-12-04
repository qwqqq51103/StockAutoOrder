package StockMainAction.persistence.session;

import StockMainAction.persistence.restore.DetachedRestoredGameSession;
import java.lang.reflect.Field;

/** Test-source bridge to the existing generation-checked publish core. */
public final class Schema2PublishValidationBridge {
    private Schema2PublishValidationBridge() { }

    public static SessionGeneration publish(
            GameSessionRuntime runtime, DetachedRestoredGameSession detached,
            SessionGeneration expectedGeneration) {
        return runtime.publishForValidationOnly(detached, expectedGeneration);
    }

    public static void failBeforeCommit(GameSessionRuntime runtime) {
        runtime.setTestFailurePoint(GameSessionRuntime.PublishFailurePoint.BEFORE_COMMIT);
    }

    public static void failAfterActivation(GameSessionRuntime runtime) {
        runtime.setTestFailurePoint(
                GameSessionRuntime.PublishFailurePoint.AFTER_ACTIVATION_BEFORE_REFERENCE_SWAP);
    }

    public static void failAfterSwap(GameSessionRuntime runtime) {
        runtime.setTestFailurePoint(
                GameSessionRuntime.PublishFailurePoint.AFTER_REFERENCE_SWAP_BEFORE_OLD_CLEANUP);
    }

    public static void exhaustGeneration(GameSessionRuntime runtime) {
        try {
            Field field = GameSessionRuntime.class.getDeclaredField("generation");
            field.setAccessible(true);
            field.set(runtime, new SessionGeneration(Long.MAX_VALUE));
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("test could not exhaust generation", exception);
        }
    }

    public static void clearFailure(GameSessionRuntime runtime) {
        runtime.setTestFailurePoint(GameSessionRuntime.PublishFailurePoint.NONE);
    }
}
