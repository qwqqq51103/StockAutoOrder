package StockMainAction.persistence.session;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.fail;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.game.GameMode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

public class GameSessionRuntimeCareerCallbackBoundaryTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void careerRejectsBothPublicCallbacksBeforeInvokingThem() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(801L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            SessionGeneration generation = runtime.currentGeneration();
            AtomicInteger invocations = new AtomicInteger();

            expectIllegalState(() -> runtime.withCurrentSession(current -> {
                invocations.incrementAndGet();
                return current;
            }));
            expectIllegalState(() -> runtime.withCurrentSession(generation, current -> {
                invocations.incrementAndGet();
                return current;
            }));

            assertEquals(0, invocations.get());
        }
    }

    @Test
    public void legacyCallbacksAndExpectedGenerationSemanticsRemainAvailable() {
        try (StockMarketModel model = new StockMarketModel(802L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            SessionGeneration generation = runtime.currentGeneration();
            assertSame(model, runtime.withCurrentSession(current -> current));
            assertSame(model, runtime.withCurrentSession(generation, current -> current));
            expectNullPointer(() -> runtime.withCurrentSession(null));
            expectNullPointer(() -> runtime.withCurrentSession(generation, null));

            AtomicInteger invocations = new AtomicInteger();
            try {
                runtime.withCurrentSession(new SessionGeneration(generation.value() + 1), current -> {
                    invocations.incrementAndGet();
                    return current;
                });
                fail("stale generation must be rejected");
            } catch (SessionPublishException expected) {
                assertEquals(SessionPublishException.Code.STALE_SESSION_GENERATION,
                        expected.code());
            }
            assertEquals(0, invocations.get());
        }
    }

    @Test
    public void newsSandboxCallbacksRemainAvailable() {
        try (StockMarketModel model = StockMarketModel.createNewsSandboxSession(
                803L, CLOCK, GameMode.SANDBOX);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            SessionGeneration generation = runtime.currentGeneration();
            assertSame(model, runtime.withCurrentSession(current -> current));
            assertSame(model, runtime.withCurrentSession(generation, current -> current));
            expectNullPointer(() -> runtime.withCurrentSession(null));
            expectNullPointer(() -> runtime.withCurrentSession(generation, null));
        }
    }

    @Test
    public void nullCallbacksAreRejectedBeforeCareerBoundaryChecks() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(804L, CLOCK);
                GameSessionRuntime runtime = new GameSessionRuntime(model)) {
            expectNullPointer(() -> model.withSessionLifecycle(null));
            expectNullPointer(() -> runtime.withCurrentSession(null));
            expectNullPointer(() -> runtime.withCurrentSession(
                    runtime.currentGeneration(), null));
        }
    }

    @Test
    public void careerModelSupplierIsRejectedBeforeUserCodeRuns() {
        try (StockMarketModel model = StockMarketModel.createCareerSession(805L, CLOCK)) {
            AtomicInteger invocations = new AtomicInteger();

            expectIllegalState(() -> model.withSessionLifecycle(() -> {
                invocations.incrementAndGet();
                return null;
            }));

            assertEquals(0, invocations.get());
        }
    }

    private static void expectIllegalState(Runnable operation) {
        try {
            operation.run();
            fail("Career must reject caller-supplied model callbacks");
        } catch (IllegalStateException expected) {
            // Expected: the public callback must fail before user code is invoked.
        }
    }

    private static void expectNullPointer(Runnable operation) {
        try {
            operation.run();
            fail("null callbacks must be rejected before route checks");
        } catch (NullPointerException expected) {
            // Expected: null validation retains its original precedence.
        }
    }
}
