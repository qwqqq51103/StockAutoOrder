package StockMainAction.model.agent.policy;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.AgentRuntimeContext;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.agent.GoalProgressEvaluator;
import StockMainAction.model.agent.GoalTerminationReason;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.bot.BotPersonality;
import StockMainAction.model.bot.BotRiskManager;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.Objects;
import java.util.Optional;

/**
 * Lao Wang's V1 target-exposure Goal bridge.
 *
 * <p>The legacy contrarian source still owns tactical direction. This adapter
 * only derives a bounded BUILD/REDUCE outcome from settled account exposure;
 * it never calls the source and never infers a Goal after a tactical result.</p>
 */
public final class LaoWangGoalPolicyAdapter implements AgentGoalPolicy {
    private static final BotPersonality PERSONALITY = BotPersonality.CONTRARIAN;

    private final GoalProgressEvaluator progressEvaluator;
    private final LaoWangGoalLifecyclePolicy lifecyclePolicy;

    public LaoWangGoalPolicyAdapter() {
        this(new GoalProgressEvaluator(), new LaoWangGoalLifecyclePolicy());
    }

    public LaoWangGoalPolicyAdapter(GoalProgressEvaluator progressEvaluator) {
        this(progressEvaluator, new LaoWangGoalLifecyclePolicy());
    }

    public LaoWangGoalPolicyAdapter(
            GoalProgressEvaluator progressEvaluator,
            LaoWangGoalLifecyclePolicy lifecyclePolicy) {
        this.progressEvaluator = Objects.requireNonNull(progressEvaluator, "progressEvaluator");
        this.lifecyclePolicy = Objects.requireNonNull(lifecyclePolicy, "lifecyclePolicy");
    }

    @Override
    public Optional<GoalProposal> propose(AgentRuntimeContext context) {
        Objects.requireNonNull(context, "context");
        MarketSnapshot snapshot = context.marketSnapshot();
        AccountSnapshot account = context.accountSnapshot();
        double price = snapshot.price();
        if (!Double.isFinite(price) || price <= 0.0) return Optional.empty();

        double equity = account.totalCashCents() / 100.0
                + account.totalStocks() * price;
        if (!Double.isFinite(equity) || equity <= 0.0) return Optional.empty();

        double targetRatio = BotRiskManager.legacyTargetPositionRatio(PERSONALITY);
        long targetShares = boundedTargetShares(equity * targetRatio / price);
        long currentShares = account.totalStocks();
        long delta = targetShares - currentShares;
        if (delta == 0L) return Optional.empty();

        GoalProposal proposal = delta > 0
                ? new GoalProposal(
                        GoalType.BUILD_POSITION, boundedDelta(delta),
                        "lao-wang-target-exposure")
                : new GoalProposal(
                        GoalType.REDUCE_POSITION, boundedDelta(-delta),
                        "lao-wang-target-exposure");
        return Optional.of(proposal);
    }

    @Override
    public GoalProgress evaluateProgress(AgentGoal goal, AccountSnapshot accountSnapshot) {
        return progressEvaluator.evaluate(goal, accountSnapshot);
    }

    @Override
    public ContinuationDecision evaluateContinuation(
            AgentRuntimeContext context,
            AgentGoal goal,
            GoalProgress progress,
            TacticalAssessment tacticalAssessment,
            RiskAssessment riskAssessment,
            ExecutionProposal proposal,
            boolean executionAllowed) {
        Objects.requireNonNull(context, "context");
        LaoWangGoalLifecyclePolicy.Evaluation evaluation = lifecyclePolicy.evaluate(
                goal, progress, tacticalAssessment, riskAssessment, proposal,
                executionAllowed, context.tick());
        return switch (evaluation.outcome()) {
            case CONTINUE, TARGET_REACHED -> ContinuationDecision.continueDecision();
            case THESIS_INVALIDATED -> ContinuationDecision.invalidate(
                    GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE,
                    "Lao Wang Goal thesis 已被持續相反 tactical evidence 失效化",
                    "THESIS_INVALIDATED_OPPOSITE_EVIDENCE");
            case EXPIRED -> ContinuationDecision.expire(
                    GoalTerminationReason.GOAL_EXPIRED,
                    "Lao Wang Goal 已達 active-age safety backstop",
                    "GOAL_EXPIRED");
        };
    }

    @Override
    public boolean requiresContinuationEvaluationWhenExecutionBlocked() {
        return true;
    }

    @Override
    public boolean allowsGoalProposal(GoalProposal proposal, AgentRuntimeContext context) {
        Objects.requireNonNull(proposal, "proposal");
        Objects.requireNonNull(context, "context");
        return lifecyclePolicy.allowsGoalProposal(proposal.goalType(), context.tick());
    }

    public BotPersonality personality() {
        return PERSONALITY;
    }

    public LaoWangGoalLifecyclePolicy lifecyclePolicy() {
        return lifecyclePolicy;
    }

    private static long boundedTargetShares(double raw) {
        if (!Double.isFinite(raw) || raw <= 0.0) return 0L;
        return Math.min(Integer.MAX_VALUE, (long) Math.floor(raw));
    }

    private static int boundedDelta(long raw) {
        if (raw <= 0L) throw new IllegalArgumentException("goal delta must be positive");
        return (int) Math.min(Integer.MAX_VALUE, raw);
    }
}
