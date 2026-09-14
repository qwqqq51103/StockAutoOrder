package StockMainAction.model;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.AgentRuntimeContext;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.agent.GoalProgressEvaluator;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.policy.AgentGoalPolicy;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.Objects;
import java.util.Optional;

/**
 * Family-level temporary Goal bridge for institutional directional intents.
 * Only BUILD_POSITION and REDUCE_POSITION are represented in this phase.
 */
public class InstitutionalGoalPolicyAdapter implements AgentGoalPolicy {
    private final InstitutionalTacticalPolicyAdapter tacticalAdapter;
    private final GoalProgressEvaluator progressEvaluator;

    public InstitutionalGoalPolicyAdapter(InstitutionalTacticalPolicyAdapter tacticalAdapter) {
        this(tacticalAdapter, new GoalProgressEvaluator());
    }

    public InstitutionalGoalPolicyAdapter(
            InstitutionalTacticalPolicyAdapter tacticalAdapter,
            GoalProgressEvaluator progressEvaluator) {
        this.tacticalAdapter = Objects.requireNonNull(tacticalAdapter, "tacticalAdapter");
        this.progressEvaluator = Objects.requireNonNull(progressEvaluator, "progressEvaluator");
    }

    protected final InstitutionalTacticalPolicyAdapter tacticalAdapter() {
        return tacticalAdapter;
    }

    @Override
    public Optional<GoalProposal> propose(AgentRuntimeContext context) {
        // A tactical source must be evaluated once by NamedAgentRuntime before
        // a temporary Goal is created. This overload deliberately cannot infer
        // a Goal from account state alone.
        return Optional.empty();
    }

    @Override
    public Optional<GoalProposal> propose(
            AgentRuntimeContext context, TacticalAssessment tacticalAssessment) {
        Objects.requireNonNull(context, "context");
        if (tacticalAssessment == null || !tacticalAssessment.actionable()) {
            return Optional.empty();
        }
        InstitutionalDecision decision = tacticalAdapter.decisionFor(context.tick());
        if (decision == null || !decision.hasIntent()) return Optional.empty();
        int delta = Math.max(1, Math.min(Integer.MAX_VALUE, decision.quantity()));
        return switch (decision.action()) {
            case BUY -> Optional.of(new GoalProposal(
                    GoalType.BUILD_POSITION, delta, "institutional-temporary-direction"));
            case SELL -> context.accountSnapshot().totalStocks() <= 0
                    ? Optional.empty()
                    : Optional.of(new GoalProposal(
                            GoalType.REDUCE_POSITION,
                            Math.min(delta, context.accountSnapshot().totalStocks()),
                            "institutional-temporary-direction"));
            case HOLD -> Optional.empty();
        };
    }

    @Override
    public GoalProgress evaluateProgress(AgentGoal goal, AccountSnapshot accountSnapshot) {
        return progressEvaluator.evaluate(goal, accountSnapshot);
    }
}
