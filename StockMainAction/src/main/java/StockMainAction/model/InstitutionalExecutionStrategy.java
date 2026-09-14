package StockMainAction.model;

import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.TacticalAssessment;
import StockMainAction.model.strategy.TacticalAction;
import java.util.Objects;

/** Goal + tactical + institutional-risk composition for one institutional cycle. */
public final class InstitutionalExecutionStrategy {
    private final InstitutionalTacticalPolicyAdapter tacticalAdapter;

    public InstitutionalExecutionStrategy(InstitutionalTacticalPolicyAdapter tacticalAdapter) {
        this.tacticalAdapter = Objects.requireNonNull(tacticalAdapter, "tacticalAdapter");
    }

    public ExecutionProposal propose(
            InstitutionalExecutionContext context,
            TacticalAssessment tactical,
            RiskAssessment risk) {
        Objects.requireNonNull(context, "context");
        if (risk != null && risk.cause() == RiskAssessment.Cause.INVALID_MARKET) {
            return ExecutionProposal.hold(TacticalAction.HOLD,
                    "市場狀態無效，無法執行 institutional candidate", risk.reasonCode());
        }
        if (tactical == null || !tactical.actionable()) {
            return ExecutionProposal.hold(actionOf(tactical),
                    "沒有可執行 institutional tactical proposal", "NO_ACTIONABLE_TACTICAL");
        }
        if (risk != null && risk.defensiveRequired()) {
            return ExecutionProposal.hold(actionOf(tactical),
                    "institutional resource/quote feasibility blocked", risk.reasonCode());
        }

        if (!compatible(context.goal().goalType(), tactical)) {
            return ExecutionProposal.wait(actionOf(tactical),
                    "Goal 仍有效，但 institutional tactical 方向不適合執行",
                    "TACTICAL_OPPOSITE");
        }

        InstitutionalDecision decision = tacticalAdapter.decisionFor(context.tick());
        if (decision == null || !decision.hasIntent()) {
            return ExecutionProposal.hold(actionOf(tactical),
                    "tactical 方向相容但沒有可執行 institutional quantity",
                    "NO_EXECUTABLE_QUANTITY");
        }
        OrderIntent intent = contextOwnerIntent(decision);
        return ExecutionProposal.allowed(intent, actionOf(tactical), decision.reason(),
                "INSTITUTIONAL_GOAL_COMPATIBLE");
    }

    private static OrderIntent contextOwnerIntent(InstitutionalDecision decision) {
        // The context contains only immutable execution primitives. The
        // existing Trader gateway will receive this exact intent afterwards.
        return decision.action() == InstitutionalDecision.Action.BUY
                ? decision.orderType() == StockMainAction.model.core.OrderType.MARKET
                        ? OrderIntent.market(StockMainAction.model.core.OrderSide.BUY,
                                decision.quantity(), decision.reason())
                        : OrderIntent.limit(StockMainAction.model.core.OrderSide.BUY,
                                decision.quantity(), decision.price(), decision.reason())
                : decision.orderType() == StockMainAction.model.core.OrderType.MARKET
                        ? OrderIntent.market(StockMainAction.model.core.OrderSide.SELL,
                                decision.quantity(), decision.reason())
                        : OrderIntent.limit(StockMainAction.model.core.OrderSide.SELL,
                                decision.quantity(), decision.price(), decision.reason());
    }

    private static boolean compatible(GoalType goalType, TacticalAssessment tactical) {
        return (goalType == GoalType.BUILD_POSITION && tactical.bullish())
                || (goalType == GoalType.REDUCE_POSITION && tactical.bearish());
    }

    private static TacticalAction actionOf(TacticalAssessment tactical) {
        if (tactical == null) return TacticalAction.HOLD;
        return tactical.sourceAction();
    }
}
