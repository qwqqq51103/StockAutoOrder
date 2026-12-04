package StockMainAction.model.intelligence;

import StockMainAction.model.intelligence.activity.ParticipantActivityBias;
import StockMainAction.model.intelligence.activity.ParticipantActivityType;

/** Adopted Balanced E0-8 tuning and the explicit public activity mapping. */
public final class CareerNamedActorInferencePolicy {
    public static final int WINDOW_TICKS = 120;
    public static final int LIN_SCORE_THRESHOLD = 6;
    public static final int LIN_MIN_DISTINCT_TICKS = 3;
    public static final int LIN_MIN_ACTIVITY_TYPES = 2;
    public static final int MEDIUM_SCORE_BAND = 9;
    public static final int STRONG_SCORE_BAND = 13;
    public static final int NO_SUPPORT_DECAY_DELAY_TICKS = 60;
    public static final int SCORE_DECAY_INTERVAL_TICKS = 30;
    public static final int KEVIN_SCORE_THRESHOLD = 5;
    public static final int KEVIN_RISING_PRICE_WINDOW_TICKS = 24;
    public static final int KEVIN_MIN_DISTINCT_TICKS = 2;

    private CareerNamedActorInferencePolicy() { }

    /**
     * Positive evidence is buy-side absorption or balanced liquidity provision.
     * Direct sell-side absorption and concentrated selling rebut that pattern.
     * Other activity types do not affect this hypothesis.
     */
    public static int signedWeight(CareerNamedActorInferenceEvidenceFrame.Activity activity) {
        if (activity.evidenceQuality() == SignalEvidenceQuality.LOW) return 0;
        int strength = switch (activity.strength()) {
            case WEAK -> 1;
            case MODERATE -> 2;
            case STRONG -> 3;
        };
        ParticipantActivityType type = activity.activityType();
        ParticipantActivityBias bias = activity.bias();
        if (type == ParticipantActivityType.ABSORPTION_ACTIVITY) {
            if (bias == ParticipantActivityBias.BUY_SIDE) return strength;
            if (bias == ParticipantActivityBias.SELL_SIDE) return -strength;
        }
        if (type == ParticipantActivityType.LIQUIDITY_PROVISION_ACTIVITY
                && bias == ParticipantActivityBias.TWO_SIDED) {
            return strength;
        }
        if (type == ParticipantActivityType.CONCENTRATED_SELLING_ACTIVITY
                && bias == ParticipantActivityBias.SELL_SIDE) {
            return -strength;
        }
        return 0;
    }
}
