package StockMainAction.application.intelligence;

import StockMainAction.model.intelligence.SignalStrength;
import java.util.List;
import java.util.Objects;

/**
 * Immutable, player-public transition data.  It deliberately contains only
 * scalar/enumerated public evidence and never a live engine object.
 */
public record PlayerPublicTransitionRecord(
        long generation,
        long sequence,
        PlayerPublicTransitionLayer layer,
        String publicType,
        PlayerPublicTransitionKind transitionKind,
        long observedTick,
        long startTick,
        Long endTick,
        PlayerPublicDirection direction,
        SignalStrength strength,
        PlayerPublicAttribution attribution,
        List<PlayerPublicEvidence> evidence) {

    public PlayerPublicTransitionRecord {
        if (generation < 1 || sequence < 1 || observedTick < 0 || startTick < 0) {
            throw new IllegalArgumentException("invalid public transition identity/lifecycle");
        }
        if (endTick != null && endTick < startTick) {
            throw new IllegalArgumentException("transition end tick precedes start tick");
        }
        layer = Objects.requireNonNull(layer, "layer");
        publicType = Objects.requireNonNull(publicType, "publicType").strip();
        if (publicType.isEmpty()) throw new IllegalArgumentException("publicType must not be blank");
        transitionKind = Objects.requireNonNull(transitionKind, "transitionKind");
        direction = Objects.requireNonNull(direction, "direction");
        strength = Objects.requireNonNull(strength, "strength");
        attribution = Objects.requireNonNull(attribution, "attribution");
        evidence = evidence == null ? List.of() : List.copyOf(evidence);
        if (evidence.size() > 16) {
            throw new IllegalArgumentException("public evidence is not bounded");
        }
        for (PlayerPublicEvidence item : evidence) Objects.requireNonNull(item, "evidence");
    }

    /** One bounded, deterministic public evidence item. */
    public record PlayerPublicEvidence(String key, String data) {
        public PlayerPublicEvidence {
            key = Objects.requireNonNull(key, "key").strip();
            data = Objects.requireNonNull(data, "data").strip();
            if (key.isEmpty()) throw new IllegalArgumentException("evidence key must not be blank");
            if (data.isEmpty()) throw new IllegalArgumentException("evidence data must not be blank");
        }
    }
}
