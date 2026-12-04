package StockMainAction.model.intelligence;

import java.util.List;
import java.util.Objects;

/** Detached, player-safe read projection of bounded public market intelligence. */
public record PublicMarketIntelligenceView(
        long sourceTick,
        String symbol,
        List<MarketSignal> currentSignals,
        List<MarketSignal> recentTransitions,
        List<MarketSignalType> insufficientDataSignals,
        List<MarketSignalType> deferredSignals,
        int historySize) {

    public PublicMarketIntelligenceView {
        if (sourceTick < 0) throw new IllegalArgumentException("sourceTick must not be negative");
        symbol = symbol == null ? "" : symbol.strip();
        currentSignals = currentSignals == null ? List.of() : List.copyOf(currentSignals);
        recentTransitions = recentTransitions == null ? List.of() : List.copyOf(recentTransitions);
        insufficientDataSignals = insufficientDataSignals == null
                ? List.of() : List.copyOf(insufficientDataSignals);
        deferredSignals = deferredSignals == null ? List.of() : List.copyOf(deferredSignals);
        if (historySize < 0) throw new IllegalArgumentException("historySize must not be negative");
        for (MarketSignal signal : currentSignals) Objects.requireNonNull(signal, "current signal");
        for (MarketSignal signal : recentTransitions) Objects.requireNonNull(signal, "transition");
        for (MarketSignalType type : insufficientDataSignals) Objects.requireNonNull(type, "insufficient type");
        for (MarketSignalType type : deferredSignals) Objects.requireNonNull(type, "deferred type");
    }
}

