package StockMainAction.model.strategy;

import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.RiskRecoveryPolicy;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.BotStrategy;
import StockMainAction.model.bot.RetailBotConfig;
import StockMainAction.model.game.MarketEventDefinition;
import java.util.Objects;
import java.util.Optional;

/**
 * Phase2B.2 Goal × TacticalAssessment × Risk composition layer.
 *
 * <p>The legacy strategy remains the tactical producer. This class owns the
 * normal Goal compatibility decision, formal WAIT semantics, execution style
 * application, and bounded defensive proposal path. It never mutates the
 * account, market, or OrderBook.</p>
 */
public final class GoalAwareRetailExecutionStrategy implements ExecutionStrategy {
    private final BotStrategy legacyStrategy;
    private final BotDecisionToOrderIntentAdapter intentAdapter;
    private final LegacyBotDecisionTacticalAdapter tacticalAdapter;
    private final RiskRecoveryPolicy riskRecoveryPolicy;
    private final boolean preserveLegacyExecutionSemantics;
    private final StockMainAction.model.bot.SmartOrderPlanner orderPlanner =
            new StockMainAction.model.bot.SmartOrderPlanner();

    public GoalAwareRetailExecutionStrategy(BotStrategy legacyStrategy) {
        this(legacyStrategy, new BotDecisionToOrderIntentAdapter(),
                new LegacyBotDecisionTacticalAdapter(), new RiskRecoveryPolicy());
    }

    public GoalAwareRetailExecutionStrategy(
            BotStrategy legacyStrategy,
            BotDecisionToOrderIntentAdapter intentAdapter,
            LegacyBotDecisionTacticalAdapter tacticalAdapter,
            RiskRecoveryPolicy riskRecoveryPolicy) {
        this(legacyStrategy, intentAdapter, tacticalAdapter, riskRecoveryPolicy, false);
    }

    /**
     * Builds a canonical-only strategy for a Retail actor whose legacy source
     * already owns SmartOrderPlanner's order-type/price semantics.  The
     * compatibility entry point is intentionally unavailable on this instance
     * so an actor cannot accidentally acquire Kevin's RiskRecoveryPolicy.
     */
    public static GoalAwareRetailExecutionStrategy forLegacyRetailSource(
            BotStrategy legacyStrategy) {
        return new GoalAwareRetailExecutionStrategy(
                legacyStrategy,
                new BotDecisionToOrderIntentAdapter(),
                new LegacyBotDecisionTacticalAdapter(),
                null,
                true);
    }

    private GoalAwareRetailExecutionStrategy(
            BotStrategy legacyStrategy,
            BotDecisionToOrderIntentAdapter intentAdapter,
            LegacyBotDecisionTacticalAdapter tacticalAdapter,
            RiskRecoveryPolicy riskRecoveryPolicy,
            boolean preserveLegacyExecutionSemantics) {
        this.legacyStrategy = Objects.requireNonNull(legacyStrategy, "legacyStrategy");
        this.intentAdapter = Objects.requireNonNull(intentAdapter, "intentAdapter");
        this.tacticalAdapter = Objects.requireNonNull(tacticalAdapter, "tacticalAdapter");
        if (!preserveLegacyExecutionSemantics && riskRecoveryPolicy == null) {
            throw new NullPointerException("riskRecoveryPolicy");
        }
        this.riskRecoveryPolicy = riskRecoveryPolicy;
        this.preserveLegacyExecutionSemantics = preserveLegacyExecutionSemantics;
    }

