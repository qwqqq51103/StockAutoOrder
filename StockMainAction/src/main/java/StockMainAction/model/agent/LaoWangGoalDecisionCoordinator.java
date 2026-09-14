package StockMainAction.model.agent;

import StockMainAction.model.agent.policy.AgentGoalPolicy;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.strategy.TacticalAssessment;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Sole owner of Lao Wang's Belief-aware Goal decisions and private decision
 * state.
 *
 * <p>The coordinator mutates only its actor-private {@link ShadowGoal} state
 * and bounded evidence clocks. It never invokes AgentGoal transition methods,
 * creates an OrderIntent, or touches an account/market object. GOAL_SHADOW and
 * GOAL_AWARE deliberately share this decision engine; their mutation targets
 * are selected by the caller.</p>
 */
public final class LaoWangGoalDecisionCoordinator {
    public static final int EVIDENCE_WINDOW_TICKS = 8;
    public static final int CREATE_SUPPORT_STREAK = 2;
    public static final int MIN_CREATE_SUPPORT_COUNT = 3;
    public static final int INVALIDATE_CONTRADICTION_STREAK = 3;
    public static final int MIN_INVALIDATE_CONTRADICTION_COUNT = 3;
    public static final int CROSS_DIRECTION_STABLE_TICKS = 3;
    public static final int SAME_DIRECTION_COOLDOWN_TICKS = 50;
    public static final int NO_PROGRESS_MIN_TICKS = 1;

    private final String actorId;
    private final String symbol;
    private final LaoWangBeliefGoalInterpreter interpreter;
    private final Deque<WindowSample> evidenceWindow = new ArrayDeque<>();
    private final Map<GoalType, Integer> sameDirectionCooldownUntil =
            new EnumMap<>(GoalType.class);

    private ShadowGoal shadowGoal;
    private ShadowGoal lastTerminalGoal;
    private GoalType lastDirectionCandidate;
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

    public LaoWangGoalDecisionCoordinator(String actorId, String symbol) {
        this(actorId, symbol, new LaoWangBeliefGoalInterpreter());
    }

    public LaoWangGoalDecisionCoordinator(
            String actorId, String symbol, LaoWangBeliefGoalInterpreter interpreter) {
        this.actorId = requireNonBlank(actorId, "actorId");
        this.symbol = requireNonBlank(symbol, "symbol");
        this.interpreter = Objects.requireNonNull(interpreter, "interpreter");
    }

    public synchronized Evaluation evaluate(
            AgentRuntimeContext context,
            BeliefView beliefView,
            AgentGoalPolicy.GoalProposal accountCandidate,
            CandidateFeasibility candidateFeasibility,
            TacticalAssessment tactical,
            RiskAssessment risk) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(beliefView, "beliefView");
        Objects.requireNonNull(candidateFeasibility, "candidateFeasibility");
        int tick = context.tick();
        if (lastEvaluation != null && lastEvaluatedTick == tick) {
            duplicateGoalEvaluationCount++;
            return lastEvaluation;
        }
        if (tick < lastEvaluatedTick) {
            throw new IllegalArgumentException("shadow Goal ticks must be monotonic");
        }

        if (shadowGoal != null && shadowGoal.state().terminal()
                && shadowGoal.updatedTick() < tick) {
            lastTerminalGoal = shadowGoal;
            shadowGoal = null;
            resetEvidenceWindow();
        }

        GoalType currentType = shadowGoal == null ? null : shadowGoal.goalType();
        GoalType candidateType = accountCandidate == null ? null : accountCandidate.goalType();
        GoalEvidenceAssessment assessment = interpreter.assess(
                beliefView, candidateType, currentType, tick);
        GoalTacticalSignal tacticalSignal = LaoWangTacticalReconciliation.classify(
                currentType == null ? candidateType : currentType, tactical, risk);
        boolean riskPause = riskPause(risk);

