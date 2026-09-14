package StockMainAction.model.agent.policy;

import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.AgentRuntimeContext;
import StockMainAction.model.agent.RiskRecoveryPolicy;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.strategy.LegacyBotDecisionTacticalAdapter;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.Objects;

/** Adapts Kevin's bounded RiskRecoveryPolicy to the generic risk port. */
public final class KevinRiskPolicyAdapter implements AgentRiskPolicy {
    private final RiskRecoveryPolicy delegate;
    private final LegacyBotDecisionTacticalAdapter tacticalAdapter;
    private final KevinTacticalPolicyAdapter tacticalPolicy;

    public KevinRiskPolicyAdapter(RiskRecoveryPolicy delegate) {
        this(delegate, new LegacyBotDecisionTacticalAdapter(), null);
    }

    public KevinRiskPolicyAdapter(
            RiskRecoveryPolicy delegate,
            LegacyBotDecisionTacticalAdapter tacticalAdapter) {
        this(delegate, tacticalAdapter, null);
    }

    public KevinRiskPolicyAdapter(
            RiskRecoveryPolicy delegate,
            KevinTacticalPolicyAdapter tacticalPolicy) {
        this(delegate, new LegacyBotDecisionTacticalAdapter(), tacticalPolicy);
    }

    private KevinRiskPolicyAdapter(
            RiskRecoveryPolicy delegate,
            LegacyBotDecisionTacticalAdapter tacticalAdapter,
            KevinTacticalPolicyAdapter tacticalPolicy) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.tacticalAdapter = Objects.requireNonNull(tacticalAdapter, "tacticalAdapter");
        this.tacticalPolicy = tacticalPolicy;
    }

    @Override
    public RiskAssessment assess(
            AgentRuntimeContext context,
            AgentGoal goal,
            TacticalAssessment tacticalAssessment) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(goal, "goal");
        int pauseAge = goal.state() == StockMainAction.model.agent.GoalState.PAUSED
                ? Math.max(0, context.tick() - goal.updatedTick()) : 0;
        BotDecision legacyDecision = sourceDecision(context.tick(), tacticalAssessment);
        RiskRecoveryPolicy.Evaluation evaluation = delegate.evaluate(
                goal.goalId(), context.marketSnapshot(), legacyDecision, pauseAge);
        BotDecision defensive = delegate.defensiveDecision(
                evaluation, legacyDecision, context.marketSnapshot());
        TacticalAssessment defensiveAssessment = defensive == null
                ? null : tacticalAdapter.assess(defensive, context.tick());
        return new RiskAssessment(
                RiskAssessment.State.valueOf(evaluation.state().name()),
                RiskAssessment.Cause.valueOf(evaluation.cause().name()),
                evaluation.riskActive(), evaluation.defensiveRequired(), evaluation.recoverySafe(),
                evaluation.resolved(), evaluation.fallbackActive(), evaluation.stableTicks(),
                evaluation.pauseAgeTicks(), evaluation.stopDistance(), evaluation.reasonCode(),
                defensiveAssessment);
    }

    @Override
    public void reset(String goalId) {
        delegate.reset(goalId);
    }

    public RiskRecoveryPolicy legacyPolicy() {
        return delegate;
    }

    private BotDecision sourceDecision(int tick, TacticalAssessment assessment) {
        if (tacticalPolicy != null) {
            BotDecision sourceDecision = tacticalPolicy.decisionFor(tick);
            if (sourceDecision != null) return sourceDecision;
        }
        return tacticalAdapter.toLegacyDecision(assessment);
    }
}
