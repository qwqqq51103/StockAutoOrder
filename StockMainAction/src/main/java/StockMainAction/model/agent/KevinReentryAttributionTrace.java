package StockMainAction.model.agent;

import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.ExecutionStyle;
import StockMainAction.model.strategy.ExecutionUrgency;
import StockMainAction.model.strategy.LegacyBotDecisionTacticalAdapter;
import StockMainAction.model.strategy.TacticalBias;

/**
 * One bounded, production-path observation for Kevin's cadence and re-entry
 * attribution.  It is intentionally diagnostics-only and never enters the
 * normal UI, persistence, Goal state, account, or OrderBook model.
 */
public record KevinReentryAttributionTrace(
        long sequence,
        int tick,
        String goalId,
        GoalType goalType,
        GoalState goalState,
        boolean sourceEligible,
        boolean sourceEvaluated,
        BotDecision.Action sourceAction,
        OrderType sourceOrderType,
        TacticalBias tacticalBias,
        boolean tacticalActionable,
        double sourceConfidence,
        double tacticalConfidence,
        String sourceReason,
        KevinHoldReason holdReason,
        ExecutionProposal.Disposition disposition,
        ExecutionUrgency urgency,
        ExecutionStyle style,
        String reasonCode,
        OrderType intentType,
        int intentQuantity,
        int sourceSuggestedCooldownTicks,
        int sourceCommittedCooldownUntilTick,
        int recheckNotBeforeTick,
        int tradeCooldownUntilTick,
        int rejectionBackoffUntilTick,
        KevinCadencePolicy.Gate cadenceGate,
        String cadenceReason,
        KevinReentryDelayCause primaryDelayCause,
        RiskRecoveryPolicy.State riskState,
        RiskRecoveryPolicy.Cause riskCause,
        boolean riskActive,
        boolean defensiveRequired,
        boolean riskResolved,
        boolean fallbackActive,
        int openOrderCount,
        boolean eventActive,
        String eventLabel,
        boolean aggressiveOpportunity,
        boolean executionAllowed,
        int pendingOwnBuyStocks,
        boolean executionAttempted,
        boolean executionAccepted,
        String executionFailureReason,
        String submittedOrderId,
        boolean immediateFilled,
        int immediateFilledVolume,
        int committedFillVolume,
        boolean cancelledAfterSubmission,
        int goalTerminalTick) {

    public KevinReentryAttributionTrace {
        if (sequence < 0 || tick < 0) throw new IllegalArgumentException("trace sequence/tick is invalid");
        goalId = normalize(goalId);
        sourceAction = sourceAction == null ? BotDecision.Action.HOLD : sourceAction;
        tacticalBias = tacticalBias == null ? TacticalBias.NEUTRAL : tacticalBias;
        holdReason = holdReason == null ? KevinHoldReason.UNKNOWN_LEGACY_HOLD : holdReason;
        disposition = disposition == null ? ExecutionProposal.Disposition.HOLD : disposition;
        urgency = urgency == null ? ExecutionUrgency.DEFERRED : urgency;
        style = style == null ? ExecutionStyle.NORMAL : style;
        reasonCode = normalize(reasonCode);
        sourceReason = normalize(sourceReason);
        cadenceReason = normalize(cadenceReason);
        executionFailureReason = normalize(executionFailureReason);
        submittedOrderId = normalize(submittedOrderId);
        eventLabel = normalize(eventLabel);
        cadenceGate = cadenceGate == null
                ? KevinCadencePolicy.Gate.ALLOW_SOURCE_EVALUATION : cadenceGate;
        primaryDelayCause = primaryDelayCause == null
                ? KevinReentryDelayCause.OTHER_UNKNOWN : primaryDelayCause;
        riskState = riskState == null ? RiskRecoveryPolicy.State.NORMAL : riskState;
        riskCause = riskCause == null ? RiskRecoveryPolicy.Cause.NONE : riskCause;
        if (sourceConfidence < 0.0 || sourceConfidence > 1.0
                || tacticalConfidence < 0.0 || tacticalConfidence > 1.0
                || !Double.isFinite(sourceConfidence) || !Double.isFinite(tacticalConfidence)) {
            throw new IllegalArgumentException("confidence must be finite and within [0,1]");
        }
        if (intentQuantity < 0 || sourceSuggestedCooldownTicks < 0
                || sourceCommittedCooldownUntilTick < 0 || recheckNotBeforeTick < 0
                || tradeCooldownUntilTick < 0 || rejectionBackoffUntilTick < 0
                || openOrderCount < 0 || pendingOwnBuyStocks < 0
                || immediateFilledVolume < 0 || committedFillVolume < 0
                || goalTerminalTick < -1) {
            throw new IllegalArgumentException("attribution counters must not be negative");
        }
    }

    /** Creates one trace from the already-produced actionability evidence. */
    public static KevinReentryAttributionTrace from(
            int tick,
            AgentGoal goal,
            boolean sourceEligible,
            boolean executionAllowed,
            int pendingOwnBuyStocks,
            boolean aggressiveOpportunity,
            KevinCadencePolicy.Evaluation cadenceEvaluation,
            int recheckNotBeforeTick,
            int tradeCooldownUntilTick,
            int rejectionBackoffUntilTick,
            int sourceSuggestedCooldownTicks,
            int sourceCommittedCooldownUntilTick,
            KevinActionabilityTrace actionability,
            ExecutionProposal proposal) {
        ExecutionProposal value = proposal == null ? ExecutionProposal.hold("missing proposal") : proposal;
        KevinActionabilityTrace evidence = actionability;
        AgentGoal safeGoal = goal;
        GoalType goalType = safeGoal == null ? null : safeGoal.goalType();
        GoalState goalState = safeGoal == null ? null : safeGoal.state();
        BotDecision.Action sourceAction = evidence == null
                ? LegacyBotDecisionTacticalAdapter.toLegacyAction(value.sourceAction())
                : evidence.sourceAction();
        OrderType sourceOrderType = evidence == null ? null : evidence.sourceOrderType();
        TacticalBias tacticalBias = evidence == null ? TacticalBias.NEUTRAL : evidence.tacticalBias();
        boolean tacticalActionable = evidence != null && evidence.tacticalActionable();
        double sourceConfidence = evidence == null ? 0.0 : safeConfidence(evidence.sourceConfidence());
        double tacticalConfidence = evidence == null ? 0.0 : safeConfidence(evidence.tacticalConfidence());
        String sourceReason = evidence == null ? "" : evidence.sourceReason();
        KevinHoldReason holdReason = evidence == null
                ? KevinHoldReason.classify(false, null, value) : evidence.holdReason();
        RiskRecoveryPolicy.State riskState = evidence == null
                ? RiskRecoveryPolicy.State.NORMAL : evidence.riskState();
        RiskRecoveryPolicy.Cause riskCause = evidence == null
                ? RiskRecoveryPolicy.Cause.NONE : evidence.riskCause();
        boolean riskActive = evidence != null && evidence.riskActive();
        boolean defensiveRequired = evidence != null && evidence.defensiveRequired();
        boolean riskResolved = evidence != null && evidence.riskResolved();
        boolean fallbackActive = evidence != null && evidence.fallbackActive();
        int openOrderCount = evidence == null ? 0 : evidence.openOrderCount();
        boolean eventActive = evidence != null && evidence.eventActive();
        String eventLabel = evidence == null ? "" : evidence.eventLabel();
        String submittedOrderId = evidence == null ? "" : evidence.submittedOrderId();
        boolean executionAttempted = evidence != null && evidence.executionAttempted();
        boolean executionAccepted = evidence != null && evidence.executionAccepted();
        String executionFailureReason = evidence == null ? "" : evidence.executionFailureReason();
        boolean immediateFilled = evidence != null && evidence.immediateFilled();
        int immediateFilledVolume = evidence == null ? 0 : evidence.immediateFilledVolume();
        KevinCadencePolicy.Gate gate = cadenceEvaluation == null
                ? KevinCadencePolicy.Gate.ALLOW_SOURCE_EVALUATION : cadenceEvaluation.gate();
        String cadenceReason = cadenceEvaluation == null ? "CADENCE_DISABLED" : cadenceEvaluation.reasonCode();
        KevinReentryDelayCause cause = classify(
                tick, goalState, sourceEligible, sourceEvaluated(evidence), value,
                holdReason, gate, recheckNotBeforeTick, tradeCooldownUntilTick,
                rejectionBackoffUntilTick, openOrderCount, executionAllowed,
                riskActive, defensiveRequired);
        OrderType intentType = value.intents().isEmpty() ? null : value.intents().get(0).type();
        int intentQuantity = value.intents().isEmpty() ? 0 : value.intents().get(0).quantity();
        return new KevinReentryAttributionTrace(
                0, tick, safeGoal == null ? "" : safeGoal.goalId(), goalType, goalState,
                sourceEligible, sourceEvaluated(evidence), sourceAction, sourceOrderType,
                tacticalBias, tacticalActionable, sourceConfidence, tacticalConfidence,
                sourceReason, holdReason, value.disposition(), value.urgency(), value.style(),
                value.reasonCode(), intentType, intentQuantity,
                Math.max(0, sourceSuggestedCooldownTicks), Math.max(0, sourceCommittedCooldownUntilTick),
                Math.max(0, recheckNotBeforeTick), Math.max(0, tradeCooldownUntilTick),
                Math.max(0, rejectionBackoffUntilTick), gate, cadenceReason, cause,
                riskState, riskCause, riskActive, defensiveRequired, riskResolved, fallbackActive,
                Math.max(0, openOrderCount), eventActive, eventLabel, aggressiveOpportunity,
                executionAllowed, Math.max(0, pendingOwnBuyStocks), executionAttempted,
                executionAccepted, executionFailureReason, submittedOrderId, immediateFilled,
                Math.max(0, immediateFilledVolume), 0, false, -1);
    }

    public KevinReentryAttributionTrace withSequence(long value) {
        return copy(value, null, null, null, null, null, null, null, null, null, null,
                null, null, null);
    }

    public KevinReentryAttributionTrace withExecution(
            boolean attempted,
            boolean accepted,
            String failureReason,
            String orderId,
            boolean filled,
            int filledVolume) {
        return copy(-1, attempted, accepted, failureReason, orderId, filled,
                Math.max(0, filledVolume), null, null, null, null, null, null, null);
    }

    public KevinReentryAttributionTrace withCadenceState(
            int recheck, int tradeCooldown, int rejectionBackoff,
            int sourceCommittedCooldown) {
        return copy(-1, null, null, null, null, null, null, Math.max(0, recheck),
                Math.max(0, tradeCooldown), Math.max(0, rejectionBackoff),
                Math.max(0, sourceCommittedCooldown), null, null, null);
    }

    public KevinReentryAttributionTrace withCommittedFill(int volume) {
        if (volume <= 0) return this;
        return copy(-1, null, null, null, null, null, null, null, null, null,
                Math.max(0, committedFillVolume + volume), null, null, null);
    }

    public KevinReentryAttributionTrace withCancelledAfterSubmission() {
        return copy(-1, null, null, null, null, null, null, null, null, null, null,
                null, true, null);
    }

    public KevinReentryAttributionTrace withGoalTerminalTick(int tick) {
        if (tick < 0) throw new IllegalArgumentException("terminal tick must not be negative");
        return copy(-1, null, null, null, null, null, null, null, null, null, null,
                null, null, tick);
    }

    private KevinReentryAttributionTrace copy(
            long sequenceOverride,
            Boolean attemptedOverride,
            Boolean acceptedOverride,
            String failureOverride,
            String orderIdOverride,
            Boolean filledOverride,
            Integer immediateVolumeOverride,
            Integer recheckOverride,
            Integer tradeCooldownOverride,
            Integer rejectionBackoffOverride,
            Integer sourceCommittedOverride,
            Integer committedFillOverride,
            Boolean cancelledOverride,
            Integer terminalTickOverride) {
        return new KevinReentryAttributionTrace(
                sequenceOverride >= 0 ? sequenceOverride : sequence,
                tick, goalId, goalType, goalState, sourceEligible, sourceEvaluated, sourceAction,
                sourceOrderType, tacticalBias, tacticalActionable, sourceConfidence,
                tacticalConfidence, sourceReason, holdReason, disposition, urgency, style,
                reasonCode, intentType, intentQuantity, sourceSuggestedCooldownTicks,
                sourceCommittedOverride == null ? sourceCommittedCooldownUntilTick : sourceCommittedOverride,
                recheckOverride == null ? recheckNotBeforeTick : recheckOverride,
                tradeCooldownOverride == null ? tradeCooldownUntilTick : tradeCooldownOverride,
                rejectionBackoffOverride == null ? rejectionBackoffUntilTick : rejectionBackoffOverride,
                cadenceGate, cadenceReason, primaryDelayCause, riskState, riskCause, riskActive,
                defensiveRequired, riskResolved, fallbackActive, openOrderCount, eventActive,
                eventLabel, aggressiveOpportunity, executionAllowed, pendingOwnBuyStocks,
                attemptedOverride == null ? executionAttempted : attemptedOverride,
                acceptedOverride == null ? executionAccepted : acceptedOverride,
                failureOverride == null ? executionFailureReason : failureOverride,
                orderIdOverride == null ? submittedOrderId : orderIdOverride,
                filledOverride == null ? immediateFilled : filledOverride,
                immediateVolumeOverride == null ? immediateFilledVolume : immediateVolumeOverride,
                committedFillOverride == null ? committedFillVolume : committedFillOverride,
                cancelledOverride == null ? cancelledAfterSubmission : cancelledOverride,
                terminalTickOverride == null ? goalTerminalTick : terminalTickOverride);
    }

    private static KevinReentryDelayCause classify(
            int tick,
            GoalState goalState,
            boolean sourceEligible,
            boolean sourceEvaluated,
            ExecutionProposal proposal,
            KevinHoldReason holdReason,
            KevinCadencePolicy.Gate gate,
            int recheckNotBeforeTick,
            int tradeCooldownUntilTick,
            int rejectionBackoffUntilTick,
            int openOrderCount,
            boolean executionAllowed,
            boolean riskActive,
            boolean defensiveRequired) {
        if (riskActive || defensiveRequired || holdReason == KevinHoldReason.RISK_OVERRIDE
                || holdReason == KevinHoldReason.RISK_SUPPRESSED
                || holdReason == KevinHoldReason.INVALID_MARKET_STATE
                || holdReason == KevinHoldReason.MARKET_CONDITION_SUPPRESSED) {
            return KevinReentryDelayCause.RISK_DELAY;
        }
        // StockMarketModel's read-only opportunity gate checks the accepted
        // trade cooldown before the tactical re-check deadline.  When that
        // gate closes before KevinGoalCoordinator reaches
        // beforeSourceEvaluation(), cadenceEvaluation is null; the absolute
        // deadline is therefore the production-supported evidence we use.
        if (!sourceEvaluated && tick < tradeCooldownUntilTick) {
            return KevinReentryDelayCause.TRADE_COOLDOWN_DELAY;
        }
        if (!sourceEvaluated && (gate == KevinCadencePolicy.Gate.TACTICAL_RECHECK_DELAY
                || tick < Math.max(recheckNotBeforeTick, rejectionBackoffUntilTick))) {
            if (tick < rejectionBackoffUntilTick) return KevinReentryDelayCause.REJECTION_BACKOFF_DELAY;
            if (tick < recheckNotBeforeTick) return KevinReentryDelayCause.TACTICAL_RECHECK_DELAY;
            return KevinReentryDelayCause.REJECTION_BACKOFF_DELAY;
        }
        if ((!executionAllowed && openOrderCount > 0) || holdReason == KevinHoldReason.OPEN_ORDER_GUARD) {
            return KevinReentryDelayCause.OPEN_ORDER_DELAY;
        }
        if (holdReason == KevinHoldReason.EVENT_SUPPRESSED) {
            return KevinReentryDelayCause.EVENT_SUPPRESSION_DELAY;
        }
        if (holdReason == KevinHoldReason.COOLDOWN) {
            return KevinReentryDelayCause.LEGACY_SOURCE_COOLDOWN_DELAY;
        }
        if (proposal.disposition() == ExecutionProposal.Disposition.WAIT
                && goalState == GoalState.ACTIVE) {
            return KevinReentryDelayCause.NO_COMPATIBLE_SIGNAL_DELAY;
        }
        if (holdReason == KevinHoldReason.SOURCE_HOLD
                || holdReason == KevinHoldReason.LOW_CONFIDENCE
                || holdReason == KevinHoldReason.ZERO_QUANTITY
                || holdReason == KevinHoldReason.EXECUTION_NOT_FEASIBLE
                || (!sourceEvaluated && !sourceEligible)) {
            return KevinReentryDelayCause.SOURCE_HOLD_DELAY;
        }
        if (proposal.disposition() == ExecutionProposal.Disposition.HOLD) {
            return KevinReentryDelayCause.SOURCE_HOLD_DELAY;
        }
        if (proposal.disposition() == ExecutionProposal.Disposition.ALLOWED) {
            return KevinReentryDelayCause.NONE;
        }
        return KevinReentryDelayCause.OTHER_UNKNOWN;
    }

    private static boolean sourceEvaluated(KevinActionabilityTrace evidence) {
        return evidence != null && evidence.sourceEvaluated();
    }

    private static double safeConfidence(double value) {
        if (!Double.isFinite(value)) return 0.0;
        return Math.max(0.0, Math.min(1.0, value));
    }

    private static String normalize(String value) {
        String normalized = value == null ? "" : value.strip();
        return normalized.length() <= 240 ? normalized : normalized.substring(0, 240);
    }
}
