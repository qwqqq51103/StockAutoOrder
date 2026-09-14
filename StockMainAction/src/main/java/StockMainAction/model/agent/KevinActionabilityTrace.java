package StockMainAction.model.agent;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.model.strategy.ExecutionContext;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.ExecutionStyle;
import StockMainAction.model.strategy.ExecutionUrgency;
import StockMainAction.model.strategy.LegacyBotDecisionTacticalAdapter;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.TacticalAssessment;
import StockMainAction.model.strategy.TacticalBias;
import StockMainAction.model.agent.policy.RiskAssessment;
import java.util.Optional;

/**
 * Immutable, bounded-runtime evidence for one Kevin actionability decision.
 *
 * <p>The trace is deliberately richer than {@link KevinDecisionTrace}: it
 * preserves the single source decision, its adapted TacticalAssessment, the
 * risk evaluation, every relevant execution gate, and post-decision order/fill
 * observations.  It is diagnostics evidence only and is not a Goal, account,
 * UI, persistence, or matching-engine model.</p>
 */
public record KevinActionabilityTrace(
        long sequence,
        int tick,
        String goalId,
        GoalType goalType,
        GoalState goalState,
        boolean sourceEvaluated,
        BotDecision.Action sourceAction,
        OrderType sourceOrderType,
        double sourceQuantityRatio,
        int sourcePriceOffsetTicks,
        double sourceConfidence,
        BotDecision.RiskDisposition sourceRiskDisposition,
        String sourceReason,
        KevinHoldReason holdReason,
        TacticalBias tacticalBias,
        boolean tacticalActionable,
        double tacticalConfidence,
        RiskRecoveryPolicy.State riskState,
        RiskRecoveryPolicy.Cause riskCause,
        boolean riskActive,
        boolean defensiveRequired,
        boolean recoverySafe,
        boolean riskResolved,
        boolean fallbackActive,
        ExecutionProposal.Disposition disposition,
        ExecutionUrgency urgency,
        ExecutionStyle style,
        String reasonCode,
        String proposalReason,
        int intentCount,
        OrderSide intentSide,
        OrderType intentType,
        int intentQuantity,
        double intentPrice,
        double price,
        double bestBid,
        double bestAsk,
        int bidVolume,
        int askVolume,
        double spreadRatio,
        double volatility,
        double relativeVolatility,
        int openOrderCount,
        int totalStocks,
        int availableStocks,
        double availableFunds,
        double totalFunds,
        double positionRatio,
        double unrealizedReturn,
        long goalProgressShares,
        long goalRemainingShares,
        long goalTargetDeltaShares,
        int pendingOwnBuyStocks,
        boolean aggressiveOpportunity,
        boolean eventActive,
        String eventLabel,
        double eventDirection,
        double eventActivity,
        double eventVolumeMultiplier,
        boolean executionAttempted,
        boolean executionAccepted,
        String executionFailureReason,
        String submittedOrderId,
        boolean immediateFilled,
        int immediateFilledVolume,
        int committedFillCount,
        int committedFillVolume,
        boolean cancelledAfterSubmission) {

    public KevinActionabilityTrace {
        if (sequence < 0 || tick < 0) throw new IllegalArgumentException("trace sequence/tick is invalid");
        goalId = goalId == null ? "" : goalId.strip();
        sourceAction = sourceAction == null ? BotDecision.Action.HOLD : sourceAction;
        sourceRiskDisposition = sourceRiskDisposition == null
                ? BotDecision.RiskDisposition.NORMAL : sourceRiskDisposition;
        sourceReason = normalize(sourceReason);
        holdReason = holdReason == null ? KevinHoldReason.UNKNOWN_LEGACY_HOLD : holdReason;
        tacticalBias = tacticalBias == null ? TacticalBias.NEUTRAL : tacticalBias;
        riskState = riskState == null ? RiskRecoveryPolicy.State.NORMAL : riskState;
        riskCause = riskCause == null ? RiskRecoveryPolicy.Cause.NONE : riskCause;
        disposition = disposition == null ? ExecutionProposal.Disposition.HOLD : disposition;
        urgency = urgency == null ? ExecutionUrgency.DEFERRED : urgency;
        style = style == null ? ExecutionStyle.NORMAL : style;
        reasonCode = normalize(reasonCode);
        proposalReason = normalize(proposalReason);
        executionFailureReason = normalize(executionFailureReason);
        submittedOrderId = normalize(submittedOrderId);
        eventLabel = normalize(eventLabel);
        sourceQuantityRatio = clamp(sourceQuantityRatio, 0.0, 1.0);
        sourceConfidence = clamp(sourceConfidence, 0.0, 1.0);
        if (sourcePriceOffsetTicks < -100 || sourcePriceOffsetTicks > 100) {
            throw new IllegalArgumentException("source price offset is invalid");
        }
        if (intentCount < 0 || intentQuantity < 0 || bidVolume < 0 || askVolume < 0
                || openOrderCount < 0 || totalStocks < 0 || availableStocks < 0
                || pendingOwnBuyStocks < 0 || immediateFilledVolume < 0
                || committedFillCount < 0 || committedFillVolume < 0) {
            throw new IllegalArgumentException("trace counters must not be negative");
        }
        if (!Double.isFinite(intentPrice) || !Double.isFinite(eventDirection)
                || !Double.isFinite(eventActivity) || !Double.isFinite(eventVolumeMultiplier)) {
            throw new IllegalArgumentException("trace intent/event values must be finite");
        }
    }

    /** Creates evidence after the one and only source-strategy evaluation. */
    public static KevinActionabilityTrace from(
            ExecutionContext context,
            BotDecision sourceDecision,
            TacticalAssessment tactical,
            RiskRecoveryPolicy.Evaluation risk,
            ExecutionProposal proposal) {
        if (context == null) throw new IllegalArgumentException("context is required");
        MarketSnapshot snapshot = context.marketSnapshot();
        AccountSnapshot account = context.accountSnapshot();
        BotDecision source = sourceDecision == null ? BotDecision.hold("legacy decision is null") : sourceDecision;
        TacticalAssessment assessment = tactical == null
                ? new LegacyBotDecisionTacticalAdapter().assess(source, context.tick()) : tactical;
        RiskRecoveryPolicy.Evaluation riskValue = risk == null
                ? new RiskRecoveryPolicy.Evaluation(
                        RiskRecoveryPolicy.State.NORMAL, RiskRecoveryPolicy.Cause.NONE,
                        false, false, false, false, false, 0, 0, 0.0, "NONE") : risk;
        ExecutionProposal value = proposal == null ? ExecutionProposal.hold("missing proposal") : proposal;
        OrderIntent intent = value.intents().isEmpty() ? null : value.intents().get(0);
        MarketEventDefinition.Effect event = context.eventEffect();
        MarketEventDefinition.Impact impact = event.impact();
        return new KevinActionabilityTrace(
                0,
                context.tick(),
                context.goal().goalId(),
                context.goal().goalType(),
                context.goal().state(),
                true,
                source.action(),
                source.orderType(),
                source.quantityRatio(),
                source.priceOffsetTicks(),
                source.confidence(),
                source.riskDisposition(),
                source.reason(),
                KevinHoldReason.classify(true, source, value),
                assessment.bias(),
                assessment.actionable(),
                assessment.confidence(),
                riskValue.state(),
                riskValue.cause(),
                riskValue.riskActive(),
                riskValue.defensiveRequired(),
                riskValue.recoverySafe(),
                riskValue.resolved(),
                riskValue.fallbackActive(),
                value.disposition(),
                value.urgency(),
                value.style(),
                value.reasonCode(),
                value.reason(),
                value.intents().size(),
                intent == null ? null : intent.side(),
                intent == null ? null : intent.type(),
                intent == null ? 0 : intent.quantity(),
                intent == null ? 0.0 : intent.price(),
                finiteOrNaN(snapshot.price()),
                finiteOrNaN(snapshot.bestBid()),
                finiteOrNaN(snapshot.bestAsk()),
                Math.max(0, snapshot.bidVolume()),
                Math.max(0, snapshot.askVolume()),
                finiteOrNaN(snapshot.spreadRatio()),
                finiteOrNaN(snapshot.volatility()),
                relativeVolatility(snapshot),
                Math.max(0, snapshot.openOrderCount()),
                Math.max(0, account.totalStocks()),
                Math.max(0, account.availableStocks()),
                finiteOrNaN(account.availableCashCents() / 100.0),
                finiteOrNaN(account.totalCashCents() / 100.0),
                finiteOrNaN(snapshot.positionRatio()),
                finiteOrNaN(snapshot.unrealizedReturn()),
                context.goalProgress().progressShares(),
                context.goalProgress().remainingShares(),
                context.goalProgress().targetDeltaShares(),
                context.pendingOwnBuyStocks(),
                context.aggressiveOpportunity(),
                event.active(),
                event.label(),
                finiteOrZero(impact.direction()),
                finiteOrZero(impact.activity()),
                finiteOrZero(impact.volumeMultiplier()),
                false,
                false,
                "",
                "",
                false,
                0,
                0,
                0,
                false);
    }

    /** Canonical runtime overload; keeps the existing Kevin trace schema stable. */
    public static KevinActionabilityTrace from(
            ExecutionContext context,
            BotDecision sourceDecision,
            TacticalAssessment tactical,
            RiskAssessment risk,
            ExecutionProposal proposal) {
        RiskAssessment value = risk == null
                ? new RiskAssessment(RiskAssessment.State.NORMAL, RiskAssessment.Cause.NONE,
                        false, false, false, false, false, 0, 0, 0.0, "NONE", null)
                : risk;
        RiskRecoveryPolicy.Evaluation legacy = new RiskRecoveryPolicy.Evaluation(
                RiskRecoveryPolicy.State.valueOf(value.state().name()),
                RiskRecoveryPolicy.Cause.valueOf(value.cause().name()),
                value.riskActive(), value.defensiveRequired(), value.recoverySafe(),
                value.resolved(), value.fallbackActive(), value.stableTicks(),
                value.pauseAgeTicks(), value.stopDistance(), value.reasonCode());
        return from(context, sourceDecision, tactical, legacy, proposal);
    }

    /** Creates evidence for a coordinator gate that returns before source evaluation. */
    public static KevinActionabilityTrace preStrategy(
            int tick,
            Optional<AgentGoal> goal,
            GoalProgress progress,
            AccountSnapshot account,
            MarketSnapshot snapshot,
            ExecutionProposal proposal) {
        if (snapshot == null || account == null) throw new IllegalArgumentException("snapshot/account are required");
        ExecutionProposal value = proposal == null ? ExecutionProposal.hold("missing proposal") : proposal;
        AgentGoal currentGoal = goal == null ? null : goal.orElse(null);
        OrderIntent intent = value.intents().isEmpty() ? null : value.intents().get(0);
        return new KevinActionabilityTrace(
                0, tick, currentGoal == null ? "" : currentGoal.goalId(),
                currentGoal == null ? null : currentGoal.goalType(),
                currentGoal == null ? null : currentGoal.state(), false,
                BotDecision.Action.HOLD, null, 0.0, 0, 0.0,
                BotDecision.RiskDisposition.NORMAL, "", KevinHoldReason.classify(false, null, value),
                TacticalBias.NEUTRAL, false, 0.0,
                RiskRecoveryPolicy.State.NORMAL, RiskRecoveryPolicy.Cause.NONE,
                false, false, false, false, false,
                value.disposition(), value.urgency(), value.style(), value.reasonCode(), value.reason(),
                value.intents().size(), intent == null ? null : intent.side(),
                intent == null ? null : intent.type(), intent == null ? 0 : intent.quantity(),
                intent == null ? 0.0 : intent.price(), finiteOrNaN(snapshot.price()),
                finiteOrNaN(snapshot.bestBid()), finiteOrNaN(snapshot.bestAsk()),
                Math.max(0, snapshot.bidVolume()), Math.max(0, snapshot.askVolume()),
                finiteOrNaN(snapshot.spreadRatio()), finiteOrNaN(snapshot.volatility()),
                relativeVolatility(snapshot), Math.max(0, snapshot.openOrderCount()),
                Math.max(0, account.totalStocks()), Math.max(0, account.availableStocks()),
                finiteOrNaN(account.availableCashCents() / 100.0),
                finiteOrNaN(account.totalCashCents() / 100.0), finiteOrNaN(snapshot.positionRatio()),
                finiteOrNaN(snapshot.unrealizedReturn()), progress == null ? 0 : progress.progressShares(),
                progress == null ? 0 : progress.remainingShares(),
                progress == null ? currentGoal == null ? 0 : currentGoal.targetDeltaShares()
                        : progress.targetDeltaShares(),
                0, false, false, "", 0.0, 0.0, 0.0,
                false, false, "", "", false, 0, 0, 0, false);
    }

    public KevinHoldReason.RootCauseLayer rootCauseLayer() {
        return holdReason.layer(sourceEvaluated);
    }

    public KevinHoldReason.RootCauseLayer rootCauseLayerEnum() {
        return rootCauseLayer();
    }

    public KevinActionabilityTrace withSequence(long value) {
        if (value < 0) throw new IllegalArgumentException("sequence must not be negative");
        return copy(value, null, null, null, null, null, -1, 0, 0, null);
    }

    public KevinActionabilityTrace withExecution(
            boolean attempted,
            boolean accepted,
            String failureReason,
            String orderId,
            boolean filled,
            int filledVolume) {
        return copy(-1, attempted, accepted, failureReason, orderId, filled, filledVolume,
                0, 0, null);
    }

    public KevinActionabilityTrace withCommittedFill(int volume) {
        if (volume <= 0) return this;
        return copy(-1, null, null, null, null, null, -1, 1, volume, null);
    }

    public KevinActionabilityTrace withCancelledAfterSubmission() {
        return copy(-1, null, null, null, null, null, -1, 0, 0, true);
    }

    private KevinActionabilityTrace copy(
            long sequenceOverride,
            Boolean attemptedOverride,
            Boolean acceptedOverride,
            String failureOverride,
            String orderIdOverride,
            Boolean filledOverride,
            int immediateVolumeOverride,
            int committedCountDelta,
            int committedVolumeDelta,
            Boolean cancelledOverride) {
        return new KevinActionabilityTrace(
                sequenceOverride >= 0 ? sequenceOverride : sequence,
                tick, goalId, goalType, goalState, sourceEvaluated, sourceAction, sourceOrderType,
                sourceQuantityRatio, sourcePriceOffsetTicks, sourceConfidence, sourceRiskDisposition,
                sourceReason, holdReason, tacticalBias, tacticalActionable, tacticalConfidence,
                riskState, riskCause, riskActive, defensiveRequired, recoverySafe, riskResolved,
                fallbackActive, disposition, urgency, style, reasonCode, proposalReason, intentCount,
                intentSide, intentType, intentQuantity, intentPrice, price, bestBid, bestAsk,
                bidVolume, askVolume, spreadRatio, volatility, relativeVolatility, openOrderCount,
                totalStocks, availableStocks, availableFunds, totalFunds, positionRatio,
                unrealizedReturn, goalProgressShares, goalRemainingShares, goalTargetDeltaShares,
                pendingOwnBuyStocks, aggressiveOpportunity, eventActive, eventLabel, eventDirection,
                eventActivity, eventVolumeMultiplier,
                attemptedOverride == null ? executionAttempted : attemptedOverride,
                acceptedOverride == null ? executionAccepted : acceptedOverride,
                failureOverride == null ? executionFailureReason : failureOverride,
                orderIdOverride == null ? submittedOrderId : orderIdOverride,
                filledOverride == null ? immediateFilled : filledOverride,
                immediateVolumeOverride < 0 ? immediateFilledVolume : immediateVolumeOverride,
                Math.max(0, committedFillCount + committedCountDelta),
                Math.max(0, committedFillVolume + committedVolumeDelta),
                cancelledOverride == null ? cancelledAfterSubmission : cancelledOverride);
    }

    private static double relativeVolatility(MarketSnapshot snapshot) {
        return snapshot != null && snapshot.price() > 0.0 && Double.isFinite(snapshot.volatility())
                ? Math.max(0.0, snapshot.volatility() / snapshot.price()) : Double.NaN;
    }

    private static double finiteOrNaN(double value) {
        return Double.isFinite(value) ? value : Double.NaN;
    }

    private static double finiteOrZero(double value) {
        return Double.isFinite(value) ? value : 0.0;
    }

    private static double clamp(double value, double min, double max) {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : min;
    }

    private static String normalize(String value) {
        String normalized = value == null ? "" : value.strip();
        return normalized.length() <= 240 ? normalized : normalized.substring(0, 240);
    }

    /** Alias for callers that prefer the shorter diagnostics terminology. */
    public KevinHoldReason reason() {
        return holdReason;
    }

    public String rootCauseLayerName() {
        return rootCauseLayer().name();
    }

    public String observedAt() {
        return "Kevin decision cycle tick " + tick;
    }
}
