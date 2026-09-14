package StockMainAction.model.agent;

import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.strategy.ExecutionProposal;

/**
 * Runtime-only, truthful classification of Kevin actionability outcomes.
 *
 * <p>This is a diagnostics vocabulary, not a strategy policy.  The classifier
 * only uses facts already emitted by the production path and deliberately
 * falls back to {@link #UNKNOWN_LEGACY_HOLD} when a legacy reason cannot be
 * separated without guessing.</p>
 */
public enum KevinHoldReason {
    SOURCE_HOLD(
            "Source strategy abstained",
            "BotStrategy / BotRiskManager",
            "Goal-aware path received an explicit source HOLD whose reason has no safer subtype.",
            RootCauseLayer.SOURCE_STRATEGY),
    LOW_CONFIDENCE(
            "Low confidence",
            "BotRiskManager / signal evaluation",
            "The source decision explicitly reported that its signal did not reach the configured confidence gate.",
            RootCauseLayer.SOURCE_STRATEGY),
    COOLDOWN(
            "Risk cooldown",
            "AdaptiveBotStrategy",
            "The source strategy is inside its deterministic cooldown window.",
            RootCauseLayer.SOURCE_STRATEGY),
    TRADE_COOLDOWN(
            "Trade cooldown",
            "KevinCadencePolicy",
            "An accepted executable order is inside the external normal trade cooldown window.",
            RootCauseLayer.GOAL_STRATEGY),
    CADENCE_RECHECK_DELAY(
            "Tactical re-check delay",
            "KevinCadencePolicy",
            "No new tactical assessment was requested because the bounded re-check cadence is not due.",
            RootCauseLayer.GOAL_STRATEGY),
    OPEN_ORDER_GUARD(
            "Open-order guard",
            "RetailInvestorAI or BotRiskManager",
            "Execution was blocked because Kevin already has the observed open-order obstruction.",
            RootCauseLayer.EXECUTION),
    RISK_SUPPRESSED(
            "Risk suppressed",
            "AdaptiveBotStrategy / BotRiskManager",
            "Risk or drawdown logic explicitly suppressed a normal tactical proposal.",
            RootCauseLayer.RISK),
    MARKET_CONDITION_SUPPRESSED(
            "Market condition suppressed",
            "BotRiskManager",
            "The source risk layer explicitly rejected the current liquidity or spread condition.",
            RootCauseLayer.RISK),
    EVENT_SUPPRESSED(
            "Event suppressed",
            "AdaptiveBotStrategy",
            "The active event overlay explicitly deferred or inhibited a new trade.",
            RootCauseLayer.SOURCE_STRATEGY),
    INVALID_MARKET_STATE(
            "Invalid market state",
            "BotRiskManager / GoalAwareRetailExecutionStrategy",
            "Price, equity, or the market snapshot was explicitly invalid for execution.",
            RootCauseLayer.RISK),
    ZERO_QUANTITY(
            "Zero source quantity",
            "Source strategy sizing",
            "A directional source decision carried no positive quantity ratio.",
            RootCauseLayer.SOURCE_STRATEGY),
    EXECUTION_NOT_FEASIBLE(
            "Execution not feasible",
            "BotDecisionToOrderIntentAdapter",
            "A directional, actionable proposal did not produce an OrderIntent at the adapter boundary.",
            RootCauseLayer.ADAPTER),
    NO_ACTIVE_GOAL(
            "No active Goal",
            "KevinGoalCoordinator",
            "The coordinator could not expose an ACTIVE Goal to the execution strategy.",
            RootCauseLayer.GOAL_STRATEGY),
    WAIT_GOAL_DIRECTION(
            "Goal direction wait",
            "GoalAwareRetailExecutionStrategy",
            "The Goal remains valid, but meaningful tactical direction is opposite to the Goal.",
            RootCauseLayer.GOAL_STRATEGY),
    RISK_OVERRIDE(
            "Risk override",
            "RiskRecoveryPolicy / GoalAwareRetailExecutionStrategy",
            "The risk path owns this cycle and may emit bounded defensive maintenance.",
            RootCauseLayer.RISK),
    ALLOWED(
            "Allowed",
            "GoalAwareRetailExecutionStrategy",
            "The proposal passed the observed tactical, risk, Goal, and intent gates.",
            RootCauseLayer.MIXED),
    UNKNOWN_LEGACY_HOLD(
            "Unknown legacy HOLD",
            "Legacy compatibility boundary",
            "The available runtime evidence is insufficient to attribute the HOLD safely.",
            RootCauseLayer.MIXED);

