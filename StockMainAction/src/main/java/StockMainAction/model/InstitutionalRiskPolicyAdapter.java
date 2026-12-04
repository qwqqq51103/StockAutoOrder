package StockMainAction.model;

import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.AgentRuntimeContext;
import StockMainAction.model.agent.policy.AgentRiskPolicy;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.Objects;

/** Family-level resource and quote feasibility adapter for institutional actors. */
public class InstitutionalRiskPolicyAdapter implements AgentRiskPolicy {
    private final InstitutionalTacticalPolicyAdapter tacticalAdapter;

    public InstitutionalRiskPolicyAdapter(InstitutionalTacticalPolicyAdapter tacticalAdapter) {
        this.tacticalAdapter = Objects.requireNonNull(tacticalAdapter, "tacticalAdapter");
    }

    protected final InstitutionalTacticalPolicyAdapter tacticalAdapter() {
        return tacticalAdapter;
    }

    @Override
    public RiskAssessment assess(
            AgentRuntimeContext context,
            AgentGoal goal,
            TacticalAssessment tacticalAssessment) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(goal, "goal");
        return assessDecision(context, tacticalAdapter.decisionFor(context.tick()));
    }

    /**
     * Read-only risk projection for an already evaluated institutional
     * decision.  This is used by the Black Shark shadow path so it can reuse
     * the existing InstitutionalRiskPolicyAdapter without evaluating the
     * tactical source a second time or manufacturing an AgentGoal.
     */
    public RiskAssessment assess(
            AgentRuntimeContext context,
            TacticalAssessment tacticalAssessment,
            InstitutionalDecision decision) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(tacticalAssessment, "tacticalAssessment");
        return assessDecision(context, decision);
    }

    private RiskAssessment assessDecision(
            AgentRuntimeContext context, InstitutionalDecision decision) {
        double price = context.marketSnapshot().price();
        if (!Double.isFinite(price) || price <= 0.0) {
            return assessment(RiskAssessment.Cause.INVALID_MARKET, true,
                    "INVALID_MARKET", 0.0);
        }
        if (decision == null || !decision.hasIntent()) return normal();

        if (decision.action() == InstitutionalDecision.Action.SELL
                && context.accountSnapshot().availableStocks() < decision.quantity()) {
            return assessment(RiskAssessment.Cause.POSITION_EXPOSURE, true,
                    "INSUFFICIENT_AVAILABLE_STOCKS", 0.0);
        }
        if (decision.action() == InstitutionalDecision.Action.BUY) {
            double executionPrice = decision.orderType()
                    == StockMainAction.model.core.OrderType.MARKET
                    ? price : decision.price();
            double required = Math.max(0.0, executionPrice * decision.quantity());
            double available = context.accountSnapshot().availableCashCents() / 100.0;
            if (!Double.isFinite(executionPrice) || executionPrice <= 0.0) {
                return assessment(RiskAssessment.Cause.INVALID_MARKET, true,
                        "INVALID_ORDER_PRICE", 0.0);
            }
            if (available + 1e-9 < required) {
                return assessment(RiskAssessment.Cause.POSITION_EXPOSURE, true,
                        "INSUFFICIENT_AVAILABLE_FUNDS", 0.0);
            }
        }
        return normal();
    }

    private static RiskAssessment normal() {
        return new RiskAssessment(RiskAssessment.State.NORMAL, RiskAssessment.Cause.NONE,
                false, false, false, false, false, 0, 0, 0.0,
                "INSTITUTIONAL_RESOURCE_OK", null);
    }

    private static RiskAssessment assessment(
            RiskAssessment.Cause cause, boolean defensiveRequired,
            String reasonCode, double stopDistance) {
        return new RiskAssessment(RiskAssessment.State.DEFENSIVE, cause,
                true, defensiveRequired, false, false, false, 0, 0,
                stopDistance, reasonCode, null);
    }
}
