package StockMainAction.model.agent;

import StockMainAction.model.RetailInvestorAI;
import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.ExecutionStyle;
import StockMainAction.model.strategy.ExecutionUrgency;
import StockMainAction.model.strategy.LegacyBotDecisionTacticalAdapter;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.StrategyExecutionResult;
import StockMainAction.model.agent.policy.RiskAssessment;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Bounded-scope runtime aggregation used only by the Kevin Phase 2B validation
 * and Phase 2B.2 correctness paths.
 * It observes existing outcomes and never changes a goal, account, order, or
 * random source. The public surface returns immutable snapshots only.
 */
public final class KevinGoalDiagnostics {
    private static final long WARNING_TICKS = 300;
    private static final int MAX_TRACKED_LIMIT_ORDERS = 4096;
    private static final int MAX_PAUSE_INTERVALS = 512;
    private static final int MAX_DECISION_TRACES = 10000;
    private static final int MAX_RISK_TRACES = 10000;
    private static final int MAX_ACTIONABILITY_TRACES = 10000;
    private static final int MAX_CADENCE_TRACES = 10000;
    private static final int MAX_REENTRY_ATTRIBUTION_TRACES = 10000;
    private static final int MAX_ACCEPTED_ORDER_TRACES = 4096;

    private long decisionTicks;
    private long strategyCycles;
    private long buyDecisions;
    private long sellDecisions;
    private long holdDecisions;
    private long normalDirectionalDecisions;
    private long blockedByGoalDecisions;
    private long allowedProposals;
    private long allowedIntents;
    private long riskOverrideDecisions;
    private long waitDecisions;
    private long passiveStyleProposals;
    private long normalStyleProposals;
    private long aggressiveStyleProposals;
    private long defensiveStyleProposals;
    private long deferredUrgencyProposals;
    private long normalUrgencyProposals;
    private long urgentUrgencyProposals;
    private long emergencyUrgencyProposals;
    private long riskFallbackDecisions;
    private long defensiveOrders;
    private long defensiveFills;
    private long orderAttempts;
    private long submittedOrders;
    private long rejectedOrders;
    private long cancelledOrders;
    private long immediateFilledOrders;
    private long partialFills;
    private long submittedTicks;
    private long fillTicks;
    private long committedKevinTransactions;
    private long kevinBuyVolume;
    private long kevinSellVolume;
    private long marketTransactions;
    private long marketVolume;
    private double marketMinPrice = Double.NaN;
    private double marketMaxPrice = Double.NaN;
    private double endingPrice = Double.NaN;

    private long goalsCreated;
    private long buildGoalsCreated;
    private long reduceGoalsCreated;
    private long completedGoals;
    private long abortedGoals;
    private long pausedGoals;
    private long resumedGoals;
    private long failedGoals;
    private long buildToReduceTransitions;
    private long reduceToBuildTransitions;
    private long maxGoalDurationTicks;
    private long completedGoalDurationTotal;
    private long completedGoalCount;
    private long maxActiveNoProgressTicks;
    private long activeNoProgressTicksAtEnd;
    private long deadGoalWarnings;
    private long stalledGoalWarnings;
    private long riskPauseCount;
    private long pauseConditionChecks;
    private long pauseResolvedChecks;
    private long resolvedPauseStillPausedTicks;
    private long longestResolvedToResumeTicks;
    private long longestPausedTicks;
    private long pausedTicksAtEnd;
    private boolean pausedAtEnd;
    private boolean pauseConditionResolvedAtEnd;
    private boolean activeGoalAtEnd;
    private String endingGoalState = "NONE";
    private String endingGoalId = "";
    private String longestGoalId = "";
    private String deadGoalId = "";
    private String stalledGoalId = "";

    private String observedGoalId;
    private GoalState observedGoalState;
    private long currentGoalMaxProgress;
    private int currentGoalLastProgressTick = -1;
    private long currentGoalAllowedProposals;
    private boolean currentGoalDeadWarned;
    private boolean currentGoalStalledWarned;
    private int currentPauseStartTick = -1;
    private int currentPauseFirstResolvedTick = -1;
    private String currentPauseCause = "RISK_UNKNOWN";
    private boolean currentPauseFallback;
    private boolean lastPauseConditionResolved;
    private final List<RiskPauseInterval> pauseIntervals = new ArrayList<>();

    private double endingAvailableCash;
    private double endingTotalCash;
    private int endingShares;
    private double endingAssets;
    private double peakAssets = Double.NaN;
    private double maxDrawdown;
    private long lastTick;
    private long lastSubmittedTick = Long.MIN_VALUE;
    private long lastFillTick = Long.MIN_VALUE;
    private long lastPauseConditionTick = Long.MIN_VALUE;
    private final Set<String> trackedLimitOrderIds = new HashSet<>();
    private final Set<Integer> defensiveDecisionTicks = new HashSet<>();
    private final List<KevinDecisionTrace> decisionTrace = new ArrayList<>();
    private final List<KevinRiskTrace> riskTrace = new ArrayList<>();
    private final List<KevinActionabilityTrace> actionabilityTrace = new ArrayList<>();
    private final List<KevinCadenceTrace> cadenceTrace = new ArrayList<>();
    private final List<KevinReentryAttributionTrace> reentryAttributionTrace = new ArrayList<>();
    private final List<KevinAcceptedOrderTrace> acceptedOrderTrace = new ArrayList<>();
    private long nextReentrySequence;
    private long sourceEvaluations;
    private long sourceSkippedByCadence;
    private long sourceSkippedByTradeCooldown;
    private int lastDecisionTraceTick = Integer.MIN_VALUE;
    private ExecutionProposal.Disposition lastDecisionDisposition;

