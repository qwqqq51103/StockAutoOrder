package StockMainAction.model.agent;

import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Actor-local bounded collector for Goal shadow evidence. */
final class LaoWangGoalShadowDiagnostics {
    private static final int MAX_TRACE = 128;
    private static final int MAX_INTERVALS = 128;
    private static final int MAX_DURATIONS = 256;

    private final String actorId;
    private final Deque<GoalShadowTrace> trace = new ArrayDeque<>();
    private final Deque<CanonicalPauseInterval> pauseIntervals = new ArrayDeque<>();
    private final Deque<Integer> goalLifetimes = new ArrayDeque<>();
    private final Deque<Integer> noGoalDurations = new ArrayDeque<>();
    private final LaoWangGoalShadowAttributionDiagnostics attribution =
            new LaoWangGoalShadowAttributionDiagnostics();
    private final LaoWangGoalShadowOpenOrderDiagnostics openOrderDiagnostics;
    private final Map<GoalDecisionOperation, Long> operations =
            new EnumMap<>(GoalDecisionOperation.class);
    private CanonicalPauseInterval openPause;
    private int noGoalStartTick = -1;
    private int lastCreatedTick = -1;
    private long evaluationCount;
    private long duplicateGoalEvaluationCount;
    private long saturatedBuyingPressureSoleGoalDecision;
    private long liquidityUnknownTreatedSafe;
    private long liquiditySoleCreate;
    private long liquiditySoleInvalidate;
    private long staleSoleCreate;
    private long staleSoleInvalidate;
    private long retiredContribution;
    private long sameTickOppositeGoal;
    private long antiThrashViolations;
    private long conflictCount;
    private long uncertaintyCount;

    LaoWangGoalShadowDiagnostics(String actorId) {
        this.actorId = actorId;
        this.openOrderDiagnostics = new LaoWangGoalShadowOpenOrderDiagnostics(actorId);
        reset();
    }

    synchronized void reset() {
        trace.clear();
        pauseIntervals.clear();
        goalLifetimes.clear();
        noGoalDurations.clear();
        attribution.reset();
        openOrderDiagnostics.reset();
        operations.clear();
        openPause = null;
        noGoalStartTick = -1;
        lastCreatedTick = -1;
        evaluationCount = 0;
        duplicateGoalEvaluationCount = 0;
        saturatedBuyingPressureSoleGoalDecision = 0;
        liquidityUnknownTreatedSafe = 0;
        liquiditySoleCreate = 0;
        liquiditySoleInvalidate = 0;
        staleSoleCreate = 0;
        staleSoleInvalidate = 0;
        retiredContribution = 0;
        sameTickOppositeGoal = 0;
        antiThrashViolations = 0;
        conflictCount = 0;
        uncertaintyCount = 0;
    }

    synchronized void record(
            GoalShadowTrace point, LaoWangGoalDecisionCoordinator.Evaluation evaluation) {
        record(point, evaluation, null);
    }

    synchronized void record(
            GoalShadowTrace point,
            LaoWangGoalDecisionCoordinator.Evaluation evaluation,
            java.util.Collection<OwnerOpenOrderDiagnostic> openOrders) {
        evaluationCount++;
        GoalDecision decision = point.decision();
        attribution.record(point);
        operations.merge(decision.operation(), 1L, Long::sum);
        GoalEvidenceAssessment assessment = decision.assessment();
        if (assessment.conflictState() != GoalConflictState.NONE) conflictCount++;
        if (assessment.uncertainty()) uncertaintyCount++;
        if (decision.sameTickOppositeGoal()) sameTickOppositeGoal++;
        if (assessment.saturatedBuyingPressure()
                && !assessment.primarySupport()
                && !assessment.primaryContradiction()
                && (decision.operation() == GoalDecisionOperation.CREATE
                || decision.operation() == GoalDecisionOperation.INVALIDATE)) {
            saturatedBuyingPressureSoleGoalDecision++;
        }
        if (assessment.liquidityUncertain()
                && !assessment.primarySupport() && !assessment.primaryContradiction()) {
            if (decision.operation() == GoalDecisionOperation.CREATE) liquiditySoleCreate++;
            if (decision.operation() == GoalDecisionOperation.INVALIDATE) liquiditySoleInvalidate++;
            if (decision.operation() == GoalDecisionOperation.CREATE
                    || decision.operation() == GoalDecisionOperation.INVALIDATE) {
                liquidityUnknownTreatedSafe++;
            }
        }
        if (assessment.staleOnly()) {
            if (decision.operation() == GoalDecisionOperation.CREATE) staleSoleCreate++;
            if (decision.operation() == GoalDecisionOperation.INVALIDATE) staleSoleInvalidate++;
        }
        if (assessment.retiredOnly() && (assessment.primarySupport()
                || assessment.corroboratingSupport() || assessment.primaryContradiction())) {
            retiredContribution++;
        }
        if (decision.operation() == GoalDecisionOperation.CREATE) {
            if (lastCreatedTick >= 0 && point.tick() - lastCreatedTick < 50) antiThrashViolations++;
            lastCreatedTick = point.tick();
            if (noGoalStartTick >= 0) addNoGoalDuration(point.tick() - noGoalStartTick);
            noGoalStartTick = -1;
        } else if (decision.operation() == GoalDecisionOperation.NO_GOAL) {
            if (noGoalStartTick < 0) noGoalStartTick = point.tick();
        }
        if ((decision.operation() == GoalDecisionOperation.INVALIDATE
                || decision.reason() == GoalDecisionReason.COMPLETED)
                && point.shadowGoal() != null && point.shadowGoal().createdTick() >= 0) {
            addGoalLifetime(point.tick() - point.shadowGoal().createdTick());
        }
        updatePause(point, decision, point.riskAssessment());
        openOrderDiagnostics.record(point, openOrders);
        trace.addLast(point);
        while (trace.size() > MAX_TRACE) trace.removeFirst();
    }