    @Override
    public ExecutionProposal propose(ExecutionContext context) {
        Objects.requireNonNull(context, "context");
        if (riskRecoveryPolicy == null) {
            throw new IllegalStateException(
                    "legacy compatibility proposal is not configured for this canonical-only strategy");
        }
        BotDecision legacyDecision = legacyStrategy.decide(
                context.marketSnapshot(), context.aggressiveOpportunity());
        TacticalAssessment tactical = tacticalAdapter.assess(legacyDecision, context.tick());
        int pauseAge = context.goal().state()
                == StockMainAction.model.agent.GoalState.PAUSED
                ? Math.max(0, context.tick() - context.goal().updatedTick()) : 0;
        RiskRecoveryPolicy.Evaluation risk = riskRecoveryPolicy.evaluate(
                context.goal().goalId(), context.marketSnapshot(), legacyDecision, pauseAge);

        if (context.goal().state() == StockMainAction.model.agent.GoalState.PAUSED) {
            return finish(context, legacyDecision, tactical, risk,
                    proposeWhilePaused(context, legacyDecision, risk));
        }
        if (risk.cause() == RiskRecoveryPolicy.Cause.INVALID_MARKET) {
            return finish(context, legacyDecision, tactical, risk,
                    ExecutionProposal.hold(actionOf(legacyDecision),
                            "市場快照或資產狀態無效，無法執行",
                            ExecutionUrgency.DEFERRED, ExecutionStyle.NORMAL, "INVALID_MARKET"));
        }
        if (risk.defensiveRequired()) {
            return finish(context, legacyDecision, tactical, risk,
                    defensiveProposal(context, legacyDecision, risk));
        }
        if (!tactical.actionable()) {
            return finish(context, legacyDecision, tactical, risk,
                    ExecutionProposal.hold(
                            actionOf(legacyDecision), "沒有可執行 tactical proposal",
                            ExecutionUrgency.DEFERRED, ExecutionStyle.NORMAL, "NO_ACTIONABLE_TACTICAL"));
        }
        if (!isCompatible(context.goal().goalType(), tactical.bias())) {
            return finish(context, legacyDecision, tactical, risk,
                    ExecutionProposal.wait(
                            tactical.sourceAction(),
                            "Goal 仍有效，但本 tick tactical 方向不適合執行",
                            ExecutionUrgency.DEFERRED, ExecutionStyle.PASSIVE,
                            "TACTICAL_OPPOSITE"));
        }

        ExecutionUrgency urgency = orderPlanner.classifyUrgency(
                legacyDecision, context.marketSnapshot(), context.goalProgress(),
                context.aggressiveOpportunity());
        ExecutionStyle style = orderPlanner.classifyStyle(
                legacyDecision, context.marketSnapshot(), urgency,
                context.aggressiveOpportunity());
        BotDecision effectiveDecision = applyExecutionSemantics(
                legacyDecision, context, style, urgency);
        Optional<OrderIntent> intent = intentAdapter.adapt(effectiveDecision, context);
        if (intent.isEmpty()) {
            return finish(context, legacyDecision, tactical, risk,
                    ExecutionProposal.hold(
                            tactical.sourceAction(), "tactical 方向相容但沒有可執行數量",
                            urgency, style, "NO_EXECUTABLE_QUANTITY"));
        }
        return finish(context, legacyDecision, tactical, risk,
                ExecutionProposal.allowed(intent.get(), tactical.sourceAction(),
                        effectiveDecision.reason(), urgency, style, "GOAL_COMPATIBLE"));
    }