    public synchronized void recordGoalTransition(AgentGoal previous, AgentGoal next) {
        if (next == null) return;
        if (previous != null && previous.goalType() != next.goalType()) {
            if (previous.goalType() == GoalType.BUILD_POSITION) buildToReduceTransitions++;
            else reduceToBuildTransitions++;
        }

        if (!next.goalId().equals(observedGoalId)) {
            if (observedGoalId != null && currentPauseStartTick >= 0) {
                closePauseIfNeeded(next.updatedTick(), true);
            }
            observedGoalId = next.goalId();
            currentGoalMaxProgress = 0;
            currentGoalLastProgressTick = next.activatedTick() >= 0
                    ? next.activatedTick() : next.createdTick();
            currentGoalAllowedProposals = 0;
            currentGoalDeadWarned = false;
            currentGoalStalledWarned = false;
            currentPauseStartTick = -1;
            currentPauseFirstResolvedTick = -1;
            currentPauseCause = "RISK_UNKNOWN";
            currentPauseFallback = false;
            lastPauseConditionResolved = false;
            lastPauseConditionTick = Long.MIN_VALUE;
        }

        GoalState priorState = observedGoalState;
        observedGoalState = next.state();
        endingGoalState = next.state().name();
        endingGoalId = next.goalId();
        switch (next.state()) {
            case CREATED -> {
                goalsCreated++;
                if (next.goalType() == GoalType.BUILD_POSITION) buildGoalsCreated++;
                else reduceGoalsCreated++;
            }
            case ACTIVE -> {
                if (priorState == GoalState.PAUSED) {
                    resumedGoals++;
                    // Paused time is not an active no-progress interval. Start a
                    // fresh active-stall window when the existing goal resumes.
                    currentGoalLastProgressTick = next.updatedTick();
                    if (currentPauseStartTick >= 0) {
                        longestPausedTicks = Math.max(longestPausedTicks,
                                next.updatedTick() - currentPauseStartTick);
                    }
                    if (currentPauseFirstResolvedTick >= 0) {
                        longestResolvedToResumeTicks = Math.max(longestResolvedToResumeTicks,
                                next.updatedTick() - currentPauseFirstResolvedTick);
                    }
                    closePauseIfNeeded(next.updatedTick(), true);
                    pauseConditionResolvedAtEnd = false;
                    currentPauseCause = "RISK_UNKNOWN";
                    currentPauseFallback = false;
                }
            }
            case PAUSED -> {
                pausedGoals++;
                riskPauseCount++;
                currentPauseStartTick = next.updatedTick();
                currentPauseFirstResolvedTick = -1;
                pauseConditionResolvedAtEnd = false;
                lastPauseConditionTick = Long.MIN_VALUE;
                lastPauseConditionResolved = false;
            }
            case COMPLETED -> {
                completedGoals++;
                recordTerminalDuration(next);
                closePauseIfNeeded(next.updatedTick(), true);
                pauseConditionResolvedAtEnd = false;
            }
            case ABORTED -> {
                abortedGoals++;
                recordTerminalDuration(next);
                closePauseIfNeeded(next.updatedTick(), true);
                pauseConditionResolvedAtEnd = false;
            }
            case FAILED -> {
                failedGoals++;
                recordTerminalDuration(next);
                closePauseIfNeeded(next.updatedTick(), true);
                pauseConditionResolvedAtEnd = false;
            }
        }
        if (next.isTerminal()) recordGoalTerminal(next.goalId(), next.updatedTick());
    }

    /** Records whether the existing risk recovery predicate is currently satisfied. */
    public synchronized void recordPauseCondition(int tick, boolean resolved) {
        if (observedGoalState != GoalState.PAUSED) return;
        if (lastPauseConditionTick == tick) {
            if (lastPauseConditionResolved == resolved) return;
            if (lastPauseConditionResolved) {
                pauseResolvedChecks--;
                resolvedPauseStillPausedTicks--;
                if (currentPauseFirstResolvedTick == tick) currentPauseFirstResolvedTick = -1;
            }
            if (resolved) {
                pauseResolvedChecks++;
                resolvedPauseStillPausedTicks++;
                if (currentPauseFirstResolvedTick < 0) currentPauseFirstResolvedTick = tick;
            }
            lastPauseConditionResolved = resolved;
            pauseConditionResolvedAtEnd = resolved;
            return;
        }
        lastPauseConditionTick = tick;
        lastPauseConditionResolved = resolved;
        pauseConditionChecks++;
        pauseConditionResolvedAtEnd = resolved;
        if (resolved) {
            pauseResolvedChecks++;
            resolvedPauseStillPausedTicks++;
            if (currentPauseFirstResolvedTick < 0) currentPauseFirstResolvedTick = tick;
        }
        lastTick = Math.max(lastTick, tick);
    }

    /** Records the cause that will be attached to the next canonical pause interval. */
    public synchronized void recordRiskPauseCause(int tick, String goalId, String cause) {
        if (goalId == null || (observedGoalId != null && !goalId.equals(observedGoalId))) return;
        currentPauseCause = normalizePauseCause(cause);
        lastTick = Math.max(lastTick, tick);
    }