    public enum RootCauseLayer {
        SOURCE_STRATEGY,
        ADAPTER,
        GOAL_STRATEGY,
        EXECUTION,
        RISK,
        ACCOUNT,
        MIXED
    }

    private final String displayName;
    private final String producedBy;
    private final String meaning;
    private final RootCauseLayer defaultLayer;

    KevinHoldReason(String displayName, String producedBy, String meaning,
            RootCauseLayer defaultLayer) {
        this.displayName = displayName;
        this.producedBy = producedBy;
        this.meaning = meaning;
        this.defaultLayer = defaultLayer;
    }

    public String displayName() {
        return displayName;
    }

    public String producedBy() {
        return producedBy;
    }

    public String meaning() {
        return meaning;
    }

    public RootCauseLayer layer() {
        return defaultLayer;
    }

    /** Source open-order risk and pre-source execution guards have different owners. */
    public RootCauseLayer layer(boolean sourceEvaluated) {
        if (this == OPEN_ORDER_GUARD) {
            return sourceEvaluated ? RootCauseLayer.RISK : RootCauseLayer.EXECUTION;
        }
        return defaultLayer;
    }

    /**
     * Classifies only the final outcome and the source evidence visible at the
     * same cycle.  It never calls a strategy, reads mutable state, or invents
     * a reason from account arithmetic.
     */
    public static KevinHoldReason classify(
            boolean sourceEvaluated,
            BotDecision sourceDecision,
            ExecutionProposal proposal) {
        if (proposal == null) return UNKNOWN_LEGACY_HOLD;
        if (proposal.disposition() == ExecutionProposal.Disposition.WAIT) {
            return WAIT_GOAL_DIRECTION;
        }
        if (proposal.disposition() == ExecutionProposal.Disposition.RISK_OVERRIDE) {
            return RISK_OVERRIDE;
        }
        if (proposal.disposition() == ExecutionProposal.Disposition.ALLOWED) {
            return ALLOWED;
        }

        String proposalReasonCode = normalize(proposal.reasonCode());
        String proposalReason = normalize(proposal.reason());
        if ("CADENCE_RECHECK_DELAY".equals(proposalReasonCode)) {
            return CADENCE_RECHECK_DELAY;
        }
        if ("TRADE_COOLDOWN".equals(proposalReasonCode)) {
            return TRADE_COOLDOWN;
        }
        if ("INVALID_MARKET".equals(proposalReasonCode)
                || containsAny(proposalReason, "市場快照", "market price unavailable")) {
            return INVALID_MARKET_STATE;
        }
        if ("NO_EXECUTABLE_QUANTITY".equals(proposalReasonCode)) {
            return EXECUTION_NOT_FEASIBLE;
        }
        if (!sourceEvaluated) {
            if (containsAny(proposalReason, "execution gate is closed", "未成交委託已達")) {
                return OPEN_ORDER_GUARD;
            }
            if (containsAny(proposalReason, "no active Goal", "沒有可執行 Goal")) {
                return NO_ACTIVE_GOAL;
            }
            return UNKNOWN_LEGACY_HOLD;
        }
        if (sourceDecision == null) return UNKNOWN_LEGACY_HOLD;

        String sourceReason = normalize(sourceDecision.reason());
        if (containsAny(sourceReason, "未成交委託已達")) return OPEN_ORDER_GUARD;
        if (containsAny(sourceReason, "訊號未達門檻")) return LOW_CONFIDENCE;
        if (containsAny(sourceReason, "風控冷卻")) return COOLDOWN;
        if (containsAny(sourceReason, "回撤", "停損", "清倉休息")) return RISK_SUPPRESSED;
        if (containsAny(sourceReason, "流動性不足", "價差超過")) {
            return MARKET_CONDITION_SUPPRESSED;
        }
        if (containsAny(sourceReason, "暫緩新交易", "利空抑制加碼")) {
            return EVENT_SUPPRESSED;
        }
        if (containsAny(sourceReason, "資金或價格不可用", "market price unavailable")) {
            return INVALID_MARKET_STATE;
        }
        if (sourceDecision.action() == BotDecision.Action.HOLD) return SOURCE_HOLD;
        if (sourceDecision.quantityRatio() <= 0.0) return ZERO_QUANTITY;
        if (sourceDecision.confidence() < 0.20) return LOW_CONFIDENCE;
        return proposal.disposition() == ExecutionProposal.Disposition.HOLD
                ? EXECUTION_NOT_FEASIBLE : UNKNOWN_LEGACY_HOLD;
    }

    private static boolean containsAny(String value, String... candidates) {
        for (String candidate : candidates) {
            if (value.contains(candidate)) return true;
        }
        return false;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.strip();
    }
}
