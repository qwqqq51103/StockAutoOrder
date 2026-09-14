package StockMainAction.model.agent;

import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.ExecutionStyle;
import StockMainAction.model.strategy.ExecutionUrgency;

/**
 * Runtime-only, immutable trace of one Kevin decision cycle.
 *
 * <p>The trace is validation evidence, not a public UI or persistence model.
 * Null order fields mean that the proposal contained no executable intent.</p>
 */
public record KevinDecisionTrace(
        int tick,
        String goalId,
        GoalType goalType,
        GoalState goalState,
        ExecutionProposal.Disposition disposition,
        BotDecision.Action sourceAction,
        ExecutionUrgency urgency,
        ExecutionStyle style,
        String reasonCode,
        int intentCount,
        OrderSide intentSide,
        OrderType intentType,
        int intentQuantity,
        double intentPrice) {

    public KevinDecisionTrace {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        goalId = goalId == null ? "" : goalId.strip();
        disposition = java.util.Objects.requireNonNull(disposition, "disposition");
        sourceAction = sourceAction == null ? BotDecision.Action.HOLD : sourceAction;
        urgency = java.util.Objects.requireNonNull(urgency, "urgency");
        style = java.util.Objects.requireNonNull(style, "style");
        reasonCode = reasonCode == null ? "" : reasonCode.strip();
        if (intentCount < 0 || intentQuantity < 0) {
            throw new IllegalArgumentException("intent counts must not be negative");
        }
        if (!Double.isFinite(intentPrice)) {
            throw new IllegalArgumentException("intentPrice must be finite");
        }
    }
}