    /** Records risk state without exposing private Goal/Risk data to formal UI. */
    public synchronized void recordRiskEvaluation(
            int tick,
            String goalId,
            String reasonCode,
            boolean resolved,
            boolean fallbackActive) {
        if (goalId == null || (observedGoalId != null && !goalId.equals(observedGoalId))) return;
        String normalizedCause = normalizePauseCause(reasonCode);
        if (!"NONE".equals(normalizedCause)
                && (!"RISK_PAUSE_FALLBACK".equals(normalizedCause)
                        || "RISK_UNKNOWN".equals(currentPauseCause))) {
            currentPauseCause = normalizedCause;
        }
        currentPauseFallback = currentPauseFallback || fallbackActive;
        if (observedGoalState == GoalState.PAUSED) {
            recordPauseCondition(tick, resolved);
        } else {
            lastTick = Math.max(lastTick, tick);
        }
    }

    /**
     * Records the full risk evidence used by the validation harness. The
     * legacy overload above remains for compatibility with focused unit tests.
     */
    public synchronized void recordRiskEvaluation(
            int tick,
            String goalId,
            RiskRecoveryPolicy.Evaluation evaluation,
            StockMainAction.model.bot.MarketSnapshot snapshot) {
        if (evaluation == null || snapshot == null) return;
        recordRiskEvaluation(tick, goalId, evaluation.reasonCode(),
                evaluation.resolved(), evaluation.fallbackActive());
        if (goalId == null || (observedGoalId != null && !goalId.equals(observedGoalId))) return;
        KevinRiskTrace trace = KevinRiskTrace.from(
                tick, goalId, observedGoalState, evaluation, snapshot);
        if (!riskTrace.isEmpty()) {
            KevinRiskTrace previous = riskTrace.get(riskTrace.size() - 1);
            if (previous.tick() == tick && previous.goalId().equals(trace.goalId())) {
                riskTrace.set(riskTrace.size() - 1, trace);
                return;
            }
        }
        if (riskTrace.size() >= MAX_RISK_TRACES) riskTrace.remove(0);
        riskTrace.add(trace);
    }

    /** Records the canonical risk port without exposing it to formal UI. */
    public synchronized void recordRiskEvaluation(
            int tick,
            String goalId,
            RiskAssessment assessment,
            StockMainAction.model.bot.MarketSnapshot snapshot) {
        if (assessment == null) return;
        RiskRecoveryPolicy.Evaluation legacy = new RiskRecoveryPolicy.Evaluation(
                RiskRecoveryPolicy.State.valueOf(assessment.state().name()),
                RiskRecoveryPolicy.Cause.valueOf(assessment.cause().name()),
                assessment.riskActive(), assessment.defensiveRequired(),
                assessment.recoverySafe(), assessment.resolved(), assessment.fallbackActive(),
                assessment.stableTicks(), assessment.pauseAgeTicks(), assessment.stopDistance(),
                assessment.reasonCode());
        recordRiskEvaluation(tick, goalId, legacy, snapshot);
    }

    public synchronized void recordDecision(
            int tick,
            Optional<AgentGoal> goal,
            ExecutionProposal proposal,
            boolean strategyCalled) {
        recordDecision(tick, goal, proposal, strategyCalled, null);
    }

    /** Records the existing summary trace plus optional single-pass source evidence. */
    public synchronized void recordDecision(
            int tick,
            Optional<AgentGoal> goal,
            ExecutionProposal proposal,
            boolean strategyCalled,
            KevinActionabilityTrace actionability) {
        decisionTicks++;
        lastTick = Math.max(lastTick, tick);
        if (strategyCalled) strategyCycles++;
        ExecutionProposal value = proposal == null
                ? ExecutionProposal.hold("missing proposal") : proposal;
        BotDecision.Action legacySourceAction =
                LegacyBotDecisionTacticalAdapter.toLegacyAction(value.sourceAction());
        switch (legacySourceAction) {
            case BUY -> buyDecisions++;
            case SELL -> sellDecisions++;
            case HOLD -> holdDecisions++;
        }
        if (value.disposition() == ExecutionProposal.Disposition.RISK_OVERRIDE) {
            riskOverrideDecisions++;
            if (defensiveDecisionTicks.size() >= MAX_RISK_TRACES) {
                defensiveDecisionTicks.remove(defensiveDecisionTicks.iterator().next());
            }
            defensiveDecisionTicks.add(tick);
        } else if (legacySourceAction == BotDecision.Action.BUY
                || legacySourceAction == BotDecision.Action.SELL) {
            normalDirectionalDecisions++;
        }
        if (value.disposition() == ExecutionProposal.Disposition.WAIT) waitDecisions++;
        if (value.disposition() == ExecutionProposal.Disposition.BLOCKED_BY_GOAL) {
            blockedByGoalDecisions++;
        }
        switch (value.style()) {
            case PASSIVE -> passiveStyleProposals++;
            case NORMAL -> normalStyleProposals++;
            case AGGRESSIVE -> aggressiveStyleProposals++;
            case DEFENSIVE -> defensiveStyleProposals++;
        }
        switch (value.urgency()) {
            case DEFERRED -> deferredUrgencyProposals++;
            case NORMAL -> normalUrgencyProposals++;
            case URGENT -> urgentUrgencyProposals++;
            case EMERGENCY -> emergencyUrgencyProposals++;
        }
        if ("RISK_PAUSE_FALLBACK".equals(value.reasonCode())) riskFallbackDecisions++;
        lastDecisionTraceTick = tick;
        lastDecisionDisposition = value.disposition();
        OrderIntent firstIntent = value.intents().isEmpty() ? null : value.intents().get(0);
        KevinDecisionTrace trace = new KevinDecisionTrace(
                tick,
                goal.map(AgentGoal::goalId).orElse(""),
                goal.map(AgentGoal::goalType).orElse(null),
                goal.map(AgentGoal::state).orElse(null),
                value.disposition(),
                legacySourceAction,
                value.urgency(),
                value.style(),
                value.reasonCode(),
                value.intents().size(),
                firstIntent == null ? null : firstIntent.side(),
                firstIntent == null ? null : firstIntent.type(),
                firstIntent == null ? 0 : firstIntent.quantity(),
                firstIntent == null ? 0.0 : firstIntent.price());
        if (decisionTrace.size() >= MAX_DECISION_TRACES) decisionTrace.remove(0);
        decisionTrace.add(trace);
        if (actionability != null) {
            if (actionabilityTrace.size() >= MAX_ACTIONABILITY_TRACES) {
                actionabilityTrace.remove(0);
            }
            actionabilityTrace.add(actionability.withSequence(decisionTicks));
        }
        if (value.disposition() == ExecutionProposal.Disposition.ALLOWED) {
            allowedProposals++;
            allowedIntents += value.intents().size();
            if (goal.isPresent() && goal.get().goalId().equals(observedGoalId)) {
                currentGoalAllowedProposals++;
            }
        }
    }

