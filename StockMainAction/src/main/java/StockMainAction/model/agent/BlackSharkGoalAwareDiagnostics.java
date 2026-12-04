package StockMainAction.model.agent;

import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.StrategyExecutionResult;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Bounded, actor-private diagnostics for the Black Shark production
 * GOAL_AWARE path. It is deliberately outside the formal UI and has no
 * authority over Goal, execution, matching, accounting, or price state.
 */
public final class BlackSharkGoalAwareDiagnostics {
    public static final int MAX_TRACE = 128;
    public static final int MAX_LIFETIMES = 256;
    public static final int MAX_NO_GOAL_DURATIONS = 256;
    public static final int MAX_PAUSE_INTERVALS = 128;
    private static final int MAX_RECORDED_TERMINAL_IDS = 512;

    private final String actorId;
    private final Deque<BlackSharkGoalAwareTrace> trace = new ArrayDeque<>();
    private final Deque<Integer> goalLifetimes = new ArrayDeque<>();
    private final EnumMap<GoalType, Deque<Integer>> goalLifetimesByType =
            new EnumMap<>(GoalType.class);
    private final Deque<Integer> noGoalDurations = new ArrayDeque<>();
    private final Deque<CanonicalPauseInterval> pauseIntervals = new ArrayDeque<>();
    private final Set<String> recordedTerminalGoalIds = new HashSet<>();
    private final EnumMap<GoalDecisionOperation, Long> operations =
            new EnumMap<>(GoalDecisionOperation.class);
    private final EnumMap<BlackSharkNoGoalReason, Long> noGoalReasonCounts =
            new EnumMap<>(BlackSharkNoGoalReason.class);
    private final BlackSharkGoalAwareMutationAudit mutationAudit =
            new BlackSharkGoalAwareMutationAudit();

    private CanonicalPauseInterval openPause;
    private int noGoalStartTick = -1;
    private GoalType lastCreateType;
    private int lastCreateTick = -1;
    private int lastEvaluationTick = -1;
    private int lastTacticalTick = -1;
    private int lastRiskTick = -1;
    private long evaluationCount;
    private long duplicateBeliefUpdateCount;
    private long duplicateGoalEvaluationCount;
    private long duplicateGoalMutationCount;
    private long tacticalEvaluationCount;
    private long riskEvaluationCount;
    private long duplicateTacticalEvaluationCount;
    private long duplicateRiskEvaluationCount;
    private long decisionMutationMismatches;
    private long noGoalDecisions;
    private long createDecisions;
    private long keepDecisions;
    private long invalidateDecisions;
    private long pauseDecisions;
    private long resumeDecisions;
    private long completionDecisions;
    private long actualCreateMutations;
    private long actualCompleteMutations;
    private long actualInvalidateMutations;
    private long actualAbortedMutations;
    private long actualFailedMutations;
    private long actualPauseMutations;
    private long actualResumeMutations;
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
    private long terminalOnProposal;
    private long rawEvidenceTicks;
    private long qualifyingEvidenceTicks;
    private long feasibleCandidateTicks;
    private long createEligibleTicks;
    private long directionReversalCount;
    private long activeGoalTicks;
    private long compatibleTacticalTicks;
    private long incompatibleTacticalTicks;
    private AgentGoal currentGoal;
    private AgentGoal lastTerminalGoal;

    public BlackSharkGoalAwareDiagnostics(String actorId) {
        this.actorId = actorId == null ? "" : actorId.strip();
        reset();
    }

