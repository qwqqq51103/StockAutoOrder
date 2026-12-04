package StockMainAction.model.intelligence;

import StockMainAction.model.intelligence.activity.ParticipantActivityBias;
import StockMainAction.model.intelligence.activity.ParticipantActivityType;
import java.util.EnumSet;
import java.util.List;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Detached, anonymous E0-8 input copied from one completed public-intelligence tick.
 * It contains no actor, order, account, transaction, or private cognition identity.
 */
public record CareerNamedActorInferenceEvidenceFrame(
        long generation,
        long sourceTick,
        String symbol,
        SourceStatus status,
        List<Activity> activities,
        boolean risingPriceTrend) {

    public CareerNamedActorInferenceEvidenceFrame {
        if (generation < 1 || sourceTick < 0) {
            throw new IllegalArgumentException("inference frame identity is invalid");
        }
        symbol = symbol == null ? "" : symbol.strip();
        if (symbol.isEmpty()) throw new IllegalArgumentException("symbol is required");
        status = Objects.requireNonNull(status, "status");
        activities = activities == null ? List.of() : List.copyOf(activities);
        EnumSet<ParticipantActivityType> seen = EnumSet.noneOf(ParticipantActivityType.class);
        Set<String> seenReferences = new HashSet<>();
        for (Activity activity : activities) {
            Objects.requireNonNull(activity, "activity");
            if (!seen.add(activity.activityType())) {
                throw new IllegalArgumentException("activity type is duplicated in source frame");
            }
            if (activity.firstObservedTick() > sourceTick) {
                throw new IllegalArgumentException("activity reference is from a future tick");
            }
            if (!seenReferences.add(activity.activityType() + ":" + activity.firstObservedTick())) {
                throw new IllegalArgumentException("activity reference is duplicated in source frame");
            }
        }
        if (status != SourceStatus.CONFIRMED && (!activities.isEmpty() || risingPriceTrend)) {
            throw new IllegalArgumentException("unconfirmed frames cannot contain evidence");
        }
    }

    public static CareerNamedActorInferenceEvidenceFrame unavailable(
            long generation, long sourceTick, String symbol) {
        return new CareerNamedActorInferenceEvidenceFrame(
                generation, sourceTick, symbol, SourceStatus.UNAVAILABLE, List.of(), false);
    }

    public static CareerNamedActorInferenceEvidenceFrame incomplete(
            long generation, long sourceTick, String symbol) {
        return new CareerNamedActorInferenceEvidenceFrame(
                generation, sourceTick, symbol, SourceStatus.INCOMPLETE, List.of(), false);
    }

    public enum SourceStatus {
        CONFIRMED,
        INCOMPLETE,
        UNAVAILABLE
    }

    /** One anonymous L2 activity type from this exact source tick. */
    public record Activity(
            ParticipantActivityType activityType,
            ParticipantActivityBias bias,
            SignalStrength strength,
            SignalEvidenceQuality evidenceQuality,
            long firstObservedTick) {
        public Activity {
            activityType = Objects.requireNonNull(activityType, "activityType");
            bias = Objects.requireNonNull(bias, "bias");
            strength = Objects.requireNonNull(strength, "strength");
            evidenceQuality = Objects.requireNonNull(evidenceQuality, "evidenceQuality");
            if (firstObservedTick < 0) {
                throw new IllegalArgumentException("activity reference tick must not be negative");
            }
        }
    }
}