    /** Records bounded Kevin cadence evidence without exposing it to the UI. */
    public synchronized void recordCadence(KevinCadenceTrace trace) {
        if (trace == null) return;
        int existing = -1;
        for (int index = cadenceTrace.size() - 1; index >= 0; index--) {
            KevinCadenceTrace candidate = cadenceTrace.get(index);
            if (candidate.tick() == trace.tick() && candidate.goalId().equals(trace.goalId())) {
                existing = index;
                break;
            }
        }
        if (existing >= 0) {
            cadenceTrace.set(existing, trace);
            lastTick = Math.max(lastTick, trace.tick());
            return;
        }
        if (trace.sourceEvaluated()) sourceEvaluations++;
        if (!trace.sourceAllowed()) {
            if (trace.gate() == KevinCadencePolicy.Gate.TRADE_COOLDOWN) {
                sourceSkippedByTradeCooldown++;
            } else if (trace.gate() == KevinCadencePolicy.Gate.TACTICAL_RECHECK_DELAY) {
                sourceSkippedByCadence++;
            }
        }
        if (cadenceTrace.size() >= MAX_CADENCE_TRACES) cadenceTrace.remove(0);
        cadenceTrace.add(trace);
        lastTick = Math.max(lastTick, trace.tick());
    }

    /** Records one Kevin-only per-tick attribution observation. */
    public synchronized void recordReentryAttribution(KevinReentryAttributionTrace trace) {
        if (trace == null) return;
        for (int index = reentryAttributionTrace.size() - 1; index >= 0; index--) {
            KevinReentryAttributionTrace candidate = reentryAttributionTrace.get(index);
            if (candidate.tick() == trace.tick() && candidate.goalId().equals(trace.goalId())) {
                reentryAttributionTrace.set(index, trace.withSequence(candidate.sequence()));
                lastTick = Math.max(lastTick, trace.tick());
                return;
            }
        }
        KevinReentryAttributionTrace value = trace.withSequence(nextReentrySequence++);
        if (reentryAttributionTrace.size() >= MAX_REENTRY_ATTRIBUTION_TRACES) {
            reentryAttributionTrace.remove(0);
        }
        reentryAttributionTrace.add(value);
        lastTick = Math.max(lastTick, trace.tick());
    }

    /** Updates the deadlines after a cadence outcome has been committed. */
    public synchronized void recordReentryCadenceState(
            int tick,
            String goalId,
            int recheckNotBeforeTick,
            int tradeCooldownUntilTick,
            int rejectionBackoffUntilTick,
            int sourceCommittedCooldownUntilTick) {
        String normalizedGoalId = goalId == null ? "" : goalId.strip();
        for (int index = reentryAttributionTrace.size() - 1; index >= 0; index--) {
            KevinReentryAttributionTrace trace = reentryAttributionTrace.get(index);
            if (trace.tick() == tick && trace.goalId().equals(normalizedGoalId)) {
                reentryAttributionTrace.set(index, trace.withCadenceState(
                        recheckNotBeforeTick, tradeCooldownUntilTick,
                        rejectionBackoffUntilTick, sourceCommittedCooldownUntilTick));
                break;
            }
        }
        for (int index = acceptedOrderTrace.size() - 1; index >= 0; index--) {
            KevinAcceptedOrderTrace trace = acceptedOrderTrace.get(index);
            if (trace.acceptedTick() == tick && trace.goalId().equals(normalizedGoalId)) {
                boolean fallback = trace.sourceSuggestedCooldownTicks() <= 0
                        && tradeCooldownUntilTick > tick;
                int effectiveDeadline = tradeCooldownUntilTick > tick
                        ? tradeCooldownUntilTick : sourceCommittedCooldownUntilTick;
                acceptedOrderTrace.set(index, trace.withCadenceState(effectiveDeadline, fallback));
            }
        }
        lastTick = Math.max(lastTick, tick);
    }

