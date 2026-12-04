package StockMainAction.model.intelligence;

import java.util.Objects;

/**
 * Immutable retained public signal.  Ticks, rather than wall time, define
 * freshness and expiry.
 */
public record MarketSignal(
        MarketSignalType type,
        long observedTick,
        long lastObservedTick,
        long lastChangedTick,
        long expiresTick,
        SignalFreshness freshness,
        MarketSignalBias bias,
        MarketSignalCondition condition,
        SignalStrength strength,
        SignalEvidenceQuality evidenceQuality,
        SignalExplanationKey explanationKey,
        SignalEvidence evidence) {

    public MarketSignal {
        type = Objects.requireNonNull(type, "type");
        freshness = Objects.requireNonNull(freshness, "freshness");
        bias = Objects.requireNonNull(bias, "bias");
        condition = Objects.requireNonNull(condition, "condition");
        strength = Objects.requireNonNull(strength, "strength");
        evidenceQuality = Objects.requireNonNull(evidenceQuality, "evidenceQuality");
        explanationKey = Objects.requireNonNull(explanationKey, "explanationKey");
        evidence = Objects.requireNonNull(evidence, "evidence");
        if (observedTick < 0 || lastObservedTick < observedTick
                || lastChangedTick < observedTick || expiresTick < lastObservedTick) {
            throw new IllegalArgumentException("invalid signal tick lifecycle");
        }
    }

    public static MarketSignal firstSeen(
            PublicMarketSignalEngine.SignalObservation observation,
            long expiryTicks) {
        return new MarketSignal(
                observation.type(),
                observation.observedTick(),
                observation.observedTick(),
                observation.observedTick(),
                observation.observedTick() + expiryTicks,
                SignalFreshness.CURRENT,
                observation.bias(),
                observation.condition(),
                observation.strength(),
                observation.evidenceQuality(),
                observation.explanationKey(),
                observation.evidence());
    }

    public boolean semanticallyEquals(MarketSignal other) {
        return other != null
                && type == other.type
                && bias == other.bias
                && condition == other.condition
                && strength == other.strength
                && evidenceQuality == other.evidenceQuality
                && explanationKey == other.explanationKey;
    }

    public MarketSignal refreshed(long tick, long expiryTicks) {
        if (tick < lastObservedTick) {
            throw new IllegalArgumentException("signal cannot move backwards");
        }
        return new MarketSignal(
                type, observedTick, tick, lastChangedTick, tick + expiryTicks,
                freshnessFor(tick), bias, condition, strength, evidenceQuality,
                explanationKey, evidence);
    }

    public MarketSignal withFreshness(SignalFreshness nextFreshness) {
        return new MarketSignal(
                type, observedTick, lastObservedTick, lastChangedTick, expiresTick,
                Objects.requireNonNull(nextFreshness, "nextFreshness"),
                bias, condition, strength, evidenceQuality, explanationKey, evidence);
    }

    private SignalFreshness freshnessFor(long tick) {
        if (tick > expiresTick) return SignalFreshness.EXPIRED;
        if (tick == expiresTick) return SignalFreshness.AGING;
        return SignalFreshness.CURRENT;
    }
}

