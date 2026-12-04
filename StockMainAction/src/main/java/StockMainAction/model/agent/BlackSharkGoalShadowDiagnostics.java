package StockMainAction.model.agent;

import StockMainAction.model.agent.policy.RiskAssessment;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Bounded private diagnostics for Black Shark Goal Shadow characterization.
 * It is intentionally not a formal UI model and never exposes private state
 * through the production presentation layer.
 */
public final class BlackSharkGoalShadowDiagnostics {
    public static final int MAX_TRACE = 128;
    public static final int MAX_LIFETIMES = 256;
    public static final int MAX_NO_GOAL_DURATIONS = 256;
    public static final int MAX_PAUSE_INTERVALS = 128;
    private static final int MAX_RECORDED_TERMINAL_IDS = 512;

    private final String actorId;
    private final Deque<BlackSharkGoalShadowTrace> trace = new ArrayDeque<>();
    private final Deque<Integer> goalLifetimes = new ArrayDeque<>();
    private final Deque<Integer> noGoalDurations = new ArrayDeque<>();
    private final Deque<CanonicalPauseInterval> pauseIntervals = new ArrayDeque<>();
    private final Set<String> recordedTerminalGoalIds = new HashSet<>();
    private final EnumMap<GoalDecisionOperation, Long> operations =
            new EnumMap<>(GoalDecisionOperation.class);
    private final EnumMap<BlackSharkNoGoalReason, Long> noGoalReasons =
            new EnumMap<>(BlackSharkNoGoalReason.class);

    private CanonicalPauseInterval openPause;
    private int noGoalStartTick = -1;
    private GoalType lastCreateType;
    private int lastCreateTick = -1;
    private long evaluationCount;
    private long duplicateBeliefUpdateCount;
    private long duplicateShadowGoalEvaluationCount;
    private long duplicateShadowGoalMutationCount;
    private long tacticalEvaluationCount;
    private long riskEvaluationCount;
    private long actualOrderIntentCount;
    private long actualAcceptedOrderCount;
    private long actualRejectedOrderCount;
    private long actualFillCount;
    private long sameTickOppositeGoal;
    private long antiThrashViolations;
    private long terminalOnProposal;
    private long waitTicks;
    private long holdTicks;
    private long allowedTicks;
    private long riskPauseTicks;
    private long riskResumeCount;
    private long activeGoalTicks;
    private long compatibleTacticalTicks;
    private long incompatibleTacticalTicks;
    private long rawOpportunityCount;
    private long qualifyingOpportunityCount;
    private long feasibleOpportunityCount;
    private long persistentOpportunityCount;
    private long opportunityConversionCount;
    private long impactSoleCreate;
    private long impactSoleInvalidate;
    private long liquiditySoleCreate;
    private long liquiditySoleInvalidate;
    private long staleCreate;
    private long staleInvalidate;
    private long retiredCreate;
    private long retiredInvalidate;
    private long conflictCount;
    private long uncertaintyCount;

    public BlackSharkGoalShadowDiagnostics(String actorId) {
        this.actorId = actorId == null ? "" : actorId.strip();
        reset();
    }

    public synchronized void reset() {
        trace.clear();
        goalLifetimes.clear();
        noGoalDurations.clear();
        pauseIntervals.clear();
        recordedTerminalGoalIds.clear();
        operations.clear();
        noGoalReasons.clear();
        openPause = null;
        noGoalStartTick = -1;
        lastCreateType = null;
        lastCreateTick = -1;
        evaluationCount = 0;
        duplicateBeliefUpdateCount = 0;
        duplicateShadowGoalEvaluationCount = 0;
        duplicateShadowGoalMutationCount = 0;
        tacticalEvaluationCount = 0;
        riskEvaluationCount = 0;
        actualOrderIntentCount = 0;
        actualAcceptedOrderCount = 0;
        actualRejectedOrderCount = 0;
        actualFillCount = 0;
        sameTickOppositeGoal = 0;
        antiThrashViolations = 0;
        terminalOnProposal = 0;
        waitTicks = 0;
        holdTicks = 0;
        allowedTicks = 0;
        riskPauseTicks = 0;
        riskResumeCount = 0;
        activeGoalTicks = 0;
        compatibleTacticalTicks = 0;
        incompatibleTacticalTicks = 0;
        rawOpportunityCount = 0;
        qualifyingOpportunityCount = 0;
        feasibleOpportunityCount = 0;
        persistentOpportunityCount = 0;
        opportunityConversionCount = 0;
        impactSoleCreate = 0;
        impactSoleInvalidate = 0;
        liquiditySoleCreate = 0;
        liquiditySoleInvalidate = 0;
        staleCreate = 0;
        staleInvalidate = 0;
        retiredCreate = 0;
        retiredInvalidate = 0;
        conflictCount = 0;
        uncertaintyCount = 0;
    }