    /**
     * Goal-aware runtime entry point. The stateful legacy source has already
     * been evaluated by AgentTacticalPolicy; this method therefore consumes
     * the canonical assessment and never calls the source a second time.
     */
    @Override
    public ExecutionProposal propose(
            ExecutionContext context,
            TacticalAssessment tactical,
            RiskAssessment risk) {
        Objects.requireNonNull(context, "context");
        TacticalAssessment assessment = tactical == null
                ? tacticalAdapter.assess(null, context.tick()) : tactical;
        BotDecision sourceDecision = tacticalAdapter.toLegacyDecision(assessment);
        RiskAssessment riskValue = risk == null ? normalRisk() : risk;

        if (context.goal().state() == StockMainAction.model.agent.GoalState.PAUSED) {
            return finishCanonical(context, sourceDecision, assessment, riskValue,
                    proposeWhilePaused(context, sourceDecision, riskValue));
        }
        if (riskValue.cause() == RiskAssessment.Cause.INVALID_MARKET) {
            return finishCanonical(context, sourceDecision, assessment, riskValue,
                    ExecutionProposal.hold(actionOf(sourceDecision),
                            "市場快照或資產狀態無效，無法執行",
                            ExecutionUrgency.DEFERRED, ExecutionStyle.NORMAL, "INVALID_MARKET"));
        }
        if (riskValue.defensiveRequired()) {
            return finishCanonical(context, sourceDecision, assessment, riskValue,
                    defensiveProposal(context, sourceDecision, riskValue));
        }
        if (!assessment.actionable()) {
            return finishCanonical(context, sourceDecision, assessment, riskValue,
                    ExecutionProposal.hold(actionOf(sourceDecision),
                            "沒有可執行 tactical proposal",
                            ExecutionUrgency.DEFERRED, ExecutionStyle.NORMAL,
                            "NO_ACTIONABLE_TACTICAL"));
        }
        if (!isCompatible(context.goal().goalType(), assessment.bias())) {
            return finishCanonical(context, sourceDecision, assessment, riskValue,
                    ExecutionProposal.wait(assessment.sourceAction(),
                            "Goal 仍有效，但本 tick tactical 方向不適合執行",
                            ExecutionUrgency.DEFERRED, ExecutionStyle.PASSIVE,
                            "TACTICAL_OPPOSITE"));
        }

        ExecutionUrgency urgency;
        ExecutionStyle style;
        BotDecision effectiveDecision;
        if (preserveLegacyExecutionSemantics) {
            // SmartOrderPlanner has already selected the source decision's
            // market/limit/FOK type and price offset. Reclassifying here would
            // apply a second, Kevin-shaped execution policy.
            urgency = ExecutionUrgency.NORMAL;
            style = ExecutionStyle.NORMAL;
            effectiveDecision = sourceDecision;
        } else {
            urgency = orderPlanner.classifyUrgency(
                    sourceDecision, context.marketSnapshot(), context.goalProgress(),
                    context.aggressiveOpportunity());
            style = orderPlanner.classifyStyle(
                    sourceDecision, context.marketSnapshot(), urgency,
                    context.aggressiveOpportunity());
            effectiveDecision = applyExecutionSemantics(
                    sourceDecision, context, style, urgency);
        }
        Optional<OrderIntent> intent = intentAdapter.adapt(effectiveDecision, context);
        if (intent.isEmpty()) {
            return finishCanonical(context, sourceDecision, assessment, riskValue,
                    ExecutionProposal.hold(assessment.sourceAction(),
                            "tactical 方向相容但沒有可執行數量",
                            urgency, style, "NO_EXECUTABLE_QUANTITY"));
        }
        return finishCanonical(context, sourceDecision, assessment, riskValue,
                ExecutionProposal.allowed(intent.get(), assessment.sourceAction(),
                        effectiveDecision.reason(), urgency, style, "GOAL_COMPATIBLE"));
    }

    public void configure(RetailBotConfig config) {
        legacyStrategy.configure(config);
    }

    public void configureEvent(MarketEventDefinition.Effect effect) {
        legacyStrategy.configureEvent(effect);
    }

    public BotStrategy legacyStrategy() {
        return legacyStrategy;
    }

    public RiskRecoveryPolicy riskRecoveryPolicy() {
        return riskRecoveryPolicy;
    }

    private ExecutionProposal finish(
            ExecutionContext context,
            BotDecision sourceDecision,
            TacticalAssessment tactical,
            RiskRecoveryPolicy.Evaluation risk,
            ExecutionProposal proposal) {
        return proposal;
    }

    private ExecutionProposal finishCanonical(
            ExecutionContext context,
            BotDecision sourceDecision,
            TacticalAssessment tactical,
            RiskAssessment risk,
            ExecutionProposal proposal) {
        return proposal;
    }

