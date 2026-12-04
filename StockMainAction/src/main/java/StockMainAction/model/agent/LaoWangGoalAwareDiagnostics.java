package StockMainAction.model.agent;

import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.StrategyExecutionResult;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Bounded actor-private diagnostics for the first actual GOAL_AWARE gate. */
final class LaoWangGoalAwareDiagnostics {
    private static final int MAX_TRACE = 128;
    private static final int MAX_INTERVALS = 128;
    private static final int MAX_DURATIONS = 256;

    private final String actorId;
    private final Deque<LaoWangGoalAwareTrace> trace = new ArrayDeque<>();
    private final Deque<Integer> goalLifetimes = new ArrayDeque<>();
    private final Deque<Integer> noGoalDurations = new ArrayDeque<>();
    private final Deque<CanonicalPauseInterval> pauseIntervals = new ArrayDeque<>();
    private final Map<GoalDecisionOperation, Long> operations =
            new EnumMap<>(GoalDecisionOperation.class);
    private final GoalDecisionMutationAudit mutationAudit = new GoalDecisionMutationAudit();

    private CanonicalPauseInterval openPause;
    private int noGoalStartTick = -1;
    private int lastCreateTick = -1;
    private int lastEvaluationTick = -1;
    private int lastTacticalTick = -1;
    private int lastRiskTick = -1;
    private long evaluationCount;
    private long duplicateGoalEvaluationCount;
    private long tacticalEvaluationCount;
    private long riskEvaluationCount;
    private long duplicateTacticalEvaluationCount;
    private long duplicateRiskEvaluationCount;
    private long duplicateGoalMutationCount;
    private long waitDecisions;
    private long holdDecisions;
    private long allowedDecisions;
    private long riskOverrideDecisions;
    private long orderIntentCount;
    private long acceptedOrders;
    private long rejectedOrders;
    private long fills;
    private long executionGateBlocks;
    private long sameTickOppositeGoal;
    private long antiThrashViolations;
    private long actualCompleteMutations;
    private long actualInvalidateMutations;
    private long actualAbortedMutations;
    private long actualFailedMutations;
    private long actualPauseMutations;
    private long actualResumeMutations;
    private AgentGoal currentGoal;
    private AgentGoal lastTerminalGoal;

    LaoWangGoalAwareDiagnostics(String actorId) {
        this.actorId = actorId;
        reset();
    }

    synchronized void reset() {
        trace.clear();
        goalLifetimes.clear();
        noGoalDurations.clear();
        pauseIntervals.clear();
        operations.clear();
        mutationAudit.reset();
        openPause = null;
        noGoalStartTick = -1;
        lastCreateTick = -1;
        lastEvaluationTick = -1;
        lastTacticalTick = -1;
        lastRiskTick = -1;
        evaluationCount = 0;
        duplicateGoalEvaluationCount = 0;
        tacticalEvaluationCount = 0;
        riskEvaluationCount = 0;
        duplicateTacticalEvaluationCount = 0;
        duplicateRiskEvaluationCount = 0;
        duplicateGoalMutationCount = 0;
        waitDecisions = 0;
        holdDecisions = 0;
        allowedDecisions = 0;
        riskOverrideDecisions = 0;
        orderIntentCount = 0;
        acceptedOrders = 0;
        rejectedOrders = 0;
        fills = 0;
        executionGateBlocks = 0;
        sameTickOppositeGoal = 0;
        antiThrashViolations = 0;
        actualCompleteMutations = 0;
        actualInvalidateMutations = 0;
        actualAbortedMutations = 0;
        actualFailedMutations = 0;
        actualPauseMutations = 0;
        actualResumeMutations = 0;
        currentGoal = null;
        lastTerminalGoal = null;
    }

    /** Restore-only continuation counter; diagnostics remain non-authoritative. */
    synchronized void restoreEvaluationCount(long restoredEvaluationCount) {
        if (restoredEvaluationCount < 0) {
            throw new IllegalArgumentException("evaluation count must not be negative");
        }
        evaluationCount = restoredEvaluationCount;
    }

    synchronized void recordTacticalEvaluation(int tick) {
        if (lastTacticalTick == tick) duplicateTacticalEvaluationCount++;
        else tacticalEvaluationCount++;
        lastTacticalTick = tick;
    }

