package StockMainAction.model.strategy;

import StockMainAction.model.agent.GoalDirectionCompatibility;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.BotStrategy;
import java.util.Objects;

/**
 * Kevin's migration adapter. It calls the existing BotStrategy exactly once,
 * applies the active Goal direction boundary, then converts the decision to
 * the existing OrderIntent without touching the market engine.
 */
public final class LegacyRetailExecutionStrategy implements ExecutionStrategy {
    private final BotStrategy legacyStrategy;
    private final BotDecisionToOrderIntentAdapter intentAdapter;

    public LegacyRetailExecutionStrategy(BotStrategy legacyStrategy) {
        this(legacyStrategy, new BotDecisionToOrderIntentAdapter());
    }

    public LegacyRetailExecutionStrategy(
            BotStrategy legacyStrategy,
            BotDecisionToOrderIntentAdapter intentAdapter) {
        this.legacyStrategy = Objects.requireNonNull(legacyStrategy, "legacyStrategy");
        this.intentAdapter = Objects.requireNonNull(intentAdapter, "intentAdapter");
    }

    @Override
    public ExecutionProposal propose(ExecutionContext context) {
        Objects.requireNonNull(context, "context");
        BotDecision decision = legacyStrategy.decide(
                context.marketSnapshot(), context.aggressiveOpportunity());
        GoalDirectionCompatibility.Verdict verdict = GoalDirectionCompatibility.evaluate(
                context.goal().goalType(), decision);
        return switch (verdict) {
            case HOLD -> ExecutionProposal.hold(
                    actionOf(decision),
                    decision == null ? "無 legacy decision" : decision.reason());
            case BLOCKED_BY_GOAL -> ExecutionProposal.blocked(actionOf(decision),
                    "Goal direction blocked legacy " + decision.action());
            case ALLOWED -> intentAdapter.adapt(decision, context)
                    .map(intent -> ExecutionProposal.allowed(intent, actionOf(decision), decision.reason()))
                    .orElseGet(() -> ExecutionProposal.hold(actionOf(decision),
                            "legacy decision has no executable quantity"));
            case RISK_OVERRIDE -> intentAdapter.adapt(decision, context)
                    .map(intent -> ExecutionProposal.riskOverride(intent, actionOf(decision),
                            "risk override: " + decision.reason()))
                    .orElseGet(() -> ExecutionProposal.riskOverride(null, actionOf(decision),
                            "risk override has no executable quantity"));
        };
    }

    private static TacticalAction actionOf(BotDecision decision) {
        return decision == null ? TacticalAction.HOLD
                : LegacyBotDecisionTacticalAdapter.toTacticalAction(decision.action());
    }

    public void configure(StockMainAction.model.bot.RetailBotConfig config) {
        legacyStrategy.configure(config);
    }

    public void configureEvent(StockMainAction.model.game.MarketEventDefinition.Effect effect) {
        legacyStrategy.configureEvent(effect);
    }

    public BotStrategy legacyStrategy() {
        return legacyStrategy;
    }
}