        if (shadowGoal != null) {
            shadowGoal = shadowGoal.advanceSettledProgress(
                    context.settledHoldings(), tick, riskPause || shadowGoal.state() == ShadowGoalState.PAUSED);
            if (shadowGoal.completed(context.settledHoldings())) {
                shadowGoal = shadowGoal.complete(tick);
                return remember(decision(tick, GoalDecisionOperation.KEEP,
                        GoalDecisionReason.COMPLETED, "COMPLETED", assessment,
                        tacticalSignal, risk, true, false));
            }
        }

        if (shadowGoal != null && !shadowGoal.state().terminal()) {
            if (riskPause) {
                boolean enteredPause = shadowGoal.state() == ShadowGoalState.ACTIVE;
                if (enteredPause) shadowGoal = shadowGoal.pause(tick);
                GoalDecisionOperation operation = enteredPause
                        ? GoalDecisionOperation.PAUSE : GoalDecisionOperation.KEEP;
                GoalDecisionReason reason = risk != null && risk.fallbackActive()
                        ? GoalDecisionReason.RISK_FALLBACK : GoalDecisionReason.RISK_PAUSE;
                return remember(decision(tick, operation, reason, reason.name(), assessment,
                        tacticalSignal, risk, false, false));
            }

            boolean riskRecovering = shadowGoal.state() == ShadowGoalState.PAUSED;
            if (riskRecovering) {
                if (risk == null || !risk.resolved() || risk.fallbackActive()) {
                    return remember(decision(tick, GoalDecisionOperation.KEEP,
                            risk != null && risk.fallbackActive()
                                    ? GoalDecisionReason.RISK_FALLBACK
                                    : GoalDecisionReason.RISK_RECOVERING,
                            "RISK_RECOVERING", assessment, tacticalSignal, risk, false, false));
                }
                updateEvidence(assessment, false, candidateType, tick);
                if (qualifiesInvalidation(assessment, context.settledHoldings(), tick)) {
                    return invalidate(tick, assessment, tacticalSignal, risk);
                }
                shadowGoal = shadowGoal.resume(tick);
                return remember(decision(tick, GoalDecisionOperation.RESUME,
                        GoalDecisionReason.RISK_RESUME, "RISK_RESUME", assessment,
                        tacticalSignal, risk, false, false));
            }

            updateEvidence(assessment, false, candidateType, tick);
            if (assessment.conflictState() == GoalConflictState.GENUINE_AND_EXHAUSTED) {
                return remember(decision(tick, GoalDecisionOperation.KEEP,
                        GoalDecisionReason.CONFLICT, "CONFLICT_KEEP", assessment,
                        tacticalSignal, risk, false, false));
            }
            if (qualifiesInvalidation(assessment, context.settledHoldings(), tick)) {
                return invalidate(tick, assessment, tacticalSignal, risk);
            }
            GoalDecisionReason reason = assessment.primaryContradiction()
                    ? GoalDecisionReason.CONTRADICTION_ENVELOPE_NOT_MET
                    : tacticalSignal == GoalTacticalSignal.MEANINGFUL_OPPOSITE
                    ? GoalDecisionReason.TACTICAL_OPPOSITE_OBSERVED
                    : GoalDecisionReason.KEEP_ACTIVE;
            return remember(decision(tick, GoalDecisionOperation.KEEP, reason,
                    reason.name(), assessment, tacticalSignal, risk, false, false));
        }

        if (accountCandidate == null || candidateFeasibility == CandidateFeasibility.NO_ACCOUNT_CANDIDATE) {
            return remember(decision(tick, GoalDecisionOperation.NO_GOAL,
                    GoalDecisionReason.NO_ACCOUNT_CANDIDATE, "NO_ACCOUNT_CANDIDATE",
                    assessment, tacticalSignal, risk, false, false));
        }
        if (candidateFeasibility != CandidateFeasibility.ELIGIBLE) {
            GoalDecisionReason reason = reasonFor(candidateFeasibility);
            return remember(decision(tick, GoalDecisionOperation.NO_GOAL, reason,
                    candidateFeasibility.name(), assessment, tacticalSignal, risk, false, false));
        }

