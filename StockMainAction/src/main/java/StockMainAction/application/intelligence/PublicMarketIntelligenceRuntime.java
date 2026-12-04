package StockMainAction.application.intelligence;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.util.Objects;

/**
 * Legacy compatibility read adapter.
 *
 * <p>Production evaluation moved to
 * {@link SimulationOwnedPublicIntelligenceJournal}.  This type deliberately
 * contains no fact provider, engine, or mutable signal state.  New code should
 * call {@link GameSessionRuntime#readPublicMarketIntelligence()} directly.</p>
 */
@Deprecated
public final class PublicMarketIntelligenceRuntime {
    private final GameSessionRuntime runtime;

    public PublicMarketIntelligenceRuntime() {
        this.runtime = null;
    }

    public PublicMarketIntelligenceRuntime(GameSessionRuntime runtime) {
        this.runtime = Objects.requireNonNull(runtime, "runtime");
    }

    public synchronized PublicMarketIntelligenceView read(StockMarketModel model) {
        Objects.requireNonNull(model, "model");
        if (runtime == null) {
            throw new IllegalStateException(
                    "query-side intelligence evaluation was removed; bind this adapter to GameSessionRuntime");
        }
        if (runtime.currentModel() != model) {
            throw new IllegalArgumentException("model is not the current GameSessionRuntime session");
        }
        return runtime.readPublicMarketIntelligence();
    }
}
