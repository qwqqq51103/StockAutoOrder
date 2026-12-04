package StockMainAction.model.agent;

import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Black Shark's actor-local Belief-to-Goal decision engine.
 *
 * <p>This coordinator is deliberately independent from the mutation target.
 * It evaluates one immutable input boundary per tick and returns a typed
 * {@link GoalDecision}; the separate shadow mutation adapter owns the
 * private lifecycle object.  No production {@link AgentGoal}, account,
 * market, order, or execution object is written here.</p>
 */
public final class BlackSharkGoalDecisionCoordinator {
    /** Institutional evidence is intentionally slower and more selective than retail Lao Wang. */
    public static final int EVIDENCE_WINDOW_TICKS = 24;
    public static final int CREATE_SUPPORT_STREAK = 3;
    public static final int MIN_CREATE_SUPPORT_COUNT = 5;
    public static final int INVALIDATE_CONTRADICTION_STREAK = 4;
    public static final int MIN_INVALIDATE_CONTRADICTION_COUNT = 6;
    public static final int CROSS_DIRECTION_STABLE_TICKS = 5;
    public static final int SAME_DIRECTION_COOLDOWN_TICKS = 80;
    public static final int NO_PROGRESS_MIN_TICKS = 6;

    private final String actorId;
    private final String symbol;
    private final BlackSharkBeliefGoalInterpreter interpreter;
    private final Deque<WindowSample> evidenceWindow = new ArrayDeque<>();
    private final Map<GoalType, Integer> sameDirectionCooldownUntil =
            new EnumMap<>(GoalType.class);

    private GoalType evidenceDirection;
    private int supportStreak;
    private int contradictionStreak;
    private int firstQualifyingTick = -1;
    private int lastQualifyingTick = -1;
    private int crossDirectionStabilizationCount;
    private int conflictCount;
    private int uncertaintyCount;
    private int lastEvaluatedTick = -1;
    private int nextGoalSequence = 1;
    private long duplicateGoalEvaluationCount;
    private Evaluation lastEvaluation;

    public BlackSharkGoalDecisionCoordinator(String actorId, String symbol) {
        this(actorId, symbol, new BlackSharkBeliefGoalInterpreter());
    }

    public BlackSharkGoalDecisionCoordinator(
            String actorId, String symbol, BlackSharkBeliefGoalInterpreter interpreter) {
        this.actorId = requireNonBlank(actorId, "actorId");
        this.symbol = requireNonBlank(symbol, "symbol");
        this.interpreter = Objects.requireNonNull(interpreter, "interpreter");
        if (!BlackSharkGoalThesis.ACTOR_ID.equals(this.actorId)) {
            throw new IllegalArgumentException("Black Shark coordinator owner mismatch");
        }
    }

    /**
     * Evaluates a single Goal boundary.  The caller must supply the active
     * shadow Goal and terminal history from the mutation adapter; this keeps
     * decision logic and lifecycle mutation separately testable.
     */
    public synchronized Evaluation evaluate(
            AgentRuntimeContext context,
            BeliefView beliefView,
            BlackSharkGoalCandidate.Candidates candidates,
            BlackSharkShadowGoal currentGoal,
            BlackSharkShadowGoal lastTerminalGoal,
            TacticalAssessment tactical,
            RiskAssessment risk) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(beliefView, "beliefView");
        Objects.requireNonNull(candidates, "candidates");
        validateContext(context);
        BlackSharkShadowGoal activeGoal = normalizeActive(currentGoal);
        BlackSharkShadowGoal terminalGoal = lastTerminalGoal != null
                ? lastTerminalGoal : terminalOf(currentGoal);
        validateGoal(activeGoal);
        validateGoal(terminalGoal);
        TacticalAssessment normalizedTactical = tactical == null
                ? TacticalAssessment.neutral(context.tick()) : tactical;

