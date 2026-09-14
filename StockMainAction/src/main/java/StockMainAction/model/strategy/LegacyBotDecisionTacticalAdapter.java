package StockMainAction.model.strategy;

import StockMainAction.model.bot.BotDecision;

/**
 * Compatibility boundary from the mixed legacy BotDecision to the tactical
 * domain model. It has no market, account, order-book, or random dependency.
 */
public final class LegacyBotDecisionTacticalAdapter {
    public TacticalAssessment assess(BotDecision decision, int observedTick) {
        if (decision == null) return TacticalAssessment.neutral(observedTick);
        TacticalBias bias = switch (decision.action()) {
            case BUY -> TacticalBias.BULLISH;
            case SELL -> TacticalBias.BEARISH;
            case HOLD -> TacticalBias.NEUTRAL;
        };
        boolean actionable = decision.action() != BotDecision.Action.HOLD
                && decision.quantityRatio() > 0.0
                && decision.confidence() >= TacticalAssessment.MIN_ACTIONABLE_CONFIDENCE;
        return new TacticalAssessment(
                bias,
                actionable,
                decision.confidence(),
                toTacticalAction(decision.action()),
                decision.reason(),
                decision.orderType(),
                decision.quantityRatio(),
                decision.priceOffsetTicks(),
                observedTick);
    }

    /** Recreates a legacy retail decision only at the Kevin compatibility boundary. */
    public BotDecision toLegacyDecision(TacticalAssessment assessment) {
        if (assessment == null) return BotDecision.hold("tactical assessment is null");
        return new BotDecision(
                toLegacyAction(assessment.sourceAction()),
                assessment.orderType(),
                assessment.quantityRatio(),
                assessment.priceOffsetTicks(),
                assessment.confidence(),
                assessment.sourceReason(),
                BotDecision.RiskDisposition.NORMAL);
    }

    public static TacticalAction toTacticalAction(BotDecision.Action action) {
        if (action == null) return TacticalAction.HOLD;
        return switch (action) {
            case BUY -> TacticalAction.BUY;
            case SELL -> TacticalAction.SELL;
            case HOLD -> TacticalAction.HOLD;
        };
    }

    public static BotDecision.Action toLegacyAction(TacticalAction action) {
        if (action == null) return BotDecision.Action.HOLD;
        return switch (action) {
            case BUY -> BotDecision.Action.BUY;
            case SELL -> BotDecision.Action.SELL;
            case HOLD -> BotDecision.Action.HOLD;
        };
    }
}