    private ExecutionProposal proposeWhilePaused(
            ExecutionContext context,
            BotDecision legacyDecision,
            RiskRecoveryPolicy.Evaluation risk) {
        BotDecision defensive = risk.resolved() ? null
                : riskRecoveryPolicy.defensiveDecision(
                        risk, legacyDecision, context.marketSnapshot());
        if (defensive != null) {
            Optional<OrderIntent> intent = intentAdapter.adapt(defensive, context);
            if (intent.isPresent()) {
                return ExecutionProposal.riskOverride(intent.get(),
                        LegacyBotDecisionTacticalAdapter.toTacticalAction(defensive.action()),
                        defensive.reason(), ExecutionUrgency.EMERGENCY,
                        ExecutionStyle.DEFENSIVE, risk.reasonCode());
            }
        }
        String reason = risk.fallbackActive()
                ? "Goal PAUSED，max-pause fallback 維持 defensive maintenance"
                : "Goal PAUSED，等待 bounded risk recovery";
        String reasonCode = risk.fallbackActive()
                ? "RISK_PAUSE_FALLBACK" : "RISK_PAUSE_RECOVERING";
        return ExecutionProposal.riskOverride(null, actionOf(legacyDecision), reason,
                risk.fallbackActive() ? ExecutionUrgency.EMERGENCY : ExecutionUrgency.NORMAL,
                ExecutionStyle.DEFENSIVE, reasonCode);
    }

    private ExecutionProposal proposeWhilePaused(
            ExecutionContext context,
            BotDecision legacyDecision,
            RiskAssessment risk) {
        TacticalAssessment defensive = risk.defensiveAssessment();
        if (!risk.resolved() && defensive != null) {
            Optional<OrderIntent> intent = intentAdapter.adapt(
                    tacticalAdapter.toLegacyDecision(defensive), context);
            if (intent.isPresent()) {
                return ExecutionProposal.riskOverride(intent.get(), defensive.sourceAction(),
                        defensive.sourceReason(), ExecutionUrgency.EMERGENCY,
                        ExecutionStyle.DEFENSIVE, risk.reasonCode());
            }
        }
        String reason = risk.fallbackActive()
                ? "Goal PAUSED，max-pause fallback 維持 defensive maintenance"
                : "Goal PAUSED，等待 bounded risk recovery";
        String reasonCode = risk.fallbackActive()
                ? "RISK_PAUSE_FALLBACK" : "RISK_PAUSE_RECOVERING";
        return ExecutionProposal.riskOverride(null, actionOf(legacyDecision), reason,
                risk.fallbackActive() ? ExecutionUrgency.EMERGENCY : ExecutionUrgency.NORMAL,
                ExecutionStyle.DEFENSIVE, reasonCode);
    }

    private ExecutionProposal defensiveProposal(
            ExecutionContext context,
            BotDecision legacyDecision,
            RiskRecoveryPolicy.Evaluation risk) {
        BotDecision defensive = riskRecoveryPolicy.defensiveDecision(
                risk, legacyDecision, context.marketSnapshot());
        if (defensive == null) {
            return ExecutionProposal.riskOverride(null, actionOf(legacyDecision),
                    "風險優先但目前沒有可執行防守數量",
                    ExecutionUrgency.EMERGENCY, ExecutionStyle.DEFENSIVE,
                    risk.reasonCode());
        }
        Optional<OrderIntent> intent = intentAdapter.adapt(defensive, context);
        TacticalAction defensiveAction =
                LegacyBotDecisionTacticalAdapter.toTacticalAction(defensive.action());
        return intent.map(value -> ExecutionProposal.riskOverride(value, defensiveAction,
                        defensive.reason(), ExecutionUrgency.EMERGENCY,
                        ExecutionStyle.DEFENSIVE, risk.reasonCode()))
                .orElseGet(() -> ExecutionProposal.riskOverride(null, defensiveAction,
                "風險優先但防守意圖未通過既有資源限制",
                        ExecutionUrgency.EMERGENCY, ExecutionStyle.DEFENSIVE,
                        risk.reasonCode()));
    }