        int tick = context.tick();
        if (lastEvaluation != null && lastEvaluatedTick == tick) {
            duplicateGoalEvaluationCount++;
            return lastEvaluation;
        }
        if (tick < lastEvaluatedTick) {
            throw new IllegalArgumentException("Black Shark Goal ticks must be monotonic");
        }

        GoalType currentType = activeGoal == null ? null : activeGoal.goalType();
        BlackSharkGoalEvidenceAssessment assessment = interpreter.assess(
                beliefView, currentType, tick);
        GoalType selectedType = assessment.candidateGoalType();
        BlackSharkGoalCandidate selectedCandidate = candidates.forType(selectedType);
        GoalTacticalSignal tacticalSignal = BlackSharkTacticalReconciliation.classify(
                currentType == null ? selectedType : currentType, normalizedTactical, risk);
        boolean riskPause = riskPause(risk);

        if (activeGoal != null && activeGoal.completed(context.settledHoldings())) {
            return remember(decision(tick, GoalDecisionOperation.KEEP,
                    GoalDecisionReason.COMPLETED, "COMPLETED", activeGoal,
                    assessment, tacticalSignal, risk, true), assessment, selectedCandidate,
                    activeGoal, terminalGoal);
        }

        if (activeGoal != null) {
            if (riskPause) {
                GoalDecisionOperation operation = activeGoal.state() == ShadowGoalState.ACTIVE
                        ? GoalDecisionOperation.PAUSE : GoalDecisionOperation.KEEP;
                GoalDecisionReason reason = risk != null && risk.fallbackActive()
                        ? GoalDecisionReason.RISK_FALLBACK : GoalDecisionReason.RISK_PAUSE;
                return remember(decision(tick, operation, reason, reason.name(), activeGoal,
                        assessment, tacticalSignal, risk, false), assessment, selectedCandidate,
                        activeGoal, terminalGoal);
            }

            if (activeGoal.state() == ShadowGoalState.PAUSED) {
                if (!riskResolved(risk)) {
                    GoalDecisionReason reason = risk != null && risk.fallbackActive()
                            ? GoalDecisionReason.RISK_FALLBACK : GoalDecisionReason.RISK_RECOVERING;
                    return remember(decision(tick, GoalDecisionOperation.KEEP, reason,
                            reason.name(), activeGoal, assessment, tacticalSignal, risk, false),
                            assessment, selectedCandidate, activeGoal, terminalGoal);
                }
                updateEvidence(assessment, activeGoal.goalType(), true, tick);
                if (qualifiesInvalidation(assessment, activeGoal,
                        context.settledHoldings(), tick)) {
                    return invalidate(tick, activeGoal, assessment, tacticalSignal, risk);
                }
                return remember(decision(tick, GoalDecisionOperation.RESUME,
                        GoalDecisionReason.RISK_RESUME, "RISK_RESUME", activeGoal,
                        assessment, tacticalSignal, risk, false), assessment, selectedCandidate,
                        activeGoal, terminalGoal);
            }

            updateEvidence(assessment, activeGoal.goalType(), false, tick);
            if (qualifiesInvalidation(assessment, activeGoal,
                    context.settledHoldings(), tick)) {
                return invalidate(tick, activeGoal, assessment, tacticalSignal, risk);
            }
            GoalDecisionReason reason = assessment.conflictState() != GoalConflictState.NONE
                    ? GoalDecisionReason.CONFLICT
                    : assessment.primaryContradiction()
                    ? GoalDecisionReason.CONTRADICTION_ENVELOPE_NOT_MET
                    : tacticalSignal == GoalTacticalSignal.MEANINGFUL_OPPOSITE
                    ? GoalDecisionReason.TACTICAL_OPPOSITE_OBSERVED
                    : tacticalSignal == GoalTacticalSignal.NO_ACTIONABLE
                    ? GoalDecisionReason.NO_ACTIONABLE_TACTICAL
                    : GoalDecisionReason.KEEP_ACTIVE;
            return remember(decision(tick, GoalDecisionOperation.KEEP, reason,
                    reason.name(), activeGoal, assessment, tacticalSignal, risk, false),
                    assessment, selectedCandidate, activeGoal, terminalGoal);
        }

