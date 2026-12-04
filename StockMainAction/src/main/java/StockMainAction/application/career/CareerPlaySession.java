package StockMainAction.application.career;

import StockMainAction.application.formal.FormalTradingCommandGateway;
import StockMainAction.application.formal.FormalTradingQueryFacade;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import java.time.Clock;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/** Owns one playable, in-memory Career root without exposing the live model. */
public final class CareerPlaySession implements AutoCloseable {
    private final GameSessionRuntime runtime;
    private final FormalTradingQueryFacade queries;
    private final FormalTradingCommandGateway commands;
    private final AtomicBoolean closed = new AtomicBoolean();

    private CareerPlaySession(GameSessionRuntime runtime) {
        this.runtime = Objects.requireNonNull(runtime, "runtime");
        this.queries = new FormalTradingQueryFacade(runtime);
        this.commands = FormalTradingCommandGateway.inMemoryCareer(runtime);
    }

    /** Starts a trusted new Career and its root-owned simulation scheduler. */
    public static CareerPlaySession start(long randomSeed, Clock clock) {
        GameSessionRuntime runtime = GameSessionRuntime.createCareer(
                randomSeed, Objects.requireNonNull(clock, "clock"));
        try {
            CareerPlaySession session = new CareerPlaySession(runtime);
            runtime.startAutoPriceFluctuation();
            return session;
        } catch (RuntimeException | Error failure) {
            try {
                runtime.close();
            } catch (RuntimeException | Error cleanupFailure) {
                if (cleanupFailure != failure) {
                    if (cleanupFailure instanceof Error fatal
                            && (fatal instanceof VirtualMachineError
                            || fatal instanceof ThreadDeath)) {
                        fatal.addSuppressed(failure);
                        throw fatal;
                    }
                    failure.addSuppressed(cleanupFailure);
                }
            }
            throw failure;
        }
    }

    public SessionGeneration generation() {
        ensureOpen();
        return runtime.currentGeneration();
    }

    public FormalTradingQueryFacade queries() {
        ensureOpen();
        return queries;
    }

    public FormalTradingCommandGateway commands() {
        ensureOpen();
        return commands;
    }

    private void ensureOpen() {
        if (closed.get()) throw new IllegalStateException("Career play session is closed");
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) runtime.close();
    }
}