    private ExecutionProposal defensiveProposal(
            ExecutionContext context,
            BotDecision legacyDecision,
            RiskAssessment risk) {
        TacticalAssessment defensive = risk.defensiveAssessment();
        if (defensive == null) {
            return ExecutionProposal.riskOverride(null, actionOf(legacyDecision),
                    "風險優先但目前沒有可執行防守數量",
                    ExecutionUrgency.EMERGENCY, ExecutionStyle.DEFENSIVE,
                    risk.reasonCode());
        }
        Optional<OrderIntent> intent = intentAdapter.adapt(
                tacticalAdapter.toLegacyDecision(defensive), context);
        return intent.map(value -> ExecutionProposal.riskOverride(value, defensive.sourceAction(),
                        defensive.sourceReason(), ExecutionUrgency.EMERGENCY,
                        ExecutionStyle.DEFENSIVE, risk.reasonCode()))
                .orElseGet(() -> ExecutionProposal.riskOverride(null, defensive.sourceAction(),
                        "風險優先但防守意圖未通過既有資源限制",
                        ExecutionUrgency.EMERGENCY, ExecutionStyle.DEFENSIVE,
                        risk.reasonCode()));
    }

    private static RiskAssessment normalRisk() {
        return new RiskAssessment(RiskAssessment.State.NORMAL, RiskAssessment.Cause.NONE,
                false, false, false, false, false, 0, 0, 0.0, "NONE", null);
    }

    private static boolean isCompatible(GoalType goalType, TacticalBias bias) {
        return (goalType == GoalType.BUILD_POSITION && bias == TacticalBias.BULLISH)
                || (goalType == GoalType.REDUCE_POSITION && bias == TacticalBias.BEARISH);
    }

    private static BotDecision applyExecutionSemantics(
            BotDecision decision,
            ExecutionContext context,
            ExecutionStyle style,
            ExecutionUrgency urgency) {
        if (decision == null || style == ExecutionStyle.NORMAL) return decision;
        if (style == ExecutionStyle.PASSIVE) {
            int offset = decision.action() == BotDecision.Action.BUY
                    ? Math.min(-1, decision.priceOffsetTicks())
                    : Math.max(1, decision.priceOffsetTicks());
            return new BotDecision(decision.action(), StockMainAction.model.core.OrderType.LIMIT,
                    decision.quantityRatio(), offset, decision.confidence(),
                    decision.reason() + "；PASSIVE/" + urgency,
                    decision.riskDisposition());
        }
        if (style == ExecutionStyle.AGGRESSIVE && hasEnoughLiquidity(decision, context)) {
            return new BotDecision(decision.action(), StockMainAction.model.core.OrderType.MARKET,
                    decision.quantityRatio(), 0, decision.confidence(),
                    decision.reason() + "；AGGRESSIVE/" + urgency,
                    decision.riskDisposition());
        }
        return decision;
    }

    private static boolean hasEnoughLiquidity(BotDecision decision, ExecutionContext context) {
        if (decision == null || decision.action() == BotDecision.Action.HOLD) return false;
        var snapshot = context.marketSnapshot();
        int quantity;
        if (decision.action() == BotDecision.Action.BUY) {
            double funds = Math.max(0.0, context.accountSnapshot().availableCashCents() / 100.0);
            quantity = (int) Math.min(Integer.MAX_VALUE,
                    Math.floor(funds * decision.quantityRatio() / Math.max(0.01, snapshot.price())));
            return quantity > 0 && snapshot.askVolume() >= quantity;
        }
        quantity = (int) Math.min(Integer.MAX_VALUE,
                Math.floor(Math.max(0, context.accountSnapshot().availableStocks())
                        * decision.quantityRatio()));
        return quantity > 0 && snapshot.bidVolume() >= quantity;
    }

    private static TacticalAction actionOf(BotDecision decision) {
        return decision == null ? TacticalAction.HOLD
                : LegacyBotDecisionTacticalAdapter.toTacticalAction(decision.action());
    }
}
