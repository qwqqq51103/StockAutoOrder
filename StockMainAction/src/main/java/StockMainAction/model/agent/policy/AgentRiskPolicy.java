package StockMainAction.model.agent.policy;

import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.AgentRuntimeContext;
import StockMainAction.model.strategy.TacticalAssessment;

/** Risk assessment boundary. It cannot submit an OrderIntent or mutate truth. */
public interface AgentRiskPolicy {
    RiskAssessment assess(
            AgentRuntimeContext context,
            AgentGoal goal,
            TacticalAssessment tacticalAssessment);

    default void reset(String goalId) { }
}