        if (riskPause) {
            return remember(noGoal(tick, GoalDecisionReason.RISK_PAUSE,
                    "RISK_CONTEXT", assessment, tacticalSignal, risk));
        }
        if (selectedCandidate == null
                || selectedCandidate.feasibility() == BlackSharkGoalCandidate.Feasibility.NO_ACCOUNT_CANDIDATE) {
            return remember(noGoal(tick, GoalDecisionReason.SUPPORT_ENVELOPE_NOT_MET,
                    BlackSharkNoGoalReason.PRIMARY_NOT_ACTIVE.name(), assessment,
                    tacticalSignal, risk));
        }
        if (!selectedCandidate.eligible()) {
            return remember(noGoal(tick, reasonFor(selectedCandidate.feasibility()),
                    selectedCandidate.reasonCode(), assessment, tacticalSignal, risk));
        }

        updateEvidence(assessment, selectedType, false, tick);
        if (assessment.conflictState() != GoalConflictState.NONE) {
            return remember(noGoal(tick, GoalDecisionReason.CONFLICT, "CONFLICT",
                    assessment, tacticalSignal, risk));
        }
        if (assessment.retiredOnly()) {
            return remember(noGoal(tick, GoalDecisionReason.RETIRED_EVIDENCE,
                    BlackSharkNoGoalReason.RETIRED_ONLY.name(), assessment,
                    tacticalSignal, risk));
        }
        if (assessment.staleOnly()) {
            return remember(noGoal(tick, GoalDecisionReason.STALE_EVIDENCE,
                    BlackSharkNoGoalReason.STALE_ONLY.name(), assessment,
                    tacticalSignal, risk));
        }
        if (!assessment.primarySupport()) {
            return remember(noGoal(tick, GoalDecisionReason.SUPPORT_ENVELOPE_NOT_MET,
                    BlackSharkNoGoalReason.PRIMARY_NOT_ACTIVE.name(), assessment,
                    tacticalSignal, risk));
        }
        if (!assessment.corroboratingSupport()) {
            return remember(noGoal(tick, GoalDecisionReason.SUPPORT_ENVELOPE_NOT_MET,
                    BlackSharkNoGoalReason.CORROBORATION_NOT_MET.name(), assessment,
                    tacticalSignal, risk));
        }
        if (supportStreak < CREATE_SUPPORT_STREAK
                || supportCount() < MIN_CREATE_SUPPORT_COUNT) {
            return remember(noGoal(tick, GoalDecisionReason.SUPPORT_ENVELOPE_NOT_MET,
                    "SUPPORT_ENVELOPE_NOT_MET", assessment, tacticalSignal, risk));
        }

        int cooldown = sameDirectionCooldownRemaining(selectedType, tick);
        if (cooldown > 0) {
            return remember(noGoal(tick, GoalDecisionReason.SAME_DIRECTION_COOLDOWN,
                    "SAME_DIRECTION_COOLDOWN", assessment, tacticalSignal, risk));
        }
        if (requiresCrossDirectionStabilization(selectedType, terminalGoal)
                && crossDirectionStabilizationCount < CROSS_DIRECTION_STABLE_TICKS) {
            return remember(noGoal(tick, GoalDecisionReason.CROSS_DIRECTION_STABILIZATION,
                    "CROSS_DIRECTION_STABILIZATION", assessment, tacticalSignal, risk));
        }

