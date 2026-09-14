package StockMainAction.model.strategy;

import StockMainAction.model.core.OrderType;
import java.util.Objects;

/**
 * Read-only normalization of one family tactical decision.
 *
 * <p>This is deliberately not a Goal, order command, account snapshot, or
 * risk state. It describes what the tactical producer observed for one tick
 * so a Goal-aware strategy can decide whether execution should happen.</p>
 */
public record TacticalAssessment(
        TacticalBias bias,
        boolean actionable,
        double confidence,
        TacticalAction sourceAction,
        String sourceReason,
        OrderType orderType,
        double quantityRatio,
        int priceOffsetTicks,
        int observedTick) {

    public static final double MIN_ACTIONABLE_CONFIDENCE = 0.20;

    /** Compact constructor for assessments without execution hints. */
    public TacticalAssessment(
            TacticalBias bias,
            boolean actionable,
            double confidence,
            TacticalAction sourceAction,
            String sourceReason,
            int observedTick) {
        this(bias, actionable, confidence, sourceAction, sourceReason,
                OrderType.LIMIT, 0.0, 0, observedTick);
    }

    public TacticalAssessment {
        bias = Objects.requireNonNull(bias, "bias");
        sourceAction = sourceAction == null ? TacticalAction.HOLD : sourceAction;
        orderType = orderType == null ? OrderType.LIMIT : orderType;
        quantityRatio = finiteClamp(quantityRatio, 0.0, 0.25);
        priceOffsetTicks = Math.max(-5, Math.min(5, priceOffsetTicks));
        confidence = finiteClamp(confidence, 0.0, 1.0);
        sourceReason = sourceReason == null ? "" : sourceReason.strip();
        if (sourceReason.length() > 240) sourceReason = sourceReason.substring(0, 240);
        if (observedTick < 0) throw new IllegalArgumentException("observedTick must not be negative");
        actionable = actionable
                && sourceAction != TacticalAction.HOLD
                && confidence >= MIN_ACTIONABLE_CONFIDENCE;
    }

    public static TacticalAssessment neutral(int observedTick) {
        return new TacticalAssessment(TacticalBias.NEUTRAL, false, 0.0,
                TacticalAction.HOLD, "tactical decision is null", OrderType.LIMIT,
                0.0, 0, observedTick);
    }

    public boolean bullish() {
        return bias == TacticalBias.BULLISH;
    }

    public boolean bearish() {
        return bias == TacticalBias.BEARISH;
    }

    private static double finiteClamp(double value, double min, double max) {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : min;
    }
}