    public synchronized void record(
            BlackSharkGoalShadowTrace point,
            boolean activatedCreate) {
        if (point == null) throw new IllegalArgumentException("shadow trace is required");
        evaluationCount++;
        GoalDecision decision = point.decision();
        operations.merge(decision.operation(), 1L, Long::sum);
        BlackSharkGoalEvidenceAssessment assessment = point.assessment();
        if (assessment.hasRawOpportunity()) rawOpportunityCount++;
        if (assessment.qualifyingEvidence()) qualifyingOpportunityCount++;
        BlackSharkGoalCandidate selectedCandidate = point.candidates()
                .forType(assessment.candidateGoalType());
        if (selectedCandidate != null && selectedCandidate.eligible()) {
            feasibleOpportunityCount++;
        }
        if (assessment.conflictState() != GoalConflictState.NONE) conflictCount++;
        if (assessment.uncertainty()) uncertaintyCount++;
        if (decision.sameTickOppositeGoal()) sameTickOppositeGoal++;
        if (activatedCreate) opportunityConversionCount++;
        if (decision.operation() == GoalDecisionOperation.CREATE) {
            persistentOpportunityCount++;
            if (lastCreateTick >= 0 && lastCreateType == decision.candidateGoalType()
                    && point.tick() - lastCreateTick
                    < BlackSharkGoalDecisionCoordinator.SAME_DIRECTION_COOLDOWN_TICKS) {
                antiThrashViolations++;
            }
            lastCreateType = decision.candidateGoalType();
            lastCreateTick = point.tick();
            closeNoGoalEpisode(point.tick());
        } else if (decision.operation() == GoalDecisionOperation.NO_GOAL) {
            if (noGoalStartTick < 0) noGoalStartTick = point.tick();
            noGoalReasons.merge(noGoalReason(point), 1L, Long::sum);
        }
        if (decision.operation() == GoalDecisionOperation.CREATE
                && point.mutation().mutated()
                && point.mutation().kind()
                != BlackSharkShadowGoalMutationAdapter.MutationKind.CREATE_SCHEDULED
                && point.mutation().goal() != null
                && point.mutation().goal().state().terminal()) {
            terminalOnProposal++;
        }
        if (decision.operation() == GoalDecisionOperation.CREATE
                || decision.operation() == GoalDecisionOperation.INVALIDATE) {
            if (assessment.impactUncertain()
                    && !assessment.primarySupport() && !assessment.primaryContradiction()) {
                if (decision.operation() == GoalDecisionOperation.CREATE) impactSoleCreate++;
                else impactSoleInvalidate++;
            }
            if (assessment.liquidityUncertain()
                    && !assessment.primarySupport() && !assessment.primaryContradiction()) {
                if (decision.operation() == GoalDecisionOperation.CREATE) liquiditySoleCreate++;
                else liquiditySoleInvalidate++;
            }
            if (assessment.staleOnly()) {
                if (decision.operation() == GoalDecisionOperation.CREATE) staleCreate++;
                else staleInvalidate++;
            }
            if (assessment.retiredOnly()) {
                if (decision.operation() == GoalDecisionOperation.CREATE) retiredCreate++;
                else retiredInvalidate++;
            }
        }

        if (point.shadowGoal() != null && !point.shadowGoal().state().terminal()) {
            activeGoalTicks++;
        }
        if (decision.currentGoalType() != null) {
            if (point.tacticalSignal() == GoalTacticalSignal.COMPATIBLE) {
                compatibleTacticalTicks++;
            } else if (point.tacticalSignal() == GoalTacticalSignal.MEANINGFUL_OPPOSITE) {
                incompatibleTacticalTicks++;
            }
        }
        if (point.wouldWait()) waitTicks++;
        if (point.wouldHold()) holdTicks++;
        if (point.wouldAllow()) allowedTicks++;
        if (point.riskAssessment() != null && riskActive(point.riskAssessment())) {
            riskPauseTicks++;
        }
        if (decision.operation() == GoalDecisionOperation.RESUME) riskResumeCount++;

        recordTerminal(point);
        updatePause(point);
        trace.addLast(point);
        while (trace.size() > MAX_TRACE) trace.removeFirst();
    }