        int proposalTick = tick;
        int activationTick = Math.addExact(proposalTick, 1);
        String goalId = actorId + ".shadow.goal." + nextGoalSequence++;
        return remember(new Evaluation(
                new GoalDecision(tick, GoalDecisionOperation.CREATE,
                        GoalDecisionReason.CREATE_SUPPORT_ENVELOPE, "CREATE_T_PLUS_1",
                        goalId, selectedType, null, assessment.toGenericAssessment(),
                        evidenceState(tick, null, ShadowGoalState.ACTIVE,
                                -1,
                                GoalDecisionOperation.CREATE,
                                GoalDecisionReason.CREATE_SUPPORT_ENVELOPE, tick),
                        tacticalSignal, risk, true, false),
                assessment, selectedCandidate, activeGoal, terminalGoal));
    }

    public synchronized Evaluation evaluate(
            AgentRuntimeContext context,
            BeliefView beliefView,
            BlackSharkGoalCandidate.Candidates candidates,
            BlackSharkShadowGoal currentGoal,
            TacticalAssessment tactical,
            RiskAssessment risk) {
        return evaluate(context, beliefView, candidates, currentGoal, null, tactical, risk);
    }

    public synchronized Evaluation evaluate(
            AgentRuntimeContext context,
            BeliefView beliefView,
            BlackSharkGoalCandidate.Candidates candidates,
            BlackSharkShadowGoal currentGoal) {
        return evaluate(context, beliefView, candidates, currentGoal, null,
                TacticalAssessment.neutral(context.tick()), null);
    }

    public synchronized void reset() {
        evidenceDirection = null;
        supportStreak = 0;
        contradictionStreak = 0;
        firstQualifyingTick = -1;
        lastQualifyingTick = -1;
        crossDirectionStabilizationCount = 0;
        conflictCount = 0;
        uncertaintyCount = 0;
        lastEvaluatedTick = -1;
        nextGoalSequence = 1;
        duplicateGoalEvaluationCount = 0;
        lastEvaluation = null;
        evidenceWindow.clear();
        sameDirectionCooldownUntil.clear();
    }

    /** Restore-only continuation seam for the bounded institutional window. */
    public synchronized void restoreContinuationState(
            BlackSharkShadowGoal restoredShadowGoal,
            BlackSharkShadowGoal restoredTerminalGoal,
            GoalEvidenceState restoredEvidence,
            int restoredNextGoalSequence) {
        Objects.requireNonNull(restoredEvidence, "restoredEvidence");
        if (!actorId.equals(restoredEvidence.actorId()) || restoredNextGoalSequence <= 0) {
            throw new IllegalArgumentException("invalid Black Shark coordinator state");
        }
        validateGoal(restoredShadowGoal);
        validateGoal(restoredTerminalGoal);
        reset();
        evidenceDirection = restoredShadowGoal != null ? restoredShadowGoal.goalType()
                : restoredTerminalGoal != null ? restoredTerminalGoal.goalType()
                : restoredEvidence.activeGoalType();
        supportStreak = restoredEvidence.supportStreak();
        contradictionStreak = restoredEvidence.contradictionStreak();
        firstQualifyingTick = restoredEvidence.firstQualifyingTick();
        lastQualifyingTick = restoredEvidence.lastQualifyingTick();
        crossDirectionStabilizationCount = restoredEvidence.crossDirectionStabilizationCount();
        conflictCount = restoredEvidence.conflictCount();
        uncertaintyCount = restoredEvidence.uncertaintyCount();
        lastEvaluatedTick = restoredEvidence.lastEvaluatedTick();
        nextGoalSequence = restoredNextGoalSequence;
        restoreWindow(restoredEvidence.supportCountWindow(),
                restoredEvidence.contradictionCountWindow(), restoredEvidence.lastEvaluatedTick());
        GoalType cooldownType = restoredEvidence.activeGoalType();
        if (cooldownType != null && restoredEvidence.sameDirectionCooldownRemaining() > 0
                && lastEvaluatedTick >= 0) {
            sameDirectionCooldownUntil.put(cooldownType,
                    Math.addExact(lastEvaluatedTick,
                            restoredEvidence.sameDirectionCooldownRemaining()));
        }
        lastEvaluation = null;
    }

    private void restoreWindow(int supportCount, int contradictionCount, int tick) {
        int size = Math.max(supportCount, contradictionCount);
        int start = Math.max(0, tick - Math.max(0, size - 1));
        GoalType direction = evidenceDirection;
        if (direction == null) return;
        for (int index = 0; index < size; index++) {
            boolean support = index >= size - supportCount;
            boolean contradiction = index >= size - contradictionCount;
            evidenceWindow.addLast(new WindowSample(
                    start + index, direction, support, contradiction));
        }
    }

    public synchronized long duplicateGoalEvaluationCount() {
        return duplicateGoalEvaluationCount;
    }

    public synchronized int lastEvaluatedTick() {
        return lastEvaluatedTick;
    }

    public synchronized Evaluation lastEvaluation() {
        return lastEvaluation;
    }

    private Evaluation invalidate(
            int tick,
            BlackSharkShadowGoal activeGoal,
            BlackSharkGoalEvidenceAssessment assessment,
            GoalTacticalSignal tacticalSignal,
            RiskAssessment risk) {
        GoalType invalidatedType = activeGoal.goalType();
        sameDirectionCooldownUntil.put(invalidatedType,
                Math.addExact(tick, SAME_DIRECTION_COOLDOWN_TICKS));
        return remember(decision(tick, GoalDecisionOperation.INVALIDATE,
                GoalDecisionReason.INVALIDATE_CONTRADICTION_ENVELOPE,
                "INVALIDATE_CONTRADICTION_ENVELOPE", activeGoal, assessment,
                tacticalSignal, risk, false), assessment, null, activeGoal, null);
    }

    private GoalDecision decision(
            int tick,
            GoalDecisionOperation operation,
            GoalDecisionReason reason,
            String reasonCode,
            BlackSharkShadowGoal currentGoal,
            BlackSharkGoalEvidenceAssessment assessment,
            GoalTacticalSignal tacticalSignal,
            RiskAssessment risk,
            boolean nextTickEligible) {
        GoalEvidenceState state = evidenceState(tick,
                currentGoal == null ? null : currentGoal.goalType(),
                currentGoal == null ? ShadowGoalState.ACTIVE : currentGoal.state(),
                currentGoal == null ? -1 : currentGoal.lastMeaningfulSettledProgressTick(),
                operation, reason, tick);
        return new GoalDecision(tick, operation, reason, reasonCode,
                currentGoal == null ? null : currentGoal.goalId(),
                assessment.candidateGoalType(),
                currentGoal == null ? null : currentGoal.goalType(),
                assessment.toGenericAssessment(), state, tacticalSignal, risk,
                nextTickEligible, false);
    }

    private GoalDecision noGoalDecision(
            int tick,
            GoalDecisionReason reason,
            String reasonCode,
            BlackSharkGoalEvidenceAssessment assessment,
            GoalTacticalSignal tacticalSignal,
            RiskAssessment risk) {
        return decision(tick, GoalDecisionOperation.NO_GOAL, reason, reasonCode,
                null, assessment, tacticalSignal, risk, false);
    }

    private Evaluation noGoal(
            int tick,
            GoalDecisionReason reason,
            String reasonCode,
            BlackSharkGoalEvidenceAssessment assessment,
            GoalTacticalSignal tacticalSignal,
            RiskAssessment risk) {
        return remember(new Evaluation(noGoalDecision(tick, reason, reasonCode,
                assessment, tacticalSignal, risk), assessment, null, null, null));
    }

    private Evaluation remember(Evaluation evaluation) {
        lastEvaluatedTick = evaluation.decision().tick();
        lastEvaluation = evaluation;
        return evaluation;
    }

    private Evaluation remember(
            GoalDecision decision,
            BlackSharkGoalEvidenceAssessment assessment,
            BlackSharkGoalCandidate selectedCandidate,
            BlackSharkShadowGoal currentGoal,
            BlackSharkShadowGoal terminalGoal) {
        return remember(new Evaluation(decision, assessment, selectedCandidate,
                currentGoal, terminalGoal));
    }

    private void updateEvidence(
            BlackSharkGoalEvidenceAssessment assessment,
            GoalType trackedDirection,
            boolean clockFrozen,
            int tick) {
        if (assessment.conflictState() != GoalConflictState.NONE) conflictCount++;
        if (assessment.uncertainty()) uncertaintyCount++;
        if (clockFrozen) return;

        if (trackedDirection == null) {
            resetEvidenceWindow();
            return;
        }
        if (evidenceDirection != trackedDirection) {
            resetEvidenceWindow();
            evidenceDirection = trackedDirection;
        }
        boolean support = assessment.createEvidenceEligible()
                && assessment.candidateGoalType() == trackedDirection;
        boolean contradiction = assessment.invalidateEvidenceEligible()
                && assessment.currentGoalType() == trackedDirection;
        evidenceWindow.addLast(new WindowSample(tick, trackedDirection, support, contradiction));
        while (evidenceWindow.size() > EVIDENCE_WINDOW_TICKS) evidenceWindow.removeFirst();
        supportStreak = support
                ? Math.min(EVIDENCE_WINDOW_TICKS, supportStreak + 1) : 0;
        contradictionStreak = contradiction
                ? Math.min(EVIDENCE_WINDOW_TICKS, contradictionStreak + 1) : 0;
        if (support || contradiction) {
            if (firstQualifyingTick < 0) firstQualifyingTick = tick;
            lastQualifyingTick = tick;
        }
        if (assessment.candidateGoalType() != null) {
            if (evidenceDirection != assessment.candidateGoalType()) {
                crossDirectionStabilizationCount = 0;
            }
            if (support && evidenceDirection == assessment.candidateGoalType()) {
                crossDirectionStabilizationCount = Math.min(EVIDENCE_WINDOW_TICKS,
                        crossDirectionStabilizationCount + 1);
            }
        }
    }

    private boolean qualifiesInvalidation(
            BlackSharkGoalEvidenceAssessment assessment,
            BlackSharkShadowGoal activeGoal,
            long settledHoldings,
            int tick) {
        if (!assessment.invalidateEvidenceEligible()
                || contradictionStreak < INVALIDATE_CONTRADICTION_STREAK
                || contradictionCount() < MIN_INVALIDATE_CONTRADICTION_COUNT) {
            return false;
        }
        int progressTicks = Math.max(0,
                tick - activeGoal.lastMeaningfulSettledProgressTick());
        return progressTicks >= NO_PROGRESS_MIN_TICKS
                && !activeGoal.completed(settledHoldings);
    }

    private boolean requiresCrossDirectionStabilization(
            GoalType candidateType, BlackSharkShadowGoal terminalGoal) {
        return terminalGoal != null
                && terminalGoal.state() == ShadowGoalState.INVALIDATED
                && candidateType != null
                && candidateType != terminalGoal.goalType();
    }

    private int sameDirectionCooldownRemaining(GoalType type, int tick) {
        return type == null ? 0
                : Math.max(0, sameDirectionCooldownUntil.getOrDefault(type, -1) - tick);
    }

    private int supportCount() {
        return (int) evidenceWindow.stream()
                .filter(WindowSample::support)
                .count();
    }

    private int contradictionCount() {
        return (int) evidenceWindow.stream()
                .filter(WindowSample::contradiction)
                .count();
    }

    private GoalEvidenceState evidenceState(
            int tick,
            GoalType activeGoalType,
            ShadowGoalState lifecycle,
            int meaningfulProgressTick,
            GoalDecisionOperation operation,
            GoalDecisionReason reason,
            int lastTick) {
        int noProgress = 0;
        if (lastTick >= 0 && meaningfulProgressTick >= 0) {
            noProgress = Math.max(0, lastTick - meaningfulProgressTick);
        }
        return new GoalEvidenceState(actorId, activeGoalType,
                lifecycle == null ? ShadowGoalState.ACTIVE : lifecycle,
                supportStreak, supportCount(), contradictionStreak, contradictionCount(),
                firstQualifyingTick, lastQualifyingTick, meaningfulProgressTick, noProgress,
                crossDirectionStabilizationCount, conflictCount, uncertaintyCount,
                sameDirectionCooldownRemaining(activeGoalType, tick), operation, reason,
                lastTick);
    }

    private void resetEvidenceWindow() {
        evidenceWindow.clear();
        supportStreak = 0;
        contradictionStreak = 0;
        firstQualifyingTick = -1;
        lastQualifyingTick = -1;
        crossDirectionStabilizationCount = 0;
    }

    private static GoalDecisionReason reasonFor(
            BlackSharkGoalCandidate.Feasibility feasibility) {
        return switch (feasibility) {
            case NO_CASH_CAPACITY -> GoalDecisionReason.NO_CASH_CAPACITY;
            case NO_SETTLED_SHARES -> GoalDecisionReason.NO_SETTLED_SHARES;
            case NO_AVAILABLE_SHARES -> GoalDecisionReason.NO_SETTLED_SHARES;
            case INVALID_MARKET -> GoalDecisionReason.ACCOUNT_INFEASIBLE;
            case ACCOUNT_INFEASIBLE -> GoalDecisionReason.ACCOUNT_INFEASIBLE;
            case NO_ACCOUNT_CANDIDATE -> GoalDecisionReason.NO_ACCOUNT_CANDIDATE;
            case ELIGIBLE -> GoalDecisionReason.SUPPORT_ENVELOPE_NOT_MET;
        };
    }

    private boolean riskPause(RiskAssessment risk) {
        return risk != null && (risk.riskActive() || risk.defensiveRequired()
                || risk.fallbackActive() || risk.state() == RiskAssessment.State.DEFENSIVE);
    }

    private boolean riskResolved(RiskAssessment risk) {
        return risk != null && !riskPause(risk) && !risk.fallbackActive()
                && (risk.resolved() || risk.state() == RiskAssessment.State.NORMAL
                || risk.state() == RiskAssessment.State.RESOLVED);
    }

    private void validateContext(AgentRuntimeContext context) {
        if (!actorId.equals(context.agentId())) {
            throw new IllegalArgumentException("Black Shark context owner mismatch");
        }
        if (context.tick() != context.marketSnapshot().tick()) {
            throw new IllegalArgumentException("Black Shark context tick mismatch");
        }
    }

    private void validateGoal(BlackSharkShadowGoal goal) {
        if (goal == null) return;
        if (!actorId.equals(goal.ownerAgentId()) || !symbol.equals(goal.symbol())) {
            throw new IllegalArgumentException("Black Shark shadow Goal owner mismatch");
        }
    }

    private static BlackSharkShadowGoal normalizeActive(BlackSharkShadowGoal goal) {
        return goal != null && !goal.state().terminal() ? goal : null;
    }

    private static BlackSharkShadowGoal terminalOf(BlackSharkShadowGoal goal) {
        return goal != null && goal.state().terminal() ? goal : null;
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }

    private record WindowSample(
            int tick, GoalType direction, boolean support, boolean contradiction) { }

    /** Immutable decision output plus the exact inputs selected for mutation and trace. */
    public record Evaluation(
            GoalDecision decision,
            BlackSharkGoalEvidenceAssessment assessment,
            BlackSharkGoalCandidate selectedCandidate,
            BlackSharkShadowGoal observedCurrentGoal,
            BlackSharkShadowGoal lastTerminalGoal) {
        public Evaluation {
            decision = Objects.requireNonNull(decision, "decision");
            assessment = Objects.requireNonNull(assessment, "assessment");
        }

        public GoalEvidenceState evidenceState() {
            return decision.evidenceState();
        }
    }
}