    public synchronized void recordExecution(OrderIntent intent, StrategyExecutionResult result, int tick) {
        if (intent == null) return;
        orderAttempts++;
        lastTick = Math.max(lastTick, tick);
        KevinActionabilityTrace actionability = latestActionabilityTrace(tick, intent);
        if (result != null && result.accepted()) {
            submittedOrders++;
            if (intent.type() == OrderType.LIMIT && result.submission() != null
                    && result.submission().orderId() != null) {
                if (trackedLimitOrderIds.size() < MAX_TRACKED_LIMIT_ORDERS) {
                    trackedLimitOrderIds.add(result.submission().orderId());
                }
            }
            if (lastSubmittedTick != tick) {
                submittedTicks++;
                lastSubmittedTick = tick;
            }
            if (result.execution() != null && result.execution().filledVolume() > 0) {
                immediateFilledOrders++;
                if (result.execution().isPartiallyFilled()) partialFills++;
            }
            if (lastDecisionTraceTick == tick
                    && lastDecisionDisposition == ExecutionProposal.Disposition.RISK_OVERRIDE) {
                defensiveOrders++;
            }
            if (actionability != null) {
                replaceActionabilityTrace(actionability.withExecution(
                        true, true, result.failureReason(),
                        result.submission() == null ? "" : result.submission().orderId(),
                        result.execution() != null && result.execution().filledVolume() > 0,
                        result.execution() == null ? 0 : Math.max(0, result.execution().filledVolume())));
            }
            updateReentryExecution(tick, true, true, result.failureReason(),
                    result.submission() == null ? "" : result.submission().orderId(),
                    result.execution() != null && result.execution().filledVolume() > 0,
                    result.execution() == null ? 0 : Math.max(0, result.execution().filledVolume()));
            recordAcceptedLimit(intent, result, tick);
        } else {
            rejectedOrders++;
            if (actionability != null) {
                replaceActionabilityTrace(actionability.withExecution(
                        true, false, result == null ? "missing execution result" : result.failureReason(),
                        "", false, 0));
            }
            updateReentryExecution(tick, true, false,
                    result == null ? "missing execution result" : result.failureReason(),
                    "", false, 0);
        }
    }

    public synchronized void recordCommittedTransaction(
            Transaction transaction,
            TransactionAttribution attribution,
            int tick) {
        if (transaction == null) return;
        int volume = transaction.isMarketOrder() ? transaction.getActualVolume() : transaction.getVolume();
        if (volume <= 0 || !Double.isFinite(transaction.getPrice()) || transaction.getPrice() <= 0.0) return;
        marketTransactions++;
        marketVolume += volume;
        marketMinPrice = Double.isNaN(marketMinPrice)
                ? transaction.getPrice() : Math.min(marketMinPrice, transaction.getPrice());
        marketMaxPrice = Double.isNaN(marketMaxPrice)
                ? transaction.getPrice() : Math.max(marketMaxPrice, transaction.getPrice());
        lastTick = Math.max(lastTick, tick);
        if (attribution == null) return;
        boolean kevinBuyer = attribution.buyerAgentId().filter("actor.kevin"::equals).isPresent();
        boolean kevinSeller = attribution.sellerAgentId().filter("actor.kevin"::equals).isPresent();
        if (kevinBuyer || kevinSeller) {
            committedKevinTransactions++;
            markFillTick(tick);
            if (kevinBuyer) kevinBuyVolume += volume;
            if (kevinSeller) kevinSellVolume += volume;
            if ((kevinBuyer || kevinSeller) && defensiveDecisionTicks.contains(tick)) {
                defensiveFills++;
            }
            if (kevinBuyer) markTrackedOrderFilled(transaction.getBuyOrder());
            if (kevinSeller) markTrackedOrderFilled(transaction.getSellOrder());
            if (kevinBuyer) recordAcceptedOrderFill(transaction.getBuyOrder(), tick, volume);
            if (kevinSeller) recordAcceptedOrderFill(transaction.getSellOrder(), tick, volume);
            if (kevinBuyer) recordActionabilityFill(tick, OrderSide.BUY, transaction.getBuyOrder(), volume);
            if (kevinSeller) recordActionabilityFill(tick, OrderSide.SELL, transaction.getSellOrder(), volume);
            if (kevinBuyer) updateReentryFill(tick, transaction.getBuyOrder(), volume);
            if (kevinSeller) updateReentryFill(tick, transaction.getSellOrder(), volume);
        }
    }

    /** Compares tracked limit orders with the current book to identify cancellations. */
    public synchronized void recordOpenOrderIds(Collection<String> openOrderIds, int tick) {
        Set<String> current = openOrderIds == null ? Set.of() : new HashSet<>(openOrderIds);
        trackedLimitOrderIds.removeIf(orderId -> {
            if (current.contains(orderId)) return false;
            KevinActionabilityTrace trace = actionabilityTrace.stream()
                    .filter(candidate -> orderId.equals(candidate.submittedOrderId()))
                    .findFirst().orElse(null);
            if (trace != null && trace.committedFillVolume() == 0) {
                replaceActionabilityTrace(trace.withCancelledAfterSubmission());
            }
            recordAcceptedOrderCancellation(orderId, tick);
            updateReentryCancellation(tick, orderId);
            cancelledOrders++;
            return true;
        });
        lastTick = Math.max(lastTick, tick);
    }

    public synchronized void recordAccountObservation(int tick, double price, RetailInvestorAI owner) {
        if (owner == null || owner.getAccount() == null || !Double.isFinite(price) || price <= 0.0) return;
        recordAccountObservation(tick, price, owner.getAccount().snapshot());
    }

