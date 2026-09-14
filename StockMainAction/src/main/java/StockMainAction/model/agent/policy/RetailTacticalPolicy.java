package StockMainAction.model.agent.policy;

import StockMainAction.model.agent.AgentRuntimeContext;
import StockMainAction.model.agent.RetailRuntimeExtension;
import StockMainAction.model.strategy.TacticalAssessment;

/**
 * Typed extension for tactical producers that require Retail-only input.
 * Institutional producers continue to use {@link AgentTacticalPolicy}
 * directly and never receive this extension.
 */
public interface RetailTacticalPolicy extends AgentTacticalPolicy {
    TacticalAssessment assess(
            AgentRuntimeContext context, RetailRuntimeExtension extension);

    @Override
    default TacticalAssessment assess(AgentRuntimeContext context) {
        return assess(context, RetailRuntimeExtension.none());
    }
}