    public synchronized void recordDuplicateBeliefUpdate(long count) {
        duplicateBeliefUpdateCount += Math.max(0L, count);
    }

    public synchronized void recordDuplicateShadowGoalEvaluation(long count) {
        duplicateShadowGoalEvaluationCount += Math.max(0L, count);
    }

    public synchronized void recordDuplicateShadowGoalMutation(long count) {
        duplicateShadowGoalMutationCount += Math.max(0L, count);
    }

    public synchronized void recordTacticalEvaluation() {
        tacticalEvaluationCount++;
    }

    public synchronized void recordRiskEvaluation() {
        riskEvaluationCount++;
    }

    /** Records an already-produced legacy gateway result for characterization only. */
    public synchronized void recordActualExecution(
            StockMainAction.model.strategy.OrderIntent intent,
            StockMainAction.model.strategy.StrategyExecutionResult result) {
        if (intent == null || result == null) return;
        actualOrderIntentCount++;
        if (result.accepted()) actualAcceptedOrderCount++;
        else actualRejectedOrderCount++;
    }

    /** Records one committed fill notification; OrderBook/account remain authoritative. */
    public synchronized void recordActualFill() {
        actualFillCount++;
    }

    public synchronized BlackSharkGoalShadowDiagnosticsSnapshot snapshot(
            boolean active,
            BlackSharkShadowGoal currentGoal,
            BlackSharkShadowGoal lastTerminalGoal,
            BlackSharkPendingShadowCreate pendingCreate,
            GoalEvidenceState evidenceState,
            BlackSharkGoalDecisionMutationAudit.Snapshot audit) {
        List<Integer> lifetimeSnapshot = new ArrayList<>(goalLifetimes);
        List<Integer> noGoalSnapshot = new ArrayList<>(noGoalDurations);
        int snapshotTick = evidenceState == null ? -1 : evidenceState.lastEvaluatedTick();
        if (noGoalStartTick >= 0 && snapshotTick >= noGoalStartTick) {
            noGoalSnapshot.add(Math.max(0, snapshotTick - noGoalStartTick));
        }
        List<CanonicalPauseInterval> pauses = new ArrayList<>(pauseIntervals);
        if (openPause != null) pauses.add(openPause);
        while (pauses.size() > MAX_PAUSE_INTERVALS) pauses.remove(0);
        return new BlackSharkGoalShadowDiagnosticsSnapshot(
                actorId, active, evaluationCount, duplicateBeliefUpdateCount,
                duplicateShadowGoalEvaluationCount, duplicateShadowGoalMutationCount,
                tacticalEvaluationCount, riskEvaluationCount, sameTickOppositeGoal,
                antiThrashViolations, terminalOnProposal, waitTicks, holdTicks,
                allowedTicks, riskPauseTicks, riskResumeCount, activeGoalTicks,
                compatibleTacticalTicks, incompatibleTacticalTicks, rawOpportunityCount,
                qualifyingOpportunityCount, feasibleOpportunityCount,
                persistentOpportunityCount, opportunityConversionCount, impactSoleCreate,
                impactSoleInvalidate, liquiditySoleCreate, liquiditySoleInvalidate,
                staleCreate, staleInvalidate, retiredCreate, retiredInvalidate,
                conflictCount, uncertaintyCount, actualOrderIntentCount,
                actualAcceptedOrderCount, actualRejectedOrderCount, actualFillCount,
                Map.copyOf(operations),
                Map.copyOf(noGoalReasons), bounded(lifetimeSnapshot, MAX_LIFETIMES),
                bounded(noGoalSnapshot, MAX_NO_GOAL_DURATIONS), List.copyOf(pauses),
                List.copyOf(trace), currentGoal, lastTerminalGoal, pendingCreate,
                evidenceState == null ? GoalEvidenceState.empty(actorId) : evidenceState,
                audit == null ? new BlackSharkGoalDecisionMutationAudit.Snapshot(
                        0, 0, 0, 0, 0, 0, 0, 0, 0, 0, Map.of(), Map.of()) : audit);
    }

    public synchronized long evaluationCount() {
        return evaluationCount;
    }