    /** Runtime boundary overload; receives only the immutable account snapshot. */
    public synchronized void recordAccountObservation(
            int tick, double price, AccountSnapshot account) {
        if (account == null || !Double.isFinite(price) || price <= 0.0) return;
        endingPrice = price;
        endingAvailableCash = account.availableCashCents() / 100.0;
        endingTotalCash = account.totalCashCents() / 100.0;
        endingShares = account.totalStocks();
        endingAssets = endingTotalCash + endingShares * price;
        if (Double.isFinite(endingAssets)) {
            if (!Double.isFinite(peakAssets)) peakAssets = endingAssets;
            peakAssets = Math.max(peakAssets, endingAssets);
            if (peakAssets > 0.0) {
                maxDrawdown = Math.max(maxDrawdown,
                        Math.max(0.0, (peakAssets - endingAssets) / peakAssets));
            }
        }
        lastTick = Math.max(lastTick, tick);
    }

    public synchronized void recordGoalProgress(AgentGoal goal, GoalProgress progress, int tick) {
        if (goal == null || progress == null || !goal.goalId().equals(observedGoalId)) return;
        lastTick = Math.max(lastTick, tick);
        if (progress.progressShares() > currentGoalMaxProgress) {
            currentGoalMaxProgress = progress.progressShares();
            currentGoalLastProgressTick = tick;
        }
        if (goal.state() == GoalState.ACTIVE && currentGoalLastProgressTick >= 0) {
            long noProgress = Math.max(0L, (long) tick - currentGoalLastProgressTick);
            if (noProgress > maxActiveNoProgressTicks) {
                maxActiveNoProgressTicks = noProgress;
                stalledGoalId = goal.goalId();
            }
            if (noProgress > WARNING_TICKS && !currentGoalStalledWarned) {
                stalledGoalWarnings++;
                stalledGoalId = goal.goalId();
                currentGoalStalledWarned = true;
            }
            // Use the current active no-progress window rather than calendar
            // age, because risk-paused ticks are measured separately.
            if (noProgress > WARNING_TICKS && progress.progressShares() == 0
                    && currentGoalAllowedProposals == 0 && !currentGoalDeadWarned) {
                deadGoalWarnings++;
                deadGoalId = goal.goalId();
                currentGoalDeadWarned = true;
            }
        }
    }

    public synchronized void recordEndState(AgentGoal goal, GoalProgress progress, int tick) {
        lastTick = Math.max(lastTick, tick);
        if (goal == null) {
            activeGoalAtEnd = false;
            pausedAtEnd = false;
            pausedTicksAtEnd = 0;
            endingGoalState = "NONE";
            return;
        }
        endingGoalState = goal.state().name();
        activeGoalAtEnd = goal.state() == GoalState.ACTIVE || goal.state() == GoalState.PAUSED;
        pausedAtEnd = goal.state() == GoalState.PAUSED;
        pausedTicksAtEnd = pausedAtEnd && currentPauseStartTick >= 0
                ? Math.max(0L, (long) tick - currentPauseStartTick) : 0L;
        if (goal.state() == GoalState.ACTIVE && currentGoalLastProgressTick >= 0) {
            activeNoProgressTicksAtEnd = Math.max(0L,
                    (long) tick - currentGoalLastProgressTick);
            if (activeNoProgressTicksAtEnd > maxActiveNoProgressTicks) {
                maxActiveNoProgressTicks = activeNoProgressTicksAtEnd;
                stalledGoalId = goal.goalId();
            }
            if (activeNoProgressTicksAtEnd > WARNING_TICKS && !currentGoalStalledWarned) {
                stalledGoalWarnings++;
                stalledGoalId = goal.goalId();
                currentGoalStalledWarned = true;
            }
            if (activeNoProgressTicksAtEnd > WARNING_TICKS && progress != null
                    && progress.progressShares() == 0
                    && currentGoalAllowedProposals == 0 && !currentGoalDeadWarned) {
                deadGoalWarnings++;
                deadGoalId = goal.goalId();
                currentGoalDeadWarned = true;
            }
        }
    }

    public synchronized KevinGoalDiagnosticsSnapshot snapshot(int goalHistorySize) {
        return new KevinGoalDiagnosticsSnapshot(
                decisionTicks, strategyCycles, buyDecisions, sellDecisions, holdDecisions,
                normalDirectionalDecisions, blockedByGoalDecisions, allowedProposals, allowedIntents,
                riskOverrideDecisions, orderAttempts, submittedOrders, rejectedOrders,
                cancelledOrders, immediateFilledOrders, partialFills, submittedTicks, fillTicks,
                committedKevinTransactions, kevinBuyVolume, kevinSellVolume,
                marketTransactions, marketVolume, marketMinPrice, marketMaxPrice, endingPrice,
                goalsCreated, buildGoalsCreated, reduceGoalsCreated, completedGoals, abortedGoals,
                pausedGoals, resumedGoals, failedGoals, buildToReduceTransitions, reduceToBuildTransitions,
                maxGoalDurationTicks,
                completedGoalCount == 0 ? 0.0 : (double) completedGoalDurationTotal / completedGoalCount,
                maxActiveNoProgressTicks, activeNoProgressTicksAtEnd, deadGoalWarnings,
                stalledGoalWarnings, riskPauseCount, pauseConditionChecks, pauseResolvedChecks,
                resolvedPauseStillPausedTicks, longestResolvedToResumeTicks, longestPausedTicks,
                pausedTicksAtEnd, pausedAtEnd, activeGoalAtEnd, endingGoalState,
                pauseConditionResolvedAtEnd, endingGoalId, longestGoalId, deadGoalId, stalledGoalId,
                endingAvailableCash, endingTotalCash,
                endingShares, endingAssets, peakAssets, maxDrawdown, goalHistorySize, lastTick,
                waitDecisions, passiveStyleProposals, normalStyleProposals, aggressiveStyleProposals,
                defensiveStyleProposals, deferredUrgencyProposals, normalUrgencyProposals,
                urgentUrgencyProposals, emergencyUrgencyProposals, riskFallbackDecisions,
                 pauseIntervalsSnapshot(), defensiveOrders, defensiveFills,
                 List.copyOf(decisionTrace), List.copyOf(riskTrace), List.copyOf(actionabilityTrace),
                sourceEvaluations, sourceSkippedByCadence, sourceSkippedByTradeCooldown,
                 List.copyOf(cadenceTrace), List.copyOf(reentryAttributionTrace),
                 List.copyOf(acceptedOrderTrace));
    }