    public synchronized void reset() {
        trace.clear();
        goalLifetimes.clear();
        goalLifetimesByType.clear();
        noGoalDurations.clear();
        pauseIntervals.clear();
        recordedTerminalGoalIds.clear();
        operations.clear();
        noGoalReasonCounts.clear();
        mutationAudit.reset();
        openPause = null;
        noGoalStartTick = -1;
        lastCreateType = null;
        lastCreateTick = -1;
        lastEvaluationTick = -1;
        lastTacticalTick = -1;
        lastRiskTick = -1;
        evaluationCount = 0;
        duplicateBeliefUpdateCount = 0;
        duplicateGoalEvaluationCount = 0;
        duplicateGoalMutationCount = 0;
        tacticalEvaluationCount = 0;
        riskEvaluationCount = 0;
        duplicateTacticalEvaluationCount = 0;
        duplicateRiskEvaluationCount = 0;
        decisionMutationMismatches = 0;
        noGoalDecisions = 0;
        createDecisions = 0;
        keepDecisions = 0;
        invalidateDecisions = 0;
        pauseDecisions = 0;
        resumeDecisions = 0;
        completionDecisions = 0;
        actualCreateMutations = 0;
        actualCompleteMutations = 0;
        actualInvalidateMutations = 0;
        actualAbortedMutations = 0;
        actualFailedMutations = 0;
        actualPauseMutations = 0;
        actualResumeMutations = 0;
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
        terminalOnProposal = 0;
        rawEvidenceTicks = 0;
        qualifyingEvidenceTicks = 0;
        feasibleCandidateTicks = 0;
        createEligibleTicks = 0;
        directionReversalCount = 0;
        activeGoalTicks = 0;
        compatibleTacticalTicks = 0;
        incompatibleTacticalTicks = 0;
        currentGoal = null;
        lastTerminalGoal = null;
    }

    public synchronized void recordBeliefUpdate(boolean duplicate) {
        if (duplicate) duplicateBeliefUpdateCount++;
    }

    /** Restore-only continuation counter; diagnostics remain non-authoritative. */
    public synchronized void restoreEvaluationCount(long restoredEvaluationCount) {
        if (restoredEvaluationCount < 0) {
            throw new IllegalArgumentException("evaluation count must not be negative");
        }
        evaluationCount = restoredEvaluationCount;
    }

    public synchronized void recordDuplicateBeliefUpdate(long count) {
        duplicateBeliefUpdateCount += Math.max(0L, count);
    }

    public synchronized void recordTacticalEvaluation(int tick) {
        if (lastTacticalTick == tick) duplicateTacticalEvaluationCount++;
        else tacticalEvaluationCount++;
        lastTacticalTick = tick;
    }

    public synchronized void recordRiskEvaluation(int tick) {
        if (lastRiskTick == tick) duplicateRiskEvaluationCount++;
        else riskEvaluationCount++;
        lastRiskTick = tick;
    }

    public synchronized void recordDuplicateGoalEvaluation() {
        duplicateGoalEvaluationCount++;
    }

    public synchronized void recordDuplicateGoalMutation() {
        duplicateGoalMutationCount++;
    }