    private static BlackSharkNoGoalReason noGoalReason(BlackSharkGoalShadowTrace point) {
        GoalDecision decision = point.decision();
        String reasonCode = decision.reasonCode();
        if (BlackSharkNoGoalReason.CORROBORATION_NOT_MET.name().equals(reasonCode)) {
            return BlackSharkNoGoalReason.CORROBORATION_NOT_MET;
        }
        if (BlackSharkNoGoalReason.PRIMARY_NOT_ACTIVE.name().equals(reasonCode)) {
            return BlackSharkNoGoalReason.PRIMARY_NOT_ACTIVE;
        }
        if (BlackSharkNoGoalReason.STALE_ONLY.name().equals(reasonCode)) {
            return BlackSharkNoGoalReason.STALE_ONLY;
        }
        if (BlackSharkNoGoalReason.RETIRED_ONLY.name().equals(reasonCode)) {
            return BlackSharkNoGoalReason.RETIRED_ONLY;
        }
        if (BlackSharkNoGoalReason.INVALID_MARKET.name().equals(reasonCode)) {
            return BlackSharkNoGoalReason.INVALID_MARKET;
        }
        if (BlackSharkNoGoalReason.NO_CASH_CAPACITY.name().equals(reasonCode)) {
            return BlackSharkNoGoalReason.NO_CASH_CAPACITY;
        }
        if (BlackSharkNoGoalReason.NO_SETTLED_SHARES.name().equals(reasonCode)) {
            return BlackSharkNoGoalReason.NO_SETTLED_SHARES;
        }
        if (BlackSharkNoGoalReason.NO_AVAILABLE_SHARES.name().equals(reasonCode)) {
            return BlackSharkNoGoalReason.NO_AVAILABLE_SHARES;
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
            default -> point.assessment().noGoalReason();
        };
    }

    private void recordTerminal(BlackSharkGoalShadowTrace point) {
        BlackSharkShadowGoal goal = point.shadowGoal();
        if (goal == null || !goal.state().terminal()) return;
        if (!recordedTerminalGoalIds.add(goal.goalId())) return;
        while (recordedTerminalGoalIds.size() > MAX_RECORDED_TERMINAL_IDS) {
            String first = recordedTerminalGoalIds.iterator().next();
            recordedTerminalGoalIds.remove(first);
        }
        goalLifetimes.addLast(Math.max(0, goal.activeLifetimeTicks()));
        while (goalLifetimes.size() > MAX_LIFETIMES) goalLifetimes.removeFirst();
    }

    private void closeNoGoalEpisode(int tick) {
        if (noGoalStartTick < 0) return;
        noGoalDurations.addLast(Math.max(0, tick - noGoalStartTick));
        while (noGoalDurations.size() > MAX_NO_GOAL_DURATIONS) noGoalDurations.removeFirst();
        noGoalStartTick = -1;
    }

    private void updatePause(BlackSharkGoalShadowTrace point) {
        RiskAssessment risk = point.riskAssessment();
        boolean riskPaused = point.decision().operation() == GoalDecisionOperation.PAUSE
                || (point.shadowGoal() != null
                && point.shadowGoal().state() == ShadowGoalState.PAUSED
                && risk != null && riskActive(risk));
        if (riskPaused && openPause == null && point.shadowGoal() != null) {
            openPause = new CanonicalPauseInterval(point.shadowGoal().goalId(), point.tick(), -1,
                    point.decision().reason(), 0, risk != null && risk.fallbackActive(), false);
        }
        if (openPause != null && riskPaused) {
            openPause = openPause.withTick(point.tick(), risk != null && risk.defensiveRequired(),
                    risk != null && risk.fallbackActive());
        }
        if (openPause != null && point.decision().operation() == GoalDecisionOperation.RESUME) {
            addPause(openPause.close(point.tick(), true));
            openPause = null;
        }
        if (openPause != null && (point.decision().reason() == GoalDecisionReason.COMPLETED
                || point.decision().operation() == GoalDecisionOperation.INVALIDATE)) {
            addPause(openPause.close(point.tick(), false));
            openPause = null;
        }
    }

    private void addPause(CanonicalPauseInterval interval) {
        pauseIntervals.addLast(interval);
        while (pauseIntervals.size() > MAX_PAUSE_INTERVALS) pauseIntervals.removeFirst();
    }

    private static boolean riskActive(RiskAssessment risk) {
        return risk.riskActive() || risk.defensiveRequired() || risk.fallbackActive()
                || risk.state() == RiskAssessment.State.DEFENSIVE;
    }

    private static <T> List<T> bounded(List<T> values, int max) {
        if (values.size() <= max) return List.copyOf(values);
        return List.copyOf(values.subList(values.size() - max, values.size()));
    }
}