        updateEvidence(assessment, false, candidateType, tick);
        if (assessment.conflictState() == GoalConflictState.GENUINE_AND_EXHAUSTED) {
            return remember(decision(tick, GoalDecisionOperation.NO_GOAL,
                    GoalDecisionReason.CONFLICT, "CONFLICT_NO_GOAL", assessment,
                    tacticalSignal, risk, false, false));
        }
        if (assessment.uncertainty() && !assessment.createEvidenceEligible()) {
            return remember(decision(tick, GoalDecisionOperation.NO_GOAL,
                    assessment.staleOnly() ? GoalDecisionReason.STALE_EVIDENCE
                            : assessment.retiredOnly() ? GoalDecisionReason.RETIRED_EVIDENCE
                            : GoalDecisionReason.UNCERTAIN_EVIDENCE,
                    assessment.reasonCode(), assessment, tacticalSignal, risk, false, false));
        }
        if (!assessment.createEvidenceEligible()
                || supportStreak < CREATE_SUPPORT_STREAK
                || supportCount() < MIN_CREATE_SUPPORT_COUNT) {
            return remember(decision(tick, GoalDecisionOperation.NO_GOAL,
                    GoalDecisionReason.SUPPORT_ENVELOPE_NOT_MET,
                    "SUPPORT_ENVELOPE_NOT_MET", assessment, tacticalSignal, risk, false, false));
        }

        int cooldown = sameDirectionCooldownRemaining(candidateType, tick);
        if (cooldown > 0) {
            return remember(decision(tick, GoalDecisionOperation.NO_GOAL,
                    GoalDecisionReason.SAME_DIRECTION_COOLDOWN,
                    "SAME_DIRECTION_COOLDOWN", assessment, tacticalSignal, risk, false, false));
        }
        if (requiresCrossDirectionStabilization(candidateType)
                && crossDirectionStabilizationCount < CROSS_DIRECTION_STABLE_TICKS) {
            return remember(decision(tick, GoalDecisionOperation.NO_GOAL,
                    GoalDecisionReason.CROSS_DIRECTION_STABILIZATION,
                    "CROSS_DIRECTION_STABILIZATION", assessment, tacticalSignal, risk, false, false));
        }