    synchronized void recordRiskEvaluation(int tick) {
        if (lastRiskTick == tick) duplicateRiskEvaluationCount++;
        else riskEvaluationCount++;
        lastRiskTick = tick;
    }

    synchronized void recordDuplicateRiskEvaluation() {
        duplicateRiskEvaluationCount++;
    }

    synchronized void recordDuplicateGoalEvaluation() {
        duplicateGoalEvaluationCount++;
    }

    synchronized void recordDuplicateGoalMutation() {
        duplicateGoalMutationCount++;
    }

    synchronized void recordEvaluation(
            GoalDecision decision,
            ShadowGoal decisionGoal,
            AgentGoal actualGoal,
            TacticalAssessment tactical,
            RiskAssessment risk,
            ExecutionProposal proposal,
            boolean executionAllowed,
            LaoWangGoalDecisionCoordinator.CandidateFeasibility feasibility,
            LaoWangActualGoalMutationAdapter.MutationResult mutation) {
        int tick = decision.tick();
        if (lastEvaluationTick == tick) {
            duplicateGoalEvaluationCount++;
            return;
        }
        lastEvaluationTick = tick;
        evaluationCount++;
        operations.merge(decision.operation(), 1L, Long::sum);
        mutationAudit.recordDecision(decision, mutation);
        if (decision.sameTickOppositeGoal()) sameTickOppositeGoal++;
        if (decision.operation() == GoalDecisionOperation.CREATE) {
            if (lastCreateTick >= 0
                    && tick - lastCreateTick < LaoWangGoalDecisionCoordinator.SAME_DIRECTION_COOLDOWN_TICKS) {
                antiThrashViolations++;
            }
            lastCreateTick = tick;
            if (noGoalStartTick >= 0) {
                addNoGoalDuration(tick - noGoalStartTick);
                noGoalStartTick = -1;
            }
        } else if (decision.operation() == GoalDecisionOperation.NO_GOAL
                && noGoalStartTick < 0) {
            noGoalStartTick = tick;
        }

        switch (proposal.disposition()) {
            case WAIT -> waitDecisions++;
            case HOLD -> holdDecisions++;
            case ALLOWED -> allowedDecisions++;
            case RISK_OVERRIDE -> riskOverrideDecisions++;
            case BLOCKED_BY_GOAL -> { }
        }
        orderIntentCount += proposal.intents().size();
        if (!executionAllowed) executionGateBlocks++;
        applyMutationTrace(mutation, decision, actualGoal, risk);
        currentGoal = actualGoal;
        trace.addLast(new LaoWangGoalAwareTrace(
                tick, actualGoal, decisionGoal, decision, tactical, risk, proposal,
                executionAllowed, feasibility, mutation));
        while (trace.size() > MAX_TRACE) trace.removeFirst();
    }

    synchronized void recordBoundaryCreation(AgentGoal goal) {
        if (goal == null) return;
        mutationAudit.recordActivatedCreate(true);
        currentGoal = goal;
    }

    synchronized void recordBoundaryPendingCreateCancelled() {
        mutationAudit.cancelPendingCreate();
    }

    synchronized void recordExecutionResult(StrategyExecutionResult result) {
        if (result == null) return;
        if (result.accepted()) acceptedOrders++;
        else rejectedOrders++;
        if (result.execution() != null && result.execution().filledVolume() > 0) fills++;
    }

    synchronized void recordCurrentGoal(AgentGoal goal) {
        currentGoal = goal;
        if (goal != null && goal.isTerminal()) lastTerminalGoal = goal;
    }

