package StockMainAction.model.agent.policy;

import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.AgentRuntimeContext;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.Objects;

/**
 * Lao Wang V1 risk boundary.
 *
 * <p>Characterization shows that the existing Retail source already produces
 * its risk-shaped BotDecision. V1 therefore keeps that risk disposition on the
 * legacy compatibility side instead of inventing a Kevin-style pause/recovery
 * lifecycle. The canonical adapter only rejects an invalid market snapshot.</p>
 */
public final class LaoWangRiskPolicyAdapter implements AgentRiskPolicy {
    @Override
    public RiskAssessment assess(
            AgentRuntimeContext context,
            AgentGoal goal,
            TacticalAssessment tacticalAssessment) {
        Objects.requireNonNull(context, "context");
        double price = context.marketSnapshot().price();
        if (!Double.isFinite(price) || price <= 0.0) {
            return new RiskAssessment(
                    RiskAssessment.State.NORMAL,
                    RiskAssessment.Cause.INVALID_MARKET,
                    true,
                    false,
                    false,
                    false,
                    false,
                    0,
                    0,
                    0.0,
                    "INVALID_MARKET",
                    null);
        }
        return normal();
    }

    private static RiskAssessment normal() {
        return new RiskAssessment(
                RiskAssessment.State.NORMAL,
                RiskAssessment.Cause.NONE,
                false,
                false,
                false,
                false,
                false,
                0,
                0,
                0.0,
                "LAO_WANG_LEGACY_RISK_ONLY",
                null);
    }
}