    synchronized void recordDuplicateGoalEvaluation(long count) {
        duplicateGoalEvaluationCount += Math.max(0, count);
    }

    synchronized GoalShadowDiagnosticsSnapshot snapshot(
            boolean active, ShadowGoal current, ShadowGoal terminal,
            GoalEvidenceState evidenceState) {
        List<CanonicalPauseInterval> intervals = new ArrayList<>(pauseIntervals);
        if (openPause != null) intervals.add(openPause);
        while (intervals.size() > MAX_INTERVALS) intervals.remove(0);
        return new GoalShadowDiagnosticsSnapshot(actorId, active, evaluationCount,
                duplicateGoalEvaluationCount, saturatedBuyingPressureSoleGoalDecision,
                liquidityUnknownTreatedSafe, liquiditySoleCreate, liquiditySoleInvalidate,
                staleSoleCreate, staleSoleInvalidate, retiredContribution,
                sameTickOppositeGoal, antiThrashViolations, conflictCount, uncertaintyCount,
                value(GoalDecisionOperation.NO_GOAL), value(GoalDecisionOperation.CREATE),
                value(GoalDecisionOperation.KEEP), value(GoalDecisionOperation.INVALIDATE),
                value(GoalDecisionOperation.REPLACE), value(GoalDecisionOperation.PAUSE),
                value(GoalDecisionOperation.RESUME), List.copyOf(goalLifetimes),
                List.copyOf(noGoalDurations), List.copyOf(intervals), List.copyOf(trace),
                current, terminal, evidenceState, attribution.snapshot(),
                openOrderDiagnostics.snapshot());
    }

    private void updatePause(
            GoalShadowTrace point, GoalDecision decision, RiskAssessment risk) {
        boolean pause = decision.operation() == GoalDecisionOperation.PAUSE
                || (point.shadowGoal() != null && point.shadowGoal().state() == ShadowGoalState.PAUSED
                && (risk != null && (risk.riskActive() || risk.defensiveRequired()
                || risk.fallbackActive())));
        if (pause && openPause == null && point.shadowGoal() != null) {
            openPause = new CanonicalPauseInterval(point.shadowGoal().goalId(), point.tick(), -1,
                    decision.reason(), 0, risk != null && risk.fallbackActive(), false);
        }
        if (openPause != null && pause) {
            openPause = openPause.withTick(point.tick(), risk != null && risk.defensiveRequired(),
                    risk != null && risk.fallbackActive());
        }
        if (openPause != null && decision.operation() == GoalDecisionOperation.RESUME) {
            addPauseInterval(openPause.close(point.tick(), true));
            openPause = null;
        }
        if (openPause != null && (decision.reason() == GoalDecisionReason.COMPLETED
                || decision.operation() == GoalDecisionOperation.INVALIDATE)) {
            addPauseInterval(openPause.close(point.tick(), false));
            openPause = null;
        }
    }

    private void addPauseInterval(CanonicalPauseInterval interval) {
        pauseIntervals.addLast(interval);
        while (pauseIntervals.size() > MAX_INTERVALS) pauseIntervals.removeFirst();
    }

    private void addGoalLifetime(int duration) {
        goalLifetimes.addLast(Math.max(0, duration));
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