    /** Adds lifecycle evidence for an accepted LIMIT submission. */
    private void recordAcceptedLimit(
            OrderIntent intent, StrategyExecutionResult result, int tick) {
        if (intent == null || result == null || !result.accepted()
                || intent.type() != OrderType.LIMIT || result.submission() == null
                || result.submission().orderId() == null
                || result.submission().orderId().isBlank()) return;
        String orderId = result.submission().orderId();
        for (KevinAcceptedOrderTrace existing : acceptedOrderTrace) {
            if (existing.orderId().equals(orderId)) return;
        }
        KevinReentryAttributionTrace attribution = latestReentryTrace(tick);
        String goalId = attribution == null ? "" : attribution.goalId();
        GoalType goalType = attribution == null ? null : attribution.goalType();
        ExecutionUrgency urgency = attribution == null ? ExecutionUrgency.NORMAL : attribution.urgency();
        ExecutionStyle style = attribution == null ? ExecutionStyle.NORMAL : attribution.style();
        ExecutionProposal.Disposition disposition = attribution == null
                ? ExecutionProposal.Disposition.ALLOWED : attribution.disposition();
        int sourceSuggested = attribution == null ? 0 : attribution.sourceSuggestedCooldownTicks();
        int sourceDeadline = attribution == null ? 0 : attribution.sourceCommittedCooldownUntilTick();
        if (acceptedOrderTrace.size() >= MAX_ACCEPTED_ORDER_TRACES) acceptedOrderTrace.remove(0);
        acceptedOrderTrace.add(new KevinAcceptedOrderTrace(
                orderId, tick, goalId, goalType, intent.side(), intent.type(), intent.quantity(),
                intent.price(), urgency, style, disposition, sourceSuggested, sourceDeadline,
                sourceSuggested <= 0 && sourceDeadline > tick, -1, 0, -1, "OPEN"));
    }

    private void updateReentryExecution(
            int tick, boolean attempted, boolean accepted, String failureReason, String orderId,
            boolean immediateFilled, int immediateFilledVolume) {
        KevinReentryAttributionTrace trace = latestReentryTrace(tick);
        if (trace == null) return;
        replaceReentryTrace(trace.withExecution(attempted, accepted, failureReason, orderId,
                immediateFilled, immediateFilledVolume));
    }

    private void updateReentryFill(int tick, Order order, int volume) {
        if (volume <= 0) return;
        KevinReentryAttributionTrace match = null;
        String orderId = order == null ? "" : order.getId();
        if (!orderId.isBlank()) {
            for (int index = reentryAttributionTrace.size() - 1; index >= 0; index--) {
                KevinReentryAttributionTrace candidate = reentryAttributionTrace.get(index);
                if (orderId.equals(candidate.submittedOrderId())) {
                    match = candidate;
                    break;
                }
            }
        }
        if (match == null) match = latestReentryTrace(tick);
        if (match != null) replaceReentryTrace(match.withCommittedFill(volume));
    }

    private void updateReentryCancellation(int tick, String orderId) {
        if (orderId == null || orderId.isBlank()) return;
        for (int index = reentryAttributionTrace.size() - 1; index >= 0; index--) {
            KevinReentryAttributionTrace trace = reentryAttributionTrace.get(index);
            if (orderId.equals(trace.submittedOrderId())) {
                reentryAttributionTrace.set(index, trace.withCancelledAfterSubmission());
                return;
            }
        }
    }

    private void recordAcceptedOrderFill(Order order, int tick, int volume) {
        if (order == null || volume <= 0) return;
        String orderId = order.getId();
        for (int index = acceptedOrderTrace.size() - 1; index >= 0; index--) {
            KevinAcceptedOrderTrace trace = acceptedOrderTrace.get(index);
            if (orderId.equals(trace.orderId())) {
                boolean fullyFilled = order.getStatus() == OrderStatus.FILLED || order.getVolume() == 0;
                acceptedOrderTrace.set(index, trace.withFill(tick, volume, fullyFilled));
                return;
            }
        }
    }

    private void recordAcceptedOrderCancellation(String orderId, int tick) {
        if (orderId == null || orderId.isBlank()) return;
        for (int index = acceptedOrderTrace.size() - 1; index >= 0; index--) {
            KevinAcceptedOrderTrace trace = acceptedOrderTrace.get(index);
            if (orderId.equals(trace.orderId())) {
                acceptedOrderTrace.set(index, trace.withCancelled(tick));
                return;
            }
        }
    }