    public synchronized void recordEvaluation(
            GoalDecision decision,
            BlackSharkShadowGoal decisionGoal,
            AgentGoal actualGoal,
            BlackSharkGoalEvidenceAssessment assessment,
            TacticalAssessment tactical,
            RiskAssessment risk,
            ExecutionProposal proposal,
            boolean executionAllowed,
            BlackSharkGoalCandidate.Candidates candidates,
            BlackSharkActualGoalMutationAdapter.MutationResult mutation,
            boolean tacticalSourceEvaluated) {
        if (decision == null || assessment == null || tactical == null || risk == null || proposal == null
                || candidates == null || mutation == null) {
            throw new IllegalArgumentException("complete Black Shark GOAL_AWARE trace is required");
        }
        int tick = decision.tick();
        if (lastEvaluationTick == tick) {
            duplicateGoalEvaluationCount++;
            return;
        }
        lastEvaluationTick = tick;
        evaluationCount++;
        operations.merge(decision.operation(), 1L, Long::sum);
        mutationAudit.recordDecision(decision, mutation);
        switch (decision.operation()) {
            case NO_GOAL -> {
                noGoalDecisions++;
                noGoalReasonCounts.merge(noGoalReason(decision, assessment), 1L, Long::sum);
            }
            case CREATE -> createDecisions++;
            case KEEP -> {
                keepDecisions++;
                if (decision.reason() == GoalDecisionReason.COMPLETED) completionDecisions++;
            }
            case INVALIDATE -> invalidateDecisions++;
            case PAUSE -> pauseDecisions++;
            case RESUME -> resumeDecisions++;
            case REPLACE -> { }
        }

        if (mutation.contractMismatch()) decisionMutationMismatches++;
        if (decision.sameTickOppositeGoal()) sameTickOppositeGoal++;
        if (decision.operation() == GoalDecisionOperation.CREATE) {
            createEligibleTicks++;
            if (lastCreateTick >= 0 && lastCreateType == decision.candidateGoalType()
                    && tick - lastCreateTick
                    < BlackSharkGoalDecisionCoordinator.SAME_DIRECTION_COOLDOWN_TICKS) {
                antiThrashViolations++;
            }
            lastCreateType = decision.candidateGoalType();
            lastCreateTick = tick;
            closeNoGoalEpisode(tick);
        } else if (decision.operation() == GoalDecisionOperation.NO_GOAL
                && noGoalStartTick < 0) {
            noGoalStartTick = tick;
        }

        if (assessment.hasRawOpportunity()) rawEvidenceTicks++;
        if (assessment.qualifyingEvidence()) qualifyingEvidenceTicks++;
        BlackSharkGoalCandidate selected = candidates.forType(assessment.candidateGoalType());
        if (selected != null && selected.eligible()) feasibleCandidateTicks++;

        if (decision.operation() == GoalDecisionOperation.CREATE
                && mutation.kind() != BlackSharkActualGoalMutationAdapter.MutationKind.CREATE_SCHEDULED
                && actualGoal != null && actualGoal.isTerminal()) {
            terminalOnProposal++;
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
        if (actualGoal != null && !actualGoal.isTerminal()) activeGoalTicks++;
        if (decision.currentGoalType() != null) {
            if (decision.tacticalSignal() == GoalTacticalSignal.COMPATIBLE) {
                compatibleTacticalTicks++;
            } else if (decision.tacticalSignal() == GoalTacticalSignal.MEANINGFUL_OPPOSITE) {
                incompatibleTacticalTicks++;
            }
        }
        applyMutationTrace(mutation, decision, actualGoal, risk);
        currentGoal = actualGoal;
        if (actualGoal != null && actualGoal.isTerminal()) lastTerminalGoal = actualGoal;
        trace.addLast(new BlackSharkGoalAwareTrace(
                tick, actualGoal, decisionGoal, decision, assessment,
                decision.tacticalSignal(), tactical, risk, proposal, executionAllowed,
                candidates, mutation, tacticalSourceEvaluated));
        while (trace.size() > MAX_TRACE) trace.removeFirst();
    }

    public synchronized void recordBoundaryCreation(AgentGoal goal) {
        if (goal == null) return;
        actualCreateMutations++;
        if (lastTerminalGoal != null && lastTerminalGoal.goalType() != goal.goalType()) {
            directionReversalCount++;
        }
        mutationAudit.recordActivatedCreate(true);
        currentGoal = goal;
    }

    public synchronized void recordBoundaryPendingCreateCancelled() {
        // Cancellation is not an actual Goal terminal transition. The audit
        // still removes the outstanding CREATE obligation.
        mutationAudit.cancelPendingCreate();
    }

    public synchronized void recordMutationAuditMismatch() {
        decisionMutationMismatches++;
    }

    public synchronized void recordExecutionResult(StrategyExecutionResult result) {
        if (result == null) return;
        if (result.accepted()) acceptedOrders++;
        else rejectedOrders++;
    }

    public synchronized void recordActualFill() {
        fills++;
    }

    public synchronized void recordCurrentGoal(AgentGoal goal) {
        currentGoal = goal;
        if (goal != null && goal.isTerminal()) lastTerminalGoal = goal;
    }

    public synchronized BlackSharkGoalAwareDiagnosticsSnapshot snapshot(
            boolean active, int currentTick,
            BlackSharkGoalAwareMutationAudit.Snapshot audit) {
        List<Integer> lifetimeSnapshot = new ArrayList<>(goalLifetimes);
        List<Integer> noGoalSnapshot = new ArrayList<>(noGoalDurations);
        int snapshotTick = Math.max(currentTick, lastEvaluationTick);
        if (noGoalStartTick >= 0 && snapshotTick >= noGoalStartTick) {
            noGoalSnapshot.add(Math.max(0, snapshotTick - noGoalStartTick));
        }
        List<CanonicalPauseInterval> pauses = new ArrayList<>(pauseIntervals);
        if (openPause != null) pauses.add(openPause);
        while (pauses.size() > MAX_PAUSE_INTERVALS) pauses.remove(0);
        int openNoGoalDuration = noGoalStartTick < 0 || snapshotTick < noGoalStartTick
                ? 0 : Math.max(0, snapshotTick - noGoalStartTick);
        int currentLifetime = currentGoal == null || currentGoal.activatedTick() < 0
                || currentGoal.isTerminal()
                ? 0 : Math.max(0, snapshotTick - currentGoal.activatedTick());
        BlackSharkGoalAwareMutationAudit.Snapshot effectiveAudit = audit == null
                ? new BlackSharkGoalAwareMutationAudit.Snapshot(
                        0, 0, 0, 0, 0, 0, 0, 0, 0, 0, Map.of(), Map.of())
                : audit;
        return new BlackSharkGoalAwareDiagnosticsSnapshot(
                actorId, active, evaluationCount, duplicateBeliefUpdateCount,
                duplicateGoalEvaluationCount, duplicateGoalMutationCount,
                tacticalEvaluationCount, riskEvaluationCount,
                duplicateTacticalEvaluationCount, duplicateRiskEvaluationCount,
                decisionMutationMismatches,
                noGoalDecisions, createDecisions, keepDecisions, invalidateDecisions,
                pauseDecisions, resumeDecisions, completionDecisions,
                actualCreateMutations, actualCompleteMutations, actualInvalidateMutations,
                actualAbortedMutations, actualFailedMutations, actualPauseMutations,
                actualResumeMutations, waitDecisions, holdDecisions, allowedDecisions,
                riskOverrideDecisions, orderIntentCount, acceptedOrders, rejectedOrders,
                fills, executionGateBlocks, sameTickOppositeGoal, antiThrashViolations,
                terminalOnProposal, rawEvidenceTicks, qualifyingEvidenceTicks,
                feasibleCandidateTicks, createEligibleTicks, directionReversalCount,
                activeGoalTicks,
                compatibleTacticalTicks, incompatibleTacticalTicks,
                bounded(lifetimeSnapshot, MAX_LIFETIMES),
                boundedLifetimeByType(),
                bounded(noGoalSnapshot, MAX_NO_GOAL_DURATIONS), List.copyOf(pauses),
                List.copyOf(trace), currentGoal, lastTerminalGoal,
                openNoGoalDuration, currentLifetime, Map.copyOf(noGoalReasonCounts), effectiveAudit);
    }

    public synchronized BlackSharkGoalAwareMutationAudit.Snapshot mutationAuditSnapshot() {
        return mutationAudit.snapshot();
    }

    private static BlackSharkNoGoalReason noGoalReason(
            GoalDecision decision, BlackSharkGoalEvidenceAssessment assessment) {
        String reasonCode = decision.reasonCode();
        if (reasonCode != null) {
            try {
                return BlackSharkNoGoalReason.valueOf(reasonCode);
            } catch (IllegalArgumentException ignored) {
                // Coordinator detail codes are folded into the bounded vocabulary below.
            }
        }
        return switch (decision.reason()) {
            case RISK_PAUSE, RISK_RECOVERING, RISK_FALLBACK ->
                    BlackSharkNoGoalReason.RISK_CONTEXT;
            case SAME_DIRECTION_COOLDOWN -> BlackSharkNoGoalReason.COOLDOWN;
            case CROSS_DIRECTION_STABILIZATION ->
                    BlackSharkNoGoalReason.CROSS_DIRECTION_STABILIZATION;
            case NO_ACCOUNT_CANDIDATE, ACCOUNT_INFEASIBLE ->
                    BlackSharkNoGoalReason.ACCOUNT_CANDIDATE_UNAVAILABLE;
            case NO_CASH_CAPACITY -> BlackSharkNoGoalReason.NO_CASH_CAPACITY;
            case NO_SETTLED_SHARES -> BlackSharkNoGoalReason.NO_SETTLED_SHARES;
            case CONFLICT -> BlackSharkNoGoalReason.CONFLICT;
            case STALE_EVIDENCE -> BlackSharkNoGoalReason.STALE_ONLY;
            case RETIRED_EVIDENCE -> BlackSharkNoGoalReason.RETIRED_ONLY;
            default -> assessment.noGoalReason();
        };
    }

    private void applyMutationTrace(
            BlackSharkActualGoalMutationAdapter.MutationResult mutation,
            GoalDecision decision, AgentGoal actualGoal, RiskAssessment risk) {
        switch (mutation.kind()) {
            case COMPLETED -> {
                actualCompleteMutations++;
                addLifetime(actualGoal);
                closePause(decision.tick(), true);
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
            }
            case PAUSED -> {
                actualPauseMutations++;
                if (actualGoal != null) {
                    openPause = new CanonicalPauseInterval(
                            actualGoal.goalId(), decision.tick(), -1,
                            decision.reason(), 0, risk.fallbackActive(), false);
                }
            }
            case RESUMED -> {
                actualResumeMutations++;
                closePause(decision.tick(), true);
            }
            case NONE, CREATE_SCHEDULED, CREATED, CONTRACT_MISMATCH -> {
                if (actualGoal != null && actualGoal.state() == GoalState.PAUSED
                        && openPause != null) {
                    openPause = openPause.withTick(decision.tick(),
                            risk.defensiveRequired(), risk.fallbackActive());
                }
            }
        }
    }

    private void addLifetime(AgentGoal goal) {
        if (goal == null || goal.activatedTick() < 0 || !goal.isTerminal()) return;
        if (!recordedTerminalGoalIds.add(goal.goalId())) return;
        goalLifetimes.addLast(Math.max(0, goal.updatedTick() - goal.activatedTick()));
        while (goalLifetimes.size() > MAX_LIFETIMES) goalLifetimes.removeFirst();
        Deque<Integer> byType = goalLifetimesByType.computeIfAbsent(
                goal.goalType(), ignored -> new ArrayDeque<>());
        byType.addLast(Math.max(0, goal.updatedTick() - goal.activatedTick()));
        while (byType.size() > MAX_LIFETIMES) byType.removeFirst();
        while (recordedTerminalGoalIds.size() > MAX_RECORDED_TERMINAL_IDS) {
            String first = recordedTerminalGoalIds.iterator().next();
            recordedTerminalGoalIds.remove(first);
        }
    }

    private void closeNoGoalEpisode(int tick) {
        if (noGoalStartTick < 0) return;
        noGoalDurations.addLast(Math.max(0, tick - noGoalStartTick));
        while (noGoalDurations.size() > MAX_NO_GOAL_DURATIONS) noGoalDurations.removeFirst();
        noGoalStartTick = -1;
    }

    private void closePause(int tick, boolean resolved) {
        if (openPause == null) return;
        pauseIntervals.addLast(openPause.close(tick, resolved));
        while (pauseIntervals.size() > MAX_PAUSE_INTERVALS) pauseIntervals.removeFirst();
        openPause = null;
    }

    private static <T> List<T> bounded(List<T> values, int max) {
        if (values.size() <= max) return List.copyOf(values);
        return List.copyOf(values.subList(values.size() - max, values.size()));
    }

    private Map<GoalType, List<Integer>> boundedLifetimeByType() {
        EnumMap<GoalType, List<Integer>> result = new EnumMap<>(GoalType.class);
        goalLifetimesByType.forEach((type, values) ->
                result.put(type, bounded(new ArrayList<>(values), MAX_LIFETIMES)));
        return Map.copyOf(result);
    }
}