        int baseline = (int) Math.min(Integer.MAX_VALUE, context.settledHoldings());
        int createdTick = Math.addExact(tick, 1);
        String goalId = actorId + ".shadow.goal." + nextGoalSequence++;
        shadowGoal = ShadowGoal.create(goalId, actorId, symbol, candidateType,
                baseline, accountCandidate.targetDeltaShares(), createdTick);
        lastDirectionCandidate = candidateType;
        return remember(decision(tick, GoalDecisionOperation.CREATE,
                GoalDecisionReason.CREATE_SUPPORT_ENVELOPE, "CREATE_T_PLUS_1",
                assessment, tacticalSignal, risk, true, false));
    }

    public synchronized void reset() {
        shadowGoal = null;
        lastTerminalGoal = null;
        lastDirectionCandidate = null;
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

    /**
     * Adopts a live actual Goal after a mode-boundary ownership handoff.
     * Evidence clocks are reset so re-entry cannot use stale Belief evidence to
     * create a new Goal, while the already-existing intent remains persistent.
     */
    public synchronized void adoptActualGoal(
            AgentGoal goal, GoalProgress progress, int boundaryTick) {
        Objects.requireNonNull(goal, "goal");
        Objects.requireNonNull(progress, "progress");
        if (boundaryTick < 0) throw new IllegalArgumentException("boundaryTick must not be negative");
        reset();
        shadowGoal = ShadowGoal.adopt(goal, progress);
        lastDirectionCandidate = goal.goalType();
        lastEvaluatedTick = Math.max(-1, boundaryTick - 1);
    }

    public synchronized ShadowGoal currentShadowGoal() { return shadowGoal; }
    public synchronized ShadowGoal lastTerminalGoal() { return lastTerminalGoal; }
    public synchronized long duplicateGoalEvaluationCount() { return duplicateGoalEvaluationCount; }

    private Evaluation invalidate(
            int tick, GoalEvidenceAssessment assessment,
            GoalTacticalSignal tacticalSignal, RiskAssessment risk) {
        GoalType invalidatedType = shadowGoal.goalType();
        shadowGoal = shadowGoal.invalidate(tick);
        lastTerminalGoal = shadowGoal;
        sameDirectionCooldownUntil.put(invalidatedType, tick + SAME_DIRECTION_COOLDOWN_TICKS);
        lastDirectionCandidate = invalidatedType;
        return remember(decision(tick, GoalDecisionOperation.INVALIDATE,
                GoalDecisionReason.INVALIDATE_CONTRADICTION_ENVELOPE,
                "INVALIDATE_CONTRADICTION_ENVELOPE", assessment,
                tacticalSignal, risk, false, false));
    }

    private GoalDecision decision(
            int tick, GoalDecisionOperation operation, GoalDecisionReason reason,
            String reasonCode, GoalEvidenceAssessment assessment,
            GoalTacticalSignal tacticalSignal, RiskAssessment risk,
            boolean nextTickEligible, boolean sameTickOpposite) {
        GoalEvidenceState state = evidenceState(tick, operation, reason);
        return new GoalDecision(tick, operation, reason, reasonCode,
                shadowGoal == null ? null : shadowGoal.goalId(),
                assessment.candidateGoalType(), assessment.currentGoalType(), assessment,
                state, tacticalSignal, risk, nextTickEligible, sameTickOpposite);
    }

    private Evaluation remember(GoalDecision decision) {
        lastEvaluatedTick = decision.tick();
        lastEvaluation = new Evaluation(decision, shadowGoal,
                lastTerminalGoal, evidenceState(decision.tick(), decision.operation(), decision.reason()));
        return lastEvaluation;
    }

    private void updateEvidence(
            GoalEvidenceAssessment assessment, boolean riskFrozen,
            GoalType candidateType, int tick) {
        if (assessment.conflictState() != GoalConflictState.NONE) conflictCount++;
        if (assessment.uncertainty()) uncertaintyCount++;
        if (riskFrozen) return;

        boolean support = assessment.createEvidenceEligible();
        boolean contradiction = assessment.invalidateEvidenceEligible();
        evidenceWindow.addLast(new WindowSample(tick, support, contradiction));
        while (evidenceWindow.size() > EVIDENCE_WINDOW_TICKS) evidenceWindow.removeFirst();
        supportStreak = support
                ? Math.min(EVIDENCE_WINDOW_TICKS, supportStreak + 1) : 0;
        contradictionStreak = contradiction
                ? Math.min(EVIDENCE_WINDOW_TICKS, contradictionStreak + 1) : 0;
        if (support || contradiction) {
            if (firstQualifyingTick < 0) firstQualifyingTick = tick;
            lastQualifyingTick = tick;
        }
        if (candidateType != null && support && lastTerminalGoal != null
                && candidateType != lastTerminalGoal.goalType()) {
            if (lastDirectionCandidate == candidateType) {
                crossDirectionStabilizationCount++;
            } else {
                crossDirectionStabilizationCount = 1;
                lastDirectionCandidate = candidateType;
            }
        } else if (candidateType != null && candidateType != lastDirectionCandidate) {
            lastDirectionCandidate = candidateType;
            crossDirectionStabilizationCount = 0;
        }
    }

    private boolean qualifiesInvalidation(
            GoalEvidenceAssessment assessment, long settledHoldings, int tick) {
        if (!assessment.invalidateEvidenceEligible()
                || contradictionStreak < INVALIDATE_CONTRADICTION_STREAK
                || contradictionCount() < MIN_INVALIDATE_CONTRADICTION_COUNT
                || shadowGoal == null) return false;
        int progressTicks = Math.max(0, tick - shadowGoal.lastMeaningfulSettledProgressTick());
        return progressTicks >= NO_PROGRESS_MIN_TICKS
                && !shadowGoal.completed(settledHoldings);
    }

    private boolean riskPause(RiskAssessment risk) {
        return risk != null && (risk.riskActive() || risk.defensiveRequired()
                || risk.fallbackActive() || risk.state() == RiskAssessment.State.DEFENSIVE);
    }

    private int supportCount() {
        return (int) evidenceWindow.stream().filter(WindowSample::support).count();
    }

    private int contradictionCount() {
        return (int) evidenceWindow.stream().filter(WindowSample::contradiction).count();
    }

    private boolean requiresCrossDirectionStabilization(GoalType candidateType) {
        return lastTerminalGoal != null && candidateType != null
                && candidateType != lastTerminalGoal.goalType();
    }

    private int sameDirectionCooldownRemaining(GoalType type, int tick) {
        return type == null ? 0
                : Math.max(0, sameDirectionCooldownUntil.getOrDefault(type, -1) - tick);
    }

    private GoalEvidenceState evidenceState(int tick, GoalDecisionOperation operation,
            GoalDecisionReason reason) {
        int progressTick = shadowGoal == null
                ? -1 : shadowGoal.lastMeaningfulSettledProgressTick();
        int noProgress = progressTick < 0 ? 0 : Math.max(0, tick - progressTick);
        GoalType direction = shadowGoal == null ? null : shadowGoal.goalType();
        return new GoalEvidenceState(actorId, direction,
                shadowGoal == null ? ShadowGoalState.ACTIVE : shadowGoal.state(),
                supportStreak, supportCount(), contradictionStreak, contradictionCount(),
                firstQualifyingTick, lastQualifyingTick, progressTick, noProgress,
                crossDirectionStabilizationCount, conflictCount, uncertaintyCount,
                sameDirectionCooldownRemaining(direction, tick), operation, reason, tick);
    }

    private void resetEvidenceWindow() {
        evidenceWindow.clear();
        supportStreak = 0;
        contradictionStreak = 0;
        firstQualifyingTick = -1;
        lastQualifyingTick = -1;
        crossDirectionStabilizationCount = 0;
    }

    private static GoalDecisionReason reasonFor(CandidateFeasibility feasibility) {
        return switch (feasibility) {
            case OPEN_ORDER_OBSTRUCTION -> GoalDecisionReason.OPEN_ORDER_OBSTRUCTION;
            case NO_CASH_CAPACITY -> GoalDecisionReason.NO_CASH_CAPACITY;
            case NO_SETTLED_SHARES -> GoalDecisionReason.NO_SETTLED_SHARES;
            case INVALID_MARKET -> GoalDecisionReason.ACCOUNT_INFEASIBLE;
            case ACCOUNT_INFEASIBLE -> GoalDecisionReason.ACCOUNT_INFEASIBLE;
            case NO_ACCOUNT_CANDIDATE, ELIGIBLE -> GoalDecisionReason.NO_ACCOUNT_CANDIDATE;
        };
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }

    private record WindowSample(int tick, boolean support, boolean contradiction) { }

    public enum CandidateFeasibility {
        ELIGIBLE,
        NO_ACCOUNT_CANDIDATE,
        NO_CASH_CAPACITY,
        NO_SETTLED_SHARES,
        OPEN_ORDER_OBSTRUCTION,
        INVALID_MARKET,
        ACCOUNT_INFEASIBLE
    }

    public record Evaluation(
            GoalDecision decision,
            ShadowGoal shadowGoal,
            ShadowGoal lastTerminalGoal,
            GoalEvidenceState evidenceState) {
        public Evaluation {
            decision = Objects.requireNonNull(decision, "decision");
            evidenceState = Objects.requireNonNull(evidenceState, "evidenceState");
        }
    }
}
