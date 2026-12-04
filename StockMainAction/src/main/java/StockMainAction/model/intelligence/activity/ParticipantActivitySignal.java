package StockMainAction.model.intelligence.activity;

import StockMainAction.model.intelligence.SignalEvidenceQuality;
import StockMainAction.model.intelligence.SignalFreshness;
import StockMainAction.model.intelligence.SignalStrength;
import java.util.List;
import java.util.Objects;

/** Immutable anonymous participant-like activity evidence. */
public record ParticipantActivitySignal(
        ParticipantActivityType activityType,
        ParticipantActivityBias bias,
        SignalStrength strength,
        SignalEvidenceQuality evidenceQuality,
        ParticipantAttributionLevel attributionLevel,
        long firstObservedTick,
        long lastObservedTick,
        long expiresTick,
        SignalFreshness freshness,
        List<ParticipantActivityEvidenceRef> evidenceRefs,
        ParticipantActivityExplanationKey explanationKey) {

    public ParticipantActivitySignal {
        activityType = Objects.requireNonNull(activityType, "activityType");
        bias = Objects.requireNonNull(bias, "bias");
        strength = Objects.requireNonNull(strength, "strength");
        evidenceQuality = Objects.requireNonNull(evidenceQuality, "evidenceQuality");
        attributionLevel = Objects.requireNonNull(attributionLevel, "attributionLevel");
        freshness = Objects.requireNonNull(freshness, "freshness");
        evidenceRefs = evidenceRefs == null ? List.of() : List.copyOf(evidenceRefs);
        explanationKey = Objects.requireNonNull(explanationKey, "explanationKey");
        if (firstObservedTick < 0 || lastObservedTick < firstObservedTick
                || expiresTick < lastObservedTick) {
            throw new IllegalArgumentException("invalid activity tick lifecycle");
        }
        if (attributionLevel != ParticipantAttributionLevel.UNKNOWN) {
            throw new IllegalArgumentException("V1 activity attribution must remain UNKNOWN");
        }
    }

    public static ParticipantActivitySignal firstSeen(
            ParticipantActivityEngine.ActivityObservation observation,
            long expiryTicks) {
        return new ParticipantActivitySignal(
                observation.activityType(), observation.bias(), observation.strength(),
                observation.evidenceQuality(), observation.attributionLevel(),
                observation.observedTick(), observation.observedTick(),
                observation.observedTick() + expiryTicks, SignalFreshness.CURRENT,
                observation.evidenceRefs(), observation.explanationKey());
    }

    public boolean semanticallyEquals(ParticipantActivitySignal other) {
        if (other == null || activityType != other.activityType || bias != other.bias
                || strength != other.strength || evidenceQuality != other.evidenceQuality
                || attributionLevel != other.attributionLevel || explanationKey != other.explanationKey
                || evidenceRefs.size() != other.evidenceRefs.size()) {
            return false;
        }
        for (int index = 0; index < evidenceRefs.size(); index++) {
            ParticipantActivityEvidenceRef left = evidenceRefs.get(index);
            ParticipantActivityEvidenceRef right = other.evidenceRefs.get(index);
            if (left.signalType() != right.signalType()
                    || left.signalBias() != right.signalBias()
                    || left.condition() != right.condition()
                    || left.strength() != right.strength()
                    || left.quality() != right.quality()) {
                return false;
            }
        }
        return true;
    }

    public ParticipantActivitySignal refreshed(long tick, long expiryTicks) {
        if (tick < lastObservedTick) {
            throw new IllegalArgumentException("activity cannot move backwards");
        }
        return new ParticipantActivitySignal(
                activityType, bias, strength, evidenceQuality, attributionLevel,
                firstObservedTick, tick, tick + expiryTicks, freshnessFor(tick),
                evidenceRefs, explanationKey);
    }

    public ParticipantActivitySignal withFreshness(SignalFreshness nextFreshness) {
        return new ParticipantActivitySignal(
                activityType, bias, strength, evidenceQuality, attributionLevel,
                firstObservedTick, lastObservedTick, expiresTick,
                Objects.requireNonNull(nextFreshness, "nextFreshness"),
                evidenceRefs, explanationKey);
    }

    private SignalFreshness freshnessFor(long tick) {
        if (tick > expiresTick) return SignalFreshness.EXPIRED;
        if (tick == expiresTick) return SignalFreshness.AGING;
        return SignalFreshness.CURRENT;
    }
}
