package StockMainAction.model.strategy;

import StockMainAction.model.agent.policy.RiskAssessment;
import java.util.List;

/** Goal-aware execution policy contract; a strategy may produce zero-to-many intents. */
public interface ExecutionStrategy {
    /** Rich result used by the migration path without executing the order. */
    ExecutionProposal propose(ExecutionContext context);

    /**
     * Canonical goal-aware seam. Legacy strategies keep the original
     * single-context entry point; goal-aware strategies may consume the
     * already-normalized tactical and risk assessments without re-evaluating
     * their stateful source.
     */
    default ExecutionProposal propose(
            ExecutionContext context,
            TacticalAssessment tacticalAssessment,
            RiskAssessment riskAssessment) {
        return propose(context);
    }

    /** Compatibility list contract for callers that only need canonical intents. */
    default List<OrderIntent> decide(ExecutionContext context) {
        return propose(context).intents();
    }
}
