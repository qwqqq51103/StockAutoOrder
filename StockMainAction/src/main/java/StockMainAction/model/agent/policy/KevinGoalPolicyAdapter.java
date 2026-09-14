package StockMainAction.model.agent.policy;

import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.AgentRuntimeContext;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.agent.GoalProgressEvaluator;
import StockMainAction.model.agent.LegacyKevinGoalPolicy;
import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.bot.BotPersonality;
import java.util.Objects;
import java.util.Optional;

/** Kevin adapter around the frozen legacy target-exposure goal policy. */
public final class KevinGoalPolicyAdapter implements AgentGoalPolicy {
    private final LegacyKevinGoalPolicy delegate;
    private final GoalProgressEvaluator progressEvaluator;
    private final BotPersonality personality;

    public KevinGoalPolicyAdapter(
            LegacyKevinGoalPolicy delegate,
            GoalProgressEvaluator progressEvaluator) {
        this(delegate, progressEvaluator, BotPersonality.BREAKOUT_SCOUT);
    }

    public KevinGoalPolicyAdapter(
            LegacyKevinGoalPolicy delegate,
            GoalProgressEvaluator progressEvaluator,
            BotPersonality personality) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.progressEvaluator = Objects.requireNonNull(progressEvaluator, "progressEvaluator");
        this.personality = personality == null
                ? BotPersonality.BREAKOUT_SCOUT : personality;
    }

    @Override
    public Optional<GoalProposal> propose(AgentRuntimeContext context) {
        return delegate.propose(
                        context.marketSnapshot(), context.accountSnapshot(), personality)
                .map(value -> new GoalProposal(
                        value.goalType(), value.targetDeltaShares(), value.reasonCategory()));
    }

    @Override
    public GoalProgress evaluateProgress(AgentGoal goal, AccountSnapshot accountSnapshot) {
        return progressEvaluator.evaluate(goal, accountSnapshot);
    }

    @Override
    public boolean riskPauseResolved(AgentRuntimeContext context) {
        return delegate.riskPauseResolved(context.marketSnapshot());
    }
}