    private KevinReentryAttributionTrace latestReentryTrace(int tick) {
        for (int index = reentryAttributionTrace.size() - 1; index >= 0; index--) {
            KevinReentryAttributionTrace trace = reentryAttributionTrace.get(index);
            if (trace.tick() == tick) return trace;
        }
        return null;
    }

    private void replaceReentryTrace(KevinReentryAttributionTrace replacement) {
        if (replacement == null) return;
        for (int index = reentryAttributionTrace.size() - 1; index >= 0; index--) {
            if (reentryAttributionTrace.get(index).sequence() == replacement.sequence()) {
                reentryAttributionTrace.set(index, replacement);
                return;
            }
        }
    }

    private void recordGoalTerminal(String goalId, int tick) {
        if (goalId == null || goalId.isBlank() || tick < 0) return;
        for (int index = 0; index < reentryAttributionTrace.size(); index++) {
            KevinReentryAttributionTrace trace = reentryAttributionTrace.get(index);
            if (goalId.equals(trace.goalId()) && trace.goalTerminalTick() < 0) {
                reentryAttributionTrace.set(index, trace.withGoalTerminalTick(tick));
            }
        }
    }

    private KevinActionabilityTrace latestActionabilityTrace(int tick, OrderIntent intent) {
        for (int index = actionabilityTrace.size() - 1; index >= 0; index--) {
            KevinActionabilityTrace trace = actionabilityTrace.get(index);
            if (trace.tick() != tick || trace.executionAttempted()) continue;
            if (trace.intentSide() == intent.side() && trace.intentType() == intent.type()) {
                return trace;
            }
        }
        return null;
    }

    private void replaceActionabilityTrace(KevinActionabilityTrace replacement) {
        if (replacement == null) return;
        for (int index = actionabilityTrace.size() - 1; index >= 0; index--) {
            if (actionabilityTrace.get(index).sequence() == replacement.sequence()) {
                actionabilityTrace.set(index, replacement);
                return;
            }
        }
    }

    private void recordActionabilityFill(int tick, OrderSide side, Order order, int volume) {
        if (volume <= 0) return;
        String orderId = order == null ? "" : order.getId();
        KevinActionabilityTrace match = null;
        for (int index = actionabilityTrace.size() - 1; index >= 0; index--) {
            KevinActionabilityTrace candidate = actionabilityTrace.get(index);
            if (candidate.tick() != tick || candidate.intentSide() != side
                    || candidate.intentCount() <= 0) continue;
            if (!orderId.isBlank() && orderId.equals(candidate.submittedOrderId())) {
                match = candidate;
                break;
            }
            if (match == null && (candidate.intentType() == OrderType.MARKET
                    || candidate.submittedOrderId().isBlank())) {
                match = candidate;
            }
        }
        if (match != null) replaceActionabilityTrace(match.withCommittedFill(volume));
    }

    private void recordTerminalDuration(AgentGoal goal) {
        if (goal.activatedTick() < 0) return;
        long duration = Math.max(0L, (long) goal.updatedTick() - goal.activatedTick());
        if (duration > maxGoalDurationTicks) {
            maxGoalDurationTicks = duration;
            longestGoalId = goal.goalId();
        }
        if (goal.state() == GoalState.COMPLETED) {
            completedGoalDurationTotal += duration;
            completedGoalCount++;
        }
    }

    private void closePauseIfNeeded(int endTick, boolean closed) {
        if (currentPauseStartTick >= 0) {
            int safeEndTick = Math.max(currentPauseStartTick, endTick);
            long duration = Math.max(0L, (long) safeEndTick - currentPauseStartTick);
            longestPausedTicks = Math.max(longestPausedTicks, duration);
            if (observedGoalId != null && pauseIntervals.size() < MAX_PAUSE_INTERVALS) {
                pauseIntervals.add(new RiskPauseInterval(
                        observedGoalId,
                        currentPauseStartTick,
                        safeEndTick,
                        currentPauseCause,
                        closed,
                        currentPauseFallback));
            }
            currentPauseStartTick = -1;
            currentPauseFirstResolvedTick = -1;
            currentPauseCause = "RISK_UNKNOWN";
            currentPauseFallback = false;
            lastPauseConditionResolved = false;
        }
    }

    private List<RiskPauseInterval> pauseIntervalsSnapshot() {
        List<RiskPauseInterval> result = new ArrayList<>(pauseIntervals);
        if (currentPauseStartTick >= 0 && observedGoalId != null) {
            int endTick = Math.max(currentPauseStartTick, (int) Math.min(Integer.MAX_VALUE, lastTick));
            result.add(new RiskPauseInterval(
                    observedGoalId,
                    currentPauseStartTick,
                    endTick,
                    currentPauseCause,
                    false,
                    currentPauseFallback));
        }
        return List.copyOf(result);
    }

    private static String normalizePauseCause(String cause) {
        if (cause == null || cause.isBlank()) return "RISK_UNKNOWN";
        return cause.strip();
    }

    private void markFillTick(int tick) {
        if (lastFillTick != tick) {
            fillTicks++;
            lastFillTick = tick;
        }
    }

    private void markTrackedOrderFilled(Order order) {
        if (order != null && order.getStatus() == StockMainAction.model.core.OrderStatus.FILLED) {
            trackedLimitOrderIds.remove(order.getId());
        }
    }
}