    synchronized LaoWangGoalAwareDiagnosticsSnapshot snapshot(
            boolean active, int currentTick, GoalDecisionMutationAudit.Snapshot audit) {
        List<CanonicalPauseInterval> intervals = new ArrayList<>(pauseIntervals);
        if (openPause != null) intervals.add(openPause);
        while (intervals.size() > MAX_INTERVALS) intervals.remove(0);
        int openNoGoalDuration = noGoalStartTick < 0 || lastEvaluationTick < noGoalStartTick
                ? 0 : lastEvaluationTick - noGoalStartTick + 1;
        int currentLifetime = currentGoal == null || currentGoal.activatedTick() < 0
                ? 0 : Math.max(0, Math.max(lastEvaluationTick, currentTick)
                        - currentGoal.activatedTick());
        GoalDecisionMutationAudit.Snapshot effectiveAudit = audit == null
                ? mutationAudit.snapshot() : audit;
        return new LaoWangGoalAwareDiagnosticsSnapshot(
                actorId, active, evaluationCount, duplicateGoalEvaluationCount,
                tacticalEvaluationCount, riskEvaluationCount,
                duplicateTacticalEvaluationCount, duplicateRiskEvaluationCount,
                duplicateGoalMutationCount, effectiveAudit.totalMismatches(),
                value(GoalDecisionOperation.NO_GOAL), value(GoalDecisionOperation.CREATE),
                value(GoalDecisionOperation.KEEP), value(GoalDecisionOperation.INVALIDATE),
                value(GoalDecisionOperation.PAUSE), value(GoalDecisionOperation.RESUME),
                effectiveAudit.completionDecisions(), effectiveAudit.actualCreates(),
                actualCompleteMutations, actualInvalidateMutations, actualAbortedMutations,
                actualFailedMutations, actualPauseMutations, actualResumeMutations,
                waitDecisions, holdDecisions, allowedDecisions,
                riskOverrideDecisions, orderIntentCount, acceptedOrders, rejectedOrders,
                fills, executionGateBlocks, sameTickOppositeGoal, antiThrashViolations,
                List.copyOf(goalLifetimes), List.copyOf(noGoalDurations),
                List.copyOf(intervals), List.copyOf(trace), currentGoal, lastTerminalGoal,
                openNoGoalDuration, currentLifetime, effectiveAudit);
    }

    synchronized GoalDecisionMutationAudit.Snapshot mutationAuditSnapshot() {
        return mutationAudit.snapshot();
    }

    private void applyMutationTrace(
            LaoWangActualGoalMutationAdapter.MutationResult mutation,
            GoalDecision decision, AgentGoal actualGoal, RiskAssessment risk) {
        switch (mutation.kind()) {
            case COMPLETED -> {
                actualCompleteMutations++;
                addLifetime(actualGoal);
                closePause(decision.tick(), true);
                lastTerminalGoal = actualGoal;
            }
            case INVALIDATED -> {
                actualInvalidateMutations++;
                if (actualGoal != null && actualGoal.state() == GoalState.ABORTED) {
                    actualAbortedMutations++;
                } else if (actualGoal != null && actualGoal.state() == GoalState.FAILED) {
                    actualFailedMutations++;
                }
                addLifetime(actualGoal);
                closePause(decision.tick(), false);
                lastTerminalGoal = actualGoal;
            }
            case PAUSED -> {
                actualPauseMutations++;
                openPause = new CanonicalPauseInterval(
                        actualGoal.goalId(), decision.tick(), -1,
                        decision.reason(), 0, risk.fallbackActive(), false);
            }
            case RESUMED -> {
                actualResumeMutations++;
                closePause(decision.tick(), true);
            }
            case NONE, CREATE_SCHEDULED, CREATED -> {
                if (actualGoal != null && actualGoal.state() == GoalState.PAUSED
                        && openPause != null) {
                    openPause = openPause.withTick(
                            decision.tick(), risk.defensiveRequired(), risk.fallbackActive());
                }
            }
        }
    }

    private void closePause(int tick, boolean resolved) {
        if (openPause == null) return;
        pauseIntervals.addLast(openPause.close(tick, resolved));
        while (pauseIntervals.size() > MAX_INTERVALS) pauseIntervals.removeFirst();
        openPause = null;
    }

    private void addLifetime(AgentGoal goal) {
        if (goal == null || goal.activatedTick() < 0) return;
        goalLifetimes.addLast(Math.max(0, goal.updatedTick() - goal.activatedTick()));
        while (goalLifetimes.size() > MAX_DURATIONS) goalLifetimes.removeFirst();
    }

    private void addNoGoalDuration(int duration) {
        noGoalDurations.addLast(Math.max(0, duration));
        while (noGoalDurations.size() > MAX_DURATIONS) noGoalDurations.removeFirst();
    }

    private long value(GoalDecisionOperation operation) {
        return operations.getOrDefault(operation, 0L);
    }
}
