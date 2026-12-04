package StockMainAction.application.research;

import StockMainAction.application.intelligence.PlayerPublicTransitionKind;
import StockMainAction.application.intelligence.PlayerPublicTransitionLayer;
import StockMainAction.model.intelligence.SignalStrength;
import java.util.Objects;

/** Bounded immutable copy of public data, independent of journal retention. */
public record PlayerResearchEvidenceSnapshot(
        long sourceGeneration,
        long sourceSequence,
        String symbol,
        PlayerPublicTransitionLayer layer,
        String publicType,
        PlayerPublicTransitionKind transitionKind,
        long observedTick,
        String direction,
        SignalStrength strength,
        String summary,
        boolean summaryComplete) {
    public PlayerResearchEvidenceSnapshot {
        if (sourceGeneration < 1 || sourceSequence < 1 || observedTick < 0) {
            throw new IllegalArgumentException("invalid research evidence snapshot identity");
        }
        symbol = required(symbol, "symbol");
        layer = Objects.requireNonNull(layer, "layer");
        publicType = required(publicType, "publicType");
        transitionKind = Objects.requireNonNull(transitionKind, "transitionKind");
        direction = required(direction, "direction");
        strength = Objects.requireNonNull(strength, "strength");
        summary = required(summary, "summary");
    }

    private static String required(String value, String name) {
        String result = Objects.requireNonNull(value, name).strip();
        if (result.isEmpty()) throw new IllegalArgumentException(name + " must not be blank");
        return result;
    }
}
