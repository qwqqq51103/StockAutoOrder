package StockMainAction.application.research;

import StockMainAction.application.intelligence.PlayerPublicTransitionKind;
import StockMainAction.application.intelligence.PlayerPublicTransitionLayer;
import StockMainAction.model.intelligence.SignalStrength;
import java.util.Objects;

/** One currently retained, player-visible public source that can be attached. */
public record PlayerResearchEvidenceOption(
        long generation,
        long sequence,
        String symbol,
        PlayerPublicTransitionLayer layer,
        String publicType,
        PlayerPublicTransitionKind transitionKind,
        long observedTick,
        String direction,
        SignalStrength strength,
        String summary,
        boolean summaryComplete) {
    public PlayerResearchEvidenceOption {
        if (generation < 1 || sequence < 1 || observedTick < 0) {
            throw new IllegalArgumentException("invalid public evidence source identity");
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
