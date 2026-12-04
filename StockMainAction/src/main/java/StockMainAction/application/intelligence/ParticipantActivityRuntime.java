package StockMainAction.application.intelligence;

import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.model.intelligence.activity.ParticipantActivityView;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.util.Map;
import java.util.Objects;

/**
 * Legacy compatibility read adapter for the simulation-owned L2 projection.
 * It no longer evaluates L1 input or owns candidate windows.
 */
@Deprecated
public final class ParticipantActivityRuntime {
    private final GameSessionRuntime runtime;

    public ParticipantActivityRuntime() {
        this.runtime = null;
    }

    public ParticipantActivityRuntime(GameSessionRuntime runtime) {
        this.runtime = Objects.requireNonNull(runtime, "runtime");
    }

    public synchronized ParticipantActivityView read(PublicMarketIntelligenceView market) {
        Objects.requireNonNull(market, "market");
        if (runtime == null) {
            throw new IllegalStateException(
                    "query-side activity evaluation was removed; bind this adapter to GameSessionRuntime");
        }
        ParticipantActivityView result = runtime.readParticipantActivity();
        if (result.sourceTick() != market.sourceTick()) {
            throw new IllegalArgumentException("market projection is not the current simulation tick");
        }
        return result;
    }
}
